# GitHub Token Broker（Android）

一个 Android App：用 **GitHub App** 的凭据，按你选择的仓库生成 **Installation Access Token**。

- 纯 Android Framework 实现，**零第三方依赖**（不用 AndroidX / OkHttp，网络用 `HttpURLConnection`）。
- 包名 / applicationId：`qeruiop.dsh.token`
- minSdk 26，targetSdk 34，compileSdk 34，Kotlin 2.0.21，AGP 8.5.2。

## 界面说明

### 设置界面（SettingsActivity）
填写 GitHub App 凭据：
- **App ID**（数字）
- **Installation ID**（数字）
- **私钥 PEM**：可直接粘贴，也可点「从文件选择私钥」读取 `.pem` 文件（两种方式都支持）

凭据保存在应用私有 `SharedPreferences`（未加密，见 `CredentialStore.kt` 的安全提示）。

### 主界面（MainActivity）
- 点「加载仓库列表」用凭据拉取该安装可访问的仓库；
- 以复选框列出仓库，**只能勾选具体仓库，至少选 1 个**；
- **没有“全选”，也不能一个都不选**，**不提供“全部仓库”全局 Token**；
- 选完仓库后，点右下角「下一个」，进入**权限选择界面**。

### 权限选择界面（PermissionActivity，仓库选完点「下一个」进入）
- 权限按分类分组显示：代码与仓库 / Actions 与工作流 / 议题与合并 / 发布与部署 / 组织与集成；
- 每个权限是一个**中文按钮**，点一下才展开，选项：**禁止 / 只读 / 允许读写**；
- 安装**没开放**的权限 → 按钮灰色、点不开；只开放**只读** → 「允许读写」灰色；
- 默认一律「禁止」；本界面底部「生成 Token」直接生成并显示 Token。

> 探测：设置界面点「保存并探测」→ 调 `GET /app/installations/{id}` 探测该安装已开放的权限，并把探测结果**保存下来**（`CredentialStore.grantedPermissions`），供上面的权限选择界面直接使用。
>
> 生成：只把**已开放权限**的选择传给 GitHub —— 禁止显式传 `none`、只读传 `read`、允许读写传 `write`。

### 自动复制
- 权限界面生成 Token 成功后，默认会**自动复制到剪贴板**；
- 设置界面有开关「生成后自动复制 Token 到剪贴板」，可关闭（默认开启）；
- 若系统不允许自动复制，Token 仍显示在界面上，可点「复制 Token」手动复制。

## 目录结构

```
settings.gradle.kts / build.gradle.kts / gradle.properties
gradle/wrapper/gradle-wrapper.properties
app/
  build.gradle.kts
  proguard-rules.pro
  src/main/AndroidManifest.xml
  src/main/kotlin/qeruiop/dsh/token/
    MainActivity.kt       主界面：选仓库 + “下一个”
    PermissionActivity.kt 权限选择界面：归类 + 中文按钮 + 生成 Token
    SettingsActivity.kt   设置界面：填凭据 / 选私钥文件 / 保存并探测
    PermissionCatalog.kt  权限归类目录 + 中文按钮名
    CredentialStore.kt    凭据持久化（SharedPreferences，含权限选择与探测结果）
    GitHubApi.kt          App JWT → Installation Token / 仓库列表 / 探测权限
    Http.kt               HttpURLConnection 版 HTTP 客户端
    Jwt.kt                RS256 JWT（手写）
    Pem.kt                PEM 私钥解析（PKCS#1 / PKCS#8）
    Json.kt               零依赖 JSON 解析/序列化
    Presets.kt            权限预设表与合法权限名
    DiffMatch.kt          权限名模糊匹配
  src/main/res/           布局与字符串资源
```

## 云端构建（本项目不在本机编译）

前提：云构建机装好 **JDK 17** 与 **Android SDK（platforms;android-34、build-tools 34.0.0）** 并设好 `ANDROID_SDK_ROOT` / `local.properties`。

生成 Debug APK：

```bash
# 若云端有 gradle（推荐 Gradle 8.7+）
gradle assembleDebug
# 或先补出 wrapper 再构建（仓库未内置 gradle-wrapper.jar 二进制）
gradle wrapper --gradle-version 8.7
./gradlew assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。

Release（未配置签名，如需可直接用 debug 签名或自行添加 signingConfig）：

```bash
gradle assembleRelease
```

### 说明
- `local.properties` 里的 `sdk.dir` 需指向云构建机的 Android SDK 路径（不要提交到仓库）。
- AGP 8.5.2 要求 JDK 17；Kotlin 已设 `jvmTarget = 17`。
- 如需签名发布，在 `app/build.gradle.kts` 增加 `signingConfigs` 并把 keystore 放在云端安全位置。
