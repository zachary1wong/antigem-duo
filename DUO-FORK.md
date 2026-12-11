# AntiGem Duo — a dual-screen fork of AntiGem

> **Upstream**: [antigem/antigem](https://github.com/antigem/antigem), branch `standalone`, **GPL-3.0**.
> This repository is a modified fork. All upstream copyright and the licence are kept (see `LICENSE`);
> everything under `ui/dual/` and the "Duo" changes described below are additions to it, released under the same
> GPL-3.0 licence.
>
> **Tested on hardware**: **Retroid Pocket Duo Lite Plus** (Qualcomm SM8550 / Snapdragon 8 Gen 2, Android 16,
> upper screen 1920×1080 + lower screen 1280×960 `FLAG_PRESENTATION`). Real-device verification, not an emulator:
> the lower-screen workbench, the IME landing on the lower screen, the end-to-end chat (`DeepSeek Harness` over
> `OpenCode Go`), on-device speech recognition and the agent questionnaires all ran on that device.

---

## 1. What Duo changes

AntiGem is a mobile IDE that wraps DeepSeek Harness / Claude Code / Codex / OpenCode into Android. It has no
dual-screen support at all: the soft keyboard covers the lower half of the chat, and the second screen is idle.

Duo moves **input and control** to the lower screen and keeps the upper screen read-only:

| Area | Behaviour |
|---|---|
| Upper screen | Chat only — no composer while the workbench is up, a 24dp status strip (`流式输出中 · 队列 N 条 · 正在输入…`), plus the existing jump-to-bottom button |
| Lower screen top bar | Model chip, thinking-level chip, collapse list, new chat |
| Lower screen left 35% | Conversations: search, archived filter, long-press actions (rename / archive / delete), streaming dot. Collapses to a 48dp strip, remembered across launches |
| Lower screen right 65% | The upstream `ChatInputBar` itself: attachments (image/file + progress), dictation, queued-message card, stop button. The `/` panel lists every command with the user's own "common" section on top |
| Quick bar | `/命令`, `文件`, `终端` (opens on the upper screen — a `FLAG_PRESENTATION` display cannot host activities), `设置` |
| Questionnaires | An agent's multiple-choice questions (with the free-text "other" option) are answered **on the lower screen**; the keyboard is put away automatically, the upper screen only shows a hint |
| Keyboard | The keyboard's height is measured and the workbench shrinks by it: while typing, the top bar and quick bar step aside and the composer becomes a compact bar directly above the keyboard, so **Send is reachable without dismissing the keyboard** |

Everything Duo-specific lives in `app/src/main/java/ai/antigem/ui/dual/` plus two small speech files; the upstream
`ChatScreen` only gained a few gated lines (composer visibility, draft hand-off, the status strip).

## 2. How the hard parts work (and why)

A `Presentation` on the lower screen is a dialog-style window, and that constrains everything:

| Problem | Cause | Solution |
|---|---|---|
| The workbench must be a `Presentation` | The second display is `FLAG_PRESENTATION`, `canHostTasks=false` | `Presentation` + `ComposeView`, with the activity's lifecycle / ViewModelStore / SavedState owners set on the view tree |
| Compose would not compose there | Those three owners are missing | set them (`setViewTreeLifecycleOwner` …); a ViewModel would otherwise throw |
| Dialogs crash | A type-2 window context vs. the window types Toast/Popup need | no Dialog/Popup **inside the workbench** at all: model picker, thinking picker, command panel, rename/delete/actions and attachment chooser are composed in place |
| A Toast crashed the whole app | `Window type mismatch…2 while LayoutParams 2005` | the workbench's Compose tree uses the Activity context (Toasts and Popups work, attached to the Activity) |
| Back would dismiss the workbench | `Presentation` is cancelable by default | `setCancelable(false)` + `onBackPressed()` forwarded to the workbench's own panels |
| The IME covers the composer | a dialog-style window ignores `adjustResize` | `OnGlobalLayoutListener` measures the IME, `DualWorkbenchState.imeHeightPx` shrinks the workbench |
| Drafts were clobbered | both screens write the same draft store | `ChatScreen`'s draft sync is gated while the workbench is up; both share `getDraft`/`setDraft` per conversation |

## 3. On-device speech recognition (no Google services)

The stock path is Android's `SpeechRecognizer`, which on this handheld fails
(`Failed to get language pack of required locale: error 12`). Duo adds a fully local recogniser instead:
**sherpa-onnx** streaming bilingual Zipformer (the same runtime/models the AZ watch assistant uses), fed by
`AudioRecord` at 16kHz mono, ~300ms partials, endpointing built in.

| Piece | Where |
|---|---|
| JNI + ONNX Runtime | `app/src/main/jniLibs/arm64-v8a/{libsherpa-onnx-jni,libonnxruntime}.so` |
| Java/Kotlin API | `app/libs/sherpa-onnx.jar` (sherpa-onnx, Apache-2.0) |
| Model | `app/src/main/assets/sherpa/{encoder,decoder,joiner}-int8.onnx` + `tokens.txt` — **not in this repo** (GitHub rejects files over 100MB); fetch them with `scripts/duo-asr-model.sh`, see `docs/duo/BUILD.md` |
| Implementation | `ai/antigem/data/audio/SherpaSpeechTranscriber.kt`, `LocalFirstSpeechTranscriber.kt` (falls back to the system recogniser when the model is absent) |

## 4. Build

Prerequisites are upstream's (JDK 17 + Android SDK with platform 37.1, NDK 27.1.12297006, Go for `:app:buildNetcap`,
and the `termux-am` / `termux-terminal-emulator` trees). The Duo fork adds:

- `applicationId` **must be exactly 10 characters** (`duodev.fun`; the debug variant is `duodev.dbg`). The Termux
  binaries carry `/data/data/com.termux/...` paths that the app rewrites byte-for-byte at install time; with another
  length the whole Linux environment (and DSH) cannot start: `bash: library "libandroid-support.so" not found`.
- The sherpa model assets (see `docs/duo/BUILD.md`); without them the app builds fine and dictation falls back to
  Android's recogniser.

```bash
./gradlew :app:assembleDebug     # ~291MB with the ASR model, ~83MB without
```

The complete, reproducible notes (mirrors for Gradle/SDK/NDK, submodule commits, the OpenCode Go provider config)
are in [`docs/duo/BUILD.md`](docs/duo/BUILD.md) and [`DUO.md`](DUO.md) (Chinese).

## 5. Product notes (Chinese)

- [`DUO.md`](DUO.md) — every Duo change, the real-device verification table, what is still missing
- [`docs/duo/PRD.md`](docs/duo/PRD.md) — the product requirements the fork was built against
- [`docs/duo/BUILD.md`](docs/duo/BUILD.md) — build / install / provider setup
- [`docs/duo/evidence/`](docs/duo/evidence/) — screenshots from the device (both screens)

## 6. What this fork is not

- Not distributed by the upstream project, and not affiliated with it; it is a personal fork, published for
  reference in the hope it is useful. No warranty.
- Only one device family is targeted (Retroid Pocket Duo Lite Plus); the layout is written with
  `BoxWithConstraints`/weights instead of fixed resolutions, but nothing else was tested.
- The release signing config is upstream's placeholder; there is no signed release build here.
