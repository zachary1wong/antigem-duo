> **This repository is the *AntiGem Duo* fork** — a dual-screen build of AntiGem for the **Retroid Pocket Duo Lite Plus**
> (upper 1920×1080 = chat, lower 1280×960 = workbench with the composer, conversation list and command panel).
> Tested on that device (Qualcomm SM8550, Android 16). See **[DUO-FORK.md](DUO-FORK.md)** for what changed, how the
> Presentation/IME parts work, and the on-device verification table; **DUO.md** (Chinese) has the detailed notes.
> Upstream: [antigem/antigem](https://github.com/antigem/antigem) (GPL-3.0). The on-device speech model is not stored
> here — fetch it with `scripts/duo-asr-model.sh`.

<div align="center">

<img src="docs/readme/icon.svg" alt="AntiGem app icon" width="112">

# AntiGem

*A gem that defies gravity. A full coding environment, light enough to carry in your pocket.*

**An AI coding workspace for Android: Antigravity, Claude Code, OpenCode, Codex and DeepSeek Harness agents, a real Linux terminal, a code editor and a browser the agent can control, all in one app.**

[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Go](https://img.shields.io/badge/Bridge-Go-00ADD8?style=flat-square&logo=go&logoColor=white)](https://go.dev)
[![License](https://img.shields.io/badge/License-GPLv3-blue?style=flat-square)](LICENSE)
[![Releases](https://img.shields.io/github/v/release/antigem/antigem?style=flat-square&label=Download)](https://github.com/antigem/antigem/releases)

[Download](https://github.com/antigem/antigem/releases) · [Website](https://antigem.github.io/) · [Docs & guides](https://antigem.github.io/docs/) · [Changelog](CHANGELOG.md) · [AntiGem for PC](https://github.com/antigem/antigem_for_pc) · [Plugin SDK](extension_docs/README.md) · [Discord](https://discord.gg/pJvvTDTc6G) · [WhatsApp community](https://chat.whatsapp.com/IGQX8q9zSVV0RarG70sclV) · [Donate](https://buymemomo.com/antigem)

<br>

[![Join the AntiGem Discord](https://img.shields.io/badge/Join%20the%20AntiGem%20Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/pJvvTDTc6G)

**Get help, share what you build, request features and hear about new releases first.**

<br>

<img src="docs/readme/hero.webp" alt="AntiGem on a phone: code editor, live browser preview, Claude Code chat, Linux terminal and model picker" width="100%">

</div>

---

## AntiGem Duo: the lower screen does the work

AntiGem is a phone IDE that wraps DeepSeek Harness / Claude Code / Codex / OpenCode. On a dual-screen handheld it
uses only one of its two screens and the soft keyboard eats the lower half of the chat. **Duo** turns the second
screen into a workbench: **the upper screen is for reading, the lower screen is for typing and controlling.**

> 中文一句话：上屏只看对话，下屏是「会话列表 + 常驻输入区 + 模型/强度/斜杠命令 + 快捷入口」的工作台。

### What it does

| | |
|---|---|
| **Lower screen: workbench** | 35% conversation column (search, archived filter, long-press rename/archive/delete, streaming dot, collapses to a 48dp strip remembered across launches) + 65% **the upstream `ChatInputBar`** (attachments with upload progress, dictation, queued-message card, stop button) |
| **Model & thinking chips** | Always visible on the lower screen; the pickers open in place (no dialog windows), the next request picks the change up |
| **Slash-command panel** | Every command the agent has (`/model`, `/settings`, `/compact`…), with a **"common" section you maintain yourself** (star to pin) and a search box; picking one only inserts it into the composer |
| **Upper screen: read only** | No composer at all; a 24dp status strip (`流式输出中 · 队列 N 条 · 正在输入…`) and the jump-to-bottom button stay; with the second screen gone the normal composer comes straight back |
| **Questionnaires on the lower screen** | When an agent asks a multiple-choice question (with the free-text "other" field), the whole panel is answered **below**, the keyboard is put away automatically and the upper screen only shows a hint |
| **Keyboard-aware composer** | The keyboard's height is measured and the workbench shrinks by it: while typing the top bar and quick bar step aside and the composer becomes a compact bar **directly above the keyboard — Send is reachable without dismissing it** |
| **Drafts** | One draft per conversation, shared with the upper screen; switching 5 chats back and forth keeps the text |
| **On-device dictation** | sherpa-onnx streaming Zipformer (no Google speech services, no network), partials ~300ms, endpointing built in; falls back to Android's recogniser if the model is missing |
| **Quick bar** | `/命令`, 文件 (attach from the device), 终端 (opens on the upper screen — the lower display cannot host activities), 设置 |

### Screenshots (taken on the device)

| Lower screen: the workbench | Upper screen: chat only |
|---|---|
| ![](docs/duo/evidence/M3-workbench-full.png) | ![](docs/duo/evidence/M4-reply-on-top-screen.png) |
| **Keyboard up: compact composer, Send reachable** | **An agent's questionnaire, answered below** |
| ![](docs/duo/evidence/M7-ime-composer.png) | ![](docs/duo/evidence/M7-question-lower.png) |
| **Slash-command panel (common section pinned)** | **On-device dictation (transcript pixelated)** |
| ![](docs/duo/evidence/M3-command-panel.png) | ![](docs/duo/evidence/M6-local-asr.png) |

More: [the status strip on the upper screen](docs/duo/evidence/M5-status-streaming.png) ·
[the jump-to-bottom button](docs/duo/evidence/M5-jump-button.png) ·
[the whole evidence folder](docs/duo/evidence) (18 screenshots, both displays).

### How the hard parts work

A `Presentation` on the second display is a dialog-style window, which constrains everything: it cannot host
Compose Dialogs or Popups, it ignores `adjustResize`, and back would dismiss it. The workbench therefore composes
every panel in place (model/thinking/commands/rename/delete/attachments), measures the IME itself, swallows back
into its own panels, and shares one draft store with the upper screen behind a gate. Full write-up, including the
window-type pitfalls that crash the app if you get them wrong: **[DUO-FORK.md](DUO-FORK.md)**.

### Build it

```bash
git clone https://github.com/zachary1wong/antigem-duo
cd antigem-duo
scripts/duo-asr-model.sh /path/to/a/sherpa-onnx/streaming-zipformer-model   # optional, for on-device dictation
./gradlew :app:assembleDebug
```

Requires upstream's build prerequisites (JDK 17, Android SDK with platform 37.1, NDK 27.1.12297006, Go for the
netcap module, the `termux-am` / `termux-terminal-emulator` trees). Note that `applicationId` **must be exactly ten
characters** (`duodev.fun`, debug `duodev.dbg`): the Termux binaries are rewritten byte-for-byte against
`/data/data/com.termux`, and another length leaves the Linux environment (and DSH) unable to start. Details:
[docs/duo/BUILD.md](docs/duo/BUILD.md).

**Verified on**: Retroid Pocket Duo Lite Plus — Qualcomm SM8550 (Snapdragon 8 Gen 2), Android 16, upper 1920×1080 +
lower 1280×960 `FLAG_PRESENTATION`. Not an emulator.

---

## See it in action

<div align="center">

A full tour on a real phone: launch, chats, settings and themes, then Claude Code builds an animated solar system from one prompt, and it runs in the app's own terminal and browser. Real recording, sped up.

<video src="https://github.com/user-attachments/assets/821731b9-9713-4988-b358-09dc62aef006" width="360" controls autoplay loop muted playsinline></video>

</div>

---

## Screenshots

<table>
  <tr>
    <td colspan="4" align="center"><b>🤖 Agents that actually code</b></td>
  </tr>
  <tr>
    <td align="center" width="25%"><img src="docs/readme/screens/agent_picker.webp" alt="Pick Antigravity, Claude Code, OpenCode or Codex" width="200"><br><sub>Pick your agent</sub></td>
    <td align="center" width="25%"><img src="docs/readme/screens/chat_agent_working.webp" alt="Claude Code working: thinking, to-do list and file edits" width="200"><br><sub>Thinking, to-dos and live edits</sub></td>
    <td align="center" width="25%"><img src="docs/readme/screens/chat_agent_summary.webp" alt="Claude Code summary with token stats" width="200"><br><sub>Tool cards and token stats</sub></td>
    <td align="center" width="25%"><img src="docs/readme/screens/model_picker_usage.webp" alt="Model picker with 5-hour and weekly plan usage" width="200"><br><sub>Models and plan usage</sub></td>
  </tr>
  <tr>
    <td colspan="4" align="center"><b>🛠️ Build, run and preview on the phone</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/readme/screens/code_editor.webp" alt="Code editor with tabs and syntax highlighting" width="200"><br><sub>Code editor</sub></td>
    <td align="center"><img src="docs/readme/screens/terminal_fastfetch.webp" alt="Linux terminal running fastfetch and a web server" width="200"><br><sub>Real Linux terminal</sub></td>
    <td align="center"><img src="docs/readme/screens/browser_live_preview.webp" alt="Built-in browser previewing the app the agent built" width="200"><br><sub>Live preview in the browser</sub></td>
    <td align="center"><img src="docs/readme/screens/solar_system.webp" alt="Animated solar system the agent built from one prompt" width="200"><br><sub>Built from one prompt</sub></td>
  </tr>
  <tr>
    <td colspan="4" align="center"><b>⚙️ Make it yours</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/readme/screens/themes_light.webp" alt="Theme gallery with light and dark themes" width="200"><br><sub>Light and dark themes</sub></td>
    <td align="center"><img src="docs/readme/screens/settings.webp" alt="Settings" width="200"><br><sub>Settings</sub></td>
    <td align="center"><img src="docs/readme/screens/mcp_presets.webp" alt="One-tap MCP server presets" width="200"><br><sub>One-tap MCP servers</sub></td>
    <td align="center"><img src="docs/readme/screens/jarvis_settings.webp" alt="Jarvis voice assistant settings" width="200"><br><sub>Jarvis voice assistant</sub></td>
  </tr>
</table>

---

## What you get

A short tour of everything in the app. Every title opens its full guide on the [website](https://antigem.github.io/docs/). For AI tools, the whole documentation is also one text file: [llms-full.txt](https://antigem.github.io/llms-full.txt) (index: [llms.txt](https://antigem.github.io/llms.txt)).

### Five coding agents

Each one is the real CLI of its maker, running in the app's Linux environment. The app reads their structured output, so replies, approvals, questions, subagents and diffs show up as a proper chat, not terminal text. Turn on any of them in **Settings → Agents**.

| Agent | In short |
| :--- | :--- |
| [**Antigravity**](https://antigem.github.io/docs/agents/antigravity/) | Google's `agy` CLI on your Google plan: live quota, security presets and cloud agents. |
| [**Claude Code**](https://antigem.github.io/docs/agents/claude-code/) | Anthropic's `claude` CLI: your Claude plan or Console account, or OpenRouter, Kimi, DeepSeek and GLM with your own key. |
| [**OpenCode**](https://antigem.github.io/docs/agents/opencode/) | The open-source agent: 200+ providers, local models with Ollama or LM Studio, and free models with no account. |
| [**Codex**](https://antigem.github.io/docs/agents/codex/) | OpenAI's `codex` CLI with your ChatGPT account: plan mode, `/review` and queued messages. |
| [**DeepSeek Harness**](https://antigem.github.io/docs/agents/deepseek-harness/) | DeepSeek's `dsh`: 24 built-in providers or your own OpenAI, Anthropic or Gemini endpoint. In the normal (arm64) app for now. |

- [**Bring your own models**](https://antigem.github.io/docs/agents/bring-your-own-models/): use other providers, local models and free models with your own keys.
- [**On-device models**](https://antigem.github.io/docs/power-features/on-device-models/): chat offline with a model that runs on the phone's GPU.

### Chat and voice

- [**Chat**](https://antigem.github.io/docs/using-the-app/chat/): streaming replies, tool cards with diffs, approvals, plan mode, subagents, images, costs and slash commands.
- [**Jarvis**](https://antigem.github.io/docs/power-features/jarvis/): use the whole app by voice and hand over long tasks, even with the screen off.
- [**Teams**](https://antigem.github.io/docs/power-features/teams/): AI members you work with like colleagues, each with a role, a memory and their own agent.
- [**Global context**](https://antigem.github.io/docs/tools-and-extensions/global-context/) and [**agent memory**](https://antigem.github.io/docs/tools-and-extensions/agent-memory/): standing instructions and memory shared by every agent.

### Build on the phone

- [**Linux terminal**](https://antigem.github.io/docs/using-the-app/terminal/): Termux packages with `pkg`, Python, Node, Git and Go. No root and no proot.
- [**Code editor and Git**](https://antigem.github.io/docs/using-the-app/editor-and-git/): a touch-friendly editor, diffs, commit, pull and push, plus [GitHub](https://antigem.github.io/docs/power-features/github/) sign-in.
- [**Browser**](https://antigem.github.io/docs/using-the-app/browser/): preview your site, let the agent click around, or drive it with Playwright and Puppeteer.
- [**Build Android apps**](https://antigem.github.io/docs/power-features/android-development/): Kotlin / Compose, Flutter and React Native, built on the phone.
- [**Ubuntu chroot**](https://antigem.github.io/docs/power-features/ubuntu-chroot/): on rooted phones, a real Ubuntu with `apt`, `glibc` and `sudo` at full speed.
- [**Linux desktop**](https://antigem.github.io/docs/power-features/x11-desktop/): XFCE or LXQt and Linux GUI apps through Termux:X11.
- [**Checkpoints**](https://antigem.github.io/docs/power-features/project-checkpoints/): a hidden copy of the project before every message, to undo what an agent did.

### Tools for your agents

- [**Built-in MCP servers**](https://antigem.github.io/docs/tools-and-extensions/built-in-mcp-servers/): one tap gives every agent the browser, the terminal, your phone, your notes, themes, pets and more.
- [**Plugins**](https://antigem.github.io/docs/tools-and-extensions/custom-plugins/) and [**skills**](https://antigem.github.io/docs/tools-and-extensions/skills/): add tools and know-how to the agents, from a ZIP or a GitHub repository ([Plugin SDK](extension_docs/README.md)).
- [**Mini apps**](https://antigem.github.io/docs/power-features/mini-apps/): small apps that run like real Android apps, from the store or built by an agent.
- [**Reverse engineering**](https://antigem.github.io/docs/power-features/reverse-engineering/): REA lets agents unpack APKs and dig into Flutter, React Native and native code.
- [**Android automation**](https://antigem.github.io/docs/power-features/android-automation/): agents tap, type and read the phone, or use apps on a hidden virtual screen (beta).
- [**Network Interceptor**](https://antigem.github.io/docs/power-features/network-interceptor/): see, edit and replay what the apps on your phone send, and let agents read the traffic.

### Your phone, your way

- [**Themes**](https://antigem.github.io/docs/settings/themes/): light, dark and custom themes, with drawn wallpapers or your own picture.
- [**Pets**](https://antigem.github.io/docs/power-features/pets/): Gemmy and friends show which chats need you, even over other apps, with more in the Pet Store.
- [**Floating chat**](https://antigem.github.io/docs/using-the-app/floating-chat-and-gemmy/): chat and keep notes on top of any other app.
- [**Home screen**](https://antigem.github.io/docs/power-features/home-screen/): widgets for chats and scripts, any chat as an icon, and your files in other apps.
- [**Private Space**](https://antigem.github.io/docs/power-features/private-space/): passwords, API keys and 2FA codes, encrypted and out of reach of the agents.
- [**Your language**](https://antigem.github.io/docs/settings/language/): languages made by the community, or let an agent translate the app.
- [**Notes and files**](https://antigem.github.io/docs/using-the-app/files-and-notes/): notes, to-dos and a file manager, also open to the agents.
- [**Backups**](https://antigem.github.io/docs/power-features/backups/) and [**data protection**](https://antigem.github.io/docs/power-features/data-protection/): back up the environment, projects and chats, and guard against an accidental uninstall.

### Run the agents elsewhere

- [**Connect to PC**](https://antigem.github.io/docs/power-features/connect-to-pc/): use the agents on your PC from the phone, with [AntiGem for PC](https://github.com/antigem/antigem_for_pc) (a VS Code extension, or in your browser without VS Code). Same chats on both.
- [**Server mode**](https://antigem.github.io/docs/power-features/server-mode/): run the agents on your own VPS, so they keep working while the phone sleeps. Full guide: [docs/remote-server.md](docs/remote-server.md).
- **Cloud agents**: run [Antigravity](https://antigem.github.io/docs/agents/antigravity/) chats on a Google cloud machine.

> [!CAUTION]
> A server on the internet is a target. Before you put the bridge on one, read the security part of the [server guide](docs/remote-server.md) and test your protections yourself.

---

## Download

Get the latest APK from [Releases](https://github.com/antigem/antigem/releases). [Which APK to pick](https://antigem.github.io/docs/getting-started/downloads/), and [how to install it](https://antigem.github.io/docs/getting-started/installation/). Coming from the old `com.termux` build? See [Moving from the old app](https://antigem.github.io/docs/getting-started/moving-from-the-old-app/).

**Termux inside, not a Termux fork.** The app is written from scratch and uses Termux's terminal libraries, bootstrap and packages. It installs as `ai.antigem` next to the Termux app, and rewrites each package for its own path instead of using proot, so everything runs at full speed. The common `termux-*` commands are built in; for the rest, install AntiGem's [Termux:API](https://github.com/antigem/termux-api/releases) and [Termux:X11](https://github.com/antigem/termux-x11/releases/latest) companions ([details](https://antigem.github.io/docs/other-apps/termux-companions/)).

---

## How it works

The app talks to a local Go server, the bridge, which starts the agents and relays their work. More on the website: [How it works](https://antigem.github.io/docs/getting-started/how-it-works/).

```
┌──────────────────────────────────────────────────────────────────────────┐
│                           AntiGem Android app                            │
│         Compose UI · terminal · editor · browser · MCPs · Jarvis         │
└───────────────────────┬─────────────────────────────────┬────────────────┘
                        │ HTTP / WebSocket                │ HTTP / WS
                        │ localhost:1234                  │ localhost:1235
┌───────────────────────┴────────────────────────┐   ┌────┴────────────────┐
│              agy_ide_bridge (Go)               │   │   Antigravity hub   │
│      Git · files · plugins · agent relays      ├──►│      agy --hub      │
│       starts and supervises every agent        ├─┐ │  (Google's agy CLI) │
└───────┬──────────────────┬──────────────────┬──┘ │ └─────────────────────┘
        │ stream-json      │ HTTP + SSE       │    └─ JSON-RPC (stdio) ─┐
        │                  │                  │ JSON-RPC (stdio)        │
┌───────┴────────┐ ┌───────┴────────┐ ┌───────┴────────┐ ┌──────────────┴─┐
│  Claude Code   │ │    OpenCode    │ │     Codex      │ │DeepSeek Harness│
│  one process   │ │   one shared   │ │   one shared   │ │   one shared   │
│    per chat    │ │ opencode serve │ │codex app-server│ │   dsh process  │
└────────────────┘ └────────────────┘ └────────────────┘ └────────────────┘
```

---

## Building from source

**Requirements:** JDK 21, the Android SDK (API 37), Android NDK 27.1.12297006 for the Termux terminal library and Go 1.26.5 or newer for the bridge.

```bash
git clone https://github.com/antigem/antigem.git
cd antigem
git submodule update --init --depth 1 termux-am termux-terminal-emulator

# Build the debug APK, or build and install it on a connected phone
./gradlew assembleDebug
./gradlew installDebug

# x86_64 instead of arm64
./gradlew assembleDebug -Pabi=x86_64
```

The APK is written to `app/build/outputs/apk/debug/`. The arm64 debug build is its own app, **AntiGem Dev** (`ai.antidev`), so it installs next to the release one. Debug builds include the Ubuntu chroot's bridge; a release build adds it with `-Pchroot=true`. `./scripts/build_all_apks.sh` builds and copies the APK to `output/` (`--release`, `--x86_64` and `--chroot` choose the build). The project layout and more: [Build from source](https://antigem.github.io/docs/developers/build-from-source/).

**Your own package name, app name or icon:** the package name must be exactly 10 characters, the length of `com.termux`, or the Linux terminal and the agents break. What to change and why: [docs/change-package-name-and-icon.md](docs/change-package-name-and-icon.md).

---

## Related projects

AntiGem comes in parts that link to each other:

| Project | What it is | Repository |
|---|---|---|
| **AntiGem** (Android app) | The coding agents, a Linux terminal, an editor and a browser on your phone. With **Connect to PC** it also uses the agents of a PC that runs AntiGem for VS Code. | [antigem/antigem](https://github.com/antigem/antigem) |
| **AntiGem for PC** | The same agents and chat on your computer: a VS Code extension, or lightweight in your browser without VS Code. Its **Connect phone** lets the app on your phone use them. | [antigem/antigem_for_pc](https://github.com/antigem/antigem_for_pc) · install: [VS Code Marketplace](https://marketplace.visualstudio.com/items?itemName=santoshkurmi.antigem-vscode-extension), [Open VSX](https://open-vsx.org/extension/santoshkurmi/antigem-vscode-extension) |
| **AntiGem Browser Bridge** (Chrome extension) | Lets agents in AntiGem for VS Code use your real Chrome. Not needed by the Android app, which has its own browser. | [antigem/antigem-browser-extension](https://github.com/antigem/antigem-browser-extension) · not in the Chrome Web Store yet: installed with *Load unpacked* from AntiGem for VS Code |
| **AntiGem Languages** | The app's translations, made by the people who use it and downloaded from **Settings → Language → Get more languages** (the app ships only English). Also the step-by-step guide to adding or improving a language, the file format and the check every translation passes. | [antigem/antigem_languages](https://github.com/antigem/antigem_languages) |
| **AntiGem mini apps** | The official mini apps (Habits, Pocket Notes, Sky, Gallery, Focus, Dev Toolbox, Explorer, Showcase), installed from **Mini Apps → Get apps**. Also the guide to building and publishing your own: real app sources using every SDK feature, signed `.agapp` packages, the catalog format and the `agapp.mjs publish` tool. | [antigem/antigem_mini_apps](https://github.com/antigem/antigem_mini_apps) |

---

## Contributing

Issues, ideas and pull requests are welcome. Before you open an issue, read the [issue guide](ISSUE_GUIDE.md). Before you write code, read [CONTRIBUTING.md](CONTRIBUTING.md): every pull request needs an issue that a maintainer approved first. **Translations** go to [AntiGem Languages](https://github.com/antigem/antigem_languages): its README shows how to add or update a language, with or without git. For help, join the [Discord server](https://discord.gg/pJvvTDTc6G) or the [WhatsApp community](https://chat.whatsapp.com/IGQX8q9zSVV0RarG70sclV?s=cl&p=a&mlu=4&ilr=4).

**Docs and guides:** the user guide lives on the [website](https://antigem.github.io/docs/): how to install and set up AntiGem, every screen and setting, the agents, MCP, plugins, mini apps, how-to guides and troubleshooting. Its source is a separate repository, [antigem/antigem_website](https://github.com/antigem/antigem_website). The docs are new and need improvement: if you figured something out, found a page that's wrong or unclear, or want to add a guide or screenshots, please contribute there (every docs page has an **Edit this page on GitHub** link).

## Privacy

Versions before **2.0.8-beta.2** used [TelemetryDeck](https://telemetrydeck.com) to count installs and updates (never chats, prompts, code, files, account emails or API keys). From **2.0.8-beta.2** on it is removed: the app has no analytics or tracking at all and sends nothing about you or how you use it.

Why? Honestly, you showed up too fast. So many of you installed AntiGem that the monthly limit of the analytics plan was used up within a few days, and the bigger plan costs more than the maintainer's monthly momo budget 🥟. So we stopped counting you and decided to just be happy you're here.

## Support AntiGem

AntiGem is free, open-source, has no ads and no tracking. It runs on tea, late nights, help from kind [contributors](https://github.com/antigem/antigem/graphs/contributors), and an alarming amount of electricity. Agents don't run on air — they run on electricity, and electricity (and momos) run on money.

If AntiGem has saved you some time, rescued you from a laptop-less emergency, or just made coding on your phone feel unfairly cool, you can help restore the maintainer's momo budget:

[![Buy Me a Momo](https://img.shields.io/badge/Buy%20Me%20a%20Momo-%F0%9F%A5%9F%20buymemomo.com%2Fantigem-FF6B8A?style=for-the-badge)](https://buymemomo.com/antigem)

**Broke too?** Totally fair. Starring the repo, telling a friend about AntiGem, or reporting a bug helps just as much — no momos were harmed in this decision.

## Disclaimer

AntiGem is an independent project. It is not affiliated with, endorsed by or sponsored by Google, Anthropic, OpenAI, OpenCode, DeepSeek or any other AI provider. Antigravity, Claude, Claude Code, Codex, DeepSeek and other product names are trademarks of their owners and are used here only to say which tools the app works with.

AntiGem does not include these tools. You install each one from its official source and sign in with that tool's own login, and the app gives you an interface on top of it. Your use of each tool and account is covered by that provider's own terms, the same as when you use the tool from a terminal.

AntiGem is free software, provided as is, without warranty, as described in the [license](LICENSE).

## License

Copyright (C) 2026 Santosh Kurmi. Licensed under the [GNU General Public License v3.0](LICENSE) or any later version.
