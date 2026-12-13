#!/bin/bash
# SoundSync build: JDK 17, Android build-tools 34, platform 34. No Gradle.
set -e
SDK=${ANDROID_SDK:-/tmp/android-sdk}
BT=$SDK/build-tools/34.0.0
PLAT=$SDK/platforms/android-34/android.jar
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/res build/gen build/classes build/dex
find app/src/main/res -type f | while read -r f; do "$BT/aapt2" compile "$f" -o build/res/; done
"$BT/aapt2" link -o build/base.apk -I "$PLAT" --manifest app/src/main/AndroidManifest.xml \
  --java build/gen --min-sdk-version 26 --target-sdk-version 34 -A app/src/main/assets \
  --version-code 4 --version-name 1.3 build/res/*.flat
find app/src/main/java build/gen -name '*.java' > build/sources.txt
javac -source 8 -target 8 -encoding UTF-8 -nowarn -cp "$PLAT" -d build/classes @build/sources.txt
"$BT/d8" --lib "$PLAT" --min-api 26 --release --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk
python3 - <<'PY'
import zipfile
z = zipfile.ZipFile('build/unsigned.apk', 'a', zipfile.ZIP_DEFLATED)
z.write('build/dex/classes.dex', 'classes.dex')
z.close()
PY
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
"$BT/apksigner" sign --ks release.jks --ks-pass pass:SoundSync2026 --key-pass pass:SoundSync2026 \
  --out build/SoundSync-1.3.apk build/aligned.apk
"$BT/apksigner" verify build/SoundSync-1.3.apk
sha256sum build/SoundSync-1.3.apk
