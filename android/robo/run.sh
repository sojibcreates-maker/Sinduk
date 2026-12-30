#!/bin/bash
# Robolectric screenshots of the real app (native graphics). Runs an x86_64 JDK under qemu (sandbox is aarch64).
# Needs ./build.sh first (uses /tmp/sinduk-build/{base.apk,cls}).
set -e
H=$(cd "$(dirname "$0")/.." && pwd); A=/workspace/work/android; D=/workspace/work/sinduk-deps; R=$A/robo
J=$(ls -d $A/jdk-17*)/bin; B=$H/build/apk; T=$H/build/robo; rm -rf $T; mkdir -p $T/cls $T/res/com/android/tools
cat > $T/res/com/android/tools/test_config.properties <<P
android_merged_manifest=$H/src/main/AndroidManifest.xml
android_resource_apk=$B/base.apk
android_merged_assets=$H/src/main/assets
android_custom_package=com.sojib.sinduk
P
LIBS=$D/sevenzipjbinding-16.02-2.01.jar:$D/sevenzipjbinding-all-platforms-16.02-2.01.jar:$D/commons-compress-1.24.0.jar:$D/xz-1.10.jar:$D/zip4j-2.11.5.jar:$D/zstd-jni-1.5.6-3.jar
CP=$(cat $R/cp2.txt | tr '\n' ':')$B/cls:$LIBS:$T/res
$J/javac -nowarn -encoding UTF-8 -cp $CP:$A/plat/android-34/android.jar -d $T/cls $H/robo/com/sojib/sinduk/*.java
RUN() { M=$1; qemu-x86_64 -L /usr/x86_64-linux-gnu $R/jdk64/bin/java -Xmx2g -Djava.io.tmpdir=$H/build/tmp -Drobolectric.offline=true -Drobolectric.dependency.dir=$R/dep -Dshots=${SHOTS:-$H/build/shots} -Dapk=$(ls $B/Sinduk-Android-v*.apk | head -1) -Dfile.encoding=UTF-8 -cp $CP:$T/cls com.sojib.sinduk.Only com.sojib.sinduk.UiTest $M; }
mkdir -p $H/build/tmp; cd $T
for M in ${METHODS:-screens jobs jobsV11 v11Light v11Dark v11Bangla}; do echo "== $M"; RUN $M || FAILED="$FAILED $M"; done
echo "robo done; failed:${FAILED:- none}"
