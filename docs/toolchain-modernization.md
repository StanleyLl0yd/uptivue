# Toolchain and dependency modernization

Owner-requested planning: 2026-12-13. Priority engineering workstream, not a new product milestone or a release authorization. Start isolated compatibility and security experiments in parallel with M1/M2 acceptance. Prefer a demonstrated upgrade that closes M1 supply-chain blockers before accepting M1; otherwise preserve the verified M1 baseline and integrate the accepted upgrade before M3. No mandatory gate may be skipped. Do not mix unrelated functional changes into the toolchain PR.

## Stable compatibility snapshot

The actual selected baseline must be recovered from the current integration base before implementation. At planning time M1 uses AGP 9.1.1, Gradle 9.3.1, Kotlin 2.4.20, KSP 2.3.6, Hilt 2.60.1, Room 2.8.4 and JDK 21. M2 adds OkHttp. Latest upstream stable versions and candidate compatibility are distinct:

| Component | Current | Latest observed stable | Initial candidate |
| --- | --- | --- | --- |
| AGP | 9.1.1 | 9.5.3 | 9.4.1 |
| Gradle | 9.3.1 | 9.9.4 | 9.9.4 (compatibility experiment) |
| Kotlin and Compose compiler plugin | 2.4.20 | 2.5.0 | 2.5.0 |
| KSP2 | 2.3.6 | 2.3.15 | 2.3.15 |
| Dagger/Hilt | 2.60.1 | 2.61 | 2.61 |
| Room (2.x) | 2.8.4 | 2.8.5 | 2.8.5 |
| JDK | 21 LTS | latest supported 21 security patch | 21 LTS |

Kotlin 2.5.0's documented fully supported range ends at Gradle 9.8.1 / AGP 9.4.1. Gradle 9.9.4 (2026-12-10) contains additional critical and high severity fixes beyond the 9.8 line, including Kotlin DSL accessor injection and repository filter matching. Security takes priority over merely staying inside the older tested range. Initial isolated experiment: AGP 9.4.1, Gradle 9.9.4, Kotlin 2.5.0, KSP 2.3.15, Hilt 2.61, Room 2.8.5. The Gradle combination exceeds the published Kotlin full-support ceiling; it is not accepted. Confirm supported compatibility or obtain a documented independently reviewed compatibility decision with full practical evidence before protected integration. Evaluate AGP 9.5.3 separately after this experiment. Do not select an older vulnerable Gradle solely for its compatibility table. No previews. Retain the current verified baseline until remediation and acceptance; independently review security exposure of that baseline too. Recheck upstream support and advisories at integration.

Primary references checked 2026-12-13:
- https://developer.android.com/build/releases/about-agp
- https://developer.android.com/build/releases/agp-9-5-0-release-notes
- https://developer.android.com/build/releases/agp-9-4-0-release-notes
- https://docs.gradle.org/9.9.4/release-notes.html
- https://gradle.org/release-checksums/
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

## First experiment: metadata discovery (2026-12-13)

The discovery workflow runs a SHA-256-verified Gradle 9.9.4 distribution in a fresh runner using a separate minimal build with no external plugins applied, no app code compiled, no signing, no production secrets, read-only repository access, and no shared Gradle cache. It collects candidate plugin and processor artifact metadata only. Gradle checksum-writing is restricted to that isolated discovery project, not the actual app or static analyzer. Candidate checksums are not accepted automatically; compare retained hashes against the existing frozen inventory and independently check each new row using the existing authoritative-repository collector. Partial failures are blockers and must be retained. No actual upgrade or compatibility assertion is made until the candidate project can run strict builds and mandatory tests. Actual plugin resolution, Android-specific variants, runtime dependencies, UTP and updated lockfiles require subsequent evidence. The official Gradle 9.9.4 distribution SHA-256 is b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b; published wrapper JAR SHA-256 is 621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8. The production wrapper and version catalog remain unchanged during this discovery.

## First discovery result and targeted follow-up

Run 49128943541 (commit cecfed3b1e94e017e856342a73ab490d0db4f130): Gradle 9.9.4 distribution verified and started; combined plugin and processor graphs incomplete (13 and 40 dependency edges, respectively; no completed artifact sets). Retained ZIP artifact 16682617384 SHA-256 d5d131c978eb9566b6083f1f4a5bb300c3a01ed1473ad3659f9db85572acb1a7 independently checked. Of 61 generated metadata rows, 23 new matches to authoritative repository bytes/checksums and 38 matches to the frozen inventory; zero observed mismatches, but this is partial acquisition, not compatibility. Hilt 2.61 metadata still references Guava 33.6.0-jre; upgrading Hilt alone must not be assumed to fix UV-ISR-005. Retain the report, do not accept partial evidence as complete. Follow-up keeps combined graph checks mandatory, adds direct nontransitive diagnostics, lenient artifact *collection* to preserve partial results (not lenient dependency verification or acceptance), full failure chains and Gradle info output. It routes Google-only coordinates to Google without broad unrelated fallback. Every failed scope fails the job. No application or signing inputs changed.

Run 49131226098 confirmed the diagnostic project's attribute-schema defect: Gradle treated JVM target 17/8 as incompatible with consumer JVM 21 because the minimal project did not register the JVM compatibility rules. It also exposed the available Kotlin 2.5.0 gradle96RuntimeElements variant. 9 plugin and 15 processor artifacts were partially selected, 61 metadata hashes matched again; direct Hilt/Protobuf and Hilt processor resolved. This is a discovery-project issue, not demonstrated application incompatibility. Fix: use only the verified distribution's built-in java-gradle-plugin to register normal JVM/plugin attribute matching, as documented at https://docs.gradle.org/current/userguide/implementing_gradle_plugins_binary.html; no external candidate plugin execution, no compile tasks, no override of actual compatibility rules. Keep all combined and direct resolution failures fatal. The separate actual M1 Gradle 9.9.4 experiment 49131290536 reached strict verification and refused kotlin-gradle-plugin-2.4.20-gradle96.jar, not covered by the old Gradle 9.3.1 variant baseline. Never bypass that guard. Verify the alternate variant against the already frozen authoritative module metadata and fresh upstream bytes before any further strict experiment.
