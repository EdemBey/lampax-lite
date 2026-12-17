#!/bin/bash
# Conscrypt 2.5.3 for the KitKat APK (app/build.sh KITKAT=1): Android 4.4's own TLS has 1.2 switched off and no AES-GCM
# cipher, so GitHub (updates), Kodik, kinohub and CDNVideoHub refuse it. This is Google's TLS (BoringSSL) for old
# Androids. Maven Central, pinned by checksum, into tools/lib/conscrypt (git-ignored): conscrypt.jar and jni/<abi>/.
# Called by app/build.sh; does nothing when it is already there. Later than 2.5 needs Android 5.
set -euo pipefail
cd "$(dirname "$0")/.."
V=2.5.3
OUT=tools/lib/conscrypt
[ -f "$OUT/$V" ] && exit 0
mkdir -p "$OUT"
curl -sSfL --retry 3 -o "$OUT/conscrypt.aar" "https://repo1.maven.org/maven2/org/conscrypt/conscrypt-android/$V/conscrypt-android-$V.aar"
echo "551ae4e301c571760d1791e647db6ed1dcb10d34dcae7aa12b67f220f2ce98d1  $OUT/conscrypt.aar" | shasum -a 256 -c --quiet
unzip -qo "$OUT/conscrypt.aar" classes.jar -d "$OUT"
mv "$OUT/classes.jar" "$OUT/conscrypt.jar"
# Android 4.4 is 32-bit only: ARM, and x86 for Intel tablets and the emulator.
unzip -qo "$OUT/conscrypt.aar" 'jni/armeabi-v7a/*' 'jni/x86/*' -d "$OUT"
touch "$OUT/$V"
