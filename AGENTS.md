# Agent instructions

Read PRODUCT.md, FEATURES.md, USER_SCENARIOS.md, ARCHITECTURE.md, SECURITY.md, PRIVACY.md, EVIDENCE_MODEL.md, RELIABILITY_MATRIX.md, PERFORMANCE.md, TESTING.md, RELEASE_CRITERIA.md, ROADMAP.md, DEVELOPMENT.md, BRAND.md, DESIGN.md, LICENSING.md, MONETIZATION.md and CHECKPOINT.md before work. Approved decisions in docs/adr are binding; pending proposals are not approvals.

Current scope: owner authorized implementation of the complete approved M1–M8 scope on 2026-12-09. M1 engineering foundation is integrated and post-merge verified; M2/M3 are active. Proceed autonomously through the approved milestones; publish only authorized releases after all applicable gates. Do not decide pending brand production details, pricing, numerical Free/Pro limits, end-user and contribution terms on the owner's behalf.

Prefer usable, secure, evidence-backed functionality, simple architecture and measured improvements over speculation. Reuse existing verified evidence; do not repeat unchanged work. Continue from the repository checkpoint across environments. Keep comments minimal, necessary and in English. Use focused changes, relevant tests and protected PR integration. Never bypass repository rules or fabricate approvals, results or device evidence.

Do not claim third-party internal behavior, causal relationships, coverage, precision or resource efficiency without supporting evidence. Unknown is not healthy. Preserve observation gaps, original evidence and privacy boundaries. Never weaken a security invariant for convenience. No root, accessibility-based monitoring, device owner/admin requirement, stealth, security bypass or mandatory cloud services.

A requested full audit or refactoring covers the entire repository unless explicitly narrowed by the owner. Record scope, findings, fixes and verification; complete repository-wide verification as required. Risk-based technical/security review follows ADR-0008. The implementation agent reviews ordinary changes and milestone integration autonomously. Separate independent review is mandatory for material threat-model changes, critical security mechanisms, production signing boundaries and first stable acceptance. When required, obtain actual attributable exact-head independent approval; self-review is not independence. Preserve confirmed findings, document proportionate residual-risk dispositions and never invent evidence or approval.

Maintain CHECKPOINT.md with verified state, active scope, blockers and next steps. Update persistent evidence when work changes it. Generate a compact context handoff only before essential context is at risk; do not restart completed work.

## Public README policy

Maintain two separate root README files: README.md (English, default) and README.ru.md (Russian). Both must have a prominent reciprocal language switch directly below the title, after the localized banner. Write each independently in natural, idiomatic language for its audience; never rely on literal translation or mechanically mirror sentence structure. Keep both factually consistent and update them together whenever product claims, status, installation, compatibility or licensing change.

Write for people first: clear, approachable, easy to scan, with restrained light humor where appropriate. Avoid technical-report prose, jargon overload, hype, repetitive claims and jokes at the expense of clarity or trust. Link detailed technical material rather than embedding it in the public introduction.

Use a concise, relevant set of badges in both versions, linked to real documentation or verified project resources. Distinguish planned targets from implemented capabilities; do not imply passing CI, available releases, verified support, an approved license or achieved metrics before evidence exists. Keep badges current and remove stale or misleading ones. Check both language switches, document links, factual parity and badge accuracy in README changes.

Place the approved localized banner as the very first content in each README, above the # Uptivue heading. Follow it with the title, reciprocal language switch, readable slogan and badges, in that order. Preserve the slogans: English “Reliability you can see.” and Russian “Надёжность без догадок.” Use repository-local assets/brand/banner.u-signal.en.svg and assets/brand/banner.u-signal.ru.svg respectively. Do not remove, move below the title, swap, rewrite or replace the banners or slogans without explicit owner approval. Maintain the approved brand and design system in BRAND.md, DESIGN.md and assets/brand/design-tokens.json; distinguish working assets from validated production assets.

The original U-Signal with the central rising peak and descending trough is the locked canonical brand mark (assets/brand/u-signal.svg; owner-confirmed 2026-12-09). The flattened-step variant is rejected. All brand assets, README banners and future Android icons must preserve the original U and signal geometry, relative proportions, stroke widths, rounded caps/joins and full-color palette. Uniform scaling/placement and required monochrome platform variants are allowed without redesign. Never simplify, smooth, redraw, reinterpret or otherwise change the mark without explicit owner approval; validate all derivatives against the canonical vector.

## Licensing and monetization policy

