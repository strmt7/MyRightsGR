# Open Decisions & Owner Action Items

The following items require **your explicit decision or action** before public commercial launch on Google Play:

1. **Repository Visibility (CRITICAL):** `MyRightsGR` is currently **PUBLIC** on GitHub. For a 100% proprietary commercial app ("zero rights for anybody else"), switch it to **Private** in GitHub Settings. (Not changed automatically.)
2. **Legal Entity & Contact Details (Zero-Leak Placeholders):** Replace these placeholders in `LICENSE`, `licenses/LICENSING.md`, `licenses/EULA_*.md`, `docs/PRIVACY_POLICY_EL_EN.md`, `SECURITY.md`, and `MyRightsAppRoot.kt`:
   - `[LEGAL_ENTITY_OR_OWNER_NAME]` (your legal name, sole proprietorship, or IKE/company)
   - `[REGISTERED_ADDRESS]`
   - `[LEGAL_CONTACT_EMAIL]` (consider a dedicated business/domain email!)
   - `[SECURITY_CONTACT_EMAIL]`
   - `[EFFECTIVE_DATE]`
3. **Architecture Confirmation (ADR-001):** Confirm **Native Android (Kotlin + Jetpack Compose)** vs rewriting in Flutter. Native Android was chosen because the app is Android-only and Android SDK/NDK/JDK 17 are installed locally while Flutter is not.
4. **Package ID (`applicationId`):** Currently set to `gr.myrights.app` — confirm ownership/availability on Google Play Console before first upload.
5. **Pricing & Free vs Pro Split:** Currently set to **€6.99 one-time** (`myrights_pro_lifetime`), with routing + 112 + official links + 2 active cases free, and unlimited cases + Evidence Vault + redaction + PDF export + reminders + encrypted backup in Pro. Confirm or adjust price/limits.
6. **Test-Only Dependency License (`junit:junit` EPL-1.0):** Test-only (never shipped in APK/AAB). Confirm whether keeping it in `testImplementation` is acceptable or replacing with Apache-2.0 `kotlin.test`.
7. **Qualified Greek Legal Review (Mandatory Gate):** Have a Greek attorney review & sign off:
   - All 32 procedures, deadlines, exclusions, and statutory citations (currently `draft_needs_legal_review`)
   - `LICENSE`, `EULA_EL.md`, `EULA_EN.md`, `PRIVACY_POLICY_EL_EN.md`
   - EU AI Act Art. 50 & GDPR DPIA screening
8. **Offline Cryptographic Keys:** Generate and store strictly offline (never in Git!):
   - Android App Upload/Release Keystore (Google Play App Signing)
   - Ed25519 Catalog Signing Keypair (pin public key in `CatalogRepository.kt`)
9. **Local AI Decision (Future v2):** Keep `deterministic_fallback` for v1.0 launch (recommended — zero risk, zero download, instant on all RAM tiers). Only approve a local SLM (`Qwen3.5-2B` etc.) after physical 6/8/12 GB Android profiling + ≥2,000 lawyer-reviewed GreekRightsBench scenarios.
10. **Git Commit / Push Strategy:** `git user.name` and `user.email` are unset locally (and we avoided inventing an identity or leaking personal details). Tell us how you want commits pushed to `MyRightsGR` (e.g., after making the repo Private, or using your GitHub noreply email).
