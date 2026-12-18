#!/usr/bin/env bash
set -euo pipefail
umask 077
[[ $# == 2 && -f "$1" && ! -e "$2" ]]
tools="$ANDROID_HOME/build-tools/35.0.0"
keyfile=$(mktemp)
trap 'rm -f "$keyfile"' EXIT
if [[ -z "${GROW_SIGNING:-}" ]]; then
  echo "::error::GROW_ANDROID_SIGNING_V1 is missing. No package signed."
  exit 1
fi
[[ "$GROW_SIGNING" =~ ^[A-F0-9]{64}\.[A-Za-z0-9+/]+=*[[:space:]]*$ ]] || { echo 'Invalid signing bundle'; exit 1; }
export KEY_PASS="${GROW_SIGNING%%.*}"
printf '%s' "${GROW_SIGNING#*.}" | tr -d '[:space:]' | base64 --decode > "$keyfile"
unset GROW_SIGNING
"$tools/apksigner" sign --ks "$keyfile" --ks-type PKCS12 --ks-pass env:KEY_PASS --key-pass env:KEY_PASS --out "$2" "$1"
unset KEY_PASS
"$tools/apksigner" verify --print-certs "$2"
