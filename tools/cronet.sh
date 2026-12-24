#!/bin/bash
# Cronet 119 for the "cronet" APK (Android 9 to 13, which have no HttpEngine): the three AARs from Google's Maven,
# pinned by checksum, unpacked into tools/lib/cronet (git-ignored): classes jars in jars/, libcronet in jni/<abi>/.
# Called by tools/check.sh and app/build.sh; does nothing when they are already there. 119 because it needs least
# besides itself: protobuf-javalite (its loader's messages, fetched here too) and androidx's BuildCompat for two API
# checks (app/cronet/androidx/core/os/BuildCompat.java). 141 and later need androidx and more.
# KITKAT=1: 113 into tools/lib/cronet-kitkat, the last whose libcronet is built for Android 4.4, for its two ABIs.
set -euo pipefail
cd "$(dirname "$0")/.."
V=119.6045.31
OUT=tools/lib/cronet
ABI64='jni/arm64-v8a/*' # with 32-bit ARM (the Fire TV Sticks), the two Android TV boxes have
SHA=(127c2e99e6eef43379687c6b080926f7d1c3536ac99b956b92dee5d5db83e6b7
     67bd54efea91e1b454e92c67cce8bae5b2870b56d1f65edcd044f559d953d2c3
     deb86f6461464bd0f055284495b511f3f965066c4db334c9897dd6385586ffd8)
if [ "${KITKAT:-}" = 1 ]; then
    V=113.5672.61
    OUT=tools/lib/cronet-kitkat
    ABI64='jni/x86/*' # no 64-bit Android 4.4; x86 phones and the emulator
    SHA=(fc6a8d0ca726aed43dde4fe1f5a471e42f751bd0a614349fbfe7ab70db185093
         ec8bc91e3bb3ff82d1104e1442a08f42a319100bfb5d76827ec0966f8f3e913c
         6dcb909645b41d724502e1d58ff3fe7d46608c915be7b01fe50a59ddc08912f1)
fi
[ -f "$OUT/$V-2" ] && exit 0
rm -rf "$OUT" && mkdir -p "$OUT/jars" "$OUT/aar"
for a in "cronet-api:${SHA[0]}" "cronet-common:${SHA[1]}" "cronet-embedded:${SHA[2]}"; do
    IFS=: read -r name sha <<<"$a"
    aar="$OUT/aar/$name.aar"
    curl -sSfL --retry 3 -o "$aar" "https://dl.google.com/android/maven2/org/chromium/net/$name/$V/$name-$V.aar"
    echo "$sha  $aar" | shasum -a 256 -c --quiet
    unzip -qo "$aar" classes.jar -d "$OUT/aar/$name"
    mv "$OUT/aar/$name/classes.jar" "$OUT/jars/$name.jar"
done
proto="$OUT/jars/protobuf-javalite.jar" # the version cronet-embedded 119's pom names
curl -sSfL --retry 3 -o "$proto" https://repo1.maven.org/maven2/com/google/protobuf/protobuf-javalite/3.22.3/protobuf-javalite-3.22.3.jar
echo "9d26bebd2607fd0553cedbfc3e4a3d3f06c6e7a207d2b74c87fa6181838ed1bf  $proto" | shasum -a 256 -c --quiet
unzip -qo "$OUT/aar/cronet-embedded.aar" 'jni/armeabi-v7a/*' "$ABI64" -d "$OUT"
rm -rf "$OUT/aar"
touch "$OUT/$V-2" # -2: with protobuf
