---
name: apk-build-sign
description: Rebuild unpacked Android APKs with apktool, align binaries with zipalign (4-byte and 16KB page-aligned native libs), manage keystores with keytool, and sign/verify with apksigner (v1/v2/v3/v4).
---

# APK Rebuild, Zipalign & Signing Workflow

Complete open-source Android build, alignment, and signing pipeline after modifying an own/open-source APK via `apktool` or `smali`.

## 1. Rebuild APK (`apktool b`)
```bash
apktool b decoded_apk -o dist/unsigned.apk
# If aapt2 resource compilation hits framework/overlay issues:
apktool b --use-aapt2 decoded_apk -o dist/unsigned.apk
```
Check `decoded_apk/apktool.yml` (`minSdkVersion`, `targetSdkVersion`, `versionCode`, `versionName`) before building.

## 2. Zipalign (Mandatory Before Signing with `apksigner`)
Always run `zipalign` **before** `apksigner` (signing first invalidates alignment, and aligning after signing invalidates v2/v3 signatures):
```bash
zipalign -p -f -v 4 dist/unsigned.apk dist/aligned.apk
# Verify alignment (note: -P 16 checks 16KB page alignment for .so files on newer Android SDKs)
zipalign -c -v 4 dist/aligned.apk
```

## 3. Keystore Management (`keytool`)
Create a fresh PKCS12 debug/release keystore when testing your own builds:
```bash
keytool -genkeypair -v \
  -keystore release.jks \
  -storetype PKCS12 \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias my_key_alias
```
Keep keystore passwords in environment variables or Secrets—never hardcode production keystore passwords into source files.

## 4. Sign & Verify (`apksigner`)
```bash
apksigner sign \
  --ks release.jks \
  --ks-key-alias my_key_alias \
  --out dist/signed-release.apk \
  dist/aligned.apk

apksigner verify --verbose --print-certs dist/signed-release.apk
```
- Confirm `Verified using v1 scheme (JAR signing): true` and `Verified using v2 scheme (APK Signature Scheme v2): true` (plus v3 when supported).
- For `.aab` app bundles, sign with `jarsigner` (`SHA256withRSA`).
