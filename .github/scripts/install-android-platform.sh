#!/bin/sh
# Installs the Android platform that gradle/libs.versions.toml's compileSdk needs into the runner's SDK, and prints
# the path of its android.jar. Newer platforms are named "android-37.0" or "android-36.1", so look the name up.
set -e
API=$(grep -E '^compileSdk' gradle/libs.versions.toml | grep -oE '[0-9]+')
SDKM=$(ls "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager | sort -V | tail -n 1)
yes | "$SDKM" --licenses > /dev/null 2>&1 || true
PKG=""
for ch in 0 1 3; do
    PKG=$("$SDKM" --list --channel=$ch 2>/dev/null | grep -oE "platforms;android-$API(\.[0-9]+)?([^0-9.a-zA-Z-]|$)" | tr -d ' |' | sort -uV | tail -n 1)
    [ -n "$PKG" ] && break
done
if [ -z "$PKG" ]; then echo "No SDK platform for API $API" >&2; "$SDKM" --list 2>/dev/null | grep 'platforms;' >&2; exit 1; fi
echo "Installing $PKG (channel $ch)" >&2
"$SDKM" --install --channel=$ch "$PKG" > /dev/null
JAR=$(ls -d "$ANDROID_HOME"/platforms/android-$API*/android.jar | sort -V | tail -n 1)
echo "$JAR"
