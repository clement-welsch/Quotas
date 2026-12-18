#!/usr/bin/env bash
# Build an isolated, locally signed Quotas test APK. No GitHub Actions or Drive credentials.
set -euo pipefail
umask 077

die() { printf 'Erreur : %s\n' "$*" >&2; exit 1; }
[[ $# -le 2 ]] || die 'Usage : bash build-quotas-test.sh [dossier QuotasApp] [fichier.apk]'
script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)
repo=$(cd -- "${1:-$script_dir/..}" && pwd -P)
[[ -f "$repo/AndroidManifest.xml" && -d "$repo/src/fr/widget/quotas" && -d "$repo/res" ]] \
  || die 'Ce dossier ne contient pas les sources de QuotasApp.'
[[ -f "$repo/src/fr/widget/quotas/CodexDashboardActivity.java" &&
   -f "$repo/src/fr/widget/quotas/CodexReconnectActivity.java" ]] \
  || die 'Les écrans Codex requis sont absents. Mets à jour la branche develop.'

base_version=$(sed -nE 's/.*android:versionName="([^"]+)".*/\1/p' "$repo/AndroidManifest.xml")
base_version=${base_version%%[-+]*}
n='(0|[1-9][0-9]*)'
[[ "$base_version" =~ ^$n\.$n(\.$n)?$ ]] || die 'La version de base doit être X.Y ou X.Y.Z.'
IFS=. read -r major minor _ <<<"$base_version"

command -v git >/dev/null || die 'Git est requis pour identifier la révision.'
# Change directory in Bash so native Git never receives an MSYS path.
git_repo() (cd "$repo" && git "$@")
revision=$(git_repo rev-parse --verify HEAD) || die 'Impossible de lire la révision Git.'
# Keep the SDK and the test signing key local; share only the version on Git.
state=${QUOTAS_TEST_HOME:-$HOME/.quotas-local-test}
mkdir -p "$state"
state=$(cd "$state" && pwd -P)
case "$state/" in "$repo/"*) die 'La clé de test doit rester hors du dépôt Git.';; esac
chmod 700 "$state"

lock="$state/build.lock"
mkdir "$lock" 2>/dev/null || die 'Une autre compilation utilise ce dossier de build.'
tmp=
cleanup() {
  if [[ -n "$tmp" ]]; then rm -rf -- "$tmp"; fi
  rmdir -- "$lock"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

mkdir -p "$state/sdk"
sdk="$state/sdk"
id=${QUOTAS_TEST_PACKAGE:-fr.widget.quotas.test}
[[ "$id" =~ ^fr\.widget\.quotas\.[a-z][a-z0-9_]*$ ]] \
  || die 'Identifiant de test invalide. Ne jamais utiliser fr.widget.quotas.'
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*)
    host=windows; exe=.exe; pathsep=';'
    tools_hash=5753c679a1b90bcf6fbc9945a2ce39dfb9e74f1df0831a1e1866ae5b594326f0
    export MSYS2_ARG_CONV_EXCL='*'
    native() { cygpath -aw "$1"; };;
  Linux)
    host=linux; exe=; pathsep=:
    tools_hash=bd3a4966912eb8b30ed0d00b0cda6b6543b949d5ffe00bea54c04c81e1561d88
    native() { printf '%s\n' "$1"; };;
  *) die 'Utilise Git Bash sous Windows, ou Bash sous Linux/WSL.';;
esac

for cmd in curl sha256sum tar java keytool od tr; do
  command -v "$cmd" >/dev/null || die "Commande manquante : $cmd"
done
if [[ -z "${ECJ_JAR:-}" ]]; then
  command -v javac >/dev/null && command -v jar >/dev/null \
    || die 'Installe un JDK 17 ou 21 (pas seulement Java Runtime), puis rouvre Git Bash.'
elif [[ ! -f "$ECJ_JAR" ]]; then
  die 'ECJ_JAR ne désigne pas un fichier.'
fi

