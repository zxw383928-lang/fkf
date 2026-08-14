#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

project_dir="$(cd "$(dirname "$0")" && pwd)"
app_dir="$project_dir/app"
build_dir="$project_dir/build"
dist_dir="$project_dir/dist"
android_jar="${ANDROID_JAR:-$HOME/codex-watch/tools/android-36/android.jar}"
keystore="$project_dir/tools/phone-bedrock.keystore"

for tool in javac aapt d8 zipalign apksigner keytool; do
  command -v "$tool" >/dev/null || { printf '%s\n' "缺少构建工具：$tool" >&2; exit 1; }
done
[[ -f "$android_jar" ]] || { printf '%s\n' "缺少 Android 36 SDK：$android_jar" >&2; exit 1; }

rm -rf "$build_dir"
mkdir -p "$build_dir/gen" "$build_dir/classes" "$build_dir/dex" "$dist_dir" "$project_dir/tools"

aapt package -f -m -J "$build_dir/gen" -M "$app_dir/AndroidManifest.xml" \
  -S "$app_dir/res" -I "$android_jar"

find "$app_dir/src" "$build_dir/gen" -name '*.java' -print0 \
  | xargs -0 javac --release 8 -encoding UTF-8 -cp "$android_jar" -d "$build_dir/classes"

find "$build_dir/classes" -name '*.class' -print0 \
  | xargs -0 d8 --min-api 23 --lib "$android_jar" --output "$build_dir/dex"

aapt package -f -M "$app_dir/AndroidManifest.xml" -S "$app_dir/res" \
  -I "$android_jar" -F "$build_dir/unsigned.apk"
(cd "$build_dir/dex" && aapt add "$build_dir/unsigned.apk" classes.dex >/dev/null)
zipalign -f 4 "$build_dir/unsigned.apk" "$build_dir/aligned.apk"

if [[ ! -f "$keystore" ]]; then
  keytool -genkeypair -noprompt -keystore "$keystore" \
    -storepass phonebedrock -keypass phonebedrock -alias phonebedrock \
    -keyalg RSA -keysize 2048 -validity 36500 \
    -dname "CN=Phone Bedrock, OU=Local, O=Local, L=Local, ST=Local, C=CN" >/dev/null
  chmod 600 "$keystore"
fi

apksigner sign --ks "$keystore" --ks-pass pass:phonebedrock \
  --key-pass pass:phonebedrock --out "$dist_dir/phone-bedrock-server.apk" "$build_dir/aligned.apk"
apksigner verify --verbose --print-certs "$dist_dir/phone-bedrock-server.apk"
printf '\nAPK 已生成：%s\n' "$dist_dir/phone-bedrock-server.apk"
