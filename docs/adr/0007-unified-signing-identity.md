# ADR-0007: Unified Signing Identity

Status: accepted by owner, 2026-12-09 (signing strategy only).

Use one owner-controlled app-signing identity for official Uptivue installations across RuStore, Google Play and standalone GitHub Releases. The owner reports having an existing release signing key used for RuStore releases and intended for Google Play. Reuse that key subject to verifying its suitability; do not generate or replace a main release key without owner authorization. No existing key material, parameters, fingerprints or store configuration have been inspected.

Distinguish the app-signing key (signs installed APKs) from store upload keys (authenticate uploaded bundles). Configure Play App Signing with the owner's existing app-signing identity and separate upload key where required; follow actual RuStore AAB signing requirements. Verify the same installed APK signing certificate or approved compatible signing lineage across channels, application ID, supported update paths and versionCode. No promise of cross-store purchase portability. Verify key algorithm, validity, store eligibility and certificate fingerprints before publication. Shared signing keys across projects increase compromise impact; do not assume project-specific isolation.

## Owner clarification: release-only delivery (2026-12-09)

Release-only delivery: do not build, distribute or install debug application packages. Owner/device acceptance uses actual release APKs signed with the verified permanent app-signing identity (or store-generated APKs with that identity). Ordinary untrusted CI must not receive production signing secrets; use JVM checks and, where packaging or emulator instrumentation requires signing, an isolated disposable CI key with release configuration. Such CI-only packages are not official releases, must never be published or installed on the owner's physical device, and cannot substitute for physical acceptance of the actual release-signed artifact. Keep all existing tests, applicable independent review and publication gates under ADR-0008; do not make a release debuggable to facilitate testing.

## Reference implementation: Password Generator

Inspected StanleyLl0yd/password-generator at c89db98492d47db6c4fbca63cf4a76ad2a288039, with published release 1.6.2. Reuse its signing workflow pattern, not its product code, historical tag convention, SDK versions, certificate assumptions or secret values:
- Protected GitHub environment release; signing inputs ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD, scoped to the signing job. Owner provisions Uptivue-specific secret access outside chat; never retrieve or transfer another repository's secret values.
- Restore keystore under runner temporary storage, create restricted temporary signing properties with correctly escaped Java properties values, fail on missing/invalid inputs, remove sensitive material even on failure. Ignore secret files in Git.
- Build signed AAB and APK from verified main; validate identity, version, package and signature, expected certificate SHA-256, mapping, checksums and attestations. Distinguish the expected installed APK certificate from any separate upload certificate. Do not copy the Password Generator fingerprint without verifying the actual owner-selected key.
- Password Generator CI currently uses temporary signing and debug tasks. Adapt internal CI to release configuration rather than using debug APKs, with no production credentials. Test tooling must not alter official release privacy/security or make it debuggable.
- Numeric-only tags and version names for Uptivue, no v prefix. Keep existing protected integration, release authorization and independent security review requirements.

Sources (pinned):
- https://github.com/StanleyLl0yd/password-generator/blob/c89db98492d47db6c4fbca63cf4a76ad2a288039/.github/workflows/release.yml
- https://github.com/StanleyLl0yd/password-generator/blob/c89db98492d47db6c4fbca63cf4a76ad2a288039/.github/workflows/android.yml
- https://github.com/StanleyLl0yd/password-generator/blob/c89db98492d47db6c4fbca63cf4a76ad2a288039/scripts/configure_android_signing.py
- https://github.com/StanleyLl0yd/password-generator/blob/c89db98492d47db6c4fbca63cf4a76ad2a288039/app/build.gradle.kts
- https://github.com/StanleyLl0yd/password-generator/releases/tag/v1.6.2

The reference establishes a practical workflow, not evidence that Uptivue secrets have been provisioned, the same certificate is in use, or Google Play/RuStore enrollment and cross-store updates have been verified.

Preserve existing SECURITY.md requirements: isolated release signing, protected secrets, encrypted backups, least privilege, no private keys/passwords in Git, logs or chat, public certificate fingerprint verification. Material changes to production signing boundaries or critical signing mechanisms and actual production signing activation require independent security review under ADR-0008. Ordinary changes outside these boundaries follow risk-based review. No new key, secret, signing workflow or store change authorized by this document.

Official references for practical verification:
- https://developer.android.com/studio/publish/app-signing
- https://www.rustore.ru/help/developers/publishing-and-verifying-apps/app-publication/new-version-app/upload-aab

Planning approval only. Implementation and publication still require explicit authorization.

## Implementation refinement pending independent verification

For private acceptance, UV-ISR-005 remediation separates unsigned release compilation from signing on a distinct trusted station/account. Do not execute Gradle or arbitrary build commands with the permanent key. Transfer verified unsigned inputs and an independently trusted receipt digest, then sign with fixed trusted SDK/JDK tools and reverify identity/signatures. The existing permanent key, certificate verification, store-specific upload roles, protected release environment, secret isolation and all release gates remain unchanged. This is a more restrictive implementation of the accepted identity strategy, not authorization to change keys or provision a new production workflow. Actual store-signing implementation must undergo independent review; the old Password Generator implementation remains a reference, not a requirement to expose signing material to build logic. See docs/device-acceptance.md and docs/evidence/m1-isolated-signing.md.
