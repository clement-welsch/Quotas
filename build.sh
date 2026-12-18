#!/usr/bin/env bash
set -euo pipefail

project=$(cd "${QUOTAS_SOURCE_DIR:-$(dirname "$0")}" && pwd)
: "${ANDROID_JAR:?Path to Android 36 android.jar}"
: "${ANDROID_BUILD_TOOLS:?Path to Android Build Tools 35.0.0}"
: "${CODEX_BINARY:?Path to the extracted official Codex App Server binary}"
: "${CODEX_LICENSE:?Path to the OpenAI Codex Apache 2.0 LICENSE}"
: "${CODEX_NOTICE:?Path to the pinned OpenAI Codex NOTICE}"
printf '%s  %s\n' '9d71575ecfd9a843fc1677b0efb08053c6ba9fd686a0de1a6f5382fd3c220915' "$CODEX_NOTICE" | sha256sum --check --status
JEMALLOC_NOTICE="$project/third_party/codex/jemalloc-COPYING.txt"
printf '%s  %s\n' '94aa2caa98c25d942f58b956c71dba6a99ff98fc3a31cbc669fe2a4cd0268b53' "$JEMALLOC_NOTICE" | sha256sum --check --status
CODEX_THIRD_PARTY_DIR="$project/third_party/codex"
printf '%s  %s\n' '1d319da1948424d078b7cbf67e2b1f480a605a142d3da0c784fefb3f73c5021c' "$CODEX_THIRD_PARTY_DIR/Codex-THIRD-PARTY-NOTICES.zip" | sha256sum --check --status
[[ -s "$CODEX_THIRD_PARTY_DIR/Codex-THIRD-PARTY-INDEX.txt" ]]

bundle=${QUOTAS_BUNDLE:-0}
if [[ $bundle == 1 ]]; then
    [[ ${QUOTAS_UNSIGNED:-0} == 1 ]] || { echo 'AAB builds must be unsigned.' >&2; exit 2; }
    : "${BUNDLETOOL_JAR:?Absolute path to the standalone bundletool JAR}"
fi
if [[ ${QUOTAS_UNSIGNED:-0} != 1 ]]; then
    : "${WIDGET_KEYSTORE:?Path to the APK signing keystore}"
    : "${WIDGET_KEY_ALIAS:?Alias of the APK signing key}"
    : "${WIDGET_KEYSTORE_PASSWORD:?Password for the APK signing keystore}"
fi
if [[ $bundle == 1 ]]; then
    apk=${1:-"$project/QuotasApp-unsigned.aab"}
    [[ $apk == *.aab ]] || { echo 'Bundle output must end in .aab.' >&2; exit 2; }
else
    apk=${1:-"$project/QuotasApp.apk"}
fi
abi=${APK_ABI:-arm64-v8a}

build=$(mktemp -d)
trap 'rm -rf "$build"' EXIT
tools=$ANDROID_BUILD_TOOLS
build_tools_root=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$build"/{generated,classes,dex,lib/"$abi",assets}
resource_dir="$project/res"
manifest="$project/AndroidManifest.xml"
case ${QUOTAS_PROVIDER_PROFILE:-codex-only} in
    codex-only)
        cp -R "$project/res" "$build/res"
        resource_dir="$build/res"
        manifest="$build/AndroidManifest.xml"
        python3 "$build_tools_root/ci/codex-only-android.py" "$project/AndroidManifest.xml" "$manifest" \
            "$resource_dir/values/provider_build_flags.xml"
        ;;
    multi-provider) ;;
    *) echo "Invalid QUOTAS_PROVIDER_PROFILE" >&2; exit 2 ;;
esac
"$tools/aapt2" compile --dir "$resource_dir" -o "$build/resources.zip"
resource_mode=()
if [[ $bundle == 1 ]]; then resource_mode+=(--proto-format); fi
"$tools/aapt2" link "${resource_mode[@]}" -I "$ANDROID_JAR" --manifest "$manifest" \
    --java "$build/generated" -o "$build/unsigned.apk" "$build/resources.zip"

