# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability, privacy issue, unauthorized URL redirect, catalog signature bypass, or personal-data leak in **MyRightsGR / Δικαιώματα**, please report it privately to:

- Security contact: `[SECURITY_CONTACT_EMAIL]` *(to be replaced by the owner before public launch)*

Do **not** open a public GitHub issue containing exploit details, credentials, or personal data.

## Security Architecture Summary

- **Local-first storage:** No app backend, product analytics or cloud inference. The standard preview cannot initialize Firebase. A separately configured release can offer [consent-based crash reporting](docs/PRIVACY_AND_STORE_REVIEW.md).
- **OS-backed encryption:** Case data and evidence attachments are encrypted locally with AES-256-GCM keys protected by Android Keystore (`MasterKey` / Tink AEAD).
- **Backup exclusion:** `android:allowBackup="false"` and explicit `dataExtractionRules` prevent OS cloud backups of encrypted vaults or keys.
- **Network restriction:** HTTPS-only `network_security_config.xml`; the core works offline. Only the explicitly configured reporting release can include `INTERNET`.
- **Domain allowlist & anti-phishing:** Handoff adapters only open verified HTTPS URLs matching the authority's `official_domain` or verified official email addresses.
- **Catalog integrity:** Catalog updates are verified with Ed25519 digital signatures, SHA-256 hashes, expiry dates, and anti-rollback version checks before atomic installation.
- **Signing key separation:** Android app release signing keys and catalog Ed25519 signing keys are kept separate and strictly offline (never committed to Git).
- **No automated Taxisnet / CAPTCHA bypass:** Authentication-gated government portals always open in the user's external system browser.
- **Redaction safety:** Original evidence files remain unmodified; redactions create separate copies.
- **AI isolation:** Any future optional on-device SLM runs sandboxed with zero network access, zero filesystem access outside its sandbox, and zero credential access.

## Key Loss Notice

Because keys remain exclusively on the user's device and no cloud backup exists, factory-resetting a device or clearing app data without a user-exported encrypted backup permanently destroys local case records.
