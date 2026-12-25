#!/bin/bash
# The unit tests on an Android 4.4 device or emulator (ANDROID_SERIAL picks one), over the KitKat APK's own classes.
# Run after every new feature. NetTest and NetSafetyTest need the JDK's HTTP server and are skipped there.
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
JAR="$SDK/platforms/android-36/android.jar"
BT="$SDK/build-tools/36.1.0" # app/build.sh's
D8="$BT/d8"
SEP=:
if [ -f "$BT/d8.bat" ]; then D8="$BT/d8.bat" SEP=';'; fi

KITKAT=1 bash app/build.sh
out=app/build/device-test
mkdir -p "$out/tc"
libs=(tools/lib/cronet-kitkat/jars/*.jar tools/lib/conscrypt/conscrypt.jar tools/lib/okhttp-*.jar tools/lib/okio-*.jar)
cp=$(printf "%s$SEP" app/build/classes "$JAR" "${libs[@]}" tools/lib/json-*.jar)
javac -nowarn -encoding UTF-8 --release 21 -cp "$cp" -d "$out/tc" app/test/local/lampanative/*.java tools/DeviceTests.java
jar cf "$out/tc.jar" -C "$out/tc" .
jar cf "$out/ac.jar" -C app/build/classes .
"$D8" --min-api 19 --force-enable-assertions --lib "$JAR" --desugared-lib tools/lib/desugar/desugar.json \
    --desugared-lib-pg-conf-output "$out/l8.pro" --output "$out/t-app.jar" "$out/ac.jar" "$out/tc.jar" "${libs[@]}" >"$out/d8.log" 2>&1 \
    || { cat "$out/d8.log"; exit 1; }
java -cp "$BT/lib/d8.jar" com.android.tools.r8.L8 --min-api 19 --desugared-lib tools/lib/desugar/desugar.json --lib "$JAR" \
    --pg-conf "$out/l8.pro" --output "$out/t-l8.jar" tools/lib/desugar/desugar_jdk_libs_nio.jar \
    tools/lib/desugar/desugar_jdk_libs_configuration_nio.jar

# MSYS_NO_PATHCONV: Git Bash would turn the device's paths into Windows ones
dir=/data/local/tmp
for f in "$out/t-app.jar" "$out/t-l8.jar"; do MSYS_NO_PATHCONV=1 adb push "$f" "$dir/${f##*/}" >/dev/null; done
MSYS_NO_PATHCONV=1 adb shell mkdir -p $dir/app/test/local/lampanative
MSYS_NO_PATHCONV=1 adb push app/test/local/lampanative/placing.json $dir/app/test/local/lampanative/placing.json >/dev/null
names=$(cd "$out/tc" && find local -name '*Test.class' ! -name NetTest.class ! -name NetSafetyTest.class | sort | sed 's/\.class$//; s#/#.#g' | tr '\n' ' ')
MSYS_NO_PATHCONV=1 adb shell "cd $dir && dalvikvm -Xmx256m -cp $dir/t-app.jar:$dir/t-l8.jar DeviceTests $names" | tee "$out/out.txt"
grep -q ' tests, 0 failed' "$out/out.txt"