mapfile -d '' sources < <(find "$project/src" "$build/generated" -name '*.java' -print0)
if [[ -n ${ECJ_JAR:-} ]]; then
    compiler=(java -jar "$ECJ_JAR")
else
    compiler=(javac)
fi
"${compiler[@]}" -proc:none -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR:$tools/core-lambda-stubs.jar" \
    -d "$build/classes" "${sources[@]}"
(cd "$build/classes" && zip -q -r "$build/classes.jar" .)
"$tools/d8" --min-api 29 --lib "$ANDROID_JAR" --output "$build/dex" "$build/classes.jar"
if [[ $bundle == 1 ]]; then
    mkdir -p "$build/base/manifest"
    unzip -q "$build/unsigned.apk" -d "$build/base"
    mv "$build/base/AndroidManifest.xml" "$build/base/manifest/AndroidManifest.xml"
    cp -R "$build/dex" "$build/base/dex"
    mkdir -p "$build/base/lib/$abi" "$build/base/assets"
    cp "$CODEX_BINARY" "$build/base/lib/$abi/libcodex.so"
    cp "$CODEX_LICENSE" "$build/base/assets/Codex-LICENSE.txt"
    cp "$CODEX_NOTICE" "$build/base/assets/Codex-NOTICE.txt"
    cp "$JEMALLOC_NOTICE" "$build/base/assets/Codex-jemalloc-COPYING.txt"
    cp "$CODEX_THIRD_PARTY_DIR/Codex-THIRD-PARTY-NOTICES.zip" "$build/base/assets/Codex-THIRD-PARTY-NOTICES.zip"
    cp "$CODEX_THIRD_PARTY_DIR/Codex-THIRD-PARTY-INDEX.txt" "$build/base/assets/Codex-THIRD-PARTY-INDEX.txt"
    (cd "$build/base" && zip -q -r "$build/base.zip" .)
    java -jar "$BUNDLETOOL_JAR" build-bundle --modules="$build/base.zip" --output="$build/unsigned.aab"
    java -jar "$BUNDLETOOL_JAR" validate --bundle="$build/unsigned.aab"
    cp "$build/unsigned.aab" "$apk"
    exit 0
fi
cp "$build/dex/classes.dex" "$build/classes.dex"
cp "$CODEX_BINARY" "$build/lib/$abi/libcodex.so"
cp "$CODEX_LICENSE" "$build/assets/Codex-LICENSE.txt"
cp "$CODEX_NOTICE" "$build/assets/Codex-NOTICE.txt"
cp "$JEMALLOC_NOTICE" "$build/assets/Codex-jemalloc-COPYING.txt"
cp "$CODEX_THIRD_PARTY_DIR/Codex-THIRD-PARTY-NOTICES.zip" "$build/assets/Codex-THIRD-PARTY-NOTICES.zip"
cp "$CODEX_THIRD_PARTY_DIR/Codex-THIRD-PARTY-INDEX.txt" "$build/assets/Codex-THIRD-PARTY-INDEX.txt"
(cd "$build" && zip -q -6 unsigned.apk classes.dex "lib/$abi/libcodex.so" assets/Codex-LICENSE.txt assets/Codex-NOTICE.txt assets/Codex-jemalloc-COPYING.txt assets/Codex-THIRD-PARTY-NOTICES.zip assets/Codex-THIRD-PARTY-INDEX.txt)
"$tools/zipalign" -P 16 -f 4 "$build/unsigned.apk" "$build/aligned.apk"
if [[ ${QUOTAS_UNSIGNED:-0} == 1 ]]; then
    cp "$build/aligned.apk" "$apk"
    exit 0
fi
"$tools/apksigner" sign --ks "$WIDGET_KEYSTORE" --ks-key-alias "$WIDGET_KEY_ALIAS" \
    --ks-pass env:WIDGET_KEYSTORE_PASSWORD --v4-signing-enabled false --out "$apk" "$build/aligned.apk"
"$tools/apksigner" verify "$apk"