check() { printf '%s  %s\n' "$2" "$1" | sha256sum -c --status; }
fetch() {
  local url=$1 file=$2 hash=$3
  if [[ ! -f "$file" ]] || ! check "$file" "$hash"; then
    local part="$file.part.$$"
    curl -fsSL --retry 2 --connect-timeout 15 --max-time 300 "$url" -o "$(native "$part")" \
      || { rm -f "$part"; die "Téléchargement impossible : $url"; }
    check "$part" "$hash" || { rm -f "$part"; die "Empreinte invalide : $url"; }
    mv -f "$part" "$file"
  fi
}
extract_zip() {
  if command -v unzip >/dev/null; then
    unzip -q "$1" -d "$2"
  else
    (cd "$2"; jar xf "$(native "$1")")
  fi
}

tmp=$(mktemp -d "$state/build.XXXXXXXX")
base='https://dl.google.com/android/repository'
download_release='https://github.com/openai/codex/releases/download/rust-v0.174.0'
codex_hash=41618cb3633595b91a96ab41c62cf0b99dcd07685ff57bc9443a560ab503ba19
platform_hash=37607369a28c5b640b3a7998868d45898ebcb777565a0e85f9acf36f29631d2e
license_hash=d17f227e4df5da1600391338865ce0f3055211760a36688f816941d58232d8dc
extract_sdk() {
  local file=$1 target=$2 marker=$3
  if [[ ! -f "$target/.complete" ]]; then
    mkdir -p "$tmp/$marker"
    extract_zip "$file" "$tmp/$marker"
    : > "$tmp/$marker/.complete"
    mv "$tmp/$marker" "$target"
  fi
}

printf 'Préparation du SDK Android 36 et du binaire officiel Codex ARM64…\n'
fetch "$base/build-tools_r35_$host.zip" "$sdk/build-tools-$host.zip" "$tools_hash"
fetch "$base/platform-36_r02.zip" "$sdk/platform-36-r02.zip" "$platform_hash"
fetch "$download_release/codex-app-server-aarch64-unknown-linux-musl.tar.gz" "$sdk/codex.tar.gz" "$codex_hash"
fetch 'https://raw.githubusercontent.com/openai/codex/rust-v0.174.0/LICENSE' "$sdk/Codex-LICENSE.txt" "$license_hash"
fetch 'https://raw.githubusercontent.com/openai/codex/rust-v0.174.0/NOTICE' "$sdk/Codex-NOTICE.txt" '9d71575ecfd9a843fc1677b0efb08053c6ba9fd686a0de1a6f5382fd3c220915'
check "$repo/third_party/codex/jemalloc-COPYING.txt" '94aa2caa98c25d942f58b956c71dba6a99ff98fc3a31cbc669fe2a4cd0268b53' || die 'Notice jemalloc absente ou invalide.'
notice_dir="$repo/third_party/codex"
check "$notice_dir/Codex-THIRD-PARTY-NOTICES.zip" '1d319da1948424d078b7cbf67e2b1f480a605a142d3da0c784fefb3f73c5021c' || die 'Codex third-party notice archive is missing or invalid.'
[[ -s "$notice_dir/Codex-THIRD-PARTY-INDEX.txt" ]] || die 'Codex third-party notice index is missing.'
extract_sdk "$sdk/build-tools-$host.zip" "$sdk/build-tools-$host" tools
extract_sdk "$sdk/platform-36-r02.zip" "$sdk/platform-36-r02" android
tool=$(find "$sdk/build-tools-$host" -type f -name "aapt2$exe" -print -quit)
platform=$(find "$sdk/platform-36-r02" -type f -name android.jar -print -quit)
[[ -n "$tool" && -n "$platform" ]] || die 'SDK Android incomplet.'
tools=$(dirname "$tool")

mkdir -p "$tmp"/{generated,classes,dex,src,lib/arm64-v8a,assets,codex}
cp -R "$repo/res" "$tmp/res"
cp -R "$repo/src/." "$tmp/src/"
cp "$repo/AndroidManifest.xml" "$tmp/AndroidManifest.source"

