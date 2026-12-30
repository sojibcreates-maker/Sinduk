#!/bin/bash
# Builds Sinduk-Android-v<ver>.apk without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Env: A = folder with jdk-17*, armtools/build-tools (aapt2, zipalign), plat/android-34/android.jar, bt/*/lib (apksigner), release.jks
#      D = folder with the dependency jars + extracted 7-Zip-JBinding-4Android AAR (a/)
set -e
H=$(cd "$(dirname "$0")" && pwd)
A=${A:-/workspace/work/android}; D=${D:-/workspace/work/sinduk-deps}
export JAVA_HOME=$(ls -d $A/jdk-17*); export PATH=$JAVA_HOME/bin:$PATH
AAPT2=$A/armtools/build-tools/aapt2; ZA=$A/armtools/build-tools/zipalign
JAR=$A/plat/android-34/android.jar; BT=$(ls -d $A/bt/* | head -1)
VER=$(grep -o 'versionName="[^"]*"' $H/src/main/AndroidManifest.xml | cut -d'"' -f2)
P=$H/src/main; O=${O:-$H/build/apk}
rm -rf $O; mkdir -p $O/gen $O/cls $O/dex $O/lib
LIBS="$D/a/classes.jar:$D/commons-compress-1.24.0.jar:$D/xz-1.10.jar:$D/zip4j-2.11.5.jar:$D/zaar/classes.jar"
$AAPT2 compile --dir $P/res -o $O/res.zip
$AAPT2 link -I $JAR -A $P/assets --manifest $P/AndroidManifest.xml -o $O/base.apk $O/res.zip --java $O/gen --min-sdk-version 24 --target-sdk-version 34
javac -implicit:none -source 8 -target 8 -Xlint:-options -nowarn -encoding UTF-8 -cp $JAR:$LIBS -d $O/cls $(find $P/java $O/gen -name '*.java')
(cd $O/cls && zip -qr ../app.jar .)
java -Xmx3g -cp $A/bt/r8-8.13.25.jar com.android.tools.r8.D8 --release --min-api 24 --lib $JAR --output $O/dex $O/app.jar $(echo $LIBS | tr ':' ' ') 2>&1 | grep -v "^Warning\|^Info\|^  " | head -20 || true
cd $O && cp base.apk unsigned.apk && (cd dex && zip -q ../unsigned.apk classes*.dex)
for abi in arm64-v8a armeabi-v7a x86_64; do mkdir -p lib/$abi && cp $D/a/jni/$abi/*.so $D/zaar/jni/$abi/*.so lib/$abi/; done
zip -q -r unsigned.apk lib
$ZA -f -p 4 unsigned.apk aligned.apk
OUT=Sinduk-Android-v$VER.apk
java -jar $BT/lib/apksigner.jar sign --ks $A/release.jks --ks-pass pass:ndlauncher --key-pass pass:ndlauncher --out $OUT aligned.apk
java -jar $BT/lib/apksigner.jar verify $OUT && ls -la $O/$OUT
