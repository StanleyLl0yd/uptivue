# UV-ISR-005 — Dependency advisory disposition draft

Evidence: exact frozen M1 dependency baseline (unchanged from reviewed 7481356); OSV query 2026-12-10T09:39:37Z, run 48516226126, artifact 16391300956 ZIP SHA-256 eae04ecc34acf96c3a152b91898e0171d8f0b83847164dfd832746ae0b4367e2; advisories.json SHA-256 b29723b0248b33f52de34d2c5a190ada4ecb0a9f3b00c10a8f2891cb20208f17. 610 coordinates queried, 21 matched coordinates, 51 distinct IDs. All queried matches absent from app releaseRuntimeClasspath. This is a preliminary implementation-agent assessment, not an accepted residual-risk exception or independent decision.

## Exact scope and individual advisory conditions

The following IDs are OSV/GitHub advisory identifiers; consult https://github.com/advisories/<ID> and the retained report for affected/fixed ranges. Every ID in the snapshot is accounted for below. No blanket claim of non-reachability.

| ID | Relevant affected behavior | Scope and next action |
|---|---|---|
| GHSA-2363-cqg2-863c | JDOM SAXBuilder external entity handling | JDOM 2.0.6 metadata-only; locate actual build/plugin graph and XML inputs; update to supported fixed version (2.0.6.1 or later). |
| GHSA-3677-xxcr-wjqv | Compressed JWE resource exhaustion | jose4j 0.9.5 metadata-only; locate build/plugin graph and token processing, supported fix >=0.9.6. |
| GHSA-389x-839f-4rhx | Windows environment file read | Netty common; UTP on Linux CI, Windows owner tooling not automatically excluded. |
| GHSA-38f8-5428-x5cv | HTTP transfer encoding ambiguity | Netty HTTP; UTP, verify absence of hostile HTTP ingress. |
| GHSA-3p8m-j85q-pgmj | Decoder resource exhaustion | Netty codec; UTP, verify decoder exposure to untrusted input. |
| GHSA-3qp7-7mw8-wx86 | IPv6 filter masking | Netty handler; UTP, verify no reliance on affected filter for trust boundary. |
| GHSA-45q3-82m4-75jr | Proxy header validation | Netty handler-proxy; UTP, verify proxy/header sources, fixed 4.1.133.Final per report. |
| GHSA-4g8c-wm8x-jfhw | Native TLS packet handling | Netty handler; UTP, inspect actual SSL engine and peer exposure. |
| GHSA-4mp9-239f-g9hg | Legacy WebSocket handshake | Netty HTTP; UTP, verify server/protocol exposure. |
| GHSA-558v-64gr-wgg4 | Bzip2 decoder hang | Netty codec; UTP, check decoder exposure. |
| GHSA-563q-j3cm-6jxm | HTTP/2 reset resource exhaustion | Netty HTTP2; UTP, check server/peer boundaries. |
| GHSA-574f-3g2m-x479 | GOST CTR keystream reuse | BC provider 1.79; UTP test-result listener, verify no GOST use; supported patched BC line required or reviewed exception. |
| GHSA-57rv-r2g8-2cj3 | HTTP client response desynchronization | Netty HTTP; UTP, inspect actual HTTP client/pipeline and trusted peer assumptions. |
| GHSA-5jpm-x58v-624v | Multipart request memory exhaustion | Netty HTTP 4.1.93.Final; UTP, verify server decoder exposure. |
| GHSA-5x3r-wrvg-rp6q | HTTP/2 stream limit enforcement | Netty HTTP2; UTP, verify actual peer/server scope. |
| GHSA-6cqp-g7gg-8hr5 | CORS short-circuit bypass | Netty HTTP; UTP, verify CORS not an access boundary. |
| GHSA-6jqx-86gh-f27w | SPDY settings allocation | Netty HTTP; UTP, verify protocol exposure. |
| GHSA-6mjq-h674-j845 | SNI allocation | Netty handler 4.1.93.Final; UTP, check TLS server exposure. |
| GHSA-7r82-7xv7-xcpj | URI authority misinterpretation | HttpClient 4.5.6; UTP result listener, verify input sources, supported fix >=4.5.13 on 4.x line. |
| GHSA-84h7-rjj3-6jx4 | HTTP request URI validation | Netty HTTP; UTP, check URI input sources. |
| GHSA-8c42-7qj2-3j46 | CORS Vary header handling | Netty HTTP; UTP, verify no cache/CORS boundary relying on affected handler. |
| GHSA-93wv-jw9v-4972 | HTTP/2 decompression buffer leak | Netty HTTP2; UTP, inspect actual decompression pipeline. |
| GHSA-9pwp-9qqc-pr26 | X.509 name constraints bypass | BC provider 1.79; UTP result listener, inspect certificate validation and trust path; fix 1.85 per report. |
| GHSA-c2gf-v879-257j | HTTP/2 decompressor buffer leak | Netty HTTP2; UTP, inspect actual decompression pipeline. |
| GHSA-c3fc-8qff-9hwx | LDAP injection | BC provider 1.79; UTP result listener, verify no LDAP lookup of untrusted values. |
| GHSA-c4c3-7fpv-j4q5 | SNI routing bypass | Netty handler; UTP, verify no affected SNI-based trust boundary. |
| GHSA-c653-97m9-rcg9 | Trust manager hostname verification | Netty handler; UTP, inspect actual trust manager and TLS peer validation. |
| GHSA-c69g-56f8-xwqj | HTTP2-to-HTTP1 host handling | Netty HTTP2; UTP, verify no untrusted protocol translation. |
| GHSA-f6hv-jmp6-3vwv | Decompression allocation bound | Netty HTTP/HTTP2; UTP, check compressed peer input. |
| GHSA-fccg-mwvh-qqg4 | TLS ClientHello resource exhaustion | Netty handler; UTP, inspect server/peer exposure. |
| GHSA-fghv-69vj-qj49 | Chunk extension parsing | Netty HTTP; UTP, inspect HTTP ingress. |
| GHSA-gcjf-9mgh-3p7g | Multipart filename header validation | Netty HTTP; UTP, inspect filename input sources. |
| GHSA-hvcg-qmg6-jm4c | HTTP initial control handling | Netty HTTP; UTP, inspect HTTP ingress. |
| GHSA-j288-q9x7-2f5v | Uncontrolled recursion in class-name processing | Commons Lang 3.16.0; UTP result listener, inspect class-name inputs, supported fix >=3.18.0. |
| GHSA-jppx-w49h-x2qq | SPDY decoder buffer leak | Netty HTTP; UTP, verify SPDY exposure. |
| GHSA-m4cv-j2px-7723 | HTTP chunk size overflow | Netty HTTP; UTP, inspect HTTP ingress. |
| GHSA-mj4r-2hfc-f8p6 | LZ4 decoder allocation | Netty codec; UTP, inspect compressed peer inputs. |
| GHSA-mvh2-crg5-v77c | SPDY header decompression | Netty HTTP; UTP, verify SPDY exposure. |
| GHSA-p93r-85wp-75v3 | FrodoKEM timing channel | BC provider 1.79; UTP result listener, verify no FrodoKEM execution. |
| GHSA-prj3-ccx8-p6x4 | HTTP/2 reset denial of service | Netty HTTP2; UTP, verify server/peer boundary. |
| GHSA-pwqr-wmgm-9rr8 | HTTP quoted chunk parsing | Netty HTTP; UTP, inspect HTTP ingress. |
| GHSA-q4f6-jm68-57ww | HTTP pipelining queue growth | Netty HTTP; UTP, verify untrusted peer exposure. |
| GHSA-qp49-qgx5-5m26 | ASN.1 nesting-depth guard | BC provider 1.79; UTP result listener, inspect certificate/ASN.1 input trust, fix 1.85 per report. |
| GHSA-v8h7-rr48-vmmv | Mutable request URI validation | Netty HTTP; UTP, inspect URI input sources. |
| GHSA-w9fj-cfpg-grvv | HTTP/2 continuation flooding | Netty HTTP2; UTP, verify server/peer boundary. |
| GHSA-wg6q-6289-32hp | Composite signature verification | BC PKIX 1.79; UTP result listener, verify composite algorithm use, fix >=1.84 per report. |
| GHSA-x4gw-5cx5-pgmh | SNI pre-handshake allocation | Netty handler; UTP, verify TLS peer boundary. |
| GHSA-xpw8-rcwv-8f8p | HTTP/2 rapid reset | Netty HTTP2 4.1.93.Final; UTP, verify server/peer boundary. |
| GHSA-xq3w-v528-46rv | Windows environment file read | Netty common; UTP on Linux CI, Windows owner tooling not automatically excluded. |
| GHSA-xxph-c9ww-hj94 | Java native deserialization resource exhaustion | Guava 32.0.1-jre/33.3.1-jre UTP; 33.6.0-jre actual Hilt/KSP processor paths; check deserialization boundaries and compatible fixed JRE artifact. OSV lists Android fix, not proof of JRE fix. |
| GHSA-xxqh-mfjm-7mv9 | HTTP/1.0 transfer-encoding handling | Netty HTTP; UTP, inspect HTTP ingress. |

