# Toolchain and dependency modernization

Owner-requested planning: 2026-12-13. Priority engineering workstream, not a new product milestone or a release authorization. Start isolated compatibility and security experiments in parallel with M1/M2 acceptance. Prefer a demonstrated upgrade that closes M1 supply-chain blockers before accepting M1; otherwise preserve the verified M1 baseline and integrate the accepted upgrade before M3. No mandatory gate may be skipped. Do not mix unrelated functional changes into the toolchain PR.

## Stable compatibility snapshot

The actual selected baseline must be recovered from the current integration base before implementation. At planning time M1 uses AGP 9.1.1, Gradle 9.3.1, Kotlin 2.4.20, KSP 2.3.6, Hilt 2.60.1, Room 2.8.4 and JDK 21. M2 adds OkHttp. Latest upstream stable versions and candidate compatibility are distinct:

| Component | Current | Latest observed stable | Initial candidate |
| --- | --- | --- | --- |
| AGP | 9.1.1 | 9.5.3 | 9.4.1 |
| Gradle | 9.3.1 | 9.9.4 | 9.8.1 |
| Kotlin and Compose compiler plugin | 2.4.20 | 2.5.0 | 2.5.0 |
| KSP2 | 2.3.6 | 2.3.15 | 2.3.15 |
| Dagger/Hilt | 2.60.1 | 2.61 | 2.61 |
| Room (2.x) | 2.8.4 | 2.8.5 | 2.8.5 |
| JDK | 21 LTS | latest supported 21 security patch | 21 LTS |

Kotlin's documented full-support matrix places Kotlin 2.5.0 at Gradle 8.14–9.8.1 and AGP 8.8.2–9.4.1. AGP 9.4/9.5 requires Gradle 9.6.0 or later. First evaluate the common fully supported range; KSP/Hilt/Room and project-specific compatibility still need verification. Evaluate AGP 9.5.3 with Gradle 9.8.1, then Gradle 9.9.4 separately; these exceed one or both published Kotlin full-support maxima, so accept only when official support is confirmed or a documented supported compatibility decision with independent review and complete practical evidence justifies the combination. Prefer fully supported stable combinations over newest individual numbers. Recheck release metadata, regression notices, actual artifact availability, and compatibility ranges at execution time. No alpha/beta/RC/nightly tooling. Do not migrate Room to a different major architecture or change approved JDK major solely for freshness.

Primary references checked 2026-12-13:
- https://developer.android.com/build/releases/about-agp
- https://developer.android.com/build/releases/agp-9-5-0-release-notes
- https://developer.android.com/build/releases/agp-9-4-0-release-notes
- https://docs.gradle.org/9.9.4/release-notes.html
- https://kotlinlang.org/docs/gradle-configure-project.html
- https://kotlinlang.org/docs/releases.html
- https://github.com/google/ksp/releases
- https://github.com/google/dagger/releases
- https://developer.android.com/jetpack/androidx/versions/stable-channel

## Execution sequence

1. Recover verified M1/M2 baseline, exact source/checkpoint, complete direct and transitive dependency inventory, buildscript/plugin, processor, test, static tool and runtime graphs; retain current lockfiles, schemas, CI results, performance and signing evidence for comparison. Record advisory IDs and affected configurations, not only packaged runtime exposure.
2. On isolated maintenance branch, align AGP, Gradle wrapper (including official distribution and wrapper SHA-256), Kotlin/Compose compiler, KSP2 and Hilt. Keep JDK 21 and stable Android SDK; minSdk 33, target/compileSdk 37 minimum approved baseline; evaluate newer compatible stable SDK minor and build tools separately without changing platform policy. Preserve built-in Kotlin, release-only variants, R8 and resource shrinking, Hilt/KSP generation. Compare clean and incremental build behavior. Keep the existing known-good baseline intact until acceptance.
3. Review all other currently used direct dependencies and related tools: Compose BOM and Material 3, Activity/Lifecycle, Room, DataStore, coroutines, Protobuf runtime/compiler/plugin, OkHttp and its test fixtures (where present), AndroidX Test/UIAutomator/JUnit, Detekt/ktlint, GitHub Actions and tooling pins. Select latest compatible stable releases in small coherent groups; verify compatibility and upstream security fixes. Do not introduce unused libraries or force unsupported transitive versions. Detekt compatibility with new Kotlin is separate from application compiler alignment. Keep existing static gates effective.
4. Regenerate dependency locks and verification metadata only on the migration branch. Independently validate every new/changed artifact from authoritative repositories (not blindly trust generated checksums); compare removed/added/changed coordinates, selected plugin and test graphs, and SBOM. Run fresh advisory and license scans for the complete resolved inventory; individually remediate or obtain independently accepted residual-risk dispositions. Explicitly reconcile UV-ISR-004/005; do not carry the old 1049/1049 or 51-advisory counts over to a changed graph. Keep repository restrictions and strict dependency verification; no dynamic versions, insecure mirrors, blanket exclusions or lock relaxation.
5. Run targeted compile/unit and static tests first; then all mandatory exact-head checks, release lint, schema migration and persistence/failure fixtures, negative and positive network journeys, signing isolation with disposable keys, packaged manifest/permission/backup/cleartext policy, R8, APK/AAB signing and 16 KB alignment, both supported ABIs. Compare startup, resource use and build behavior with verified baseline where applicable. Required real-device acceptance, independent review, full repository/security audits and soak criteria remain in force; revalidate affected prior evidence.
6. Protected PR-only squash, exact-head ADR-0008 independent decision and all required CI checks; verify actual main and build artifacts after merge. No production key in CI or Gradle; maintain application ID, permanent signing identity, numeric-only version policy, AAB-first, privacy, diagnostic accuracy and Free/Pro boundaries. No new release merely because dependencies changed.
7. Rollback: retain exact prior accepted commits and lock/checksum evidence; abandon failing candidate or revert through protected PR if regression is discovered. No force pushes, status-check bypass, credential exposure or downgrade of security. Record remaining incompatibilities and reevaluate at a concrete upstream stable release or fix, not repeated unchanged retries.

## Acceptance

Latest mutually compatible stable stack actually demonstrated, with exact versions and reproducible evidence, full changed-dependency provenance and advisory disposition, no regression in existing workflows, independent approval and protected integration. If full compatibility cannot yet be established, retain the newest verified supported combination and record the precise constraint. Recheck upstream on subsequent planned maintenance/security updates. No change to product scope or mandatory release criteria.
