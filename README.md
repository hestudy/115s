# 115s — Android Liquid Glass Video Player for 115

一款面向私人/大体积 BT 视频场景的纯手机端直连 **115** Android 播放器，采用深空影院 **Liquid Glass（液态玻璃）** 视觉设计与弹簧物理动效，基于 Kotlin + Jetpack Compose + Media3 (ExoPlayer) + FFmpeg 解码器构建。

## 核心特性

- **纯端侧直连登录**：支持 115 扫码登录（可选支付宝小程序 / TV / 微信小程序 / 网页等独立终端槽位，不挤掉官方 115 手机 App）与内置 WebView 登录；内置风控验证弹窗兜底与低频限流器。
- **视频封面突破（无官方缩略图也能有封面）**：
  - 针对 115 官方不提供视频封面的现状，支持手动限流触发 **HTTP Range 关键帧抽封面**（不下载完整视频，跳过开头黑屏帧），按 `sha1` 永久缓存到手机本地；
  - 支持同目录 BT 海报图片兜底、单视频 BT 文件夹封面透传与一键播放，以及播放页随时点击相机按钮将当前帧设为封面。
- **大体积 BT 视频高兼容播放**：
  - 集成 **AndroidX Media3 1.6.1 + Jellyfin FFmpeg 解码扩展**，支持 AC3 / EAC3 / DTS / TrueHD / FLAC 等 BT 常见音轨与 MKV / MP4 / TS 封装；
  - 支持 `m115` 加密获取 **原画直链** 与多清晰度云端 **`m3u8`** 无缝切换、`403` 直链过期自动续签、断点续播与「继续观看」记录。
- **实时帧拖动预览（双通道）**：
  - 优先复用同一视频的低码率 `m3u8` 建立静音副解码通道，拖动进度条或横滑快进时以极低流量实时渲染视频预览帧；未转码视频自动降级为 HTTP Range 关键帧抽取 + LRU 缓存。
- **丰富手势与长按加速**：
  - 统一 `awaitEachGesture` 手势状态机：单击显隐 HUD、双击快退/播放/快进、左右滑实时帧快进、上下滑调亮度/音量；
  - **长按画面加速**（默认 `2.0x`，支持在设置与倍速面板自定义 `2.0x / 3.0x / 4.0x`，按住期间左右滑动实时调速 `1.5x–4.0x`，松手瞬间恢复原速）。
- **Liquid Glass 视觉与动效**：
  - 动态深空极光光场背景（支持系统减弱动画）、方向性菲涅尔高光边框、弹簧滑动分段控制器、定制液态玻璃开关与细长发光进度条。

## 技术栈

- **UI / 架构**：Kotlin 2.0 + Jetpack Compose (Material 3) + MVVM
- **播放引擎**：AndroidX Media3 (`exoplayer`, `exoplayer-hls`, `datasource-okhttp`) + `org.jellyfin.media3:media3-ffmpeg-decoder`
- **网络与本地持久化**：OkHttp 4 + Kotlinx Serialization + Room + DataStore + Coil + ZXing Core

## 构建与测试

> 需要 JDK 17 与 Android SDK (API 35)。

```bash
# 运行全部 JVM 单元测试（M115 加解密、M3U8 解析、BT 目录过滤、MockWebServer API 客户端、倍速辅助）
./gradlew testDebugUnitTest

# 编译 Debug APK
./gradlew assembleDebug

# 在连接的真机或模拟器上运行仪器化测试
./gradlew connectedDebugAndroidTest
```

生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

## GitHub Actions CI 与自动发版

- **持续集成（`.github/workflows/ci.yml`）**：每次推送或向 `main` 提交 PR 时自动运行全部单元测试并构建 Debug APK 上传为工作流产物。
- **自动发版（`.github/workflows/release.yml`）**：
  - 推送版本标签即可自动跑测试、编译安装版 APK、生成 SHA-256 校验并发布 GitHub Release：
    ```bash
    git tag v0.1.0
    git push origin v0.1.0
    ```
  - 也可在仓库 **Actions → Release Android APK → Run workflow** 手动填入版本号（如 `v0.1.0`）一键发版。
  - **可选正式签名**：在仓库 `Settings → Secrets and variables → Actions` 配置 `ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` 四个 Secret 后，发版流会自动使用你的正式签名密钥签名（未配置时默认回退调试签名，保证 APK 可直接安装）。

## 免责声明

本项目仅供个人学习、技术研究与自有 115 会员账号单人自用，不内置任何第三方资源或共享服务。请遵守 115 平台服务条款，切勿用于批量爬取、高频并发扫描或违规外链分发。
