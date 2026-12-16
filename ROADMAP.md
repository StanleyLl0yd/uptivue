# Roadmap

Approved development strategy: Product-First, Expectation-Driven, Evidence-Based, Resource-Efficient, Risk-Based Security, Autonomous, Release-Oriented Development.

Current delivery focus: **M2/M3 — First Usable Product and Core Reliability Platform**. The roadmap is the delivery sequence for the complete approved scope in FEATURES.md and USER_SCENARIOS.md. M1 protected engineering integration and post-merge CI are complete; physical acceptance remains. M2/M3 implementation and technical validation proceed in parallel. M1–M8 implementation is owner-authorized; milestone completion still requires applicable exit evidence. This document does not itself authorize implementation, release publication or payment activation.

## Milestone overview

| Milestone | Target | Indicative version | Status |
| --- | --- | --- | --- |
| M0 | Product Definition | — | Complete |
| M1 | Engineering Foundation | 0.1.0 | Integrated; physical acceptance pending |
| M2 | First Usable Product | 0.2.0 | Active; integration/physical acceptance pending |
| M3 | Core Reliability Platform | 0.3.0 | Active |
| M4 | Intelligent Diagnostics | 0.4.0 | Pending |
| M5 | Complete Free Edition | 0.5.0 | Pending |
| M6 | Complete Pro Edition | 0.6.0 | Pending |
| M7 | Release Candidate & Validation | 0.7.0 | Pending |
| M8 | Stable Release & Maintenance | 1.0.0 | Pending |

Versions are indicative internal delivery markers, not commitments to public releases. Numeric-only versioning following semantic MAJOR.MINOR.PATCH increments. Use only numeric MAJOR.MINOR.PATCH product versions, with three nonnegative integer components and no leading zeros except zero itself (for example 0.1.0 or 1.0.0). No alphabetic prefixes or suffixes, prerelease identifiers, build metadata or other qualifiers in versionName, release versions, Git release tags or artifact version identifiers. Keep readiness, testing stage and release-channel labels separate from the version number. Android versionCode must increase monotonically for published builds. Apply this policy to project versions, not third-party dependency identifiers or internal milestone labels. Reserve 1.0.0 for the first stable release; M7 candidate validation uses 0.7.0 or subsequent numeric revisions, not a suffix on 1.0.0. Track actual completed scope and evidence, not merely version numbers.

## M0 — Product Definition

Completed: product concept and approved engineering foundation; Kotlin/Compose architecture, monitoring, evidence/analytics, privacy/security/resource policy, modern Android build/distribution, CI/CD and testing/release requirements; brand identity and canonical U-Signal; bilingual README; protected repository; source-available license and reserved brand rights; ethical Free/one-time Pro business model; complete qualitative feature allocation and user acceptance scenarios. Roadmap and development strategy now recorded.

Approved application identity: application ID and namespace com.sl.uptivue (ADR-0006).

Approved signing strategy: Unified Signing Identity using the owner's existing release key, subject to verifying its suitability and actual signing identity in each channel (ADR-0007). Release-only delivery: no debug application packages; use the Password Generator signing-workflow pattern with project-specific verification (ADR-0007). No new main key required merely for Uptivue. Configure protected signing before first owner-device build; store setup remains pending channel preparation.

Owner authorized implementation of M1–M8 on 2026-12-09. Remaining non-bootstrap decisions: Final positioning as needed is not a bootstrap blocker. Pricing, numerical limits, payment eligibility, contribution terms and user-facing legal terms are not prerequisites for starting implementation; resolve them before the applicable feature activation or distribution. Verify actual stable toolchain and device access at M1. Prepare protected release signing early enough for the first owner-device installation; continue independent work if credentials are not yet provisioned. Production brand assets require implementation and validation within the approved identity.

Exit met: mandatory bootstrap decisions accepted; implementation authorized on 2026-12-09. Do not equate approval of planning with permission to implement or release.

## M1 — Engineering Foundation

- Verify stable SDK 37, compatible Gradle/AGP/Kotlin and JDK 21; keep minSdk 33 and target/compileSdk 37, no preview toolchain or silent fallback. Document any blocker.
- Bootstrap a minimal installable app with applicationId and namespace com.sl.uptivue using the approved Kotlin-first stack, Compose/Material 3, Hilt/KSP, Room, Proto DataStore and independent analytical core; choose practical module boundaries.
- Establish design tokens, light/dark/system themes, five-destination navigation, natural EN/RU localization, canonical U-Signal adaptive/themed icon; no fake diagnostic data presented as real.
- Implement minimal typed local evidence persistence, provenance, coverage representation and basic history display. Test schema/migration and failure behavior.
- Establish reproducible build controls, dependency verification, pinned actions, CI tests and static analysis on GitHub Actions; configure required checks after successful runs. Preserve least privilege, protected integration and proportionate risk-based review under ADR-0008, with mandatory separate review for material security changes.

