# AntiGem Duo 构建手册

> 本机从零构建 AntiGem Duo（包名 `duodev.fun` / debug `duodev.dbg`）的完整过程。2026-12-10 首次构建 6m22s（79MB），增量为 37 秒~1 分钟。

## 0. 源码位置

| 内容 | 路径 |
|---|---|
| 工作副本（含改动） | `antigem-duo/`（本项目目录内，42MB） |
| 上游 | `https://github.com/antigem/antigem`，分支 `standalone` |
| 首次构建产物 | `antigem-duo/app/build/outputs/apk/debug/antiGem-debug.apk` |

## 1. 一次性环境准备

本机已有的：JDK 17（Zulu）、Android SDK（`~/Library/Android/sdk`）、Android Studio。

### 1.1 Gradle 9.6.1（官方源只有 11KB/s）

```bash
curl -o gradle-9.6.1-bin.zip \
  https://mirrors.cloud.tencent.com/gradle/gradle-9.6.1-bin.zip   # 22MB/s
shasum -a 256 gradle-9.6.1-bin.zip
# 9c0f7faeeb306cb14e4279a3e084ca6b59689408... 必须与 gradle-wrapper.properties 里的 distributionSha256Sum 一致
```

然后 `duo-work/.../gradle/wrapper/gradle-wrapper.properties` 里改成：

```
distributionUrl=file\:///tmp/gradle-9.6.1-bin.zip
```

### 1.2 JDK 21（toolchain 要求 `jvmToolchain(21)`）

foojay 自动下载只有 **4KB/s**（约 12 小时）。**复用 Android Studio 自带的 JBR 21**：

```properties
# gradle.properties
org.gradle.java.installations.paths=/Applications/Android Studio.app/Contents/jbr/Contents/Home
```

同时**删掉** `settings.gradle.kts` 里的 foojay 插件（否则它仍会尝试联网）：

```kotlin
// 删除这段
plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }
```

### 1.3 Android Platform 37.1（依赖强制要求）

Compose 1.13 等依赖要求 `compileSdk ≥ 37.1`，而本地只有 34/35/36/36.1。

包名很反直觉，是 **`platform-37.1_r01.zip`**（带小版本号），从 `repository2-4.xml` 里查到：

```bash
curl https://dl.google.com/android/repository/repository2-4.xml   # 搜 api-level 37
curl -o platform-37.1.zip \
  https://mirrors.cloud.tencent.com/AndroidSDK/platform-37.1_r01.zip  # 9.5MB/s
unzip -q platform-37.1.zip -d ~/Library/Android/sdk/platforms/
```

### 1.4 NDK 27.1.12297006（terminal 模块用 ndkBuild）

```bash
curl -o ndk-r27b.zip \
  https://mirrors.cloud.tencent.com/AndroidSDK/android-ndk-r27b-darwin.zip  # 836MB，13MB/s
unzip -q ndk-r27b.zip -d /tmp/ndk-tmp
cp -R /tmp/ndk-tmp/android-ndk-r27b/. ~/Library/Android/sdk/ndk/27.1.12297006/
grep Pkg.Revision ~/Library/Android/sdk/ndk/27.1.12297006/source.properties  # 27.1.12297006
```

### 1.5 两个 submodule（必须用**锁定 commit**，不能用 master）

```bash
# 从 GitHub API 取 gitlink SHA
curl -s https://api.github.com/repos/antigem/antigem/git/trees/standalone
# termux-am                -> fdc83ef1f3c70b04a19c04e5acd159609a7e5a1d
# termux-terminal-emulator -> 43317b78c920a48254f8846f5e14b5f873faa271

curl -o tm-am.tar.gz  https://codeload.github.com/termux/TermuxAm/tar.gz/<AM_SHA>
curl -o tm-app.tar.gz https://codeload.github.com/termux/termux-app/tar.gz/<APP_SHA>
```

⚠️ 用 `master` 会编译失败：`TerminalSessionClient` 的接口签名已经漂移
（`onPasteTextFromClipboard(TerminalSession)` 变成了带 p2/p3 的版本），
表现为 `LocalPtySession is not abstract and does not implement abstract members`。

