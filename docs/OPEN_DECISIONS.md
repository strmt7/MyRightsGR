# Open Decisions & Owner Action Items

The following items require **your explicit decision or action** before public commercial launch on Google Play:

1. **Repository Visibility (CRITICAL):** `MyRightsGR` is currently **PUBLIC** on GitHub. Review visibility before launch. The owner reserves commercial rights under [LICENSE](../LICENSE). [GitHub’s public repository terms](https://docs.github.com/en/site-policy/github-terms/github-terms-of-service#d-user-generated-content) still apply. Check build costs and access to diagnostics before changing visibility.
2. **Legal Entity & Contact Details (Zero-Leak Placeholders):** Replace these placeholders in `LICENSE`, `licenses/LICENSING.md`, `licenses/EULA_*.md`, `docs/PRIVACY_POLICY_EL_EN.md`, `SECURITY.md`, and the public store listing:
   - `[LEGAL_ENTITY_OR_OWNER_NAME]` (your legal name, sole proprietorship, or IKE/company)
   - `[REGISTERED_ADDRESS]`
   - `[LEGAL_CONTACT_EMAIL]` (consider a dedicated business/domain email!)
   - `[SECURITY_CONTACT_EMAIL]`
   - `[EFFECTIVE_DATE]`
3. **Architecture Confirmation (ADR-001):** Confirm **Native Android (Kotlin + Jetpack Compose)** vs rewriting in Flutter. Native Android was chosen because the app is Android-only and Android SDK/NDK/JDK 17 are installed locally while Flutter is not.
4. **Package ID (`applicationId`):** Currently set to `gr.myrights.app` — confirm ownership/availability on Google Play Console before first upload.
5. **Pricing & Free vs Pro Split:** A **€6.99 one-time** price is proposed (`myrights_pro_lifetime`), with routing + 112 + official links + 2 active cases free, and unlimited cases + Evidence Vault + redaction + PDF export + reminders + encrypted backup in Pro. Confirm or adjust price/limits.
6. **Test-Only Dependency License (`junit:junit` EPL-1.0):** Test-only (never shipped in APK/AAB). Confirm whether keeping it in `testImplementation` is acceptable or replacing with Apache-2.0 `kotlin.test`.
7. **Qualified Greek Legal Review (Mandatory Gate):** Have a Greek attorney review & sign off:
   - All 61 draft procedures, deadlines, exclusions, and statutory citations (currently `draft_needs_legal_review`)
   - `LICENSE`, `EULA_EL.md`, `EULA_EN.md`, `PRIVACY_POLICY_EL_EN.md`
   - EU AI Act Art. 50 & GDPR DPIA screening
8. **Offline Cryptographic Keys:** Generate and store strictly offline (never in Git!):
   - Android App Upload/Release Keystore (Google Play App Signing)
   - Ed25519 Catalog Signing Keypair (pin the public verification key as `catalog_public.b64`)
9. **On-device AI.** The release build uses local topic matching and guided questions. No model weights ship with it. See the [debug trial](ANDROID_REVIEW.md#customisation-and-conversation-checks). Evaluate performance, quality and redistribution terms before proposing any model for release.
10. **Development publication** uses the official GitHub CLI on the owner-authorized main branch with the authenticated account’s noreply identity. Publication of a release requires separate approval.
