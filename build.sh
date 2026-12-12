#!/bin/bash
set -eu
sdk=/workspace/sdk
tools=$sdk/android-15
jar=$sdk/android-35/android.jar
out=$(mktemp -d)
mkdir -p dist
java -jar "$sdk/ecj.jar" -1.8 -proc:none -classpath "$jar" -d "$out" Daily.java Seal.java
"$tools/d8" --min-api 29 --lib "$jar" --output "$out" "$out"/app/liveon/daily/*.class
"$tools/aapt" package -M AndroidManifest.xml -I "$jar" -F "$out/app.apk"
(cd "$out" && zip -q app.apk classes.dex)
"$tools/zipalign" 4 "$out/app.apk" "$out/aligned.apk"
key=$sdk/dev.p12
if [ ! -e "$key" ]; then
  keytool -genkeypair -keystore "$key" -alias liveon -keyalg RSA -keysize 3072 -validity 3650 -dname CN=LiveOn -storepass android
fi
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out dist/LiveOn.apk "$out/aligned.apk"
"$tools/apksigner" verify --verbose dist/LiveOn.apk
