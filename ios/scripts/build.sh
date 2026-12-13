#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 scripts/generate_project.py --check
out="$PWD/build"
mkdir -p "$out"
xcodebuild -project Lanjing.xcodeproj -scheme Lanjing -configuration Release -sdk iphoneos \
  -destination 'generic/platform=iOS' -derivedDataPath "$out/Device" CODE_SIGNING_ALLOWED=NO \
  CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY='' build | tee "$out/device.log"
app="$out/Device/Build/Products/Release-iphoneos/Lanjing.app"
widget="$app/PlugIns/LanjingWidget.appex"
for file in "$app/Lanjing" "$widget/LanjingWidget"; do
  lipo -info "$file"
  test "$(lipo -archs "$file")" = arm64
  otool -L "$file" > "$out/$(basename "$file").deps.txt"
  python3 -c 'import sys; s=open(sys.argv[1]).read(); assert not any(k in s for k in ["StoreKit", "RevenueCat"])' "$out/$(basename "$file").deps.txt"
  if codesign -dv "$file" 2>/dev/null; then exit 1; fi
done
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
mkdir "$stage/Payload"
ditto --norsrc --noextattr "$app" "$stage/Payload/Lanjing.app"
cd "$stage"
zip -qry Lanjing_1.0.0_unsigned.ipa Payload
mv Lanjing_1.0.0_unsigned.ipa "$out/"
cd "$out"
shasum -a 256 Lanjing_1.0.0_unsigned.ipa | tee SHA256SUMS
