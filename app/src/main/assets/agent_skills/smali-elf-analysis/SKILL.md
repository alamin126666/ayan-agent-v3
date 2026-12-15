---
name: smali-elf-analysis
description: Static analysis and surgical debugging of Dalvik smali bytecode (baksmali/smali), multi-dex layouts, and native ARM/x86 ELF shared libraries (.so) using readelf, objdump, nm, and strings.
---

# Smali Bytecode & Native ELF (.so) Static Analysis

Open-source techniques for reading, verifying, and cleanly patching Dalvik/ART `smali` bytecode and inspecting native Android `.so` libraries (`arm64-v8a`, `armeabi-v7a`, `x86_64`).

## 1. Dalvik & Smali Bytecode Workflow (`baksmali` / `smali`)
- **Disassemble a specific DEX directly**:
  `baksmali d classes.dex -o smali_out/`
- **Reassemble back to DEX**:
  `smali a smali_out/ -o classes.dex`
- **Essential Smali Reading Rules**:
  - **Method signature**: `.method public static foo(ILjava/lang/String;)Z` (`V`=void, `Z`=boolean, `I`=int, `J`=long, `F`=float, `D`=double, `Lpkg/Cls;`=object, `[T`=array).
  - **Registers**: `p0` is `this` for instance methods (or first param for `static`); `v0..vN` are locals declared by `.locals K`. Never reference a register index outside `.locals` + params!
  - **Control flow**: `if-eq`, `if-ne`, `if-eqz`, `if-nez`, `goto`, `:cond_0`, `:goto_0`. Verify every branch target label exists in the same method.
  - **Constants & Returns**:
    - `const/4 v0, 0x1` + `return v0` (boolean true)
    - `return-void` (void method)
    - `const-string v0, "..."` + `return-object v0`
- **Common Pitfalls to Avoid**:
  - Do NOT exceed 16 registers (`v0..v15`) in 4-bit opcodes (`const/4`, `invoke-virtual` vs `invoke-virtual/range`).
  - Keep `.prologue` / `.line` annotations tidy and verify try/catch labels remain balanced.
  - For multi-dex (`classes.dex`, `classes2.dex`, ...), confirm you edit the exact DEX holding the target class.

## 2. Native ELF `.so` Inspection
- **Check ABI & ELF headers**: `file lib/arm64-v8a/libnative.so` and `readelf -h lib/arm64-v8a/libnative.so`
- **Inspect dynamic symbols & JNI exports**:
  `nm -D libnative.so | grep Java_` or `readelf --dyn-syms libnative.so`
- **Check linked shared libraries & RPATH**:
  `readelf -d libnative.so | grep NEEDED`
- **Inspect printable strings & version tags**:
  `strings -n 6 libnative.so | head -n 100`
- **Disassemble specific native functions**:
  `llvm-objdump -d --demangle libnative.so` (or `aarch64-linux-android-objdump -d`)
- **Verify 16 KB page-size ELF alignment (Android 15+ compliance)**:
  `readelf -l libnative.so | grep LOAD` -> check `Align` is `0x4000` (16384) or larger for Android 15 compatibility.
