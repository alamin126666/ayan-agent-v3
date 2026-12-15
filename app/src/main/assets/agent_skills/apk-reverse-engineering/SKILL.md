---
name: apk-reverse-engineering
description: Open-source Android APK structural inspection, decompilation, AndroidManifest analysis, and resource customization using apktool, jadx, and aapt2 for authorized debugging, security auditing, and own-app engineering.
---

# Open-Source APK Reverse Engineering & Resource Modding

Legitimate open-source Android APK inspection, debugging, localization, and resource modification workflow (based on open-source tooling such as `apktool`, `jadx`, `aapt2`, and Android SDK build-tools).

> **Scope & Compliance**: Apply strictly to open-source APKs, your own builds, or apps with explicit owner authorization for debugging, security auditing, accessibility, or UI/resource customization.

## Core Open-Source Tooling
- **`apktool`** (`apktool d app.apk -o out_dir`): Decodes `AndroidManifest.xml`, `resources.arsc`, `res/` XML layouts/strings/drawables, and disassembles DEX into `smali*/` directories.
- **`jadx` / `jadx-cli`** (`jadx -d src_out app.apk`): Decompiles Dalvik bytecode (`.dex`) into readable Java source for auditing control flow, API usage, and components.
- **`aapt2`** (`aapt2 dump badging app.apk`, `aapt2 dump xmltree app.apk --file AndroidManifest.xml`): Fast manifest, package name, `versionCode`, SDK levels, permissions, and exported component inspection without full unpack.
- **`unzip` / `zipinfo`**: Inspect raw APK layout (`classes*.dex`, `lib/<abi>/*.so`, `assets/`, `META-INF/`).

## Recommended Investigation Workflow
1. **Quick Metadata & Surface Audit**:
   - Inspect package ID, min/target SDK, permissions, and signing state before modifying:
     `aapt2 dump badging target.apk`
     `apksigner verify --print-certs target.apk`
2. **Resource & Manifest Inspection (`apktool`)**:
   - Decode cleanly: `apktool d target.apk -o decoded_apk`
   - Audit `decoded_apk/AndroidManifest.xml` for:
     - `android:exported="true"` components lacking permissions
     - `android:debuggable`, `android:usesCleartextTraffic`, and `network_security_config.xml`
     - Intent filters, deep links, and FileProvider paths
   - Modify UI text, themes, colors, or layouts safely under `decoded_apk/res/values*/strings.xml`, `colors.xml`, `styles.xml`, or `layout/*.xml`.
3. **Java Code Comprehension (`jadx`)**:
   - Decompile to a separate directory (`jadx --no-res -d java_src target.apk`) to trace classes, intents, preferences, and native library bindings (`System.loadLibrary(...)`).
4. **Search & Patch Safely**:
   - Always locate exact symbols and resource IDs (`res/values/public.xml`) using `search_files` before editing any `.xml` or `.smali`.
   - Rebuild and re-sign using the companion `apk-build-sign` skill.