## Disposition by exposure boundary

40 Netty advisory IDs map to two locked UTP families, 4.1.93.Final (UTP core) and 4.1.110.Final (emulator control). The 11 remaining IDs map to the exact components in the table. Known Bouncy Castle, Apache HttpClient and Commons Lang matches are in the internal UTP test-result listener. Guava also occurs on release annotation processor classpaths, so it cannot be treated purely as emulator tooling. JDOM and jose4j have no project lock configurations in this snapshot: metadata presence is not proof of runtime/build reachability or proof of absence. Inspect buildscript/classloader/tool dependency graphs. No blanket risk acceptance.

Actual CI jobs use disposable keys and no production credentials. UTP jobs execute in isolated GitHub-hosted CI; this reduces impact to disposable runs but does not prove that every affected protocol or input is unreachable. The private physical acceptance helper runs Gradle with access to temporary production signing files; any build/plugin/processor exposure is material to the shared key. Before permanent signing, prefer explicit isolation of unsigned build/verification from a minimal signing-only step (subject to ADR-0007 and independent review), or prove equivalent secret isolation. Do not start UTP or process untrusted test output in a key-bearing signing job. Until actual compatible updates or reviewer-approved justified dispositions, all affected build/test coordinates remain open for UV-ISR-005. Confirm actual patched dependency ranges, evaluate supported AGP/UTP release options, test strict builds for changes, never force a transitive override without compatibility evidence.

Next evidence: resolve full buildscript/plugin graph and inspect affected actual call paths, distinguish no execution from no lock membership; verify no key exposure, obtain independently reviewed disposition for each advisory/group. Preserve strict dependency verification, no change to the frozen baseline in this draft. No security finding closure or sign-off from this document.

## Signing exposure remediation evidence

The proposed separation was implemented and exercised successfully at 1cbc3624d8eadabd7eda1acd0ee2d7ca5a1d6898, run 48604928921 (39 tooling tests, actual unsigned release packages and fixed-tool disposable signing). The retired Gradle permanent-signing path is removed; ordinary build/test processes need no permanent key. Actual separately trusted signing station remains an operational requirement, not established by same-runner disposable test. All advisory-specific dispositions and build graph remain subject to independent review. This mitigation limits key exposure but does not establish that build artifacts are safe if the build environment is compromised.
