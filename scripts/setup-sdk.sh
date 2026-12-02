#!/usr/bin/env bash
# Sets up an Android SDK outside the repo and points local.properties at it.
#
# Usage: scripts/setup-sdk.sh [SDK_DIR]        (default: $ANDROID_SDK_ROOT or /opt/android-sdk)
#
# Strategy
#   1. Normal machines / networks that can reach dl.google.com:
#        download Google's command-line tools and install platform android-36 + build-tools with sdkmanager.
#   2. Restricted sandboxes (this is what the CCR container looked like on 2026-10-20):
#        dl.google.com answers 403 to CONNECT and maven.google.com only *redirects* to dl.google.com, so
#        sdkmanager and the Google Maven repository (AGP, androidx, Compose, Room, Maps SDK ...) are unreachable.
#        What IS reachable: raw.githubusercontent.com. Reginer/aosp-android-jar publishes an android.jar built
#        from android-16.0.0_r2 (API 36). It is enough to *compile against* the platform API but it is NOT a
#        complete SDK (no build-tools, no aapt2, no core-for-system-modules.jar), and AGP itself still has to
#        come from Google Maven. So in that environment `./gradlew assembleDebug` cannot succeed; use
#        `./gradlew -p tools/jvm-check test` to verify the pure-Kotlin logic instead (see README).
set -euo pipefail

SDK_DIR="${1:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
API=36
BUILD_TOOLS=36.0.0
CMDLINE_TOOLS_ZIP=commandlinetools-linux-11076708_latest.zip

mkdir -p "$SDK_DIR"

reachable() { curl -sS -o /dev/null -m 15 -I -f "$1" 2>/dev/null; }

if reachable "https://dl.google.com/android/repository/repository2-3.xml"; then
  echo "dl.google.com reachable: installing the official SDK packages"
  if [ ! -x "$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" ]; then
    tmp="$(mktemp -d)"
    curl -fsSL -o "$tmp/cmdline.zip" "https://dl.google.com/android/repository/$CMDLINE_TOOLS_ZIP"
    unzip -q "$tmp/cmdline.zip" -d "$tmp"
    mkdir -p "$SDK_DIR/cmdline-tools"
    mv "$tmp/cmdline-tools" "$SDK_DIR/cmdline-tools/latest"
    rm -rf "$tmp"
  fi
  yes | "$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK_DIR" --licenses >/dev/null || true
  "$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK_DIR" \
    "platform-tools" "platforms;android-$API" "build-tools;$BUILD_TOOLS"
else
  echo "dl.google.com NOT reachable: falling back to a bare android.jar (compile-only, see header)"
  dest="$SDK_DIR/platforms/android-$API"
  mkdir -p "$dest"
  if [ ! -s "$dest/android.jar" ]; then
    curl -fsSL -o "$dest/android.jar" \
      "https://raw.githubusercontent.com/Reginer/aosp-android-jar/main/android-$API/android.jar"
  fi
  cat > "$dest/source.properties" <<PROPS
Pkg.Desc=Android SDK Platform $API (android.jar from Reginer/aosp-android-jar, android-16.0.0_r2)
Pkg.UserSrc=false
Platform.Version=16
Platform.CodeName=
Pkg.Revision=1
AndroidVersion.ApiLevel=$API
Layoutlib.Api=15
Layoutlib.Revision=1
Platform.MinToolsRev=22
PROPS
  echo "WARNING: this is not a full SDK: assembleDebug still needs Google Maven + build-tools."
fi

# local.properties is git-ignored; keep existing keys, replace/add sdk.dir.
LP="$REPO_ROOT/local.properties"
touch "$LP"
if grep -q '^sdk.dir=' "$LP"; then
  sed -i "s#^sdk.dir=.*#sdk.dir=$SDK_DIR#" "$LP"
else
  echo "sdk.dir=$SDK_DIR" >> "$LP"
fi
echo "sdk.dir=$SDK_DIR written to $LP"
