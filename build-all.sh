#!/usr/bin/env bash
set -e
if [ -n "$JUBATUS_KEYSTORE" ]; then
  TASK=:android:assembleRelease; APK=android/build/outputs/apk/release/android-release.apk
else
  echo "UYARI: JUBATUS_KEYSTORE yok, DEBUG APK üretiliyor (yayınlama!)"
  TASK=:android:assembleDebug; APK=android/build/outputs/apk/debug/android-debug.apk
fi
./gradlew :desktop:packageDeb :desktop:createDistributable $TASK
mkdir -p dist
cp desktop/build/compose/binaries/main/deb/*.deb dist/
cp "$APK" dist/JubatusRemote.apk
./make-appimage.sh
echo "Çıktılar: dist/"
