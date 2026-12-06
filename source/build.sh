#!/bin/bash
# 基岩工坊 · Android 打包脚本
# 用法：在工程根目录执行 bash build.sh
# 需先准备：JDK17、Android SDK 34（build-tools 34.0.0 + platforms/android-34）
# 需先设置：KS_PASS（签名口令），证书 yangku.jks 放本目录，来源见 README
set -e

HERE=$(cd "$(dirname "$0")" && pwd)
cd "$HERE"

: "${JAVA_HOME:?请设置 JAVA_HOME 指向 JDK17}"
: "${KS_PASS:?请设置 KS_PASS 为签名口令}"
BT="${BT:?请设置 BT 指向 build-tools/34.0.0}"
AJ="${AJ:?请设置 AJ 指向 platforms/android-34/android.jar}"
export PATH="$JAVA_HOME/bin:$PATH"

# 若与页面文件同处一个项目目录，自动把最新页面同步进 assets
if [ -f "$HERE/../基岩工坊.html" ]; then
  cp "$HERE/../基岩工坊.html" "$HERE/assets/app.html"
  echo "[sync] assets/app.html <- ../基岩工坊.html"
fi

rm -rf gen classes dexout base.apk aligned.apk res.zip
"$BT/aapt2" compile --dir res -o res.zip
"$BT/aapt2" link -o base.apk -I "$AJ" --manifest AndroidManifest.xml -R res.zip -A assets \
  --min-sdk-version 24 --target-sdk-version 34 --java gen --auto-add-overlay
mkdir -p classes
"$JAVA_HOME/bin/javac" -source 8 -target 8 -bootclasspath "$AJ" -d classes \
  $(find src gen -name "*.java") -nowarn
mkdir -p dexout
"$BT/d8" --lib "$AJ" --min-api 24 --output dexout $(find classes -name "*.class")
(cd dexout && zip -q ../base.apk classes.dex)
"$BT/zipalign" -p -f 4 base.apk aligned.apk
"$BT/apksigner" sign --ks yangku.jks --ks-pass env:KS_PASS --key-pass env:KS_PASS \
  --v1-signing-enabled true --v2-signing-enabled true --out 基岩工坊.apk aligned.apk
"$BT/apksigner" verify 基岩工坊.apk && echo SIGN_OK
ls -lh 基岩工坊.apk
