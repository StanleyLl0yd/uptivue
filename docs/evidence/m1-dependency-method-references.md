# M1 dependency method-reference evidence

Exact M1 reviewed baseline: 8ef4e94f749395198837dd0de689be2e35975775. Evidence-only collector 59dab96f1526e367f484eaca6fceb5f5b096752d (descendant with no app or frozen dependency changes), [run 49128175231](https://github.com/StanleyLl0yd/uptivue/actions/runs/49128175231), SUCCESS. Downloaded ZIP 16682222090 SHA-256 4b412b74f72182e2d2f5f3e8e19affcdc2ccdb1d633d06c4dac910536c6bc2e8 matches published artifact digest. callsite-report.json SHA-256 da059bb21b3b7cff5631e8ae66ac2b66b6efdb6f9e9b7afc383588a27b261307. No code execution of inspected JAR classes by scanner. All 230 selected distinct JAR artifacts match frozen checksums, 105918 classes parsed; no unresolved or skipped non-JAR artifacts within seven selected configurations. Parser fixture passed. Seven configurations: root buildscript, UTP core/emulator control/result listener, release KSP and Hilt processor paths. This is not exhaustive whole-build invocation tracing, not whole-repository independent audit, not a proof of absence of vulnerable behavior.

## External references observed

| Family | Distinct per-class method references | Evidence |
| --- | ---: | --- |
| JDOM | 26 | jetifier-processor 1.0.0-beta10, including XmlUtils SAXBuilder.build and POM parsing |
| jose4j | 18 | bundletool 1.18.3, AddTransparencyCommand, ApkTransparencyCheckUtils, BundleTransparencyCheckUtils and CodeTransparencyCryptoUtils (JWS signing/verification) |
| Bouncy Castle | 88 | sdk-common 32.1.1 KeystoreHelper (11), kotlin-gradle-plugin 2.4.20 publishing PGP tasks (30), Netty 4.1.93/4.1.110 TLS/PEM and self-signed-certificate helpers (47) |
| Apache HttpClient | 21 | AGP, sdklib and analytics crash-report references |
| Netty | 1217 | grpc-netty 1.57.2 (604) and 1.69.1 (613) |
| ObjectInputStream (outside Guava) | 402 | Includes Kotlin plugin, AGP, DataBinding, bundletool, BC and other libraries |
| Commons Lang ClassUtils.getClass (outside Commons) | 0 | No direct constant-pool method refs selected by this limited scanner |

## Updated preliminary disposition (all remain open until independently resolved)

From prior complete frozen OSV inventory (artifact 16391300956, 610 coordinates, 51 distinct IDs): no matching application releaseRuntimeClasspath coordinate. All 21 affected coordinates selected in actual previously collected graphs. The method-reference evidence adds scope; it does not by itself establish vulnerable inputs, invocation, reflection, provider selection, or transitive reachability.

- GHSA-2363-cqg2-863c (JDOM): actual SAXBuilder construction/build references in Jetifier POM parsing. Require explicit verification of enabled task/input paths and parser configuration; prefer upstream patched JDOM (2.0.6.1 or later supported). No non-reachability assertion.
- GHSA-3677-xxcr-wjqv (jose4j): visible bundletool references are JWS-related code transparency classes. Advisory affects compressed JWE processing. This is narrower than generic dependency presence, but does not prove all paths are safe. Prefer supported jose4j >=0.9.6.
- GHSA-574f-3g2m-x479 (BC GOST CTR), GHSA-p93r-85wp-75v3 (FrodoKEM), GHSA-c3fc-8qff-9hwx (LDAP): observed BC references concern certificate creation, PEM and PGP; no direct reference to the advisory-specific algorithm/helper in the selected external references. Indirect/provider selection is not excluded.
- GHSA-9pwp-9qqc-pr26 (BC PKIX constraints) and GHSA-qp49-qgx5-5m26 (ASN.1 parsing): certificate/PEM parsing and ASN.1 references are present, so require further input-path review; no blanket non-reachability.
- GHSA-wg6q-6289-32hp (BC composite verifier): same certificate/PKIX trust-boundary issue; do not infer safety from normal signing workflow. Supported aligned BC releases should address all six known matches; 1.85 is the minimum fixed version covering all six in the frozen advisory snapshot, subject to current scan and upstream compatibility.
- GHSA-j288-q9x7-2f5v (Commons Lang): no external direct ClassUtils.getClass reference in selected sample. Internal/reflection/other configs not excluded. Prefer supported >=3.18.0.
- GHSA-7r82-7xv7-xcpj (HttpClient): 4.5.6 selected in UTP result listener; root buildscript selects 4.5.14, not affected by this specific advisory. Reference counts alone do not prove which runtime URI inputs reach 4.5.6. Prefer supported fixed 4.5.13+ within 4.x.
- GHSA-xxph-c9ww-hj94 (Guava): generic native deserialization references exist in several build libraries; affected Guava collection class invocation has not been demonstrated. Affected three JRE versions selected in buildscript/UTP/processors. Do not select an Android artifact variant as a JRE upgrade based solely on a single OSV fixed-event label. Verify proper patched JRE variant with upstream metadata and actual plugin compatibility.
- Remaining 40 Netty advisory IDs (all enumerated individually in m1-advisory-disposition.md): previous actual graph identifies UTP core and emulator-control only. Direct gRPC Netty references confirm active code dependencies, not runtime invocation of all advisory-specific handlers. Preserve Linux-only disposable, bounded test runner and restricted fixture; these constraints mitigate but do not close findings. Prefer upgraded supported UTP/AGP family. Frozen OSV fixed-version ranges extend to 4.1.137.Final / 4.2.17.Final; these are screening thresholds, not authorization for a forced transitive override. Fresh full scan needed after migration.

## Next action

Owner-approved toolchain modernization is the preferred way to remove supported build-tool advisories without forcing arbitrary transitive versions. Gradle 9.9.4 includes additional security fixes; assess current baseline and new combination independently. Metadata discovery is in isolated maintenance/toolchain-discovery, no change to product baseline or production signing. If supported upgrade fails, retain prior evidence, perform narrowly scoped input-path validation and obtain actual independent acceptance of justified residual risks. No risk accepted by implementation agent, no findings closed merely by absence of runtime packaging. No M1 merge or release authorization.