Exit: reproducible build path established; app builds, installs, launches and stores/displays clearly labeled test observations using release configuration; actual owner-device acceptance requires the permanent signing identity; relevant tests pass; actual protected PR/CI integration verified. Record environment and evidence. No claim of full diagnostic readiness.

## M2 — First Usable Product

Deliver a thin end-to-end network-reliability workflow before widening architecture: onboarding and explicit endpoint selection; passive network state and own bounded availability check; typed evidence and local flight recorder; basic availability contract and grace window; monitoring integrity; dashboard, incident explanation and manual retest/recovery. Prioritize F01–F04, F07 and F10 baseline workflow; U01, U04–U06 and U09 applicable slices.

Use a controlled endpoint/test environment with known success, failure and missing coverage; distinguish no connection, unsupported or unobserved checks, endpoint failure and recovery. No arbitrary app-traffic claim or automatic VPN bypass.

Exit: user independently configures an expectation, observes a real controlled failure, inspects supporting evidence and verifies recovery. Test negative and unknown cases; persist results, explain limitations and verify on appropriate actual device(s). Start applicable stability/resource evidence as soon as the workflow is stable.

## Engineering workstream — Toolchain & Dependency Modernization

Owner requested 2026-12-13. Prepare isolated migration in parallel with M1/M2; prioritize a verified upgrade that resolves M1 supply-chain blockers where feasible. Complete accepted modernization before M3, without bypassing M1/M2 gates or restarting validated functionality. Select latest mutually compatible stable AGP, Gradle, Kotlin/Compose compiler, KSP2, Hilt, AndroidX, networking, data, testing and CI tooling; validate dependency provenance, actual advisory exposure, full integration, signing and rollback. See [migration plan](docs/toolchain-modernization.md). This is an engineering workstream, not an additional product milestone or authorization to release.

## M3 — Core Reliability Platform

- Extend Notification Reliability (F05), Background Reliability (F06), Network Reliability (F07) and System Change Monitor (F08) using only approved platform capabilities and consent.
- Complete core DNS/TCP/TLS/HTTP stage outcomes, IPv4/IPv6 support, connection transitions, own scheduling probes, accessible notification and system/package/power changes.
- Complete shared recorder, coverage, lifecycle, permission/freshness/gap/recovery handling and baseline dashboard/history.
- Implement the basic contract types and applicability semantics in FEATURES.md; advanced compositions/dependency graphs and dedicated regression workflows remain M6. Cover missed/late/on-time/unknown outcomes, clock/reboot, duplicate/out-of-order and permission cases.
- Implement adaptive hybrid monitoring and governor: Eco/Balanced/Enhanced, bounded resources, safe scheduling and truthful degradation.

Exit: common evidence pipeline supports the approved core sources and basic expectations; controlled ground truth verifies observable outcomes, negative cases and recovery. Maintain RELIABILITY_MATRIX.md per capability and expand physical compatibility and resource measurements. Applicable U02–U04, U06–U07, U12 and U16 exercised.

## M4 — Intelligent Diagnostics

Implement personal contextual baselines, robust incremental statistics, negative-event detection, anomaly/change detection, baseline protection, minimum samples, false-positive control and explainable incident grouping/correlation. Record supporting and conflicting evidence, context, hypotheses, recommendations and recovery checks (F09/F10 and related F02/F04).

Measure diagnostic benefit against simple threshold rules with controlled positive/negative cases, comparable conditions and ground truth. Report accuracy, latency, coverage and unknowns with denominators; do not infer causation or fabricate an accuracy threshold. Version and replay derived analysis where supported.

Exit: meaningful measured diagnostic value, reproducible explanations and honest uncertainty; no unsupported causal claims or false healthy results. Applicable U05, U08 and U09 verified. Improve only where evidence shows need.

## M5 — Complete Free Edition

Complete all 18 shared Free capabilities specified in FEATURES.md, including the end-to-end dashboard, templates/editor, timeline search/filter/bookmarks, basic diagnostic sessions, basic widgets and alerts, data access/deletion, JSON/CSV export, Simple/Expert and all three monitoring intensities. Complete onboarding, settings, accessibility, natural EN/RU, meaningful empty/error/unknown states and app/icon assets within approved brand rules.

