#!/usr/bin/env python3
"""Generate a minimal SPDX 2.3 SBOM JSON listing runtime & tooling dependencies."""
from __future__ import annotations

import hashlib
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT_PATH = ROOT / "licenses" / "sbom.spdx.json"

PACKAGES = [
    ("myrightsgr-app", "1.0.0-alpha", "NOASSERTION", "Proprietary-All-Rights-Reserved", "Owner proprietary Android application"),
    ("org.jetbrains.kotlin:kotlin-stdlib", "2.3.20", "pkg:maven/org.jetbrains.kotlin/kotlin-stdlib@2.3.20", "Apache-2.0", "Runtime"),
    ("org.jetbrains.kotlinx:kotlinx-serialization-json", "1.10.0", "pkg:maven/org.jetbrains.kotlinx/kotlinx-serialization-json@1.10.0", "Apache-2.0", "Runtime"),
    ("org.jetbrains.kotlinx:kotlinx-coroutines-android", "1.10.2", "pkg:maven/org.jetbrains.kotlinx/kotlinx-coroutines-android@1.10.2", "Apache-2.0", "Runtime"),
    ("androidx.core:core-ktx", "1.17.0", "pkg:maven/androidx.core/core-ktx@1.17.0", "Apache-2.0", "Runtime"),
    ("androidx.appcompat:appcompat", "1.7.1", "pkg:maven/androidx.appcompat/appcompat@1.7.1", "Apache-2.0", "Runtime"),
    ("androidx.activity:activity-compose", "1.11.0", "pkg:maven/androidx.activity/activity-compose@1.11.0", "Apache-2.0", "Runtime"),
    ("androidx.lifecycle:lifecycle-runtime-ktx", "2.9.4", "pkg:maven/androidx.lifecycle/lifecycle-runtime-ktx@2.9.4", "Apache-2.0", "Runtime"),
    ("androidx.compose:compose-bom", "2025.08.00", "pkg:maven/androidx.compose/compose-bom@2025.08.00", "Apache-2.0", "Runtime BOM"),
    ("androidx.work:work-runtime-ktx", "2.10.5", "pkg:maven/androidx.work/work-runtime-ktx@2.10.5", "Apache-2.0", "Runtime"),
    ("com.google.crypto.tink:tink-android", "1.18.0", "pkg:maven/com.google.crypto.tink/tink-android@1.18.0", "Apache-2.0", "Runtime Crypto"),
    ("com.android.billingclient:billing-ktx", "9.2.1", "pkg:maven/com.android.billingclient/billing-ktx@9.2.1", "LicenseRef-Android-SDK-License-Agreement", "Runtime Play Billing"),
]


def main() -> int:
    catalog_path = ROOT / "apps" / "android" / "app" / "src" / "main" / "assets" / "catalog.json"
    catalog_sha = hashlib.sha256(catalog_path.read_bytes()).hexdigest() if catalog_path.exists() else "NOT_BUILT"

    sbom = {
        "spdxVersion": "SPDX-2.3",
        "dataLicense": "CC0-1.0",
        "SPDXID": "SPDXRef-DOCUMENT",
        "name": "MyRightsGR-SBOM",
        "documentNamespace": "https://myrights.gr/spdx/1.0.0-alpha",
        "creationInfo": {
            "created": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "creators": ["Tool: myrightsgr-generate-sbom-1.0"],
            "comment": "Seed manifest-level SBOM. Re-generate from resolved Gradle lockfile before Play Store release.",
        },
        "packages": [
            {
                "SPDXID": f"SPDXRef-Pkg-{idx}",
                "name": name,
                "versionInfo": ver,
                "downloadLocation": "NOASSERTION",
                "licenseConcluded": lic,
                "licenseDeclared": lic,
                "comment": note,
                "externalRefs": (
                    [{"referenceCategory": "PACKAGE-MANAGER", "referenceType": "purl", "referenceLocator": purl}]
                    if purl != "NOASSERTION"
                    else []
                ),
            }
            for idx, (name, ver, purl, lic, note) in enumerate(PACKAGES, start=1)
        ]
        + [
            {
                "SPDXID": "SPDXRef-Catalog",
                "name": "myrightsgr-catalog-json",
                "versionInfo": "2026.12.24.1",
                "downloadLocation": "NONE",
                "licenseConcluded": "LicenseRef-Proprietary-All-Rights-Reserved",
                "licenseDeclared": "LicenseRef-Proprietary-All-Rights-Reserved",
                "checksums": [{"algorithm": "SHA256", "checksumValue": catalog_sha}],
                "comment": "Original bilingual catalog summaries; no verbatim CC-BY-SA text copied.",
            }
        ],
    }

    OUT_PATH.write_text(json.dumps(sbom, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Generated {OUT_PATH} with {len(sbom['packages'])} entries.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
