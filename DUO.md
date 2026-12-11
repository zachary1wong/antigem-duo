# AntiGem Duo —— 双屏改造说明

> 本文档记录 AntiGem Duo 分支相对上游的全部改动，以及如何在真机上验证。
> 产品需求见上级目录的 `AntiGem-Duo-PRD.md`。
> 最后更新：2026-12-11 07:00

## 1. 设计原则

| 原则 | 说明 |
|---|---|
| **上屏只读** | 副屏工作台激活时，上半屏没有任何输入框，全部留给聊天内容 |
| **键盘跟焦点** | 输入框只存在于下屏 → 系统 IME 只能出现在下屏（Android 的 IME 跟随"持有焦点的输入框所在 display"） |
| **兜底优先** | Presentation 挂不上（副屏被拒/拔出）时，`DualWorkbenchState.active` 自动回 false，上屏输入框立刻恢复 |
| **改动最小** | 对上游 `ChatScreen` 只加门控（输入条 1 行 + 草稿同步 2 处小闸门）；Duo 逻辑全部在 `ui/dual/` |
| **配色一致** | 下屏复用上屏的 `GeminiTheme(darkTheme = useDarkTheme)`，主题/自定义配色两屏同步 |
| **不建第二个窗口** | 下屏所有弹层（模型/推理强度/命令面板）都是工作台内部的自绘 Surface，不使用 Dialog |

## 2. 文件清单

| 文件 | 动作 | 说明 |
|---|---|---|
| `ui/dual/DualScreenHost.kt` | 新增 | 副屏探测 + `Presentation` 承载 + Compose 生命周期桥接 + `DualWorkbenchState` + 返回键拦截 |
| `ui/dual/DualWorkbench.kt` | 新增 | 下屏工作台：顶栏 / 35% 会话栏（或 48dp 细栏）/ 65% 输入区 / 底部快捷区 |
| `ui/dual/DualComposer.kt` | 新增 | 复用上游 `ChatInputBar`（模型 chip、推理强度、附件、语音、队列、停止） |
| `ui/dual/DualConversationList.kt` | 新增 | 会话列表：搜索、归档切换、长按菜单（重命名/归档/删除）、流式小点 |
| `ui/dual/DualCommandPanel.kt` | 新增 | 斜杠命令面板：全量 + 常用置顶 + 搜索 + 星标 |
| `ui/dual/DualPickers.kt` | 新增 | 模型选择器、推理强度选择器（工作台内自绘，替代上游 ModalBottomSheet） |
| `ui/dual/DualPrefs.kt` | 新增 | 折叠状态、常用命令持久化（`duo_workbench` SharedPreferences） |
| `data/audio/SherpaSpeechTranscriber.kt` | 新增 | **本地语音识别**（sherpa-onnx 流式 Zipformer，无 Google 服务、无网络） |
| `data/audio/LocalFirstSpeechTranscriber.kt` | 新增 | 本地优先、系统识别兜底 |
| `app/libs/sherpa-onnx.jar`、`src/main/jniLibs/arm64-v8a/*.so`、`assets/sherpa/*.onnx` | 新增 | sherpa 运行时 + 双语 Zipformer 模型（190MB） |
| `ui/chat/ChatScreen.kt` | 改 | 输入条渲染条件 + 草稿同步闸门（工作台激活时不写、不抢草稿） |
| `MainActivity.kt` | 改 | 挂载 `DualScreenHost`，把 `display.displayId` 传给工作台 |
| `ui/settings/LocalToolsInstallDialog.kt` | 改 | 弹窗可滚动（1080p 横屏下底部按钮原本不可达） |
| `data/remote/BridgeInfo.kt` | 改 3 行 | 版本比较时剥掉 `-duo.N` 后缀，否则每次启动都弹「Update the IDE bridge」 |
| `app/build.gradle.kts` | 改 | `applicationId = duodev.fun`、debug 变体 `duodev.dbg`、`versionName + "-duo.1"` |

## 3. 关键实现

### 3.1 副屏承载

