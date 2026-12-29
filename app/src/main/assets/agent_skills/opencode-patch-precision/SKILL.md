---
name: opencode-patch-precision
description: OpenCode exact-context patch rules for conflict-free multi-file edits, clean diffs, and zero accidental deletions.
source: anomalyco/opencode
---

# OpenCode Surgical Patch Precision

Follow these strict rules when modifying files with `edit_file` or unified patches:
1. Always read the target line range with `read_file` right before patching.
2. Include at least 3 lines of exact unchanged context above and below every changed hunk so `old_string` matches uniquely.
3. Never use `edit_file` to rewrite an entire 500-line file when only 15 lines need updating.
4. Immediately inspect the returned `@@ diff @@` and verify compilation/tests.

## Upstream OpenCode Patch Grammar & Rules
Use the `patch` tool to edit files. Your patch language is a stripped‑down, file‑oriented diff format designed to be easy to parse and safe to apply. You can think of it as a high‑level envelope:

*** Begin Patch
[ one or more file sections ]
*** End Patch

Within that envelope, you get a sequence of file operations.
You MUST include a header to specify the action you are taking.
Each operation starts with one of three headers:

*** Add File: <path> - create a new file. Every following line is a + line (the initial contents).
*** Delete File: <path> - remove an existing file. Nothing follows.
*** Update File: <path> - patch an existing file in place (optionally with a rename).

Example patch:

```
*** Begin Patch
*** Add File: hello.txt
+Hello world
*** Update File: src/app.py
*** Move to: src/main.py
@@ def greet():
-print("Hi")
+print("Hello, world!")
*** Delete File: obsolete.txt
*** End Patch
```

It is important to remember:

- You must include a header with your intended action (Add/Delete/Update)
- You must prefix new lines with `+` even when creating a new file

