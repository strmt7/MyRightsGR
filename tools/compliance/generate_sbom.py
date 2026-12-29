"""Build notices for each profile and SPDX inventories for release graphs offline."""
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
PLAY = "LicenseRef-Play-Core-SDK"


def sha(data):
    return hashlib.sha256(data).hexdigest()


def graph(path, name="releaseRuntimeClasspath"):
    return {line.partition("=")[0] for line in path.read_text().splitlines()
            if name in line.partition("=")[2].split(",")}


def evaluation():
    name = "assistantRuntimeClasspath"
    local = graph(APP / "gradle.lockfile", name)
    base = graph(APP / "delivery.lockfile", name)
    delivery = graph(APP.parent / "conversation/gradle.lockfile", name)
    ordinary = json.loads((LICENSES / "runtime-metadata.json").read_bytes())
    extras = json.loads((LICENSES / "evaluation-metadata.json").read_bytes())
    if not base < delivery or any(coord.startswith("com.google.ai.edge.") for coord in base):
        raise SystemExit("Base and feature runtime versions differ or engine is no longer on demand")
    play = {coord for coord in delivery if coord.startswith("com.google.android.play:")}
    if not play or not play <= base or delivery - play != local or delivery - ordinary.keys() != extras.keys():
        raise SystemExit("Review changed evaluation dependencies")
    for coord, source in extras.items():
        required = PLAY if coord in play else "Apache-2.0"
        group, artifact, version = coord.split(":")
        suffix = group.replace(".", "/") + f"/{artifact}/{version}/{artifact}-{version}.pom"
        if (source["declared"] != required
                or source["url"] not in (f"https://dl.google.com/dl/android/maven2/{suffix}",
                                         f"https://repo.maven.apache.org/maven2/{suffix}")
                or any(not re.fullmatch("[0-9a-f]{64}", source[key]) for key in ("pom_sha256", "archive_sha256"))):
            raise SystemExit(f"Review evaluation dependency {coord}")
    result = {}
    for folder, runtime in (("bundledEngine", local), ("play", delivery)):
        records = ordinary | extras
        result[APP / f"src/{folder}/assets/open_source_licenses.txt"] = license_list(sorted(runtime), records)
    return result


def license_list(locked, metadata):
    notices = []
    for coord in locked:
        license_id = metadata[coord]["declared"]
        notices.append(f"{coord}  {license_id}")
        if license_id == "BSD-3-Clause":
            notices.append("Protocol Buffers. Copyright 2008 Google Inc. All rights reserved. BSD terms in the component licence.")
    if any(metadata[coord]["declared"] == PLAY for coord in locked):
        notices.extend(["", "Play Core SDK terms • https://developer.android.com/guide/playcore/license"])
    notices.extend(["", "Android SDK terms • https://developer.android.com/studio/terms", "",
                    (LICENSES / "Apache-2.0.txt").read_text(encoding="utf-8").rstrip(), ""])
    return "\n".join(notices)


def generate(reporting=False):
    lock = "reporting.lockfile" if reporting else "gradle.lockfile"
    assets = APP / "src/reporting/assets" if reporting else ASSETS
    locked = sorted(graph(APP / lock))
    metadata = json.loads((LICENSES / "runtime-metadata.json").read_bytes())
    if not locked or not set(locked) <= metadata.keys() or (reporting and locked != sorted(metadata)):
        raise SystemExit("Release lock and reviewed POM inventory differ. Review new or removed dependencies.")
    manifest = json.loads((ASSETS / "catalog_manifest.json").read_bytes())
    catalog_hash = sha((ASSETS / "catalog.json").read_bytes())
    if catalog_hash != manifest["sha256"]:
        raise SystemExit("Bundled catalog does not match the manifest")
    version = re.search(r'versionName = "([^"]+)"', (APP / "build.gradle.kts").read_text())[1]
    packages = []
    for coord in locked:
        record = metadata[coord]
        group, artifact, ver = coord.split(":")
        lic = record["declared"]
        if lic not in ("Apache-2.0", "BSD-3-Clause", SDK) or not re.fullmatch("[a-f0-9]{64}", record["pom_sha256"]):
            raise SystemExit(f"Review license evidence for {coord}")
        packages.append({
            "SPDXID": "SPDXRef-Module-" + sha(coord.encode())[:16],
            "name": f"{group}:{artifact}", "versionInfo": ver, "filesAnalyzed": False,
            "downloadLocation": record["url"].rsplit("/", 1)[0] + "/",
            "licenseDeclared": lic, "licenseConcluded": "NOASSERTION", "copyrightText": "NOASSERTION",
            "sourceInfo": f'POM SHA256 {record["pom_sha256"]}. See runtime-metadata.json for provenance.',
            "externalRefs": [{"referenceCategory": "PACKAGE-MANAGER", "referenceType": "purl",
                              "referenceLocator": f"pkg:maven/{group}/{artifact}@{ver}"}],
        })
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
            assets / "open_source_licenses.txt": license_list(locked, metadata)}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    for path, content in (generate() | generate(reporting=True) | evaluation()).items():
        if parser.parse_args().check:
            if not path.exists() or path.read_bytes() != content.encode():
                raise SystemExit(f"Stale generated file {path.name}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content.encode())
        print(path.name, sha(content.encode()))
