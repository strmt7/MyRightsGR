"""Build the app notices and SPDX inventory offline from the locked release graph."""
import argparse
import hashlib
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LICENSES = ROOT / "licenses"
APP = ROOT / "apps/android/app"
ASSETS = APP / "src/main/assets"
SDK = "LicenseRef-Android-SDK-License-Agreement"


def sha(data):
    return hashlib.sha256(data).hexdigest()


def generate(reporting=False):
    lock = "reporting.lockfile" if reporting else "gradle.lockfile"
    assets = APP / "src/reporting/assets" if reporting else ASSETS
    locked = sorted(line.split("=")[0] for line in (APP / lock).read_text().splitlines()
                    if line.endswith("=releaseRuntimeClasspath"))
    metadata = json.loads((LICENSES / "runtime-metadata.json").read_bytes())
    if not locked or not set(locked) <= metadata.keys() or (reporting and locked != sorted(metadata)):
        raise SystemExit("Release lock and reviewed POM inventory differ. Review new or removed dependencies.")
    manifest = json.loads((ASSETS / "catalog_manifest.json").read_bytes())
    catalog_hash = sha((ASSETS / "catalog.json").read_bytes())
    if catalog_hash != manifest["sha256"]:
        raise SystemExit("Bundled catalog does not match the manifest")
    version = re.search(r'versionName = "([^"]+)"', (APP / "build.gradle.kts").read_text())[1]
    packages = []
    notices = ["MyRightsGR • Third-party components", "", "Resolved release dependencies, including platform constraints.",
               "License identifiers reflect publisher metadata. Android SDK terms require separate review.", ""]
    for coord in locked:
        record = metadata[coord]
        group, artifact, ver = coord.split(":")
        lic = record["declared"]
        if lic not in ("Apache-2.0", "BSD-3-Clause", SDK) or not re.fullmatch("[a-f0-9]{64}", record["pom_sha256"]):
            raise SystemExit(f"Review license evidence for {coord}")
        notices.append(f"{coord}  {lic}")
        if lic == "BSD-3-Clause":
            notices.append("Protocol Buffers. Copyright 2008 Google Inc. All rights reserved. BSD terms in the component licence.")
        packages.append({
            "SPDXID": "SPDXRef-Module-" + sha(coord.encode())[:16],
            "name": f"{group}:{artifact}", "versionInfo": ver, "filesAnalyzed": False,
            "downloadLocation": record["url"].rsplit("/", 1)[0] + "/",
            "licenseDeclared": lic, "licenseConcluded": "NOASSERTION", "copyrightText": "NOASSERTION",
            "sourceInfo": f'POM SHA256 {record["pom_sha256"]}. See runtime-metadata.json for provenance.',
            "externalRefs": [{"referenceCategory": "PACKAGE-MANAGER", "referenceType": "purl",
                              "referenceLocator": f"pkg:maven/{group}/{artifact}@{ver}"}],
        })
    notices.extend(["", "Android SDK terms • https://developer.android.com/studio/terms", "",
                    (LICENSES / "Apache-2.0.txt").read_text(encoding="utf-8").rstrip(), ""])
    app = {"SPDXID": "SPDXRef-App", "name": "MyRightsGR", "versionInfo": version,
           "filesAnalyzed": False, "downloadLocation": "NOASSERTION", "licenseDeclared": "NOASSERTION",
           "licenseConcluded": "NOASSERTION", "copyrightText": "NOASSERTION"}
    catalog = {**app, "SPDXID": "SPDXRef-Catalog", "name": "catalog.json", "versionInfo": manifest["catalog_version"],
               "checksums": [{"algorithm": "SHA256", "checksumValue": catalog_hash}]}
    key = sha(json.dumps([app, packages, catalog], sort_keys=True).encode())
    target = LICENSES / ("reporting.spdx.json" if reporting else "sbom.spdx.json")
    old = json.loads(target.read_bytes()) if target.exists() else {}
    namespace = "https://myrights.gr/spdx/" + key
    if old.get("documentNamespace") == namespace:
        created = old["creationInfo"]["created"]
    else:
        from datetime import UTC, datetime
        created = datetime.now(UTC).strftime("%Y-%m-%dT%H:%M:%SZ")
    doc = {
        "spdxVersion": "SPDX-2.3", "dataLicense": "CC0-1.0", "SPDXID": "SPDXRef-DOCUMENT",
        "name": "MyRightsGR-SBOM", "documentNamespace": namespace,
        "creationInfo": {"created": created, "creators": ["Tool: myrightsgr-generate-sbom-2.0"],
                         "comment": "Resolved Gradle release graph. Final packaged files and notices require review."},
        "documentDescribes": [app["SPDXID"]], "packages": [app, catalog, *packages],
        "relationships": [{"spdxElementId": app["SPDXID"], "relationshipType": "DEPENDS_ON",
                           "relatedSpdxElement": x["SPDXID"]} for x in [catalog, *packages]],
        "hasExtractedLicensingInfos": [{"licenseId": SDK, "name": "Android Software Development Kit License",
                                       "extractedText": "Android Software Development Kit License",
                                       "seeAlsos": ["https://developer.android.com/studio/terms"]}],
    }
    return {target: json.dumps(doc, ensure_ascii=False, indent=2) + "\n",
            assets / "open_source_licenses.txt": "\n".join(notices)}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    for path, content in (generate() | generate(reporting=True)).items():
        if parser.parse_args().check:
            if not path.exists() or path.read_bytes() != content.encode():
                raise SystemExit(f"Stale generated file {path.name}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content.encode())
        print(path.name, sha(content.encode()))
