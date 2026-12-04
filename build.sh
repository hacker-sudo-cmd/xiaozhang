#!/usr/bin/env bash
# 不依赖 Gradle / Android Studio 的极简构建脚本
set -e

SDK="${SDK:-$HOME/build/sdk}"
JDK="${JDK:-$HOME/build/jdk-17.0.21.1+2}"
BT="$SDK/build-tools/34.0.0"
AJAR="$SDK/platforms/android-34/android.jar"
JAVAC="$JDK/bin/javac"
KEYTOOL="$JDK/bin/keytool"

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "[1/6] 编译资源"
"$BT/aapt2" compile --dir res -o build/res.zip

echo "[2/6] 链接资源 + 生成 R.java"
"$BT/aapt2" link -o build/base.apk \
  -I "$AJAR" \
  --manifest AndroidManifest.xml \
  --java build/gen \
  build/res.zip

echo "[3/6] 编译 Java"
"$JAVAC" -source 11 -target 11 -Xlint:-options -classpath "$AJAR" \
  -d build/classes \
  $(find src -name "*.java") build/gen/com/xiaozhang/R.java

echo "[4/6] 转 dex"
"$BT/d8" --lib "$AJAR" --min-api 24 --output build/dex \
  $(find build/classes -name "*.class")

echo "[5/6] 打包"
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

echo "[6/6] 签名"
if [ ! -f keystore.jks ]; then
  "$KEYTOOL" -genkeypair -keystore keystore.jks -alias xz \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass xiaozhang -keypass xiaozhang -dname "CN=xiaozhang" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks keystore.jks --ks-pass pass:xiaozhang --key-pass pass:xiaozhang \
  --out 小账.apk build/aligned.apk

echo "完成 → $(pwd)/小账.apk"
ls -lh 小账.apk