### 1.6 Go（`:app:buildNetcap` 会编译 Go 代码）

Go 1.20+。默认 `GOPROXY=proxy.golang.org` 在国内会卡死，构建时加：

```bash
GOPROXY=https://goproxy.cn,direct GOSUMDB=off
```

## 2. 对上游源码的改动（M2 之前的基线改动）

| 文件 | 改动 |
|---|---|
| `app/build.gradle.kts` | `applicationId = "duodev.fun"`；`versionName = "$appVersionName-duo.1"`；debug 变体 applicationId → `duodev.dbg`（**两者都必须正好 10 个字符**，见 §5.1） |
| `settings.gradle.kts` | 两个 repositories 块顶部加阿里云镜像（google / public / gradle-plugin）；删除 foojay 插件 |
| `gradle.properties` | 加 `org.gradle.java.installations.paths=…/jbr/Contents/Home` |
| `gradle/wrapper/gradle-wrapper.properties` | `distributionUrl=file:///tmp/gradle-9.6.1-bin.zip` |
| `termux-terminal-emulator-build/build.gradle.kts` | 补 `dependencies { implementation("androidx.annotation:annotation:1.9.1") }`（包装模块只引了上游源码，注解依赖漏了） |
| `local.properties` | `sdk.dir=…/Library/Android/sdk` |

> `compileSdk` 保持上游的 37 + `compileSdkMinor = 1`，不要降（依赖会拒绝）。

## 3. 构建命令

```bash
cd antigem-duo
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
JAVA_HOME=$(/usr/libexec/java_home -v 17) \
GOPROXY=https://goproxy.cn,direct GOSUMDB=off \
./gradlew :app:assembleDebug --no-daemon
```

首次 6m22s（含 Go + Kotlin + NDK）；增量约 1~1.5 分钟。

产物：

```
app/build/outputs/apk/debug/antiGem-debug.apk   79MB
package = duodev.dbg（release 为 duodev.fun）
versionName = 2.0.9-beta.1-duo.1
```

## 4. 安装到掌机

```bash
ADB=/opt/homebrew/bin/adb
D=<your device>
ADB=/opt/homebrew/bin/adb
D=<your device, e.g. its wireless-debugging mDNS name>
$ADB -s "$D" install -r app/build/outputs/apk/debug/antiGem-debug.apk
$ADB -s "$D" shell am start -n duodev.dbg/ai.antigem.MainActivity
```

与官方版 `ai.antigem` 共存（包名不同）。主屏直接 `input tap` 只作用于 display 0，下屏要 `input -d 2 tap`。

### 5.5 本地语音识别（sherpa-onnx，2026-12-11）

掌机没有可用的 Google 语音包，`SpeechRecognizer` 直接报错，所以听写换成**完全本地**的 sherpa-onnx
（和 CD56MAX 手表的 AZ 助手同一套模型）。三份东西都在仓库里：

| 内容 | 位置 | 大小 |
|---|---|---|
| Java/Kotlin 封装 | `app/libs/sherpa-onnx.jar`（来自 CD56MAX `vosk-dl/ext/sherpa/classes.jar`） | 254KB |
| JNI + ORT | `app/src/main/jniLibs/arm64-v8a/{libsherpa-onnx-jni,libonnxruntime}.so` | 27MB |
| 流式双语 Zipformer | `app/src/main/assets/sherpa/{encoder,decoder,joiner}-int8.onnx + tokens.txt` | 189MB |

- 只在 **arm64** 上有 .so；armeabi-v7a 设备会走系统识别兜底
- APK 因此从 83MB 变成 **291MB**（安装约 70 秒）
- `ChatViewModel.codexVoice` 换成 `LocalFirstSpeechTranscriber`：模型可用就用本地，否则回退系统识别
- 首次点麦克风会加载模型（约 1~3 秒），之后常驻 native 内存约 257MB

## 5. 已知问题 / 后续

