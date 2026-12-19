#!/usr/bin/env bash
# Validate the entire transition before any release is created.
set -euo pipefail
previous=$1
current=$2
previous_tag=$3
tools="$ANDROID_HOME/build-tools/35.0.0"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
inspect() {
  "$tools/apksigner" verify --print-certs "$1" > "$tmp/$2.cert"
  "$tools/aapt" dump badging "$1" > "$tmp/$2.info"
  awk '/certificate SHA-256 digest:/ && !/Source Stamp/ {print tolower($NF)}' "$tmp/$2.cert" > "$tmp/$2.sha"
  [[ "$(cat "$tmp/$2.sha")" =~ ^[a-f0-9]{64}$ ]]
}
inspect "$previous" old
inspect "$current" new
stable=cn.grow.personal.focus.stable
grep -F "package: name='$stable'" "$tmp/new.info"
if grep -Ei 'application-debuggable|application-testOnly' "$tmp/new.info" || grep -Eiq 'CN=Android Debug|CN=Migration Test|CN=Disposable Test' "$tmp/new.cert"; then
  echo 'Rejecting test build or test identity'
  exit 1
fi
code=$(awk -F"'" '/^package: name=/{print $4}' "$tmp/new.info")
name=$(awk -F"'" '/^package: name=/{print $6}' "$tmp/new.info")
old_code=$(awk -F"'" '/^package: name=/{print $4}' "$tmp/old.info")
[[ "$name" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && "$code" =~ ^[0-9]+$ && "$old_code" =~ ^[0-9]+$ ]]
test "$code" -gt "$old_code"
if [[ "$previous_tag" == v1.3.0 ]]; then
  echo "0afe8e711fdeba23c5330decf7cef39289b92647f1adfd952a50640e8f24362a  $previous" | sha256sum -c -
  grep -F "package: name='cn.grow.personal.focus' versionCode='14' versionName='1.3.0'" "$tmp/old.info"
  test "$(cat "$tmp/old.sha")" = 2f64558411cc230329b4d41b457c8c22f5d223a86756a1ee48b4babba97dad78
  test "$name" = 1.5.0
  test "$code" = 17
else
  grep -F "package: name='$stable' versionCode='$old_code' versionName='${previous_tag#v}'" "$tmp/old.info"
  cmp "$tmp/old.sha" "$tmp/new.sha" || { echo 'Signing identity changed'; exit 1; }
  test "$(printf '%s\n' "${previous_tag#v}" "$name" | sort -Vu | tail -1)" = "$name"
  test "$previous_tag" != "v$name"
fi
notes="1.6.2 顶部可直接查找待办，长按底部标签打开工具，搜索并置顶常用功能。在「全部」和「今天」点「之前未完成」，可先看今天总时长，再把选中的任务安排到今天或明天。支持按搜索结果批量加入。保存只更新计划日期，原截止、提醒和时间块保持不变。1.5、1.6 正式版可覆盖升级。1.3 或预览版请先保存草稿，导出完整 JSON 备份，在新应用「我的 → 从旧版迁移」导入。1.3 定时工作需手动重建。"
jq -n --arg name "$name" --argjson code "$code" --arg package "$stable" \
  --arg notes "$notes" --argjson size "$(stat -c %s "$current")" \
  --arg hash "$(sha256sum "$current" | cut -d' ' -f1)" --arg cert "$(cat "$tmp/new.sha")" \
  '{versionName:$name,versionCode:$code,packageId:$package,apkName:"grow-android.apk",apkSize:$size,apkSha256:$hash,certificateSha256:$cert,notes:$notes,updatedAt:(now|todate)}' > version.json
cat version.json
