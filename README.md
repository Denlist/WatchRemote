# 网易云遥控 · 手表端 APK（Wear OS / 安卓表）

配套后端：`../netease-phone-bridge`（server.mjs）。

## 一、这个 App 做什么
手表上的 5 个按钮 → HTTP 调用桥接服务 → 控制**手机**上的网易云 App：
- 上一首 / 播放暂停 / 下一首（adbd 媒体键）
- ♥ 收藏当前歌曲（走 NeteaseCloudMusicApi /like，账号级收藏）
- 显示手机当前播放的歌名/歌手

## 二、改成你自己的地址（必做）
打开 `app/src/main/java/cn/wearbbs/watchremote/MainActivity.java` 顶部：
```java
private static final String BRIDGE_BASE = "http://192.168.1.50:8770"; // 改成跑 server.mjs 那台机器的内网 IP
private static final String TOKEN = "";                               // 桥接开了 TOKEN 就填
```

## 三、如何编译出 APK

工程已**自包含**：`gradle/wrapper/gradle-wrapper.jar`、`gradlew`、`gradlew.bat`、`keystore/debug.keystore` 都已放好，不需要本地预装 Gradle。

### 方式 0：GitHub Actions 云端出包（最省事，完全不用本地环境）
把整个 `WatchRemote` 推到 GitHub，`.github/workflows/build-apk.yml` 会自动用云端 SDK 编译；
去仓库 Actions → 最新一次运行 → 下载 artifact `WatchRemote-debug-apk` 即得 APK。
（也可在 Actions 页面点 Run workflow 手动触发。）

### 方式 1：Android Studio（本机开发最省事）
1. Android Studio → Open → 选本目录 `WatchRemote`
2. 等待 Gradle Sync（会自动下 SDK/依赖，需联网）
3. 菜单 Build → Build Bundle(s)/APK(s) → Build APK(s)
4. 产物：`app/build/outputs/apk/debug/app-debug.apk`

### 方式 2：命令行（需先装 Android SDK + 配好 local.properties）
```bash
# 在 WatchRemote 目录
# 首次：确保 local.properties 里有 sdk.dir
echo "sdk.dir=C:\\Users\\你的用户名\\AppData\\Local\\Android\\Sdk" > local.properties

# wrapper 已在工程内，直接编译（首次会自动下 gradle-8.7，需联网）
./gradlew assembleDebug        # Windows: .\gradlew.bat assembleDebug
```
产物同上：`app/build/outputs/apk/debug/app-debug.apk`

> 注意：`minSdk 26`，如果你的手表（如 OPPO Watch X3）系统低于 Android 8.0 需调低，但安卓表一般 ≥ 8.0。

## 四、安装到手表
手表开启「开发者选项 → ADB 调试」（部分机型需在手表设置里开"通过 WLAN/蓝牙调试"），或用 OPPO 健康 App 的侧载能力。最常见是 ADB 安装：
```bash
adb install -r app-debug.apk
```
若手表没有直接 ADB，可参考 WearBBS 的 ADB 教程（`https://wearbbs.cn/threads/adb.110/`）。

## 五、前提回顾
1. 手机：开 USB 调试，数据线连到跑桥接服务的机器（或按 README 用无线 adb）
2. 桥接服务：`NET_API=http://127.0.0.1:3000 PORT=8770 node server.mjs` 已启动
3. 手表与桥接机**同一局域网**
4. 手机解锁、网易云在播放（通知栏有媒体控件）

## 六、拿不到歌名/收藏失败怎么办
- `/nowplaying` 依赖 `adb shell dumpsys media_session`，不同 ROM 格式不同；若解析不到：
  - 收藏可改为「手表端扫码登录后直接用 WearMusic 的红心」（见 `WearMusic改造点清单.md` 的 `likeMusic`），或
  - 在桥接服务里增强 `parseMediaSession()` 正则以匹配你的 ROM。
- 收藏 `/cmd?action=like` 若返回 code!=200：cookie 失效，重新登录 NeteaseCloudMusicApi。
