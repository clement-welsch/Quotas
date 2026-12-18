#!/usr/bin/env bash
set -euo pipefail
umask 077

tools=${ANDROID_BUILD_TOOLS:?Missing Android build tools}
: "${QUOTAS_APK_KEYSTORE_B64:?Missing signing environment keystore}"
: "${QUOTAS_APK_KEY_ALIAS:?Missing signing environment key alias}"
: "${QUOTAS_APK_STORE_PASSWORD:?Missing signing environment store password}"
apk=${1:?Unsigned APK path required}
out=${2:?Signed APK output path required}
test "$apk" != "$out"
test ! -e "$out"
state=$(mktemp -d)
trap 'rm -rf -- "$state"' EXIT
# This is the public signing-certificate fingerprint already used by the installed app.
expected=4480d4af5bfccfe19ac1dd9eff6af953f352183b4a8c0344276a45c1e6505980

"$tools/zipalign" -c -P 16 4 "$apk" >/dev/null
metadata=$("$tools/aapt2" dump badging "$apk")
grep -q "^package: name='fr.widget.quotas' " <<< "$metadata"
grep -q "^native-code: 'arm64-v8a'" <<< "$metadata"
printf '%s' "$QUOTAS_APK_KEYSTORE_B64" | base64 --decode > "$state/signing.keystore"
unset QUOTAS_APK_KEYSTORE_B64
pk=${QUOTAS_APK_KEY_PASSWORD:-$QUOTAS_APK_STORE_PASSWORD}
export APK_KEY_PASSWORD="$pk"
unset pk QUOTAS_APK_KEY_PASSWORD

"$tools/apksigner" sign --ks "$state/signing.keystore" --ks-key-alias "$QUOTAS_APK_KEY_ALIAS" \
    --ks-pass env:QUOTAS_APK_STORE_PASSWORD --key-pass env:APK_KEY_PASSWORD \
    --v4-signing-enabled false --out "$state/signed.apk" "$apk"
unset QUOTAS_APK_STORE_PASSWORD APK_KEY_PASSWORD QUOTAS_APK_KEY_ALIAS
rm -f -- "$state/signing.keystore"
verified=$("$tools/apksigner" verify --print-certs "$state/signed.apk")
mapfile -t fingerprints < <(sed -nE 's/^Signer #[0-9]+ certificate SHA-256 digest: ([[:xdigit:]]+)$/\1/p' <<< "$verified" | tr '[:upper:]' '[:lower:]')
if [[ ${#fingerprints[@]} != 1 || ${fingerprints[0]} != "$expected" ]]; then
    echo "Signature certificate does not match the installed Quotas release." >&2
    exit 1
fi
"$tools/zipalign" -c -P 16 4 "$state/signed.apk" >/dev/null
cp "$state/signed.apk" "$out"
