#!/usr/bin/env bash
set -euo pipefail
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1
root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)
source "$root/release/reserve-build-number.sh"
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
remote="$tmp/shared.git"
git init -q --bare "$remote"
git init -q "$tmp/pasta"
git -C "$tmp/pasta" -c user.email=test@example.invalid -c user.name=Tests commit -q --allow-empty -m source
git clone -q "$tmp/pasta" "$tmp/m2i"
revision=$(git -C "$tmp/pasta" rev-parse HEAD)
claim() (
  cd "$tmp/$1"
  # Both copies see the same empty remote before the first push. They will
  # contend for 16 even though they are building the same commit.
  local machine=$1 peer=$2
  local initial=1
  git_repo() {
    if [[ "$1" == ls-remote && ! -e "$tmp/$machine.ready" ]]; then
      local rows
      rows=$(git "$@") || return 1
      : > "$tmp/$machine.ready"
      for ((second=0; second<10; second++)); do
        [[ -e "$tmp/$peer.ready" ]] && break
        sleep 1
      done
      [[ -e "$tmp/$peer.ready" ]] || return 1
      printf '%s' "$rows"
    else
      git "$@"
    fi
  }
  # The first wildcard query on retries must reflect the winner.
  reserve_quota_build 1.3 "$revision" "$remote" 15
)
claim pasta m2i > "$tmp/a" &
a=$!
claim m2i pasta > "$tmp/b" &
b=$!
wait "$a"
wait "$b"
[[ "$(cat "$tmp/a" "$tmp/b" | sort -n | tr '\n' ' ')" == '16 17 ' ]]
git_repo() (cd "$tmp/pasta" && git "$@")
[[ "$(reserve_quota_build 1.3 "$revision" "$remote" 15)" == 18 ]]
[[ "$(reserve_quota_build 1.4 "$revision" "$remote" 0)" == 1 ]]
if reserve_quota_build 1.3 "$revision" "$tmp/missing.git" 15; then exit 1; fi
[[ "$(git --git-dir="$remote" tag --list | wc -l | tr -d ' ')" == 4 ]]
echo 'Shared build counter checks passed.'
