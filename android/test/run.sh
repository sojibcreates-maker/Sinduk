#!/bin/bash
# JVM engine tests. Sandbox is aarch64; the desktop 7-Zip-JBinding natives are x86_64, so the JVM runs under qemu.
set -e
H=$(cd "$(dirname "$0")/.." && pwd); A=/workspace/work/android; D=/workspace/work/sinduk-deps
J=$(ls -d $A/jdk-17*)/bin; O=$H/build/test; rm -rf $O; mkdir -p $O
CP=$D/sevenzipjbinding-16.02-2.01.jar:$D/sevenzipjbinding-all-platforms-16.02-2.01.jar:$D/commons-compress-1.24.0.jar:$D/xz-1.10.jar:$D/zip4j-2.11.5.jar:$D/zstd-jni-1.5.6-3.jar:$D/junit-4.13.2.jar:$D/hamcrest-core-1.3.jar
$J/javac -nowarn -encoding UTF-8 -cp $CP -d $O $H/src/main/java/com/sojib/sinduk/Engine.java $H/src/main/java/com/sojib/sinduk/FileOps.java $H/test/com/sojib/sinduk/EngineTest.java $H/test/com/sojib/sinduk/EngineV11Test.java
qemu-x86_64 -L /usr/x86_64-linux-gnu $A/robo/jdk64/bin/java -Dfixtures=$H/test/fixtures -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 -cp $CP:$O org.junit.runner.JUnitCore ${TESTS:-com.sojib.sinduk.EngineTest com.sojib.sinduk.EngineV11Test}