Preserve LICENSE verbatim, NOTICE, LICENSING.md and reserved brand rights. Describe the repository as source available, not open source. Respect third-party licenses and do not accept contributions requiring unresolved rights. Follow MONETIZATION.md: useful Free, one-time optional Pro, no ads, subscriptions, tracking, mandatory accounts or backend; never paywall integrity, privacy, security, coverage transparency or basic user-data rights. Isolate billing adapters and local entitlements from diagnostic logic. Do not change the approved feature tiers or decide prices, numerical limits, commercial licensing terms or payment activation without authorization. Never weaken evidence or security guarantees to enforce payment.

## Product scope

Follow FEATURES.md and USER_SCENARIOS.md as the approved functional scope and acceptance journeys. Preserve all 14 subsystems, contract types, evidence boundaries and Free/Pro allocation; do not invent additional product commitments, change tier boundaries or reopen settled decisions without owner approval. Sequence delivery through the approved M0–M8 milestone roadmap. Keep both UI modes and all monitoring intensities available in Free; never paywall basic recovery verification or diagnostic truth. Update RELIABILITY_MATRIX.md only from actual capability evidence. Implementation is authorized; preserve all applicable release gates.

## Development strategy

Product-First, Expectation-Driven, Evidence-Based, Resource-Efficient, Risk-Based Security, Autonomous, Release-Oriented Development. Follow DEVELOPMENT.md and ROADMAP.md. Prioritize usable end-to-end product workflows and completion of approved scope over speculative architecture, research or redundant verification. Once implementation is authorized, continue autonomously within that authorization through implementation, relevant testing, remediation, protected PR integration and post-merge verification. Preserve applicable risk-based and mandatory independent review, all full repository-wide audit requirements, physical-device and release acceptance gates. Continue unblocked independent work when a gate is blocked; never misrepresent completion. GitHub and CHECKPOINT.md are canonical across environments. Transition to maintenance after intended product maturity and authorized stable distribution. Implementation authorization is recorded in CHECKPOINT.md; publication remains subject to applicable acceptance and authorization.

## Product versioning

Use only numeric MAJOR.MINOR.PATCH product versions, with three nonnegative integer components and no leading zeros except zero itself (for example 0.1.0 or 1.0.0). No alphabetic prefixes or suffixes, prerelease identifiers, build metadata or other qualifiers in versionName, release versions, Git release tags or artifact version identifiers. Keep readiness, testing stage and release-channel labels separate from the version number. Android versionCode must increase monotonically for published builds. Apply this policy to project versions, not third-party dependency identifiers or internal milestone labels.

## Android application identity

The owner-approved applicationId and application module namespace are both `com.sl.uptivue` (ADR-0006). Use this identity for official channel builds; keep internal packages and module namespaces consistent with the approved root. Do not change the official identity or add channel-specific applicationId suffixes without explicit owner approval. Preserve the approved Unified Signing Identity (ADR-0007) using the owner's existing release key, subject to practical verification. Follow release-only delivery as clarified in ADR-0007; isolate release secrets and follow SECURITY.md. Release authorization remains separate.

## Release-only builds

Release-only delivery: do not build, distribute or install debug application packages. Owner/device acceptance uses actual release APKs signed with the verified permanent app-signing identity (or store-generated APKs with that identity). Ordinary untrusted CI must not receive production signing secrets; use JVM checks and, where packaging or emulator instrumentation requires signing, an isolated disposable CI key with release configuration. Such CI-only packages are not official releases, must never be published or installed on the owner's physical device, and cannot substitute for physical acceptance of the actual release-signed artifact. Keep all existing tests, applicable independent review and publication gates under ADR-0008; do not make a release debuggable to facilitate testing.

### CI/CD Continuity Policy

- Pending, queued, or running GitHub Actions workflows are temporary execution states, not terminal development blockers.
- Never terminate an otherwise productive development session solely because CI is running.
- Continue independent high-value implementation, testing, review, or remediation while awaiting CI results.
- Enable protected auto-merge for eligible, reviewed and authorized pull requests under ADR-0008; reassess head changes and never bypass required independent approval.
- Use event-driven workflows for deterministic downstream integration and release steps where appropriate.
- When no independent work remains, use bounded, resource-efficient waiting where supported by the execution environment.
- Resume from existing workflow results without restarting completed work.
- Do not repeatedly poll unchanged workflow states or unnecessarily restart workflows.
- Preserve all required checks, applicable independent approvals, repository protections, security boundaries, full repository-wide audits, and release acceptance criteria.
- If execution limits prevent further waiting, persist exact workflow IDs, commit SHAs, PR numbers, pending checks, and the next executable action in the canonical checkpoint.
- Distinguish temporary CI dependencies from genuine external blockers requiring owner intervention.
