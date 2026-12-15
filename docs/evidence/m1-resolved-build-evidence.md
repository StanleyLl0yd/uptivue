# M1 resolved dependency evidence — 2026-12-11

Evidence-only branch from exact PR #13 head 8ef4e94f749395198837dd0de689be2e35975775. Collector commit 9ef4db3ee54af35fdad70cd63c3eebb7ba97ac32; run [48834800885](https://github.com/StanleyLl0yd/uptivue/actions/runs/48834800885), both jobs SUCCESS. No changes to dependency metadata, locks, application code or signing. No production key, no release. Exact-head M1 remains unmerged; independent approval is mandatory.

## UV-ISR-004: remaining artifact evidence

Both strict Gradle tasks succeeded, using the existing project and static tool configurations. Logs independently show fresh downloads from https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-compiler-embeddable/ for all three JARs. Downloaded evidence ZIP digests verified against GitHub's published artifact digests, JSON reports inspected. All three actual SHA-256 values match unchanged frozen expectations:

| Configuration | Version | Actual and expected SHA-256 |
|---|---|---|
| :core:kotlinCompilerClasspath | 2.4.20 | cf97161430683fb9af96dc6a7017ffae1fe8737b80d12eee11f2fe3e76f8ded8 |
| :core:kotlinAbiValidationCompatClasspath | 2.4.0 | c2b25e8c1c93ec416ba4327f5e31eaec0f0c8847241b9353e294b8db9dce564f |
| static-analysis:detektCli | 2.0.21 | 9fa8cdd1de0dccffe154c997d423ec6b5f53cd6d9177e3a77a9b0de03fb1bc81 |

Combined with retained prior 1046 matches, 1049/1049 frozen artifact rows matched, zero mismatches, zero unresolved rows. This establishes matching authoritative repository bytes/sidecars, not independent publisher signatures or proof of publisher identity. Technical evidence collection complete; independent reviewer must validate its authenticity limits and disposition before integration.

| Evidence | ID / SHA-256 |
|---|---|
| project-graph job | 150158535503 |
| static-compiler job | 150158534677 |
| project ZIP | 16551486511 / d1d32c76b705db74832a839eab1db40bb90c2f617a6cc86ba10d26d5fe3509f0 |
| static ZIP | 16550636980 / fffd155d8b893b8286122a1be23f48d5b4e0f989ce0f25e83f416d7ecbd712fc |
| project-compilers.json | 3800e98974bd15b1e6be83b8a6e9b7ef3e863d42f3a9b8d39babcf4a42b77206 |
| static-compiler.json | bee2883c1cb43e7c367b7faf0e90c40d76203258bd5a95203da1d9f231955583 |
| resolved-graph.json | b1090752f94c1860ff11decddf3cdcfbd7daae6eb8be609653eeff6d551f6684 |

## UV-ISR-005: corrected actual resolved exposure

24 configurations: root/app/core buildscript classpaths, 13 UTP configurations, 7 release/test processor configurations, and releaseRuntimeClasspath. 3829 dependency edges, zero unresolved entries; two project buildscript classpaths have no direct graph edges, with root buildscript containing 328. Counts are configuration/edge counts, not unique dependency counts.

Previous OSV artifact 16391300956 re-downloaded and verified ZIP SHA-256 eae04ecc34acf96c3a152b91898e0171d8f0b83847164dfd832746ae0b4367e2; advisories.json SHA-256 b29723b0248b33f52de34d2c5a190ada4ecb0a9f3b00c10a8f2891cb20208f17. Exact intersection of 21 affected coordinates and 51 distinct advisory IDs with actual resolved graph: all 21 present in at least one selected configuration; none in releaseRuntimeClasspath. This is actual dependency resolution, not invocation proof.

Root buildscript paths through Android Gradle Plugin 9.1.1:
- jetifier-processor 1.0.0-beta10 -> org.jdom:jdom2:2.0.6 (GHSA-2363-cqg2-863c).
- bundletool 1.18.3 -> org.bitbucket.b_c:jose4j:0.9.5 (GHSA-3677-xxcr-wjqv).
- builder 9.1.1 -> bcprov-jdk18on:1.79 and bcpkix-jdk18on:1.79 (six distinct matched BC advisories).
- repository 32.1.1 -> commons-compress 1.27.1 -> commons-lang3:3.16.0 (GHSA-j288-q9x7-2f5v).
- databinding-compiler-common 9.1.1 -> guava:33.3.1-jre (GHSA-xxph-c9ww-hj94).
- Root resolves httpclient:4.5.14, not the matched UTP 4.5.6 version.

Consequently JDOM and jose4j are not merely metadata-only, and BC, Commons Lang and Guava are not UTP-only. Prior preliminary disposition must be revised. The UTP result-listener also selects both BC 1.79 components, Commons Lang 3.16.0 and HttpClient 4.5.6. Guava 32.0.1-jre and 33.3.1-jre appear in UTP; Guava 33.6.0-jre appears in seven actual Hilt/KSP processor configurations. All 40 distinct Netty IDs are confined to actual UTP core (4.1.93.Final) and emulator-control (4.1.110.Final) selected configurations in this collected graph.

| Affected coordinate family | Matched advisory count | Actual selected exposure |
|---|---:|---|
| Guava three JRE versions | 1 | UTP, root buildscript, processors |
| Netty codec 4.1.93 / 4.1.110 | 3 / 3 | UTP core / emulator-control |
| Netty codec-http 4.1.93 / 4.1.110 | 19 / 18 | UTP core / emulator-control |
| Netty codec-http2 4.1.93 / 4.1.110 | 9 / 8 | UTP core / emulator-control |
| Netty common 4.1.93 / 4.1.110 | 2 / 2 | UTP core / emulator-control |
| Netty handler 4.1.93 / 4.1.110 | 7 / 6 | UTP core / emulator-control |
| Netty handler-proxy 4.1.93 / 4.1.110 | 1 / 1 | UTP core / emulator-control |
| Commons Lang 3.16.0 | 1 | root buildscript, UTP result listener |
| HttpClient 4.5.6 | 1 | UTP result listener |
| jose4j 0.9.5 | 1 | root buildscript |
| BC PKIX 1.79 | 1 | root buildscript, UTP result listener |
| BC Provider 1.79 | 5 | root buildscript, UTP result listener |
| JDOM 2.0.6 | 1 | root buildscript |

Counts overlap across components and versions; the exact advisory IDs and individual conditions are in the earlier OSV artifact and disposition draft. No advisory-specific risk accepted or finding closed by this report. Prior signing isolation remains applicable but does not establish safety of build artifacts. Review actual affected methods and input paths, supported compatible updates, and independently approve any justified residual risk. Do not equate absence from app runtime with absence from the build supply chain. Do not force unsupported dependency changes. Evidence workflow and collector are branch-only and must not be blindly merged.

## Current integration state

Ruleset 29126977 active, no bypass, strict required GitHub Actions checks (all 8 configured and successful on PR #13 exact head). Administrative CI blocker closed. UV-ISR-004 technical evidence complete pending independent decision; UV-ISR-005 actual graph collected, remaining call-path/risk disposition and review required. UV-ISR-002/003/006 remediation evidence previously retained; closure subject to reviewer. No merge, no publication, no physical acceptance. Next: finish risk disposition, obtain separate attributable ADR-0008 review for actual M1 head, preserve protected integration.
