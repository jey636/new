#!/usr/bin/env bash
# Keep v1.1's fixed download URLs working alongside versioned Android releases.
set -euo pipefail
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$work"
export GH_REPO="$GITHUB_REPOSITORY"
old=280f7478a4c323e22be89a49a336c2724411c7541bde08ec8ef7ce62dc66fad3
old_json=dea194e22aeb938aa51e4a7a66a8e30f1692befca1247028fa505b58db578a07
fetch() {
  gh release download "$1" -D "$2" -p grow-android.apk -p version.json
}
check_archive() {
  echo "$old  $1/grow-android.apk" | sha256sum -c -
  echo "$old_json  $1/version.json" | sha256sum -c -
}

tag=$(gh api "repos/$GH_REPO/releases/latest" --jq .tag_name)
[[ "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]
fetch "$tag" current
fetch android-latest previous
if ! gh release view v1.1 --json tagName >/dev/null 2>&1; then
  check_archive previous
  gh release create v1.1 --latest=false --target 27c17c00b70008a6889ad2d6af4894a120678fd4 \
    --title '向内生长 v1.1 · 旧版存档' --notes '仅供旧版恢复和迁移。新安装请使用最新正式版本。' \
    previous/grow-android.apk previous/version.json
fi
fetch v1.1 archive
check_archive archive
tools="$ANDROID_HOME/build-tools/$(ls "$ANDROID_HOME/build-tools" | sort -V | tail -1)"
"$tools/apksigner" verify --print-certs current/grow-android.apk > current.cert
grep -iq 'certificate SHA-256 digest: 8c362da187f545058975b067ee890f2dfc9b9865d35879cde25c1d1dd32ab992$' current.cert
"$tools/aapt" dump badging current/grow-android.apk > current.info
code=$(jq -er '.versionCode' current/version.json)
size=$(stat -c%s current/grow-android.apk)
grep -F "package: name='cn.grow.personal.focus' versionCode='$code' versionName='${tag#v}'" current.info
jq -e --arg name "${tag#v}" --argjson size "$size" --argjson prev "$(jq .versionCode previous/version.json)" \
  '.versionName==$name and .versionCode>12 and .versionCode>=$prev and .apkName=="grow-android.apk" and .apkSize==$size' current/version.json
mkdir channel
cp current/grow-android.apk channel/
jq '.notes="新版与旧版并存。请先在旧版「我的 → 备份 | 恢复」导出完整备份。安装后打开「向内生长·专注」，在「我的 → 数据导入」导入 JSON。核对前请保留旧版。"' current/version.json > channel/version.json
test "$(gh api "repos/$GH_REPO/releases/latest" --jq .tag_name)" = "$tag"
for asset in grow-android.apk version.json; do
  if ! cmp -s "previous/$asset" "channel/$asset"; then
    gh release upload android-latest "channel/$asset" --clobber
  fi
done
gh release edit android-latest --latest=false --title "向内生长 · 旧版更新入口 → $tag" \
  --notes "$(jq -r .notes channel/version.json) [原版 v1.1 存档](https://github.com/$GH_REPO/releases/tag/v1.1)"
test "$(gh api "repos/$GH_REPO/releases/latest" --jq .tag_name)" = "$tag"
fetch android-latest checked
for asset in version.json grow-android.apk; do
  cmp "channel/$asset" "checked/$asset"
  curl --fail --silent --show-error --location --proto '=https' --retry 3 \
    -A GrowPersonal-Android/android-latest "https://github.com/$GH_REPO/releases/download/android-latest/$asset" -o "public-$asset"
  cmp "channel/$asset" "public-$asset"
done
echo "ANDROID_UPDATE_OK from=12 to=$code release=$tag apk=$size archive=verified anonymous=verified"
