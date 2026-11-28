# 网易云遥控 · 手表端 APK（BLE 版）

配套手机端 App：`WatchRemotePhone`（BLE GATT Server / 内应）。

## 一、这个 App 做什么
手表上的按钮 → **蓝牙 BLE** 连接手机端 App → 控制手机上的网易云：
- 上一首 / 播放暂停 / 下一首
- ♥ 收藏当前歌曲
- 显示手机当前播放的歌名/歌手

**不用 WiFi、不用开热点**，手表默认蓝牙连手机即可，适合出门在外使用。

## 二、通信架构
```
手表 App(本工程) ──BLE(GATT Client)──► 手机端 App(GATT Server) ──► 网易云
                                                                切歌: MediaSession
                                                                收藏: NeteaseCloudMusicApi /like
```
- 手表是 GATT **Client（中心/发起方）**，点「连接手机」扫描手机端广播并自动连接。
- 两端 UUID / 指令字必须完全一致（见各自 `BleProtocol.java`）。
- 收藏依赖手机端 App 配置的 API 地址和 cookie。

## 三、如何编译出 APK

工程已**自包含**：`gradle/wrapper/gradle-wrapper.jar`、`gradlew`、`gradlew.bat`、`keystore/debug.keystore` 都已放好，不需要本地预装 Gradle。

### 方式 0：GitHub Actions 云端出包（最省事，完全不用本地环境）
把整个 `WatchRemote` 推到 GitHub，`.github/workflows/build-apk.yml` 会自动用云端 SDK 编译；
去仓库 Actions → 最新一次运行 → 下载 artifact `WatchRemote-debug-apk` 即得 APK。

### 方式 1：Android Studio
1. Android Studio → Open → 选本目录
2. 等待 Gradle Sync
3. Build → Build Bundle(s)/APK(s) → Build APK(s)
4. 产物：`app/build/outputs/apk/debug/app-debug.apk`

### 方式 2：命令行（需先装 Android SDK + 配好 local.properties）
```bash
echo "sdk.dir=C:\\Users\\你的用户名\\AppData\\Local\\Android\\Sdk" > local.properties
./gradlew assembleDebug        # Windows: .\gradlew.bat assembleDebug
```

> `minSdk 26`（Android 8.0+）。安卓表一般 ≥ 8.0。

## 四、安装到手表
手表开启「开发者选项 → ADB 调试」，或 OPPO 健康 App 侧载，或 ADB：
```bash
adb install -r app-debug.apk
```

## 五、使用步骤
1. 手机装好**手机端 App**并启动服务（见 `WatchRemotePhone/README.md`），手机打开网易云播放一首歌。
2. 手表开蓝牙（默认就连着手机，无需额外操作；BLE 与蓝牙通话可共存）。
3. 手表打开本 App → 点「连接手机 (蓝牙)」→ 首次会申请蓝牙权限，允许。
4. 扫到手机端后自动连接，显示「已连接手机 ✓」即可控制。

## 六、常见问题
- **扫不到手机**：确认手机端 App 已点「启动手表遥控服务」并出现常驻通知；确认手机蓝牙开着；两端版本一致。
- **切歌没反应**：手机端「通知使用权」没开，或网易云没在播放。
- **收藏失败**：手机端未配置 API 地址 / cookie，或 cookie 失效。
- **手表连不上**：个别 ROM BLE 兼容性差，可重启两端蓝牙再试。
