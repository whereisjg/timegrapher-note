#!/bin/sh
# run.sh [test]   opens the app without a phone, inside Robolectric (Android's own code for text, drawing, permissions, alarms, files).
#   run.sh             everything, about 3 minutes
#   run.sh Screens     every screen as a picture (also: Flow = permissions, alarms, files, microphone; Versions = Android 7 to 16)
#   LANGS=en,ja WAV=recording.wav run.sh Store     pictures for Google Play; without WAV the watch on them is made up
# Pictures: app/build/screens. The project itself knows nothing of this (all of it comes from init.gradle), so Android Studio loads no test libraries.
set -e
cd "$(dirname "$0")/../.."; R=$PWD; export ANDROID_HOME=${ANDROID_HOME:-$HOME/android-sdk}
[ -d "$ANDROID_HOME/platforms/android-36" ] || {   # first time: the Android SDK
  echo "Android SDK -> $ANDROID_HOME"; T=$(mktemp -d); curl -fsSL --retry 6 -o "$T/t.zip" https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
  mkdir -p "$ANDROID_HOME/cmdline-tools"; unzip -q "$T/t.zip" -d "$T"; rm -rf "$ANDROID_HOME/cmdline-tools/latest"; mv "$T/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"; rm -rf "$T"
  yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-36" "build-tools;35.0.0" > /dev/null; }
exec "${GRADLE:-gradle}" --console=plain -I tools/screens/init.gradle -Pscreens="$R/tools/screens" :app:testDebugUnitTest --tests "app.tgnote.timegrapher.screens.${1:-*}*"
