# Compatibility matrix

Required supported API coverage. Internal Android 13 x86-64 AOSP emulator release-configuration checks have succeeded for the M1 foundation and M2/M3 development candidates. This does not establish final compatibility or physical acceptance.

| Android | API | Emulator | Physical |
| --- | --- | --- | --- |
| 13 | 33 | Partial: guarded x86-64 AOSP emulator, M1 and M2/M3 candidate evidence | Required, pending |
| 14 | 34 | Required, pending | Required, pending |
| 15 | 35 | Required, pending | Required, pending |
| 16 | 36 | Required, pending | Required, pending |
| 17 | 37 | Required, pending | Required, pending |

Stable SDK 37 has been used in verified CI release builds; full platform compatibility is still pending. No Android 12 or earlier legacy edition. Risk-oriented OEM matrix: Pixel, Samsung One UI, Xiaomi/Redmi/POCO HyperOS, OPPO/OnePlus, vivo, Honor, compatible Huawei/no-GMS environments and AOSP/GrapheneOS. Not every OEM/API combination is mandatory; disclose untested combinations. No implied support for non-Android or incompatible Huawei systems.

ARM64 mandatory; x86-64 supported. No dedicated 32-bit native support. Test 4 KB and 16 KB page environments, inspect all bundled native libraries and APKs generated from AAB. Validate GMS-independent operation, permissions, background restrictions, OEM-specific coverage and recovery. Physical-device access and final device acceptance are not yet established. See [checkpoint](CHECKPOINT.md) and [evidence](docs/evidence/README.md) for exact candidate results and limitations.
