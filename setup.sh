#!/usr/bin/env bash
# Proje klasöründe (logo ile aynı yerde) bir kez çalıştırın.
set -e
LOGO=jubatus-remote-logo.png
[ -f "$LOGO" ] || { echo "logo bulunamadı: $LOGO"; exit 1; }
cp "$LOGO" desktop/src/main/resources/logo.png
cp "$LOGO" android/src/main/res/mipmap-xxhdpi/ic_launcher.png
command -v gradle >/dev/null && [ ! -f gradlew ] && gradle wrapper --gradle-version 8.10.2
echo "Hazır. Sonra: ./build-all.sh"
