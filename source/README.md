# 基岩工坊 · 源码备份（2.9.27）

作者：羊枯

这个目录是安卓外壳的源码备份，用途只有一个：**换电脑、换环境、误删之后能在这里把工程捞回来重新打包**。

## 目录内容

- `src/com/yangku/bedrock/MainActivity.java` — 主界面 + 应用内更新（读线上 meta → 原生弹窗 → 下载 → 校验 → 拉起系统安装器）
- `src/com/yangku/bedrock/ApkProvider.java` — `content://` 提供者，把缓存里的更新包交给系统安装器，必须是顶层类
- `AndroidManifest.xml` — 版本号、权限、组件
- `res/` — 图标在本地（二进制没法走文本接口），这里只有 `values/strings.xml` 和 `values/styles.xml`
- `build.sh` — 一键打包（aapt2 → javac → d8 → zipalign → apksigner）

## 不在这里的东西

- **`yangku.jks` 签名证书：故意不放**。私钥进公开仓库等于别人可以伪造「基岩工坊」的更新覆盖真用户。
- **`assets/app.html`（约 594KB 单文件页面）：太大没法走文本接口**。恢复办法二选一：
  1. `unzip 基岩工坊-v2.9.27.apk assets/app.html` —— APK 里就是完整页面，一定能捞回来；
  2. 打开线上页面 `https://4mnvj6cd3cr5x.doubao.link/app/app_17kdawt8mf7` 另存为。

## 怎么打包

```bash
# 1) 装工具链：JDK 17、Android SDK 34（build-tools 34.0.0 + platforms/android-34）
export JAVA_HOME=/path/to/jdk17
export BT=/path/to/sdk/build-tools/34.0.0
export AJ=/path/to/sdk/platforms/android-34/android.jar

# 2) 设置签名口令（证书从本地私有备份取回，勿提交）
export KS_PASS='你的签名口令'

# 3) 补回图标与页面，再打包
#    把 res/mipmap-* 的 ic_launcher.png、assets/app.html 放回对应位置
bash build.sh
```

成功标志：最后打印 `SIGN_OK`，生成 `基岩工坊.apk`。

## 三条硬规则

1. **证书不能换**。证书 SHA-256 应为 `fcaeab8770c982e9b721ef86266a0667bf542b7fbacbcb64a21be201b6ad27ff`，换签名 = 老用户只能卸载重装，本地资源全丢。
2. **versionCode 只能加**。manifest 的 `versionCode`（2.9.27 是 28）每版 +1，内部 `VERSION_CODE`（2.9.27 是 20927）按「主×10000+次×100+修订」递增。两套号码不互相比较。
3. **清单里的组件必须是顶层类**。写成内部类，App 一启动就崩。
