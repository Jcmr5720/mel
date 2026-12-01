# Contributing to MEL

Thank you for helping improve this open-source Android remote camera.

1. Read [README](README.md) and [SECURITY.md](SECURITY.md).
2. Search existing issues before opening a bug or proposing a feature. Include device model, Android version, app version and steps to reproduce; redact PINs, fingerprints, tokens and personal data.
3. Fork, create a descriptive feature branch, and keep changes focused in the relevant module.
4. Run `./gradlew --no-daemon testDebugUnitTest assembleDebug`. For camera/transport changes, also test two physical Android devices, including wrong fingerprint, revocation, interrupted downloads and reconnect.
5. Open a pull request with a concise summary, test results and screenshots where relevant.

No proprietary credentials, signing keys, private media or unpublished APKs in commits. Contributions follow the repository's GPL-3.0 license. Security issues must be reported privately.
