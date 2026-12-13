#!/usr/bin/env bash
# Regenerates the baseline and startup profiles (app/src/release/generated/baselineProfiles).
# Rules match exact method signatures, so regenerate before a release and commit the result.
# Usage: scripts/baseline-profile.sh   (requires a running emulator; installs the release package there)
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
# The generator installs com.praveenpuglia.cleansms itself; never let that replace the Play build on a phone
[[ $ANDROID_SERIAL == emulator-* ]] || { echo "Run on an emulator, not $ANDROID_SERIAL"; exit 1; }

# Give the journeys threads to open: seed through the debug build, which shares the SMS provider
D=com.praveenpuglia.cleansms.debug
./gradlew -q installDebug
adb shell cmd role add-role-holder android.app.role.SMS $D 0
adb shell pm grant $D android.permission.READ_CONTACTS
adb shell pm grant $D android.permission.WRITE_CONTACTS
adb logcat -c
# -f 0x20: a fresh install is in the stopped state, which drops broadcasts otherwise
adb shell am broadcast -f 0x20 -p $D -a com.praveenpuglia.cleansms.DEBUG_SEED >/dev/null
timeout 60 sh -c 'until adb logcat -d -s DebugSeedReceiver | grep -q "Seeded "; do sleep 1; done' || echo "Seed not confirmed; generating anyway"

./gradlew :app:generateBaselineProfile
git status --short app/src/release/generated