```kotlin
object DualWorkbenchState {
    val active = mutableStateOf(false)
    var onBack: (() -> Boolean)? = null   // 下屏返回键先关面板，永不 dismiss 工作台
}
```

`DualScreenHost` 监听 `DisplayManager`，对每个非默认 display 创建 `Presentation`。三个 owner 必须设：

```kotlin
setViewTreeLifecycleOwner(activity)
setViewTreeViewModelStoreOwner(activity)
setViewTreeSavedStateRegistryOwner(activity)
```

另外两个**必须**的坑（本机实测）：

| 坑 | 现象 | 正解 |
|---|---|---|
| Compose 上下文 | 用 Activity context → 弹层出现在**上屏**；用 Presentation 的 display context（窗口类型 2037）→ `Window type mismatch` 崩溃 | `createWindowContext(TYPE_APPLICATION)` 拿到该 display 的 type-2 窗口上下文 |
| Dialog 无 token | type-2 上下文没有 Activity token → `token null is not valid` 崩溃（ModalBottomSheet 必崩） | **不在下屏用 Dialog**：模型/强度/命令面板全部改成工作台内 Surface |
| ActivityResult | `rememberLauncherForActivityResult` 在 Presentation 里抛 `No ActivityResultRegistryOwner` | 提供 `LocalActivityResultRegistryOwner` |
| 返回键 | `Presentation` 默认 cancelable，返回键会直接销毁工作台 | `setCancelable(false)` + 覆写 `onBackPressed()` 转发到 `onBack` |
| 工作台里弹任何“自带窗口” | 用 type-2 窗口上下文：一弹 Toast 就崩（`window type 2 vs 2005`）；用 `createWindowContext(2005)` 得到的是 1003，Toast 仍拒 | ComposeView 用 **Activity context**（Toast/Popup 正常，挂在上屏），工作台自己的面板全部**在组合内自绘**（模型/强度/命令/**重命名·删除·会话操作/附件**），不用 Dialog、不用 DropdownMenu |

### 3.2 草稿

`ChatScreen` 与工作台共用同一个 `TextEditing` 草稿存储（`viewModel.getDraft/setDraft/clearDraft`）：

- 工作台激活时，`ChatScreen` 的草稿回写与切换搬运都跳过（否则上屏那个空输入框会把下屏的字擦掉）
- 工作台消失时，`ChatScreen` 重新载入当前会话草稿，保证"拔屏后草稿不丢"
- 工作台按会话 id 保存/恢复草稿，切 5 个会话回来字还在

### 3.3 下屏布局

- 顶栏 56dp：模型 chip / 推理强度 chip / 收起列表 / 新建会话
- 左侧 35%：会话列表（搜索 + 归档切换 + 长按菜单 + 流式小点）；收起后是 48dp 竖条（点一下展开），状态持久化
- 右侧 65%：`ChatInputBar`（expanded，占满高度，右上角可缩回小条）
- 底部快捷区 56dp：`/命令`、`文件`、`终端`、`设置`

## 4. 真机验证结果（Retroid Pocket Duo Lite Plus）

| 项 | 结果 | 证据 |
|---|---|---|
| 副屏可挂 Presentation | ✅ | `evidence/M1-secondary-presentation.png` |
| 下屏工作台渲染 + 配色一致 | ✅ | `evidence/M2-workbench-themed.png`、`M3-workbench-full.png` |
| 点下屏输入框 → 键盘在下屏 | ✅ `mCurTokenDisplayId=2` | `evidence/M2-ime-on-lower-screen.png` |
| 上屏无输入框 | ✅ | `evidence/M2-top-no-composer.png`、`M3-top-chat.png` |
| 模型选择器在下屏、深色、不崩 | ✅ | 本机实测（`DualModelPicker`） |
| 斜杠命令面板（常用置顶 + 搜索 + 星标） | ✅ | `/model`、`/settings`、`/compact`… 可见可插入 |
| 折叠为 48dp 细栏 + 重启记忆 | ✅ | `DualPrefs` |
| 返回键不销毁工作台 | ✅ 只收起键盘/面板 | — |
| Linux 环境安装（本地 ZIP） | ✅ 验证输出 `GEMINI_LOCAL_TOOLS_OK` | 25.6 GB 可用 |
| DSH 安装 + 启动 | ✅ dsh 0.2.2-rc.5，自检全绿，server running | — |
| **OpenCode Go 提供商 + Key** | ✅ 37 个模型，默认 `deepseek-v4.1-flash` | 下屏 chip 显示 DeepSeek V4.1 Flash 1017 |
| **端到端：下屏发消息 → 上屏出回复** | ✅ 4.2s，`deepseek-v4.1-flash` | `evidence/M4-reply-on-top-screen.png`、`M4-sent-from-workbench.png` |
| **上屏 24dp 状态条** | ✅ `就绪` / `正在输入…` / `流式输出中`（队列条数同一数据源） | `evidence/M5-status-idle.png`、`M5-status-typing.png`、`M5-status-streaming.png` |
| **「↓ 回到底部」浮标** | ✅ 上游 `ChatJumpButton` 已有，离底时出现，位置可在 设置 → 外观 里改 | `evidence/M5-jump-button.png` |
| **本地语音识别（下屏麦克风）** | ✅ sherpa-onnx 流式 Zipformer，native heap ~257MB，实时出中文 partial + endpoint 定稿 | `evidence/M6-local-asr.png` |
| 工作台内 Toast 不再崩溃 | ✅ 换回 Activity context + 面板自绘 | — |
| **键盘自适应输入区** | ✅ 键盘高度由 `OnGlobalLayoutListener` 量出来喂给工作台：键盘开时收起顶栏与快捷区，输入条自动收成紧凑条贴在键盘正上方，发送键直接可点 | `evidence/M7-ime-composer.png` |
| **AI 的选择题在下屏作答** | ✅ `AgentQuestionPanel` 移入工作台（含单选框、多选、"其他"输入框）；问题出现自动收键盘；上屏只留一行提示 | `evidence/M7-question-lower.png`、`M7-question-upper-hint.png` |
| 上屏那句提示改成「请在下屏作答」 | ✅ `ChoiceQuestionnaireCard` 里按 `DualWorkbenchState.active` 切换 | `evidence/M7-question-upper-hint.png` |
| 快速入口：终端 | ✅ 跳到上屏（副屏 `canHostTasks=false`，不能承载 Activity） | — |
| 无「Update the IDE bridge」误报 | ✅ 比较时剥离 `-duo.1` | — |
| 增量构建 | 37 秒 ~ 1 分钟 | — |

## 5. 已知未完成

| 项 | 原因 | 下一步 |
|---|---|---|
| 会话操作：复制最近回复、清空草稿 | PRD 5.5（P1） | 下一轮 |
| 按工作区/置顶分组 | PRD 5.4 的分组开关 | 下一轮 |
| 热插拔压测（10 次） | 需要真机反复拔插 | 下一轮 |
| 「文件」快捷入口用系统选择器 | 上游 FileExplorer 依赖 IDE bridge，DSH-only 场景不可用 | 若需要文件树再加 |
| 语音：离线 TTS（朗读） | 手表里还有 vits-icefall-zh-aishell3（约 210MB），本版只移植了识别 | 需要朗读再加 |
| 语音：模型进 APK 撑到 291MB | 若嫌大，可改成首次使用下载到 `filesDir` | 视需要 |
| 会话切换的焦点规则 | 已按「原本在输入才保持」实现（键盘 1.5s 内开过才算） | — |
| release 签名 | 上游 keystore 缺失，明确不做 | — |

## 6. 构建与安装

见上级目录 `BUILD.md`（含全部镜像、版本、踩坑）。

> ⚠️ **包名必须是 10 个字符**（`duodev.fun` / `duodev.dbg`）。Termux 包内的路径是按
> `/data/data/com.termux`（10 字节）字节级重写的，包名长度不同则整套 Linux 环境（含 DSH）无法运行：
> 表现为 `bash: library "libandroid-support.so" not found`。
