# Modernized M1 POM license evidence: complete acquisition, scoped declaration review

Exact frozen locked M1 input base 4e7964fef6decdff56f0f4cd83dda9818d5d1089; source acquisition commit fb19b394fa4d899d0457f8961839e8d8f04d3cd5, workflow 49249346688 job151515195795. Six deterministic unit tests passed. Workflow conclusion failure is intentional fail-closed declaration incompleteness (four missing explicit/inherited declarations), not missing bytes, hash mismatch or acquisition failure.

## Exact retained evidence

Artifact 16733233077 ZIP SHA-256 83dd8335a3028cbe08dacbfabf532bff6a2e6c6e95cce1e82aeba9ee7d0273e2 (1,133,798 bytes). Downloaded and independently inspected archive. All 724 POM members individually SHA-256 checked against the source report; zero mismatches. Reused96 frozen POMs from prior run, did not acquire them again. 448 total source records matched previously frozen POM hashes; 248 supplemental license-only records matched authoritative repository checksum; 28 supplemental records matched second authoritative download SHA and size. Supplemental records are NOT Gradle verification inputs and never change build hashes. No missing or rate-limited POM at this stage.

- licenses.jsonl SHA-256 666764faaa8a62d83f7eb2420339767b3deac7e61c040e1dc5442f27072e14a2
- pom-sources.jsonl SHA-256 7054a6709f88312babf07243b39e038b34667495b50b71351e5091a2dfb73ee3
- license-summary.json SHA-256 6bcb77c3e29bc2d13474cc24e56bd06020a2844b53156a0ef9dc6c77fe5b63db

| Scope | Coordinates | Direct | Inherited | No declaration |
|---|---:|---:|---:|---:|
| Frozen/locked/static | 724 | 638 | 82 | 4 |
| Actual selected | 339 | 307 | 31 | 1 |
| App release runtime | 135 | 133 | 2 | 0 |
| UTP locked, not resolved | 153 | 103 | 50 | 0 |

All 135 selected runtime declarations correspond to 134 Apache 2.0 name variants and one BSD-3-Clause (com.google.protobuf:protobuf-javalite:4.32.1, inherited from protobuf-parent:4.32.1; POM SHA 2a19fa71e37e1b76c59193936ddd477cbbaa4a17cb11a8e62c5a564c0e2b9f25). These are declaration classifications, not SPDX licensing guarantees, actual archive notice completeness or redistribution approval. Multiple and nonstandard licenses among host/test tool inputs remain separately reviewable (EPL, EDL, GPL with classpath exception, LGPL, MPL, CDDL, BC, Android SDK agreement, MIT/BSD, others); do not infer runtime exposure or dual-license choice from a list of names.

## Four exceptions, exact POM manual inspection

| Coordinate | POM SHA-256 | Evidence and scope |
|---|---|---|
| com.google.protobuf:com.google.protobuf.gradle.plugin:0.10.1 | b55acabb5384a06bf94f96e5b05536b4cc37c86f14baf9aecf7b8ec5cd51e8b8 | Actual root buildscript selected marker, packaging pom, one dependency com.google.protobuf:protobuf-gradle-plugin:0.10.1. No license element or parent. Do not copy dependency license to marker or declare it accepted. Obtain marker publication/licensing evidence or independent metadata-only disposition. |
| net.java:jvnet-parent:3 | 30f5789efa39ddbf96095aada3fc1260c4561faf2f714686717cb2dc5049475a | Packaging pom, no selected actual graph scope. Exact POM XML comment states copyright Sonatype 2007–2011 and Apache License 2.0 terms. POM-file-level license evidence, not license declaration inherited by unrelated dependencies. |
| org.sonatype.oss:oss-parent:7 | b51f8867c92b6a722499557fc3a1fdea77bdf9ef574722fe90ce436a29559454 | Same Apache 2.0 comment in exact POM, metadata-only in actual graph. |
| org.sonatype.oss:oss-parent:9 | fb40265f982548212ff82e362e59732b2187ec6f0d80182885c14ef1f982827a | Same Apache 2.0 comment in exact POM, metadata-only in actual graph. |

Three parent POMs thus have explicit file-header license evidence. Keep automated declaration result unchanged (720/724), not 724/724. The fourth remains without a declared license. No exception is automatically approved.

## Remaining work

Preserve exact source records and POM bytes before artifact expiry; no repeat acquisition of verified bytes. Review actual packaged runtime license/NOTICE/copyright texts from exact AAR/JAR and release APK/AAB (including native libraries), compare third-party notices and distribution obligations, and preserve the distinction between code bundled in app and build/test-only inputs. Handle actual M3 forward-port delta (OkHttp5.5.1, Okio3.18.1, annotations and startup) separately, reuse unchanged coordinates. Full license review, legal policy, security, independent approval and physical acceptance remain required. Do not infer publication authorization. No source/Gradle changes, no legal advice or legal approval, no closure of UV-ISR-005.
