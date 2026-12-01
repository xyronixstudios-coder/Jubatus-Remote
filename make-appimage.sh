#!/usr/bin/env bash
# appimagetool gerekir: https://github.com/AppImage/appimagetool/releases
set -e
SRC=desktop/build/compose/binaries/main/app/jubatus-remote
rm -rf AppDir && mkdir -p AppDir/usr
cp -r "$SRC" AppDir/usr/jubatus-remote
cp jubatus-remote-logo.png AppDir/jubatus-remote.png
cat > AppDir/jubatus-remote.desktop <<D
[Desktop Entry]
Type=Application
Name=Jubatus Remote
Exec=jubatus-remote
Icon=jubatus-remote
Categories=Network;
D
cat > AppDir/AppRun <<'R'
#!/bin/sh
HERE="$(dirname "$(readlink -f "$0")")"
exec "$HERE/usr/jubatus-remote/bin/jubatus-remote" "$@"
R
chmod +x AppDir/AppRun
mkdir -p dist
ARCH=x86_64 appimagetool AppDir dist/JubatusRemote-x86_64.AppImage
