#!/usr/bin/env bash
# Builds the release APK and signs it with key rotation, so phones that still have an
# old test-key build (v1.0 / v1.1) can UPDATE to it and keep their data and playlists.
#
# Needs (kept OUT of git):
#   keystore.properties            storeFile, storePassword, keyAlias, keyPassword  (Pixel Pluse key)
#   quran-player-key-lineage.bin   proof that the old test key hands over to the Pixel Pluse key
#   old-test-key.keystore          the old test key (store/key password: android)
# Point to them with QP_KEYSTORE_PROPS, QP_LINEAGE and QP_OLD_KEY, or place them in this folder.
set -euo pipefail
cd "$(dirname "$0")"
PROPS="${QP_KEYSTORE_PROPS:-keystore.properties}"
LINEAGE="${QP_LINEAGE:-quran-player-key-lineage.bin}"
OLD_KEY="${QP_OLD_KEY:-old-test-key.keystore}"
prop() { grep "^$1=" "$PROPS" | cut -d= -f2-; }
BT="$(ls -d "${ANDROID_HOME:?set ANDROID_HOME}"/build-tools/* | sort -V | tail -1)"

QP_KEYSTORE_PROPS="$PROPS" ./gradlew -q assembleRelease bundleRelease
IN=app/build/outputs/apk/release/app-release.apk
OUT=app/build/outputs/apk/release/app-release-rotated.apk
"$BT/apksigner" sign --out "$OUT" --lineage "$LINEAGE" --rotation-min-sdk-version 28 \
  --ks "$OLD_KEY" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android \
  --next-signer --ks "$(prop storeFile)" --ks-key-alias "$(prop keyAlias)" \
  --ks-pass "pass:$(prop storePassword)" --key-pass "pass:$(prop keyPassword)" \
  "$IN"
"$BT/apksigner" verify --print-certs "$OUT" | grep -E "Verified|DN"
echo "Signed: $OUT"