# This optional isolated test profile preserves the local signing key and package.
case ${QUOTAS_PROVIDER_PROFILE:-multi-provider} in
  multi-provider) ;;
  codex-only)
    command -v python3 >/dev/null || die 'Python 3 est requis pour le profil Codex seul.'
    # Native Windows Python needs Windows paths while MSYS conversion is disabled.
    python3 "$(native "$repo/ci/codex-only-android.py")" "$(native "$repo/AndroidManifest.xml")" \
      "$(native "$tmp/AndroidManifest.source")" "$(native "$tmp/res/values/provider_build_flags.xml")"
    ;;
  *) die 'QUOTAS_PROVIDER_PROFILE doit être multi-provider ou codex-only.' ;;
esac

# 1.3.15 is the highest pre-migration APK confirmed by the maintainer.
floor=0
if [[ "$major.$minor" == 1.3 ]]; then floor=15; fi
source "$script_dir/reserve-build-number.sh"
counter_remote=${QUOTAS_BUILD_COUNTER_REMOTE:-origin}
build=$(reserve_quota_build "$major.$minor" "$revision" "$counter_remote" "$floor") \
  || die 'Réservation du numéro impossible : vérifie la connexion et les droits Git sur le dépôt du compteur.'
stamp=$(LC_ALL=C date -u '+%Y%m%dT%H%M%S%3N')
[[ "$stamp" =~ ^[0-9]{8}T[0-9]{9}$ ]] || die 'Impossible de générer l’horodatage du fichier.'
version="$major.$minor.$build"
output=$(realpath -m -- "${2:-$script_dir/Quotas-$version-test.apk}")
[[ "$output" == *.apk ]] || die 'Le fichier de sortie doit se terminer par .apk.'
[[ ! -e "$output" ]] || die "Le fichier existe déjà : $output. Choisis un autre nom."
printf 'Version : %s\nAPK prévu : %s\n' "$version" "$output"

sed -E 's/package="fr\.widget\.quotas"/package="'"$id"'"/; s/android:name="\./android:name="fr.widget.quotas./g; s/android:versionName="[^"]+"/android:versionName="'"$version"'"/' \
  "$tmp/AndroidManifest.source" > "$tmp/AndroidManifest.xml"
grep -Fq "package=\"$id\"" "$tmp/AndroidManifest.xml" || die 'Le paquet isolé n’a pas été appliqué.'
printf 'Compilation de Quotas…\n'
"$tool" compile --dir "$(native "$tmp/res")" -o "$(native "$tmp/resources.zip")"
"$tool" link -I "$(native "$platform")" --manifest "$(native "$tmp/AndroidManifest.xml")" \
  --custom-package fr.widget.quotas --java "$(native "$tmp/generated")" \
  -o "$(native "$tmp/unsigned.apk")" "$(native "$tmp/resources.zip")"
if [[ -n "${ECJ_JAR:-}" ]]; then
  compiler=(java -jar "$(native "$ECJ_JAR")")
else
  compiler=(javac)
fi
sources=()
while IFS= read -r -d '' p; do sources+=("$(native "$p")"); done \
  < <(find "$tmp/src" "$tmp/generated" -name '*.java' -print0)
"${compiler[@]}" -proc:none -encoding UTF-8 -source 8 -target 8 \
  -bootclasspath "$(native "$platform")$pathsep$(native "$tools/core-lambda-stubs.jar")" \
  -d "$(native "$tmp/classes")" "${sources[@]}"
if command -v jar >/dev/null; then
  (cd "$tmp/classes"; jar cf "$(native "$tmp/classes.jar")" .)
else
  (cd "$tmp/classes"; zip -q -r "$tmp/classes.jar" .)
fi
java -cp "$(native "$tools/lib/d8.jar")" com.android.tools.r8.D8 --min-api 29 \
  --lib "$(native "$platform")" --output "$(native "$tmp/dex")" "$(native "$tmp/classes.jar")"
