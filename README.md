# 仓库目录说明

本仓库按项目划分为三个独立文件夹，各自内容互不混杂：

- `GitHub-Token-Broker/` — Android 端 GitHub App Installation Access Token 生成工具（Kotlin，零第三方依赖），含 Gradle 工程、图标与签名配置；CI 见 `.github/workflows/android-apk.yml`。
- `OpenFicM/` — OpenFic / OpenFicM 项目：`backend/`、`frontend/`、`desktop/`、`mobile-rn/`、`docs/`、`plugins/`、`resources/` 及项目文档与许可。
- `Droidspaces-OSS/` — Droidspaces-OSS 完整源码（`Android/`、`src/`、`Documentation/` 等）。

仓库级 `.github/` 存放各项目的 CI 工作流与 Issue/PR 模板，已按上述目录调整路径。
