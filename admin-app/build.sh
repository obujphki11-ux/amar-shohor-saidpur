#!/bin/bash
set -e
export PATH=~/workspace/tools/jdk-17.0.20.1+1/bin:$PATH
APP=~/workspace/your_files/saidpur-admin-app
SRC=$APP/app-project/app/src/main
MB=$APP/manual-build
SDK=~/workspace/android-sdk
BT=$SDK/build-tools/34.0.0
AJAR=$SDK/platforms/android-34/android.jar
KS=$MB/debug.keystore
cd "$MB"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US"
fi
echo "== 1. aapt2 compile =="
rm -rf compiled && mkdir -p compiled
$BT/aapt2 compile --dir $SRC/res -o compiled/
echo "== 2. aapt2 link =="
rm -f base.apk; rm -rf gen && mkdir -p gen
$BT/aapt2 link -o base.apk -I $AJAR --manifest $SRC/AndroidManifest.xml --java gen/ compiled/*.flat
echo "== 3. javac =="
rm -rf classes && mkdir -p classes
find $SRC/java gen -name "*.java" > sources.txt
javac -encoding UTF-8 -source 17 -target 17 -nowarn -cp $AJAR -d classes/ @sources.txt
echo "== 4. d8 =="
rm -rf dex && mkdir -p dex
cd classes && jar cf ../app-classes.jar com && cd ..
$BT/d8 --min-api 26 --output dex/ app-classes.jar
echo "== 5. dex at APK root + zipalign =="
rm -f unaligned.apk aligned.apk
cp base.apk unaligned.apk
cd dex && $BT/aapt add ../unaligned.apk classes.dex && cd ..
$BT/zipalign -f 4 unaligned.apk aligned.apk
echo "== 6. apksigner =="
rm -f $APP/saidpur-admin-app.apk
$BT/apksigner sign --ks $KS --ks-pass pass:android --key-pass pass:android \
  --out $APP/saidpur-admin-app.apk aligned.apk
echo "== 7. verify =="
$BT/apksigner verify --print-certs $APP/saidpur-admin-app.apk | head -3
$BT/aapt2 dump badging $APP/saidpur-admin-app.apk | grep -E "package:|sdkVersion|targetSdkVersion|application-label:"
unzip -t $APP/saidpur-admin-app.apk | tail -1
unzip -l $APP/saidpur-admin-app.apk
ls -l $APP/saidpur-admin-app.apk
echo "BUILD OK"
