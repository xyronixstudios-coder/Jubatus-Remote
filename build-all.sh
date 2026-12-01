#!/usr/bin/env bash
set -e
./gradlew :desktop:packageDeb :desktop:createDistributable :android:assembleDebug
mkdir -p dist
cp desktop/build/compose/binaries/main/deb/*.deb dist/
cp android/build/outputs/apk/debug/android-debug.apk dist/JubatusRemote.apk
./make-appimage.sh
echo "Çıktılar: dist/"
