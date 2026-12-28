# PICO VibeLab 提交要求与自检（中国大陆）

依据官方文档：[Android Spatial 与 Unity 应用的提交要求（中国大陆）](https://developer-cn.picoxr.com/document/distribute/pico-vibelab-requirements/)

本项目属于 **Android Spatial** 工程，适用云端打包器要求。以下为逐项自检结果。

## 提交方式

| 要求 | 本项目状态 |
|------|-----------|
| 提交 GitHub 仓库地址 + 完整 40 位 commit id | 仓库：`https://github.com/Sggg5/twelve-gauge-roulette`；commit id 用 `git rev-parse HEAD` 获取 |
| 不接受直接上传 APK | ✅ 只提交源码，不上传 APK |
| 一个仓库只放一个应用，工程根目录就是仓库根目录 | ✅ 仓库根目录即 Gradle 根工程 |
| 审核与构建基于锁定的 commit，每次更新需新 commit 并重新审核 | ✅ |

## 工程与产物

| 要求 | 本项目状态 |
|------|-----------|
| 完整 Android Gradle 工程，保持 `gradle/` 原样 | ✅ `gradle/wrapper/gradle-wrapper.jar`、`gradle-wrapper.properties`、`gradle/libs.versions.toml` 均已提交 |
| 只有一个 Application module；产物为 APK，不支持 AAB / Split APK | ✅ 仅 `:app`，`assembleRelease` 产出唯一 `app-release-unsigned.apk` |
| `gradle.properties` 不指定 `org.gradle.java.home` | ✅ 未指定 |
| 根目录执行 `./gradlew assembleRelease` 能产出唯一 release APK | ✅ 已本地验证通过 |
| 依赖均来自公开 Maven 仓库，不使用 `mavenLocal()`、私有凭据或内网源 | ✅ `google()`、`mavenCentral()`、`https://artifact.bytedance.com/repository/Volcengine` |
| 构建过程不调用 Node 等其他工具 | ✅ 纯 Gradle + Kotlin 编译 |
| 不提交 `local.properties`、密钥、token、部署私钥 | ✅ `.gitignore` 已排除 `local.properties`、`.artifacts/`、`.workbuddy/`、`reference/`、`*.miora` |
| APK 由 VibeLab 统一签名，脚本不配置 release 签名 | ✅ release 构建为 unsigned，未配置 `signingConfig` |

## Android Spatial 技术口径

| 项目 | 要求 | 本项目 |
|------|------|--------|
| Gradle wrapper | 8.13 | ✅ `gradle-8.13-bin.zip` |
| AGP | 8.13.x | ✅ `8.13.2` |
| compileSdk / targetSdk | 35 或 36 | ✅ `35 / 35` |
| minSdk | 不高于 35 | ✅ `35` |
| 云端 JDK | 17，Java/Kotlin 目标版本与 toolchain 不高于 17 | ✅ Java 11 / JVM target 11 |
| ndkVersion | 推荐不声明或 `27.2.12479018` | ✅ 未声明 |
| PICO Spatial SDK 来源 | `https://artifact.bytedance.com/repository/Volcengine` | ✅ `BOM 6.3.4` |
| 包名 | 不能沿用模板默认值或与其他应用相同 | ✅ `com.atian.gaugeroulette` |

## 应用图标

模板默认图标不可用于发布，本项目已生成专属《十二号轮盘》图标：

- **设计**：暗黑手绘恐怖插画风（对标《恶魔轮盘》气质）——高礼帽恶魔庄家面具、巨大黑洞眼窝、咧到耳根的锯齿尖牙与血泪、叼着的香烟、横置泵动霰弹枪与苍白双手、血污脏黄牌桌，右上角血印「12」；粗墨线、排线、划痕与胶片颗粒质感。背景层为破败俱乐部与牌桌，前景层为恶魔与枪械主体，3D 分层时产生景深视差。
- **应用内资源**（已提交到仓库）：
  - `app/src/main/res/mipmap-xxxhdpi/ic_spatial_launcher.png`（1024×1024 圆形回退图标）
  - `app/src/main/res/drawable/icon_3d_layer_0.png`、`icon_3d_layer_1.png`（两层 3D 分层图）
  - `app/src/main/res/drawable/icon_3d_sdf_0.png`、`icon_3d_sdf_1.png`（对应 SDF 景深图）
  - `app/src/main/res/values/drawables_3d.xml`（`icon_3d_list` / `icon_sdf_list`）
  - `app/src/main/res/drawable/ic_launcher_foreground.png`（Android 自适应图标前景）
  - `app/src/main/AndroidManifest.xml` 引用 `android:icon`、`android:roundIcon`、`icon.3d.list`、`icon.sdf.list`
- **VibeLab 发布图标**：`assets/icon.png`（1024×1024 PNG，约 1.6 MB，≤4 MB），属于本地发布工作区，按 VibeLab CLI 规范在 `.gitignore` 中排除，不进入 Git 索引。

## 本地复验命令

```bash
export JAVA_HOME="<JDK 17 路径>"
./gradlew :app:testDebugUnitTest assembleRelease --console=plain
git rev-parse HEAD
```
