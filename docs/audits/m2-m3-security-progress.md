# M2/M3 material-change security audit — work in progress

Scope: entire repository, not a diff-only audit. Protected base 8c02e41cb1f8c147e3504303f4247dc2d5ccbd0e; active PR25 head10590ed467517c050e1e7429f15c038c99386957; staged implementation through 7be124dcf6136a2849a39c671b039e8db9027936. ADR-0008 requires independent exact-head approval in addition to full audit. This is implementation-agent progress, not an independent report or completed audit.

## Coverage performed across continuation sessions

- Enumerated complete candidate tree and reconciled it with protected M1 (previous 265 tracked blobs, 124 identical, 141 added/changed, no base paths lost). Reuse applicable unchanged M1 evidence, not an assertion that all M1 residual risks are closed.
- Examined all production Kotlin in app and core, typed evidence/state and lifecycle, bounded explicit network/TLS path, encrypted endpoint storage, callback consent and minimization, scheduling and resource policies, Room and settings integration, timeline and diagnostic UI. Examined all JVM test sources including newly staged regression fixtures; actual previous successful Android and optimized run evidence retained.
- Examined all eight ADRs, architecture, security/privacy/evidence model and relevant product/release policies, manifest/backup configuration, five permanent CI workflows, build/catalog/repository and static-tool configuration, disposable emulator/device guard, isolated signing and selected release artifact verifiers. No new permissions, dependencies, schema or production-signing activation introduced in staged remediation.
- Two implementation correctness findings remediated in staged commits cf771638 and 7be124dc: canonical endpoint bounds and consistent projection validation. New tests prepared, not executed. Do not characterize local storage as tamper-proof or a shared decoder as full integrity verification.
- Actual previous PR25 head8869c41: seven required checks succeeded, including Android instrumentation and all six optimized journeys. Detekt sole ReturnCount corrected in active10590ed. Its new Detekt/CodeQL stopped before analysis on upstream HTTP429; Gitleaks/dependency-review/ktlint passed, three other workflows pending at last read.

## Remaining full-scope work

Complete the repository-wide pass of Android instrumentation sources, Python/Java/shell tooling and test fixtures, all resources/assets/schema and remaining documentation/evidence files. Reconcile entire selected dependency and lock/hash provenance, historical UTP residual exposure and current advisory findings, using retained original artifacts rather than duplicate acquisition where adequate. Examine actual final CodeQL analysis/diagnostics and adjudicate findings; connector cannot substitute unavailable private evidence. Verify effective repository protection and all eight required contexts on final head, remediate findings, record severity and disposition with exact evidence, complete independent exact-head review. No protected merge, permanent signing or distribution until applicable gates. Physical-device and release acceptance separate.

Do not publish sensitive raw security evidence on the public repository. No external paid scan or production credential access. No claim of completed audit, independent approval or release readiness.
