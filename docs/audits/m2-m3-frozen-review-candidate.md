# M2/M3 frozen material integration candidate — implementation-agent report

Date: 2026-12-16. PR25. This is a repository-wide implementation-agent examination and frozen evidence index, **not an independent APPROVED decision or completed final security audit**. Keep the PR draft and exact source HEAD unchanged while independent review is pending. This report is on a separate audit branch; do not merge it to the candidate and thereby invalidate exact-head CI.

## Exact scope

- Protected base: 8c02e41cb1f8c147e3504303f4247dc2d5ccbd0e.
- Proposed head: 833f7d4ad1359de999eb5f523ca8fc9699f7c4b2.
- Actual PR merge commit analyzed/tested: feb9b26c4fe66b2e5348bae210b1a935a4f7da77, exact parents base and head; both head and merge tree 1a00621f0bebcf50b9b86a9a519799a04bb88134.
- Full recursive tree inventory: 268 tracked blobs; base150,118 identical by path/blob/mode,150 changed/new, no base path removed, neither inventory truncated. Scope is the whole repository, not just changed files. Reuse prior verified M1 unchanged evidence rather than rerun.
- Actual material boundaries: own selected HTTPS/network state, encrypted endpoint data/Keystore, selected consented notification callbacks, own scheduling, immutable evidence/migrations, bounded resource sessions. ADR-0008 separate independent review mandatory. F03 search and F04 overview are deliberately outside this head.

## Repository-wide examination

See [cumulative audit progress](m2-m3-security-progress.md) for actual scope and prior evidence. Across continuation sessions examined app/core production Kotlin, JVM and nine instrumentation sources; lifecycle, consent/revocation, typed evidence/unknown, endpoint validation, default network identity, TLS/no redirects/retry budget, crypto/storage, scheduler identity and bounds, resource admission, UI, Room v1–5 schema, manifest/backup, resources and localization; Gradle/catalog/wrapper/strict locks and verification, five permanent workflows, guarded direct ADB and signing-only path, all37 scripts/fixture paths and related tooling tests; eight ADRs, product/security/privacy/licensing/brand/compatibility/testing/release/performance policies, evidence records and repository governance. Final deltas are test-only action selection/launch observation diagnostics, fail-closed suite aggregation, formatting and audit/docs. No production accessibility permission, key, new dependencies, schema or scope change in those deltas. Historical records preserve their original limitations; final exact evidence supersedes older pending or failed results.

## Mandatory exact-head verification

| Context | Run | Job | Outcome |
| --- | --- | --- | --- |
| release-checks | 49788116427 | 153388390684 | PASS |
| blackbox | 49788116314 | 153388390588 | PASS |
| codeql | 49788116303 | 153388390209 | PASS |
| gitleaks | 49788116303 | 153388389555 | PASS |
| dependency-review | 49788116303 | 153388390150 | PASS |
| detekt | 49788116282 | 153388389793 | PASS |
| ktlint | 49788116282 | 153388390280 | PASS |
| isolated-signing | 49788116278 | 153388390065 | PASS |

Android logs: 58 tooling tests, successful core/app release unit tasks, Lint, APK/AAB/test APK and disposable signer/policy/alignment, unchanged frozen inputs. All seven UI cases, six storage/policy suites (3+1+1+3+4+3), five availability storage cases including encrypted Unicode canonical endpoint round-trip, one actual recovery fixture. Actual HEAD request sequence 204/503/204, three handshakes,363 HTTP header bytes, no failure, linked incident/recovery. Optimized ordinary release: all six actual journeys, passive network point, synthetic and combined history, two TLS refusals without HTTP, retained power, selected notification window and redacted receipt, natural own scheduled callback, cancellation/process-loss unknown, Eco low-battery zero traffic/manual availability, two real Eco connections spacing60.049s, cancellation/no later traffic. Android13 AOSP x86_64 only, no physical, continuous coverage, energy or production signature claim.

Retained report artifact16994958186 Android149366 bytes SHA256 0a8863325cd8671cff0324ae42cc9a54bf7c3715fee11d18f208a7c410d2195c; optimized16997055514 149471 bytes SHA256 72429dfe43849dd0970596815180e36d210974c433a993809c56b60ae149f427. Service metadata read back; archive bytes not newly downloaded. Final CodeQL actual compile/SARIF export succeeded, check153390293851 no new alerts in changed code, zero annotations, four raw diagnostic messages/zero summary diagnostics; exact retained summary retrieval run49794688879 job153410949118 SUCCESS: analysis2414520101 for feb9b26, 120 rules, 0 results, no reported analysis error; returned SARIF one run, no invocation/notification records. Four raw diagnostic messages remain unavailable. Earlier exact predecessor aggregate120 rules/zero results does not substitute for final head. No extraction completeness assertion.

## Findings and disposition