### 5.1 包名必须正好 10 个字符（重要，2026-12-11 实测）
Termux 的二进制把库搜索路径（ELF `DT_RUNPATH`）按 `/data/data/com.termux/files/usr/lib` 写死，应用安装时用
`TermuxRelocation` 做**等长字节重写**（`com.termux` / `ai.antigem` 都是 10 字符）。包名长度不是 10 时重写被跳过，环境装完也起不来：

```
Shell verification test failed: CANNOT LINK EXECUTABLE ".../files/usr/bin/bash":
library "libandroid-support.so" not found: needed by main executable
```

所以 release 用 `duodev.fun`、debug 用 `duodev.dbg`（都是 10 字符）。`duodev.anze.fun`（16 字符）不可用。

### 5.2 装 Linux 环境（国内网络，走本地 ZIP）
应用内"Auto Download"走 GitHub/HuggingFace，本机实测 9~24 KB/s（400MB 要十几小时）。用本地 ZIP：

```bash
# Mac 上下载（hf-mirror 约 650KB/s，10 分钟；GitHub 直连只有 ~24KB/s）
curl -L -C - -o bootrapz_2026-11-19.zip \
  https://hf-mirror.com/datasets/santoshkurmi/rootfs-v2/resolve/main/bootrapz_2026-11-19.zip
adb push bootrapz_2026-11-19.zip /sdcard/Download/          # 8.1MB/s，47 秒
```

应用内：Settings → 搜 "linux" → **Where agents run → Install AntiGem's environment → Local ZIP Archive →
Browse & Select ZIP File**（选 Download 里那个 zip）→ **Install Local ZIP**。

> 该弹窗在 1080p 横屏下原本超出屏幕且不能滚动，底部按钮点不到；Duo 分支已改成可滚动
> （`LocalToolsInstallDialog.kt` 的 `heightIn(max = 92%) + verticalScroll`）。
> 临时改 `wm density` 能让它放下，但会**把上屏字体变得很小**，用完必须 `wm density reset`。

### 5.3 装 DSH
Settings → DeepSeek Harness → **Install & server → Install**（0.2.2-rc.5，pnpm 安装 27.7 秒，占 0.7GB），
装完点 **Start**，状态变 `running` 即可。模型 Key 在 **Providers & models** 里加。

### 5.4 提供商：OpenCode Go（也可以直接用配置文件，省得在掌机上打字）
DSH 的配置由 IDE bridge 保存在 `files/home/.local/share/dsh/config.json`（0600）。app 的 "Providers & models" 页面
写的也是这个文件；直接写文件更省事：

```json
{
  "provider": "opencode-go",
  "model": "deepseek-v4.1-flash",
  "max_tokens": 32768,
  "keys": { "ANTIGEM_DSH_KEY_OPENCODE_GO": "<你的 key>" },
  "custom_providers": [{
    "id": "opencode-go",
    "name": "OpenCode Go",
    "base_url": "https://opencode.ai/inference/go/v1",
    "api": "openai-completions",
    "models": [{ "id": "deepseek-v4.1-flash", "name": "DeepSeek V4.1 Flash 1017" }]
  }]
}
```

- 自定义提供商的 key 环境变量名固定为 `ANTIGEM_DSH_KEY_<ID>`（id 大写、`-`→`_`）
- 模型清单可以直接问端点要：`curl -H "Authorization: Bearer $KEY" https://opencode.ai/inference/go/v1/models`
  （本机实测 37 个模型，含 `deepseek-v4.1-flash` / `deepseek-v4-pro` / `glm-5.3` / `kimi-k3` …）
- 写完 **force-stop 应用再启动**，bridge 会用新配置拉起 dsh；下屏 chip 变成 "DeepSeek V4.1 Flash 1017" 即生效

> key 属于你自己的账号，仓库和文档里都没有。


- **release 构建需要签名**：`app/build.gradle.kts` 里 `signingConfigs.release` 指向 `app/release.jks`（上游没提供）。
  要出正式包需自建 keystore 并替换路径/密码。
- `netcap/testapp` 里也有 `compileSdk = 37`，但它没被 `settings.gradle.kts` 包含，不影响构建。
- 首次安装是**全新数据**（新包名），需要走一遍 onboarding；官方版的会话/设置不会自动迁过来。
