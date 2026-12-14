#!/usr/bin/env bash
# Regenerates the baseline and startup profiles (app/src/release/generated/baselineProfiles).
# Rules match exact method signatures, so regenerate before a release and commit the result
# (the Release workflow also regenerates them on its own emulator).
# Usage: scripts/baseline-profile.sh               regenerate
#        scripts/baseline-profile.sh --benchmark   measure cold start without vs with the profile
# Requires a running emulator; installs the release package there.
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
# The generator installs com.praveenpuglia.cleansms itself; never let that replace the Play build on a phone
[[ $ANDROID_SERIAL == emulator-* ]] || { echo "Run on an emulator, not $ANDROID_SERIAL"; exit 1; }
OUT=app/src/release/generated/baselineProfiles
PKG=com.praveenpuglia.cleansms.baselineprofile

# Give the journeys threads to open: seed through the debug build, which shares the SMS provider
D=com.praveenpuglia.cleansms.debug
./gradlew -q installDebug
adb shell cmd role add-role-holder android.app.role.SMS $D 0
adb shell pm grant $D android.permission.READ_CONTACTS
adb shell pm grant $D android.permission.WRITE_CONTACTS
adb logcat -c
# -f 0x20: a fresh install is in the stopped state, which drops broadcasts otherwise
adb shell am broadcast -f 0x20 -p $D -a com.praveenpuglia.cleansms.DEBUG_SEED >/dev/null
timeout 60 sh -c 'until adb logcat -d -s DebugSeedReceiver | grep -q "Seeded "; do sleep 1; done' || echo "Seed not confirmed; continuing anyway"

if [[ ${1:-} == --benchmark ]]; then
  # Emulator timings are only indicative; compare the two runs against each other
  ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=Macrobenchmark \
    -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR \
    -Pandroid.testInstrumentationRunnerArguments.class=$PKG.StartupBenchmark
  find baselineprofile/build/outputs/connected_android_test_additional_output/benchmarkRelease -name '*benchmarkData.json' \
    -exec python3 -c '
import json, sys
for b in json.load(open(sys.argv[1]))["benchmarks"]:
    m = b["metrics"]["timeToInitialDisplayMs"]
    print("%s: median %.0f ms, min %.0f ms, max %.0f ms" % (b["name"], m["median"], m["minimum"], m["maximum"]))
' {} \;
  exit
fi

# Only the generator: the benchmark class would also run, skipping itself as an assumption failure
./gradlew :app:generateBaselineProfile -Pandroid.testInstrumentationRunnerArguments.class=$PKG.BaselineProfileGenerator
# A run that collects nothing leaves no rules; never ship (or commit) that in place of the last good profile
if [[ ! -s $OUT/baseline-prof.txt || ! -s $OUT/startup-prof.txt ]]; then
  git checkout -- "$OUT" 2>/dev/null || true
  echo "No profile rules were generated"
  exit 1
fi
git status --short "$OUT"
