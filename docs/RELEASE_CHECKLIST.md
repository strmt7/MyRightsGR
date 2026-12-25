# Release Checklist (P0–P3 Gates — Do Not Publish Until All Pass)

## P0 — Foundations
- [x] Monorepo layout mirroring PDF B/17 (no `services/api`)
- [x] Proprietary `LICENSE`, bilingual EULAs, `license-policy.json`, `THIRD_PARTY_NOTICES.md`
- [x] Zero-leak / zero-cost / license compliance script (`tools/compliance/check_all.py`)
- [x] Verified schema & 18 authorities / 32 procedures / 25 primary sources / 11 bilingual templates
- [x] Deterministic Rights Graph engine + golden test suite (224 seed scenarios)
- [ ] Owner switches GitHub repo to **Private**
- [ ] Owner confirms ADR-001 (Native Android Kotlin/Compose) and `applicationId`

## P1 — Case Management & Security
- [x] Android Keystore + Tink AES-256-GCM encrypted vault
- [x] Copy-safe image redaction dialog (original untouched)
- [x] Built-in `PdfDocument` exporter with EU AI Act Art. 50 origin metadata
- [x] On-device `WorkManager` deadline reminders (verified deadlines only)
- [x] SHA-256 `ConsentToken` handoff gate & `UNKNOWN` retry blocker
- [x] Greek (`Δικαιώματα`) default + English (`MyRightsGR`) localization + `locales_config.xml`
- [x] Google Play Billing 9.2.1 integration (`myrights_pro_lifetime`)
- [x] Full Gradle debug build (`:apps:android:app:assembleDebug` succeeded; smoke test on physical device/emulator pending)
- [ ] Verify resolved transitive dependency licenses from Gradle lockfile & update `sbom.spdx.json`

## P2 — Optional Local AI (Deferred Post-v1.0)
- [ ] Physical Android profiling on 4 / 6 / 8 / 12 GB RAM devices (`tests/device/`)
- [ ] Expand `tests/golden/` from 224 seed cases to ≥2,000 lawyer-reviewed cases
- [ ] AI red-team test suite (PDF injection, fake citations, recipient spoofing)

## P3 — Production Launch
- [ ] Independent Greek legal review & sign-off of all rules (`review_status = "reviewed"`)
- [ ] Replace all `[LEGAL_ENTITY_OR_OWNER_NAME]` / email placeholders
- [ ] Complete UNIQUE-01 checks on Product Hunt, CORDIS, and Espacenet
- [ ] Provision offline Ed25519 catalog-signing keypair & pin public key in `CatalogRepository.kt`
- [ ] Provision offline Android release keystore & enable Play App Signing
- [ ] Create `myrights_pro_lifetime` in Google Play Console & complete Data Safety + Tax setup
- [ ] Verify zero `INTERNET` permission in final merged release manifest AND test Play Billing IPC purchase/restore on a real device with `tools:node="remove"` active
- [ ] User interviews (20 citizens, 5 domain experts per PDF B/19) & closed beta pilot
