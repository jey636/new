#!/usr/bin/env bash
# v1.1 has no signer checks. Keep the archived update path pinned at v1.3.
set -euo pipefail
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$work"
export GH_REPO="$GITHUB_REPOSITORY"
for tag in v1.1 android-latest; do
  gh release download "$tag" -D "$tag" -p grow-android.apk -p version.json
done
sha256sum -c <<'HASHES'
280f7478a4c323e22be89a49a336c2724411c7541bde08ec8ef7ce62dc66fad3  v1.1/grow-android.apk
dea194e22aeb938aa51e4a7a66a8e30f1692befca1247028fa505b58db578a07  v1.1/version.json
0afe8e711fdeba23c5330decf7cef39289b92647f1adfd952a50640e8f24362a  android-latest/grow-android.apk
ecf7417e13723c74f4354bfac037ce87c8506ae992683eede18572ff76d92a6c  android-latest/version.json
HASHES