tar -xzf "$sdk/codex.tar.gz" -C "$tmp/codex"
bin=$(find "$tmp/codex" -type f -name 'codex-app-server-aarch64-unknown-linux-musl' -print -quit)
[[ -n "$bin" ]] || die 'Binaire Codex ARM64 absent.'
cp "$bin" "$tmp/lib/arm64-v8a/libcodex.so"
cp "$sdk/Codex-LICENSE.txt" "$tmp/assets/Codex-LICENSE.txt"
cp "$sdk/Codex-NOTICE.txt" "$tmp/assets/Codex-NOTICE.txt"
cp "$repo/third_party/codex/jemalloc-COPYING.txt" "$tmp/assets/Codex-jemalloc-COPYING.txt"
cp "$notice_dir/Codex-THIRD-PARTY-NOTICES.zip" "$tmp/assets/Codex-THIRD-PARTY-NOTICES.zip"
cp "$notice_dir/Codex-THIRD-PARTY-INDEX.txt" "$tmp/assets/Codex-THIRD-PARTY-INDEX.txt"
printf '%s / %s / %s\n' "$version" "${revision:0:12}" "$stamp" > "$tmp/assets/quotas-test-build.txt"
cp "$tmp/dex/classes.dex" "$tmp/classes.dex"
(cd "$tmp"; "$tools/aapt$exe" add "$(native "$tmp/unsigned.apk")" \
  classes.dex lib/arm64-v8a/libcodex.so assets/Codex-LICENSE.txt assets/Codex-NOTICE.txt assets/Codex-jemalloc-COPYING.txt assets/Codex-THIRD-PARTY-NOTICES.zip assets/Codex-THIRD-PARTY-INDEX.txt assets/quotas-test-build.txt >/dev/null)
"$tools/zipalign$exe" -P 16 -f 4 "$(native "$tmp/unsigned.apk")" "$(native "$tmp/aligned.apk")"

key="$state/quotas-test.p12"
passfile="$state/quotas-test.pass"
if [[ ! -f "$key" && ! -f "$passfile" ]]; then
  od -An -N32 -tx1 /dev/urandom | tr -d ' \n' > "$tmp/password"
  export QUOTAS_TEST_PASS=$(cat "$tmp/password")
  keytool -genkeypair -storetype PKCS12 -keyalg RSA -keysize 3072 -validity 3650 \
    -dname 'CN=Quotas Local Test' -alias quotas-local-test -keystore "$(native "$tmp/key.p12")" \
    -storepass:env QUOTAS_TEST_PASS -noprompt
  mv "$tmp/key.p12" "$key"
  mv "$tmp/password" "$passfile"
fi
[[ -s "$key" && -s "$passfile" ]] || die "Clé de test ou mot de passe manquant dans $state ; ne remplace pas un seul des deux."
export QUOTAS_TEST_PASS=$(cat "$passfile")
signer="$(native "$tools/lib/apksigner.jar")"
java -jar "$signer" sign --ks "$(native "$key")" --ks-key-alias quotas-local-test \
  --ks-pass env:QUOTAS_TEST_PASS --v4-signing-enabled false \
  --out "$(native "$tmp/verified.apk")" "$(native "$tmp/aligned.apk")"
unset QUOTAS_TEST_PASS
java -jar "$signer" verify --verbose --print-certs "$(native "$tmp/verified.apk")"
badging=$("$tool" dump badging "$(native "$tmp/verified.apk")")
grep -Fq "package: name='$id'" <<<"$badging" || die 'Le paquet APK ne correspond pas à la version isolée.'
printf 'Paquet Android vérifié : %s (%s)\n' "$id" "${QUOTAS_PROVIDER_PROFILE:-multi-provider}"
grep -Fxq "application-label:'Quotas'" <<<"$badging" || die 'Le nom affiché doit rester Quotas.'
grep -Fq "versionName='$version'" <<<"$badging" || die 'Le numéro de build Android ne correspond pas à celui attendu.'
grep -Fq "arm64-v8a" <<<"$badging" || die 'Bibliothèque ARM64 manquante.'
mkdir -p "$(dirname "$output")"
cp -n "$tmp/verified.apk" "$output"
cmp -s "$tmp/verified.apk" "$output" || die "L’APK vérifié n’a pas été copié : $output"
printf '\nAPK signé et vérifié : %s\n' "$(native "$output")"
printf 'Compte et données distincts de Quotas. Dépose ce fichier .apk tel quel dans ton Google Drive.\n'
sha256sum "$output"

