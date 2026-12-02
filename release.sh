#!/usr/bin/env bash
# Kullanım: ./release.sh v1.0.0   (önce ./build-all.sh çalışmış olmalı, gh kurulu ve giriş yapılmış olmalı)
set -e
[ -n "$JUBATUS_KEYSTORE" ] || { echo "Yayın için JUBATUS_KEYSTORE gerekli (debug APK yayınlanmaz)"; exit 1; }
V="${1:?sürüm ver, örn: ./release.sh v1.0.0}"
rm -rf dist/release && mkdir -p dist/release
cp dist/JubatusRemote.apk dist/release/JubatusRemote.apk
cp "$(ls -t dist/jubatus-remote_*.deb | head -1)" dist/release/jubatus-remote_amd64.deb
cp dist/JubatusRemote-x86_64.AppImage dist/release/JubatusRemote-x86_64.AppImage
(cd dist/release && sha256sum * > SHA256SUMS.txt)
gh release create "$V" dist/release/* --title "Jubatus Remote $V" \
  --notes "Android: JubatusRemote.apk • Debian/Ubuntu: jubatus-remote_amd64.deb • Diğer Linux: AppImage. Lisans: GPL-3.0-or-later."
