#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mode="${1:-dev}"
case "$mode" in
    dev|release) ;;
    *) echo "Usage: $0 [dev|release]" >&2; exit 2 ;;
esac
out="$PWD/build-cli"
mkdir -p "$out"
manifest=app/src/main/AndroidManifest.xml
version="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$manifest")"
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]
if [[ "$mode" == release ]]; then
    : "${RELEASEWATCH_KEYSTORE:?Release needs the maintainer’s existing private keystore}"
    : "${RELEASEWATCH_STOREPASS:?Set the keystore password in the environment}"
    : "${RELEASEWATCH_KEYPASS:?Set the key password in the environment}"
    : "${RELEASEWATCH_KEY_ALIAS:?Set the key alias}"
    : "${RELEASEWATCH_CERT_SHA256:?Set the trusted public SHA-256 certificate fingerprint}"
    [[ -f "$RELEASEWATCH_KEYSTORE" ]] || { echo "Keystore not found" >&2; exit 1; }
    expected="$(printf '%s' "$RELEASEWATCH_CERT_SHA256" | tr -d '[:space:]:' | tr '[:upper:]' '[:lower:]')"
    [[ "$expected" =~ ^[0-9a-f]{64}$ ]] || { echo "Invalid certificate fingerprint" >&2; exit 1; }
    apk="$out/ReleaseWatch-$version-universal.apk"
else
    apk="$out/ReleaseWatch-$version-dev.apk"
fi
: "${ANDROID_JAR:?Set ANDROID_JAR to an Android SDK platform android.jar file (34+)}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS to the Android SDK build-tools bin directory}"
tmp="$(mktemp -d "$out/.compile.XXXXXXXX")"
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p "$tmp/generated" "$tmp/classes" "$tmp/dex"
app_id="$(sed -n "s/^[[:space:]]*applicationId '\([^']*\)'.*/\1/p" app/build.gradle)"
[[ "$app_id" =~ ^[a-zA-Z0-9._]+$ ]]
if [[ "$mode" == dev ]]; then
    app_id="$app_id.dev"
    sed 's/android:label="@string\/app_name"/android:label="@string\/app_name_dev"/' "$manifest" > "$tmp/AndroidManifest.dev.xml"
    manifest="$tmp/AndroidManifest.dev.xml"
    RELEASEWATCH_KEYSTORE="$out/local-dev.jks"
    RELEASEWATCH_STOREPASS=android RELEASEWATCH_KEYPASS=android RELEASEWATCH_KEY_ALIAS=releasewatch-dev
    if [[ ! -f "$RELEASEWATCH_KEYSTORE" ]]; then
        keytool -genkeypair -keystore "$RELEASEWATCH_KEYSTORE" -storepass android -keypass android \
          -alias releasewatch-dev -dname 'CN=ReleaseWatch Local Development' -keyalg RSA -keysize 2048 -validity 3650
    fi
fi
# Gradle gets applicationId from app/build.gradle. The standalone aapt2 build supplies it here.
sed -e 's#<manifest xmlns:#<manifest package="'"$app_id"'" xmlns:#' \
    -e 's/\${applicationId}/'"$app_id"'/g' "$manifest" > "$tmp/AndroidManifest.link.xml"
manifest="$tmp/AndroidManifest.link.xml"
export RELEASEWATCH_STOREPASS RELEASEWATCH_KEYPASS
"$BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o "$tmp/resources.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$manifest" --custom-package ir.robino.releasewatch \
  --java "$tmp/generated" -o "$tmp/base.apk" "$tmp/resources.zip"
if [[ -n "${ECJ_JAR:-}" ]]; then compiler=(java -jar "$ECJ_JAR" -proc:none -8); else compiler=(javac --release 8); fi
mapfile -d '' -t sources < <(find app/src/main/java "$tmp/generated" -name '*.java' -print0)
"${compiler[@]}" -encoding UTF-8 -cp "$ANDROID_JAR" -d "$tmp/classes" "${sources[@]}"
(cd "$tmp/classes"; zip -qr "$tmp/classes.jar" .)
"$BUILD_TOOLS/d8" --min-api 26 --lib "$ANDROID_JAR" --output "$tmp/dex" "$tmp/classes.jar"
(cd "$tmp/dex"; zip -q "$tmp/base.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f -p 4 "$tmp/base.apk" "$tmp/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$RELEASEWATCH_KEYSTORE" --ks-key-alias "$RELEASEWATCH_KEY_ALIAS" \
  --ks-pass env:RELEASEWATCH_STOREPASS --key-pass env:RELEASEWATCH_KEYPASS --out "$tmp/signed.apk" "$tmp/aligned.apk"
report="$("$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$tmp/signed.apk")"
printf '%s\n' "$report"
if [[ "$mode" == release ]]; then
    actual="$(printf '%s\n' "$report" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p')"
    [[ "$actual" == "$expected" ]] || { echo "Signing certificate differs from trusted fingerprint; no artifact written" >&2; exit 1; }
fi
mv "$tmp/signed.apk" "$apk"
printf '%s\n' "Output: $apk"