| ID | Severity / character | Remediation and actual verification |
| --- | --- | --- |
| M3-A01 | Medium correctness: canonical percent-expanded endpoint could exceed re-open bound | cf771638 limits canonical encoded length; boundary JVM and encrypted Unicode persistence/reopen included in final green Android run. |
| M3-A02 | Medium diagnostic integrity: malformed retained projections could be interpreted as evidence | 7be124dc mutually exclusive decoded probe fields, valid HTTP/status types and callback offset; final JVM and actual combined history pass. |
| M3-A03 | Low test coverage: passive identity-change fixture supplied null capabilities, did not isolate identity guard | acadf5b0 positive/stable and changed non-null capability tests, conversion before second identity read; final JVM/actual passive point pass. No transition continuity claim. |
| M3-A04 | Medium verification integrity: five-case storage suite formerly required four; short-circuit concealed other independent outcomes | 8cdea9d strict five count; 8b75a104 fail-closed aggregate independent suites. Final actual five storage and recovery cases reached, PASS. |
| M3-A05 | Medium acceptance reliability: inconsistent UI navigation, keyboard Back, coordinate taps, no valid cold UI snapshot | 9d75fef8/8b75a104/74640ecc/833f7d4: scoped visible controls, exact enabled accessible action in instrumentation only, DB counts, bounded60s launch observation and snapshot diagnostics, no removed assertions. Final seven UI and six optimized PASS. Root cause not proven, no statistical flake-free assertion. |
| M3-A06 | Low maintainability: actual Detekt and ktlint findings | 0d0dfe4/0f370399/78a9a8c corrections preserve behavior; final both gates PASS. |
| M3-R01 | Retained host/test supply-chain residual (upstream severity varies; not established runtime exploit) | Actual75 scopes,340 selected,137 runtime,464/464 OSV coordinates queried, no selected/runtime match; 18 historical UTP locked-only coordinates/49 IDs, unchanged13 non-independently-resolvable scopes. Per-ID conditions and exact graph/proof in retained M1/M3 records; direct guarded ADB, no connected/managed UTP or hostile device tasks, no key in build. Host compromise can still affect artifacts. Recommend bounded internal integration only after independent review accepts actual residual scope. No blanket nonreachability/exception. |
| M3-R02 | Analysis limitation | Final CodeQL actual successful compile/analysis, no new changed-code alerts; four raw messages unavailable, independent reviewer to evaluate adequacy/extraction. No claim all vulnerabilities absent. |
| M3-R03 | Compatibility limitation | Kotlin2.4.21/AGP9.3.1/Gradle9.9.4/CodeQL2.27.7 actual tested combination, Gradle beyond Kotlin official full-support ceiling9.7.0. Maintain strict verified inputs, no arbitrary force or untested upgrade. |
| M3-R04 | Distribution acceptance open | Actual unsigned notice inventory run49789383345 on b089a804: 137 exact runtime coordinates,94 external archives,43 coordinates without archive,36 archives without embedded notices,3 distinct source notice digests,8 package notice entries and4 native entries each, one source digest not exactly present in either APK/AAB. Not legal clearance; assess missing exact match, merged text, native attribution and full redistribution obligations, SBOM/provenance. |
| M3-R05 | Physical/release gates open | Actual permanent identity, trusted isolated signing station, bundle-derived/physical ABI/API/16KB, device coverage/performance/energy, applicable functionality, first stable30-day soak, privacy/legal/store and publication authorization remain. No release now. |

Additional provenance: root1368 SHA256 rows vs1351 base, static89 unchanged, no prior hash replacement/removal;391 retained exact proof rows reconciled. Prior selected graph record and OSV logs reused; metadata-only and embedded standalone analyzer coverage limited, no new full scan claimed. Prior M1 historical independent decisions remain as recorded. All actual findings above are implementation-agent dispositions, not independent closure.

## Independent review request

Separate reviewer must independently obtain base/head and assess whole repository and material changes, verify actual required contexts, prior findings/evidence, trust/consent/cryptography and evidence boundaries, UTP residual, CodeQL limitations, and current compatibility. Record findings, severity, evidence, remediation verification, residual disposition, limitations and actual APPROVED / CHANGES_REQUIRED / BLOCKED tied to exact head, attributable to separate execution. No self-approval or proxy owner review. If evidence inadequate for a material decision keep blocked. No implementation changes by review-only reviewer. Link result to PR25.

Ruleset29126977 read back active default branch, strict eight contexts app15368, no bypass, linear history, PR-only squash, stale-review dismissal and thread resolution; no GitHub reviews recorded, auto-merge false. Keep head frozen; after actual applicable independent approval, verify current base/head, exact checks, threads/protection and perform guarded expected-head squash and verify main. Direct effective-rule endpoint unavailable; previous actual enforcement evidence reused. Any material change needs fresh exact-head verification and review. No release authorization.

Independent work continues on F03 and F04 separate branches. Notice artifact16994198234,9245 bytes service SHA256 62989e303814bc15aab6ca7d6c5b6706e06d67aef9f7b25bca524212d0213841, not independently downloaded. No installable artifact published.

F04 retained-source projection: target run49789159495 job153392928957 passed strict release build/Lint/Room5/5, retained on product branch7b5496a3d98b3085f2bac2aaeb6537cf6d42e23f. Separate optimized integrity UI run49794593268 job153410619967 in progress; no verdict claimed. F03/F04 excluded from frozen review.
