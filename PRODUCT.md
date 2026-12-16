# Product foundation

## Approved direction

Uptivue is a Personal Digital Reliability & Observability Platform for Android. Transfer useful ideas from SRE, observability, incident management, event correlation, synthetic monitoring and regression testing into a personal digital environment. Focus on expected behavior, not generic hardware statistics.

The product concept comprises:
- Reliability Contracts: periodic, deadline/one-off, heartbeat, latency, availability, conditional, state and regression expectations; ready-made templates and visual configuration rather than mandatory scripting.
- Negative Event Detection: distinguish an expected event not observed, a confirmed violation, a late observation and insufficient coverage.
- Digital Flight Recorder: bounded local diagnostic evidence history.
- Monitoring Integrity: source-specific coverage, freshness, gaps and recovery.
- Personal Adaptive Baselines and context-aware anomaly detection.
- Incident Correlation: explainable hypotheses, supporting and contradicting evidence, controlled retests, recovery confirmation.
- Personal Regression Testing: compare comparable conditions before and after changes.
- Reliability Assurance: observed success, known failures, observation coverage, freshness and unknowns separately; no misleading global health score.

Target initial platform Android 13+. Local-first, no mandatory backend, GMS independence. Users control permissions and intensity separately. Simple and Expert UI modes must not silently change permissions or monitoring coverage. Own probes prove their own outcomes, not third-party end-to-end delivery. Standard Android access cannot prove arbitrary app internals or the receipt of all push messages, alarm sound or uninterrupted observation.

## Approved functional scope

Expectation-Driven Personal Reliability Platform + Declarative Reliability Contracts + Digital Flight Recorder + Monitoring Integrity + Adaptive Analytics + Evidence-Based Incident Management + Personal Regression Testing + Ethical Free/Pro Feature Separation.

The approved 14-subsystem scope, nine contract types (including dependent contracts), complete Free/Pro allocation, excluded functions and maturity criteria are defined in [FEATURES.md](FEATURES.md). [USER_SCENARIOS.md](USER_SCENARIOS.md) defines end-to-end acceptance journeys. Diagnostic capabilities remain unverified; the [reliability matrix](RELIABILITY_MATRIX.md) records observation boundaries. Basic monitoring, incident explanations, integrity, both UI modes, all three intensity modes, basic sessions/widgets and JSON/CSV export are Free. Pro adds advanced composite/dependency contracts, deeper analysis and investigation, dedicated regression testing, extended history, configurable diagnostic scenarios, automation, HTML reports and extra widgets. Basic recovery checks and data rights remain Free.

## Boundaries and pending decisions

This is a product foundation, not a feature-complete specification or validated market demand. Tech-oriented users and users experiencing digital reliability problems are the initial audience hypothesis. Functional scope and qualitative Free/Pro separation are approved. MVP sequencing, M0–M8 roadmap and autonomous development strategy are recorded in ROADMAP.md and DEVELOPMENT.md. Application ID and namespace com.sl.uptivue are approved (ADR-0006). Unified Signing Identity is approved (ADR-0007). Exact positioning as needed, production brand assets, practical signing setup, implementation of M1–M8 is authorized; release authorization and acceptance remain separate. Licensing and monetization are approved: source available under PolyForm Noncommercial 1.0.0 with reserved brand rights; useful Free edition plus optional one-time Pro purchase; no mandatory account, advertising, tracking, subscription or backend. Basic data access/export/deletion, honest diagnostics, coverage transparency, security and privacy are not paywalled. Pricing, numerical limits and payment availability remain pending. See LICENSING.md and MONETIZATION.md. No claims of implementation or diagnostic coverage are made.