Exit: complete Free product independently useful without a store account, billing SDK, GMS or mandatory backend; applicable U01–U13 and U16 work end to end. Verify retention, recovery, resource safety, privacy and data controls. No Free dependency on Pro completion. A staged Free preview is possible only with explicit release authorization and applicable gates; disclose pending capabilities and do not call it the complete stable product.

## M6 — Complete Pro Edition

Complete all 10 additional Pro capabilities from FEATURES.md: composite contracts, advanced dependency graphs, deeper statistics and incident investigation, dedicated Personal Regression Testing, extended history within quotas, custom diagnostic scenarios, advanced automation, HTML reports and additional widgets. Preserve all Free functionality and diagnostic semantics.

Implement isolated channel-specific billing adapters and local entitlement management in accordance with MONETIZATION.md; verify supported store policy, SDK, eligibility, completed/pending/cancelled transactions, restore, acknowledgement, refund/revocation reconciliation, offline behavior and Free fallback. Keep standalone Free independent of billing dependencies. No live purchase activation before authorization.

Exit: Pro functionality demonstrates actual benefit and tested integration; applicable U14–U15 verified with real evidence as required. If merchant eligibility or channel infrastructure blocks paid activation, continue independent Pro development/testing and record outstanding payment acceptance. Do not mark the blocked paid channel ready or waive its gates. An authorized compliant Free release may proceed separately; incomplete Pro is not full product maturity.

## M7 — Release Candidate & Validation

Close approved scope and release blockers. Apply TESTING.md, PERFORMANCE.md, COMPATIBILITY_MATRIX.md, SECURITY.md, PRIVACY.md, RELEASE_CRITERIA.md and all other mandatory policies in full.

- Functional acceptance: applicable U01–U16, all advertised capability ground truth, negative controls, coverage, fault injection, migration and recovery.
- Compatibility: emulator and physical evidence for APIs 33–37; risk-oriented OEM matrix, ARM64/x86-64, 4 KB/16 KB compatibility including transitive native libraries and AAB-derived APKs; GMS independence.
- Physical performance and energy: defined representative workloads, baseline/control, measured variability and applicable resource budgets.
- Stability: 1h/24h/72h/7d/30d evidence; 30-day stability evidence mandatory before first stable release. Begin long-running testing as early as useful in M2–M6; reuse only demonstrably applicable evidence for the actual candidate, retest affected behavior after changes.
- Full repository-wide audit and full security audit; privacy, dependencies/licenses, performance/architecture and release audits as required. Remediate all blockers; Risk-based security review (ADR-0008); mandatory separate independent review for material threat-model changes, critical security mechanisms, production signing boundaries and first stable acceptance; no self-approval where independence is required. Full audits remain repository-wide.
- Production branding, UX, accessibility, localized texts, privacy disclosures, user terms, signing identity, store materials and compliant distribution. Signed AAB primary, APK secondary; mapping, SHA-256, SBOM, attestations/provenance, signature and certificate verification.

Exit: all mandatory applicable gates satisfied with commit/artifact-linked evidence, findings closed and protected integration/post-merge verification complete. Actual physical-device, independent review, signing and store-access blockers cannot be replaced with emulation or assertions. Candidate status is not authorization to publish.

## M8 — Stable Release & Maintenance

After owner-authorized publication and full applicable acceptance, deliver stable releases: RuStore first, Google Play second, GitHub Releases additional standalone Free (no billing SDK). Actual channel eligibility and approval determine availability; no promised simultaneous launch or transfer of purchases between stores. Huawei/AppGallery and F-Droid remain conditional.

Verify published artifacts/signatures, versioning, store listing, release notes, available update path and evidence. Record actual publication state, separate channel blockers and unresolved work. A staged compliant Free release does not close the approved full scope if Pro or other mandatory requirements remain outstanding.

Exit: intended Free and Pro product scope completed, all mandatory acceptance requirements met and authorized stable distribution delivered; transition to maintenance instead of inventing new milestones. Maintain security updates, bug fixes, Android compatibility and evidence-based improvements. New product scope needs owner approval.

## Priorities and execution

Development priorities (distinct from the internal resource governor): P0 safety/privacy/evidence integrity and blocking defects; P1 end-to-end core user workflows; P2 diagnostic coverage and accuracy; P3 resource efficiency, usability and visual maturity; P4 optimization and maintenance. Never postpone a mandatory safety or release gate because of a priority label.

Follow DEVELOPMENT.md, AGENTS.md and CHECKPOINT.md. Milestone status changes require verified exit evidence; work may proceed on independent tasks while blockers remain. Maintain traceability to F01–F14, all 28 Free/Pro allocation rows and U01–U16. Do not reclassify pending work as done, expand scope speculatively or reopen verified work without demonstrated need.
