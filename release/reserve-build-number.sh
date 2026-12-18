#!/usr/bin/env bash
# Sourced by the local APK builder. git_repo runs Git in the source checkout.
# Reserve an immutable tag before building. Never reuse a number after a failure.
reserve_quota_build() {
  local series=$1 revision=$2 remote=$3 floor=$4
  local prefix="refs/tags/quotas-test-build/v$series."
  local attempt rows oid ref tail previous next tag tag_oid old exact nonce
  for ((attempt=1; attempt<=10; attempt++)); do
    rows=$(git_repo ls-remote --refs --tags "$remote" "${prefix}*") || return 1
    previous=$floor
    while IFS=$'\t' read -r oid ref; do
      [[ -n "$ref" ]] || continue
      tail=${ref#"$prefix"}
      [[ "$tail" =~ ^(0|[1-9][0-9]{0,8})$ ]] || return 1
      if (( tail > previous )); then previous=$tail; fi
    done <<< "$rows"
    next=$((previous + 1))
    (( next <= 999999999 )) || return 1
    ref="$prefix$next"
    tag=${ref#refs/tags/}
    # Each client generates a different tag object, even for the same source
    # commit. Git then rejects concurrent attempts to create the same ref.
    nonce=$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n') || return 1
    [[ "$nonce" =~ ^[0-9a-f]{32}$ ]] || return 1
    tag_oid=$(
      printf 'object %s\ntype commit\ntag %s\ntagger Quotas Build <build@quotas.invalid> %s +0000\n\nLocal test build %s.%s\nReservation: %s\n' \
        "$revision" "$tag" "$(date +%s)" "$series" "$next" "$nonce" |
        git_repo mktag
    ) || return 1
    if git_repo push --porcelain "$remote" "$tag_oid:$ref" >&2; then
      printf '%s\n' "$next"
      return 0
    fi
    # Recover an acknowledged server write after a lost connection, or retry
    # when another client reserved this number first. Never force-push.
    exact=$(git_repo ls-remote --refs --tags "$remote" "$ref") || return 1
    IFS=$'\t' read -r old _ <<< "$exact"
    [[ -n "$old" ]] || return 1
    if [[ "$old" == "$tag_oid" ]]; then
      printf '%s\n' "$next"
      return 0
    fi
  done
  return 1
}
