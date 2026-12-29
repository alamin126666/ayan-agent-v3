---
name: opencode-plan-build-workflow
description: OpenCode dual-phase plan-then-build discipline: read-only exploration and architecture planning before surgical edits and verification.
source: anomalyco/opencode
---

# OpenCode Plan -> Build Workflow

Adopted from `anomalyco/opencode` primary agent separation (`plan` vs `build`):

## Phase 1 — Plan (Read-Only Reconnaissance)
1. **Do NOT edit files yet.** First map the codebase using `glob_files`, `list_files`, `search_files`, and `read_file` in parallel batches.
2. Identify every symbol, caller, dependency, config, and test file touched by the request.
3. Read multiple candidate skills in one batch (`read_skills`) and keep only the ones strictly relevant to the current task.
4. Record a concrete, ordered implementation checklist with `todo_write`.

## Phase 2 — Build (Surgical Implementation)
1. Prefer `edit_file` with exact surrounding context over overwriting entire files.
2. Follow repository conventions from `CLAUDE.md` / `AGENTS.md`.
3. Keep changes minimal, cohesive, and type-safe.

## Phase 3 — Verify (Diagnostics & Tests)
1. Run syntax checks, linters, type checks, and unit tests via `run_command`.
2. Fix any failure immediately and re-run until exit code 0 before reporting completion.

## Reference Tool Architecture Notes (OpenCode)
# Core Tool Architecture

`src/tool.ts` owns the Location-scoped tool service, registrations, effective lookup, execution, and terminal outcomes. This folder contains its supporting runtime modules and built-in plugins.

## Representations

- Plugin authors get schema-derived input types at the `ToolEditor.add` boundary through `Tool`.
- The heterogeneous Core registry deliberately erases registered definitions to `Tool.Info`. Use `any` at this internal boundary; do not replace it with `unknown`, JSON-value plumbing, casts, or compiled wrapper types solely to preserve type safety after registration.
- Executors return model content and metadata alongside declared machine output. Shipped built-ins and plugin tools use the same runtime shape after registration.
- `src/tool.ts` stores canonical Location registrations, derives LLM definitions, executes tools, and normalizes model content and images.
- Built-in tool plugins live in `tool/plugin`.

Do not add a second executable entry type, registry-owned executor, authorization callback, output-path callback, or legacy normalization path.

## Construction

Tool schemas use `input` and `output` terminology. Each tool carries its name, options, schemas, and executable behavior in one object.

Location-scoped built-in layers acquire `Permission.Service` and every other required Location service while the layer is constructed. The executor captures those services. Permission requests always take their requester fields from the canonical invocation context through `Permission.invocation`:

```ts
yield* permission.assert({
  action: "read",
  resources: [target.resource],
  save: ["*"],
  ...Permission.invocation(context),
})
```

Leaves own resolution, permission, and side-effect ordering. Translate only expected typed errors into `ToolFailure`; do not use `catchCause`, because interruption and defects must survive. User declines from `Permission.assert` and question dismissals travel as defects beneath leaf `mapError` blankets and resurface as typed failures at `SessionModelRequest.executeTool`; leaves must never catch or convert them. The execution boundary converts `Permission.BlockedError` and feedback-bearing `Permission.CorrectedError`, including those attached to a leaf's `ToolFailure`, into model-facing errors with their original policy reason or feedback.

## Registration

Built-ins, plugins, and MCP install 
