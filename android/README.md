# gcheck Android

`gcheck` 的原生 Android 客户端（Kotlin + Jetpack Compose + OkHttp），完整移植桌面端的多平台 AI 视角检测与隐形泄漏体检能力。

## 功能概览

- **通用环境与泄漏体检**：出口 IP / 机房与住宅归属识别、本机时区与出口一致性比对、IPv6 双栈分离探测、递归 DNS 出口泄漏检测、RFC 5389 原生 STUN/UDP 公网 IP 暴露排查。
- **平台专门检测**：Google `.hk` 302 跳转采样、YouTube Premium 送中（`INNERTUBE_CONTEXT_GL`）、Gemini 匿名页、Claude / ChatGPT `cdn-cgi/trace` 与拦截检查、跨平台分流分叉自动告警。
- **四大模式**：
  1. **综合体检**（含 Watch Mode 监听切节点自动测）
  2. **策略组遍历**（支持本机或局域网 Clash / Mihomo / FlClash / sing-box 与 Surge HTTP API，自动还原原节点）
  3. **批量代理检测**（多行 `http://` / `socks5://` 代理）
  4. **发现环境**（检测系统 VPN/TUN 活跃状态、系统代理、扫描本机常见代理端口与控制接口）
- **双视图与分享**：支持卡片视图 / 横向矩阵对比表、点击展开 302 与 `cdn-cgi/trace` 原始证据、一键分享 CSV 报告。

## 获取 APK（GitHub Actions 自动构建）

本仓库通过 [android.yml](../.github/workflows/android.yml) 自动编译与发布 APK，**不在代码分支中提交二进制 `.apk` 文件**：

1. **正式版本**：推送 `v*` 标签（例如 `git tag v2.1.0 && git push origin v2.1.0`），GitHub Actions 会自动跑单元测试、编译 Release APK 并附上 `SHA256SUMS.txt` 发布到 GitHub Releases。
2. **随时测试包**：在 GitHub 仓库的 **Actions → Android APK Build & Release → Run workflow** 点击手动触发，几分钟后即可在 Artifacts 下载可安装的 APK。

### 可选：配置正式签名密钥（GitHub Secrets）

未配置密钥时，Actions 会自动使用默认签名产出可直接安装的 APK。若需固定应用签名以便后续覆盖升级，可在仓库 **Settings → Secrets and variables → Actions** 中添加以下 4 项：

- `ANDROID_KEYSTORE_BASE64`（`.jks` 文件的 Base64 编码）
- `ANDROID_STORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

## 本地编译（Android Studio / CLI）

- 环境要求：JDK 17、Android SDK（API 35）、Gradle 8.11.1（或直接用 Android Studio 打开 `android/` 目录）。
- 常用命令（在 `android/` 目录下执行）：

```bash
gradle testDebugUnitTest   # 运行单元测试
gradle assembleRelease     # 构建 APK（输出至 app/build/outputs/apk/release/）
```
