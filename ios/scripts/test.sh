#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build
xcrun simctl list -j devices available >build/sims.json
id=$(python3 - <<'PY'
import json
s=[(k,d) for k,v in json.load(open('build/sims.json'))['devices'].items() if 'iOS-26-' in k for d in v if d['name'].startswith('iPhone')]
print(max(s,key=lambda row:(row[0].endswith('26-2'),row[1]['name']=='iPhone 17 Pro',row[0]))[1]['udid'])
PY
)
python3 -c 'import json,sys;print([(k,d["name"]) for k,a in json.load(open("build/sims.json"))["devices"].items() for d in a if d["udid"]==sys.argv[1]])' "$id" | tee build/model.txt
xcrun simctl boot "$id" || true
base=(-project Lanjing.xcodeproj -scheme Lanjing -configuration Debug -sdk iphonesimulator -destination "platform=iOS Simulator,id=$id" -derivedDataPath "$PWD/build/Sim" -parallel-testing-enabled NO)
xcodebuild "${base[@]}" build-for-testing | tee build/sim-build.log
xcrun simctl bootstatus "$id" -b
app=io.github.louisvuittonty.lanjing
xcrun simctl install "$id" build/Sim/Build/Products/Debug-iphonesimulator/Lanjing.app
if [[ ${1:-regular} == unit ]]; then
  xcodebuild "${base[@]}" test-without-building -only-testing:LanjingTests -skip-testing:LanjingTests/PublicConnectivityTests | tee build/tests.log
  exit 0
fi
if [[ ${1:-regular} == motion ]]; then
  xcrun simctl ui "$id" appearance light
  set +e
  xcrun simctl io "$id" recordVideo --codec=h264 --force build/interaction.mp4 >build/recording.log 2>&1 &
  recorder=$!
  xcodebuild "${base[@]}" test-without-building -only-testing:LanjingUITests/LanjingUITests/testDetailMotion \
    -only-testing:LanjingUITests/LanjingUITests/testSearchTabReturn \
    -testLanguage zh-Hans -testRegion CN -resultBundlePath "$PWD/build/Motion.xcresult" \
    -test-timeouts-enabled YES -maximum-test-execution-time-allowance 360 2>&1 | tee build/motion.log
  rc=${PIPESTATUS[0]}
  kill -INT "$recorder"
  wait "$recorder"
  xcrun xcresulttool export attachments --path build/Motion.xcresult --output-path build/attachments
  exit "$rc"
fi
if [[ ${1:-regular} == appearance ]]; then
  xcrun simctl ui "$id" appearance light
  xcrun simctl launch "$id" "$app" -AppleLanguages '(zh-Hans)' -AppleLocale zh_CN -welcome.v1 YES --lanjing-preview-settings | tee build/launch.txt
  for state in light dark light; do
    xcrun simctl ui "$id" appearance "$state"
    python3 -c 'import time; time.sleep(9)'
    n=$((${n:-0}+1))
    xcrun simctl io "$id" screenshot "build/settings-$n-$state.png"
  done
  shasum -a 256 build/*.png
  if cmp -s build/settings-1-light.png build/settings-2-dark.png; then exit 2; fi
  exit 0
fi
for screen in welcome settings home discover search detail editor; do
  args=(-AppleLanguages '(zh-Hans)' -AppleLocale zh_CN -appearance 0)
  if [[ $screen != welcome ]]; then args+=(-welcome.v1 YES "--lanjing-preview-$screen"); fi
  if [[ $screen == home || $screen == discover || $screen == detail || $screen == editor ]]; then args+=(--lanjing-test-presentation); fi
  xcrun simctl ui "$id" appearance light
  xcrun simctl launch --terminate-running-process "$id" "$app" "${args[@]}"
  python3 -c 'import time; time.sleep(5)'
  xcrun simctl io "$id" screenshot "build/$screen-light.png"
  xcrun simctl ui "$id" appearance dark
  python3 -c 'import time; time.sleep(2)'
  xcrun simctl io "$id" screenshot "build/$screen-dark.png"
done
xcrun simctl terminate "$id" "$app" || true
xcodebuild "${base[@]}" test-without-building -only-testing:LanjingTests -skip-testing:LanjingTests/PublicConnectivityTests | tee build/tests.log
