---
name: browser-automation
description: Control the built-in Chrome Android browser and complete DevTools suite (Elements, Console, Sources, Network, Storage) inside the active chat session to navigate URLs, interact with web apps, evaluate JS, and debug frontend issues.
---

# Built-In Chrome Android Browser & DevTools Automation

Use the session's built-in Chrome Android browser tools whenever the user asks to open a website, research live pages, test a local/hosted web server (`http://127.0.0.1:<port>`), automate forms/clicks, or debug Console, Sources, Network, Elements, or Storage telemetry.

## Available Browser Tools
1. `browser_navigate(url)` — Open an `http://` or `https://` URL in the active Chrome tab and wait for initial load.
2. `browser_read_page(max_chars)` — Capture the live page title, URL, visible body text, links (`href`), form inputs (`selector`, `type`, `placeholder`), and buttons (`selector`, `text`). Always call this after loading or clicking before guessing selectors.
3. `browser_click(target)` — Click an element by CSS selector (`#submit`, `button[type="submit"]`, `.nav-link`) or visible button/link text.
4. `browser_type(selector, text, submit)` — Type into `<input>`, `<textarea>`, or `[contenteditable=true]` with React/Vue-compatible input/change event dispatch, and optionally submit.
5. `browser_scroll(direction, amount_px)` — Scroll `"down"`, `"up"`, `"top"`, or `"bottom"`.
6. `browser_eval_js(script)` — Execute JavaScript inside the live page context and inspect returned JSON/strings.
7. `browser_devtools(section)` — Inspect live Chrome DevTools panels:
   - `"all"`: Complete DevTools snapshot across Console, Network, Sources, Elements, and Storage
   - `"console"`: Runtime `console.error`/`warn`/`log`, uncaught exceptions, and unhandled promise rejections
   - `"network"`: Intercepted HTTP resource loads, `fetch`, and `XHR` calls with method, status, type, and latency
   - `"sources"`: Document HTML plus linked/inline `<script>` JavaScript and `<link>`/`<style>` CSS source files
   - `"elements"`: Live `document.documentElement.outerHTML` DOM structure
   - `"storage"`: `document.cookie`, `localStorage`, and `sessionStorage`

## Pro Automation Workflows
- **SPA & Dynamic Content Verification**: After `browser_click` or `browser_type(..., submit=true)`, wait briefly or re-read with `browser_read_page` / `browser_eval_js` checking `document.readyState` and target DOM nodes.
- **Full-Stack Bug Triage**: Open the web app via `browser_navigate`, reproduce the flow via `browser_click`/`browser_type`, then run `browser_devtools(section="console")` and `browser_devtools(section="network")` to pinpoint 4xx/5xx API failures or JS exceptions, and `browser_devtools(section="sources")` to inspect the served scripts.
- **Precise Extraction via JS**: When complex tables, JSON state, or Shadow DOM nodes are needed, run a clean self-invoking IIFE in `browser_eval_js` returning `JSON.stringify(...)`.
- **Transparent Reporting**: Summarize actions and DevTools findings clearly in Bengali (including exact failing URLs, HTTP codes, or DOM selectors).
- **Safety**: Never submit user passwords, API secrets, or payment forms unless explicitly requested by the user.
