# Release criteria

Public stable release requires evidence for all applicable gates, no unresolved blocking findings and owner-authorized publication.

| Gate | Required evidence |
| --- | --- |
| Functional | Approved user scenarios work end to end |
| Evidence | Each advertised capability validated against ground truth |
| Coverage | Missing data, limitations and unknowns reported accurately |
| Reliability | Failure/recovery, migration and stability tests |
| Security | No blocking vulnerabilities; risk-based security review and attributable exact-head independent review where mandatory under ADR-0008 |
| Privacy | Data minimization, consent, deletion, export and disclosure verification |
| Performance | Defined resource budgets measured on representative physical devices |
| Compatibility | Supported APIs, ARM64/x86-64 and 4 KB/16 KB evidence |
| Audit | Required repository-wide reviews and remediations completed |
| Distribution | Signed AAB/APK, mapping, SHA-256, SBOM, attestation and provenance |

PR checks: compilation, Android Lint, Detekt, ktlint, unit/property tests, dependency review, CodeQL Java/Kotlin, secret scanning, relevant instrumentation/UI/migration/performance tests. Ruleset 29126977 currently enforces release-checks, blackbox, codeql, gitleaks, dependency-review, detekt, ktlint and isolated-signing from GitHub Actions app 15368 with strict up-to-date checks. Re-read effective settings before integration and require actual successful checks for the current PR head. No approval is implied by configured contexts. Post-merge verification mandatory. Release build isolated from untrusted PRs; stable compatible toolchain and reproducible-build strategy, verify reproducibility rather than assume it. No preview SDK in production.

Full repository audit before first stable and major releases. Full security audit before first stable and material threat-model changes. Architecture review on major changes; dependency audit automated and before release; privacy audit before release and data model changes; performance audit before major releases; release audit every public release. Full audit means whole repository, not a diff. Apply risk-based review under ADR-0008; ordinary integration does not require separate independent approval. For material threat-model changes, critical security mechanisms, production signing boundaries and first stable acceptance, separate independent review cannot be replaced by self-review or automated checks. Record attributable exact-head decisions and closure of blockers; retain full audit scope. Preserve all findings and evidence, close blockers before publication.

AAB primary, APK secondary; RuStore first, Google Play second, GitHub Releases additional. Single codebase; isolated adapters/flavors where needed. Huawei AppGallery and F-Droid conditional, not committed. Unified Signing Identity approved (ADR-0007); actual signing setup, certificate verification and publication access pending. No release or version is presently authorized by this document.

## Licensing and monetization gates

Before distribution, verify LICENSE/NOTICE, reserved brand rights, third-party notices and license compatibility, official distribution/user terms and applicable store disclosures. For builds with paid features, additionally verify merchant eligibility, supported billing integration, completed/pending/cancelled purchases, acknowledgement, restoration, refund/revocation reconciliation, offline entitlement use, privacy, Free fallback and absence of billing dependencies in the standalone Free build. No mandatory backend, subscription, advertising or tracking. Unavailable payment infrastructure blocks paid activation in that channel, not an otherwise authorized and compliant Free release. Never invent passing payment evidence. See LICENSING.md and MONETIZATION.md.

## Product maturity gates

Trace applicable release requirements to FEATURES.md and USER_SCENARIOS.md. Verify complete end-to-end setup, expectation configuration, meaningful incident detection, evidence/unknown distinction, investigation, grounded recommendations, recovery, history and user control. Verify Free/Pro separation and all non-paywalled guarantees; basic monitoring, explanations, data rights, UI modes, intensity modes and recovery checks work independently of billing. Validate every advertised capability against RELIABILITY_MATRIX.md. Final stable product scope must not be silently reduced; any staged release must explicitly state delivered and pending functionality and satisfy applicable release gates. Dedicated Pro regression workflows require comparable runs and evidence; a paid-channel blocker may defer paid activation only as previously allowed.

## Milestone delivery

Follow ROADMAP.md and DEVELOPMENT.md. Milestone exits require actual linked evidence, not version labels or assertions. Begin applicable stability measurements early and preserve mandatory 30-day first-stable evidence, physical testing, independent review and full audits. Prior-build evidence may be reused only when demonstrably applicable to the release candidate. Staged releases require authorization, accurate scope disclosures and applicable gates; a compliant Free-only release is not completion of the full Free/Pro product. No publication or payment activation is authorized by roadmap approval. Transition to maintenance only after intended product maturity and authorized stable delivery.

## Version format gate

Use only numeric MAJOR.MINOR.PATCH product versions, with three nonnegative integer components and no leading zeros except zero itself (for example 0.1.0 or 1.0.0). No alphabetic prefixes or suffixes, prerelease identifiers, build metadata or other qualifiers in versionName, release versions, Git release tags or artifact version identifiers. Keep readiness, testing stage and release-channel labels separate from the version number. Android versionCode must increase monotonically for published builds. Apply this policy to project versions, not third-party dependency identifiers or internal milestone labels. Verify the format and consistency of versionName, release tag, release title version and version-bearing artifact names before publication. Numeric versions do not establish readiness or authorize publication.

## Application identity gate

Verify official distribution artifacts declare the approved application ID `com.sl.uptivue`; verify the application module namespace is `com.sl.uptivue` in build configuration. Preserve identity across official store and standalone variants. Signing compatibility, certificate verification and publication authorization remain independent mandatory gates. See ADR-0006.

## Release-only artifact gate

Release-only delivery: do not build, distribute or install debug application packages. Owner/device acceptance uses actual release APKs signed with the verified permanent app-signing identity (or store-generated APKs with that identity). Ordinary untrusted CI must not receive production signing secrets; use JVM checks and, where packaging or emulator instrumentation requires signing, an isolated disposable CI key with release configuration. Such CI-only packages are not official releases, must never be published or installed on the owner's physical device, and cannot substitute for physical acceptance of the actual release-signed artifact. Keep all existing tests, applicable independent review and publication gates under ADR-0008; do not make a release debuggable to facilitate testing. Verify application ID, numeric versionName and tag, monotonic versionCode, non-debuggable release manifest, APK/AAB signatures and the separately verified expected certificate for each artifact role (app-signing versus store-upload key), checksums and provenance. Reference the Password Generator workflow pattern in ADR-0007; preserve AAB primary and signed APK secondary. No public release before authorization and applicable acceptance; signed build artifacts prepared for controlled physical acceptance are not a claim of publication or stable readiness.
