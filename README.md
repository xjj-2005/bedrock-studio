# 基岩工坊 · 发布仓库

作者：羊枯

这里放 **APK 安装包**、**版本信息**，以及一份 **安卓外壳源码备份**。应用本体是一个单文件 HTML，跑在 WebView 里。

## 下载最新版

右侧 Releases → 最新一版 → Assets 里点 `基岩工坊-x.y.z.apk`。

## 目录

| 路径 | 内容 |
|---|---|
| `source/` | 安卓外壳源码（Java、清单、构建脚本、资源），**不含签名证书**，详见 `source/README.md` |
| `docs/发版与升级说明.md` | 升级机制、发版 5 步、踩过的坑、丢了东西怎么救 |
| `version.json` | 给外部工具用的当前版本信息 |

## 发新版本

1. 用同一把 `yangku.jks` 重新打包（`AndroidManifest.xml` 的 `versionCode` 必须比上一版大，否则覆盖安装失败）
2. Releases → Draft a new release → Tag 填 `v2.10.0` → 把 apk 拖进去，文件名保持 `基岩工坊-2.10.0.apk` → Publish
3. 下载链接形状固定为：

   `https://github.com/yangku-dev/bedrock-studio/releases/download/v2.10.0/基岩工坊-2.10.0.apk`

4. 把链接写进应用页面头部的 `<meta name="app-apk">`，并把 `<meta name="app-version">` 改成新版本号，重新发布页面

之后装了旧版的用户，下次打开 App 会自动弹升级提示。

完整流程和踩坑记录见 `docs/发版与升级说明.md`。

## 三条硬规则

- **证书不能换**：换签名 = 老用户只能卸载重装，本地保存的资源全丢。
- **versionCode 只能加**：保持不变或变小都装不上。
- **私钥不进仓库**：`yangku.jks` 永远不提交，泄露等于别人能用你的名义发假更新。

## version.json

给外部工具/自定义检查用的版本信息，字段：`versionName` / `versionCode` / `apkUrl` / `notes`。
