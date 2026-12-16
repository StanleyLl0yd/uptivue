# Private physical-device acceptance

No CI-only or debug APK may be installed on an owner device. Use only the verified existing permanent app-signing identity under ADR-0007. Applicable independent review of production signing boundaries and critical signing mechanisms, protected integration and actual required CI on main must be complete before these commands are used for owner acceptance. This procedure is private acceptance, not distribution.

## 1. Prepare unsigned release inputs

On the build machine, use a trusted clean verified main checkout, JDK 21, stable SDK 37.0/build-tools 37.0.0 and SDK command-line tools (latest directory). Python 3.11+. Do not supply permanent key material, password, signing properties or CI signing variables. Use a new private output directory outside the checkout.

```bash
python3 scripts/build_for_device_acceptance.py \
  --commit '<verified-full-main-sha>' \
  --output "$HOME/uptivue-unsigned-0.1.0"
```

This runs strict unsigned release compilation/packaging, checks frozen baseline and actual package policy, and records the exact unsigned APK/AAB/mapping hashes and receipt SHA-256. Transfer only those four data files to a separate trusted signing station or isolated OS account inaccessible to build processes. Obtain the expected receipt digest over an independent trusted channel from the reviewed build evidence; do not simply trust a receipt shipped with arbitrary artifacts. The signing station must have independently trusted reviewed signing/verifier scripts from the exact approved source and trusted JDK/SDK/Python tools, not scripts carried in the build output. Prefer offline signing, with no build processes, Gradle, plugin execution or untrusted background processes running under the signing identity. Same-user sequential execution on a potentially compromised build host is not isolation.

## 2. Sign on the isolated station

```bash
python3 scripts/sign_for_device_acceptance.py \
  --commit '<verified-full-main-sha>' \
  --prepared '/private/path/to/uptivue-unsigned-0.1.0' \
  --receipt-sha256 '<trusted-unsigned-receipt-sha256>' \
  --certificate '<verified-public-certificate-sha256>' \
  --keystore '/private/path/to/existing-keystore' \
  --alias '<existing-key-alias>' \
  --output "$HOME/uptivue-acceptance-0.1.0"
```

The signing helper verifies transferred input hashes, package policy and certificate identity; asks for passwords in a trusted terminal. Only fixed JDK/Android SDK signing commands receive password environment variables. No Gradle execution, arbitrary child build command, copied key, temporary Gradle signing properties, permanent secret in CI, or password in command arguments. It aligns APK before signing, verifies APK signer, signed AAB entries, package policy, native ELF and APK ZIP alignment after signing, and writes the signed artifacts, mapping and hash receipt in a new private directory. Temporary copies are cleaned on normal completion/failure. Python cannot guarantee secure memory erasure, protection from a compromised OS or cleanup after forced termination; isolation and trusted machine remain prerequisites. The same key signs the private acceptance APK and AAB; this is not a decision on store-upload certificate roles. Bundle-derived APK validation, SBOM, attestations and distribution gates remain separate. Verify output and retain privately.

Install only the verified permanently signed APK on the intended device. Record actual artifact hash, device model/ABI/API/page size, installation, launch, history/retention/deletion, appearance persistence, failures and limitations; no device identifiers, private data or secrets. No release authorization implied.

The former Gradle permanent-signing helper is retired; CI remains release-only with disposable signing for instrumentation and normal optimized black-box. An isolated CI fixture verifies signing-only commands using a disposable key after unsigned build. It does not establish physical acceptance, owner key access, independent approval or actual separate production signing station.
