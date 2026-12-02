#!/usr/bin/env bash
set -euo pipefail

# Installs JDK 11, Gradle 7.6.4, and Android SDK (API 30)
# Run on Linux or macOS, then build the Lewear Companion APK with: gradle assembleDebug

SDK_ROOT="${ANDROID_HOME:-$HOME/Android/Sdk}"
mkdir -p "$SDK_ROOT/cmdline-tools"

echo "==> Installing OpenJDK 11 & Gradle 7.6.4..."
if command -v apt-get >/dev/null 2>&1; then
  sudo apt-get update && sudo apt-get install -y openjdk-11-jdk unzip curl
elif command -v brew >/dev/null 2>&1; then
  brew install openjdk@11 gradle
fi

echo "==> Installing Android SDK Command-Line Tools into $SDK_ROOT..."
CMDLINE_ZIP="/tmp/commandlinetools.zip"
curl -fsSL "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" -o "$CMDLINE_ZIP"
unzip -qo "$CMDLINE_ZIP" -d "$SDK_ROOT/cmdline-tools"
rm -rf "$SDK_ROOT/cmdline-tools/latest"
mv "$SDK_ROOT/cmdline-tools/cmdline-tools" "$SDK_ROOT/cmdline-tools/latest"

export ANDROID_HOME="$SDK_ROOT"
export PATH="$SDK_ROOT/cmdline-tools/latest/bin:$SDK_ROOT/platform-tools:$PATH"

yes | sdkmanager --licenses >/dev/null || true
sdkmanager "platform-tools" "platforms;android-30" "build-tools;30.0.3"

echo "sdk.dir=$SDK_ROOT" > local.properties
echo "==> Toolchain ready for Android API 30 (Gradle 7.6.4 / AGP 7.4.2 / JDK 11)!"
