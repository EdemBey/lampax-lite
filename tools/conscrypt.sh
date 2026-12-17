#!/bin/bash
# Conscrypt 2.5.3 for the KitKat APK (app/build.sh KITKAT=1): Android 4.4's own TLS has 1.2 switched off and no AES-GCM
# cipher, so GitHub (updates), Kodik, kinohub and CDNVideoHub refuse it. This is Google's TLS (BoringSSL) for old
# Androids. Maven Central, pinned by checksum, into tools/lib/conscrypt (git-ignored): conscrypt.jar and jni/<abi>/.
# Later than 2.5 needs Android 5. With it, cacert.pem: the root certificates Mozilla trusts (curl.se's extract), since
# 4.4's own list of 2013 has no DigiCert G2, USERTrust, Amazon, Google or Let's Encrypt root.
# Called by app/build.sh; does nothing when they are already there.
set -euo pipefail
cd "$(dirname "$0")/.."
V=2.5.3
CA=2026-12-03
OUT=tools/lib/conscrypt
[ -f "$OUT/$V-$CA" ] && exit 0
mkdir -p "$OUT"
curl -sSfL --retry 3 -o "$OUT/conscrypt.aar" "https://repo1.maven.org/maven2/org/conscrypt/conscrypt-android/$V/conscrypt-android-$V.aar"
echo "551ae4e301c571760d1791e647db6ed1dcb10d34dcae7aa12b67f220f2ce98d1  $OUT/conscrypt.aar" | shasum -a 256 -c --quiet
unzip -qo "$OUT/conscrypt.aar" classes.jar -d "$OUT"
mv "$OUT/classes.jar" "$OUT/conscrypt.jar"
# Android 4.4 is 32-bit only: ARM, and x86 for Intel tablets and the emulator.
unzip -qo "$OUT/conscrypt.aar" 'jni/armeabi-v7a/*' 'jni/x86/*' -d "$OUT"
curl -sSfL --retry 3 -o "$OUT/cacert.pem" "https://curl.se/ca/cacert-$CA.pem"
echo "e356a5219f234da64b8589947e3a6f1ed9fc0906358c8d354d804bf3c0ff2f12  $OUT/cacert.pem" | shasum -a 256 -c --quiet
touch "$OUT/$V-$CA"
