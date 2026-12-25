# ADR-001: Native Android (Kotlin + Jetpack Compose) vs Flutter

- **Status:** Accepted for v1.0-alpha (flagged for owner confirmation)
- **Date:** 2026-12-24

## Context

The base specification (*ΔΙΚΑΙΩΜΑ ΜΟΥ | v4.0*, Sections A4 & B/07) suggested *"Android-first, Flutter for future iOS."* The owner's explicit request specifies: **Android-only app** (`MyRightsGR` in English, `Δικαιώματα` default in Greek), with zero mandatory infrastructure cost, high security, on-device AI readiness, and Google Play one-time in-app billing.

## Environment Reality

- Installed locally: Android SDK 36/36.1, Build Tools 34–37, NDK 25.1, Android Studio, JDK 17, Gradle 9.4.1/9.5.0, AGP 9.1.0/9.2.0, Kotlin 2.3.20.
- Not installed locally: Flutter / Dart SDK.

## Decision

Build **native Android using Kotlin + Jetpack Compose + Material 3**, with pure-Kotlin JVM core modules (`packages/domain`, `packages/rules`, `packages/retrieval`, `packages/adapters`, `packages/inference`) mirroring Section B/17 of the specification.

## Consequences

**Advantages:**
- Matches the explicit Android-only requirement with zero cross-platform runtime RAM overhead (critical for 4/6/8 GB devices running future local SLMs via NDK + `llama.cpp`).
- First-class native integrations: Android Keystore + Tink AES-256-GCM, Google Play Billing Library 9.2.1, `PdfDocument`, `WorkManager`, Storage Access Framework, and Android 13+ per-app localized launcher names (`Δικαιώματα` / `MyRightsGR`).
- Pure-Kotlin core modules compile and test rapidly on JVM with zero emulator overhead.
- Runtime libraries remain Apache-2.0 / MIT (plus explicit Android SDK License Agreement exception for Play Billing).

**Trade-off:**
- A future iOS app would require either a native SwiftUI shell (potentially sharing logic via Kotlin Multiplatform later) or a Flutter rewrite. If iOS becomes a firm requirement, revisit this ADR before adding major UI screens.
