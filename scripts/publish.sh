#!/usr/bin/env bash
# 一键发布脚本：构建 -> 签名 -> 更新发布页 -> 提交推送 GitHub -> 创建 Release 并上传 APK
#
# 用法：
#   scripts/publish.sh -n "本次更新说明"
#   scripts/publish.sh -n "本次更新说明" --skip-build      # 复用已有构建产物
#   scripts/publish.sh -n "本次更新说明" --no-upload       # 只生成站点文件，不推送
#
# 环境变量（均有默认值，见下）：GH_TOKEN / GITHUB_TOKEN、ANDROID_HOME、KEYSTORE 等。

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

# ---------- 配置 ----------
REPO="${GH_REPO:-nim661585-bit/WatchBudsController}"
ANDROID_HOME="${ANDROID_HOME:-/root/android-sdk}"
export ANDROID_HOME
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"
BUILD_TOOLS="${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}"
# 项目使用 Gradle 8.7（/opt/gradle-8.7 为本机常见安装位置），可用 GRADLE 覆盖
if [ -z "${GRADLE:-}" ]; then
  if [ -x /opt/gradle-8.7/bin/gradle ]; then
    GRADLE=/opt/gradle-8.7/bin/gradle
  else
    GRADLE=gradle
  fi
fi
GRADLE_FLAGS="${GRADLE_FLAGS:---offline -x lintVitalAnalyzeRelease -x lintVitalReportRelease -x lintVitalRelease}"
KEYSTORE="${KEYSTORE:-/root/.android/debug.keystore}"
KEY_ALIAS="${KEY_ALIAS:-androiddebugkey}"
KS_PASS="${KS_PASS:-android}"
KEY_PASS="${KEY_PASS:-android}"
SITE_DIR="${SITE_DIR:-/workspace/clip-download-site}"
DELIVER_DIR="${DELIVER_DIR:-/workspace}"
UPDATE_HOST="${UPDATE_HOST:-ab16d849dd3e1cd50.app.workbuddy.host}"
SHARECODE="${SHARECODE:-BCY63AXKTR}"

NOTES=""
SKIP_BUILD=0
NO_UPLOAD=0
FORCE=0

usage() {
  sed -n '2,10p' "$0" | sed 's/^# \{0,1\}//'
  exit "${1:-0}"
}

die() { echo "错误：$*" >&2; exit 1; }

while [ $# -gt 0 ]; do
  case "$1" in
    -n|--notes) NOTES="${2:-}"; shift 2 ;;
    --notes-file) NOTES="$(cat "${2:-}")"; shift 2 ;;
    --skip-build) SKIP_BUILD=1; shift ;;
    --no-upload) NO_UPLOAD=1; shift ;;
    --force) FORCE=1; shift ;;
    -h|--help) usage 0 ;;
    *) die "未知参数：$1（使用 --help 查看用法）" ;;
  esac
done

[ -n "${NOTES//[[:space:]]/}" ] || die "必须通过 -n/--notes 提供本次更新说明"
for tool in "$GRADLE" python3 git curl jq sha256sum; do
  command -v "$tool" >/dev/null 2>&1 || die "缺少命令：$tool"
done
for f in "$BUILD_TOOLS/zipalign" "$BUILD_TOOLS/apksigner" "$BUILD_TOOLS/aapt"; do
  [ -x "$f" ] || die "找不到构建工具：$f"
done

# ---------- 版本号 ----------
version_name=$(sed -nE 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' app/build.gradle.kts | head -1)
version_code=$(sed -nE 's/^[[:space:]]*versionCode[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p' app/build.gradle.kts | head -1)
[ -n "$version_name" ] && [ -n "$version_code" ] || die "无法从 app/build.gradle.kts 读取 versionName/versionCode"

if [ -f "$SITE_DIR/update.json" ]; then
  old_code=$(jq -r '.versionCode // 0' "$SITE_DIR/update.json")
  if [ "$old_code" -ge "$version_code" ] && [ "$FORCE" -ne 1 ]; then
    die "版本号未提升：当前 versionCode=$version_code，线上已是 $old_code。请先提升 app/build.gradle.kts 中的 versionCode/versionName，或加 --force 强制重发。"
  fi
fi

TAG="v${version_name}"
echo "==> 发布 ${TAG} (versionCode ${version_code})"

# 上传前检查凭据（避免构建完才发现无法推送）
# 顺序：GH_TOKEN / GITHUB_TOKEN 环境变量 -> 本机凭据文件 -> gh auth token
TOKEN_FILE="${WATCHBUDS_TOKEN_FILE:-${XDG_CONFIG_HOME:-$HOME/.config}/watchbuds/github_token}"
TOKEN="${GH_TOKEN:-${GITHUB_TOKEN:-}}"
if [ "$NO_UPLOAD" -ne 1 ] && [ -z "$TOKEN" ] && [ -s "$TOKEN_FILE" ]; then
  TOKEN="$(tr -d '[:space:]' < "$TOKEN_FILE")"
fi
if [ "$NO_UPLOAD" -ne 1 ] && [ -z "$TOKEN" ]; then
  TOKEN="$(gh auth token 2>/dev/null || true)"
fi
if [ "$NO_UPLOAD" -ne 1 ] && [ -z "$TOKEN" ]; then
  die "未找到 GitHub 凭据：请设置 GH_TOKEN（或 GITHUB_TOKEN）、写入 ${TOKEN_FILE}，或先执行 gh auth login。也可加 --no-upload 只生成站点文件。"
fi

# ---------- 构建 ----------
if [ "$SKIP_BUILD" -ne 1 ]; then
  echo "==> 运行单元测试并构建 Release"
  # shellcheck disable=SC2086
  "$GRADLE" testDebugUnitTest assembleRelease $GRADLE_FLAGS
fi
UNSIGNED="app/build/outputs/apk/release/app-release-unsigned.apk"
[ -f "$UNSIGNED" ] || die "找不到构建产物：$UNSIGNED"
echo "==> 单元测试与构建通过"

# ---------- 签名 ----------
mkdir -p "$SITE_DIR" "$DELIVER_DIR"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
APK_NAME="huawei-buds-controller-${TAG}.apk"
APK_PATH="$SITE_DIR/$APK_NAME"

"$BUILD_TOOLS/zipalign" -f -p 4 "$UNSIGNED" "$TMP_DIR/aligned.apk"
rm -f "$APK_PATH" "$APK_PATH.idsig"
"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
  --out "$APK_PATH" "$TMP_DIR/aligned.apk"

"$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$APK_PATH" > "$TMP_DIR/verify.txt" \
  || die "APK 签名校验失败"
grep -q 'Verified using v2 scheme (APK Signature Scheme v2): true' "$TMP_DIR/verify.txt" || die "APK 未通过 v2 签名校验"
grep -q 'Verified using v3 scheme (APK Signature Scheme v3): true' "$TMP_DIR/verify.txt" || die "APK 未通过 v3 签名校验"

badging="$("$BUILD_TOOLS/aapt" dump badging "$APK_PATH")"
pkg_ver="$(printf '%s\n' "$badging" | sed -nE "s/^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'.*/\2 \3/p" | head -1)"
[ "$pkg_ver" = "${version_code} ${version_name}" ] || die "APK 内版本信息不符：${pkg_ver}，期望 ${version_code} ${version_name}"

sha="$(sha256sum "$APK_PATH" | awk '{print $1}')"
size="$(stat -c %s "$APK_PATH")"
echo "==> APK 已签名：$APK_PATH（${size} 字节，sha256 ${sha}）"

# 交付副本（中文名，方便直接发给用户）
cp -f "$APK_PATH" "$DELIVER_DIR/手表耳机控制器-${TAG}.apk"

# ---------- 更新发布页 ----------
download_url="https://${UPDATE_HOST}/${APK_NAME}?sharecode=${SHARECODE}"

python3 - "$SITE_DIR/update.json" "$version_code" "$version_name" "$download_url" "$sha" "$size" "$NOTES" <<'PY'
import json, sys
path, code, name, url, sha, size, notes = sys.argv[1:8]
data = {
    "versionCode": int(code),
    "versionName": name,
    "downloadUrl": url,
    "sha256": sha,
    "size": int(size),
    "releaseNotes": notes.strip(),
}
with open(path, "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False, indent=2)
    f.write("\n")
PY

if [ -f "$SITE_DIR/index.html" ]; then
  python3 - "$SITE_DIR/index.html" "$version_name" "$version_code" "$APK_NAME" "$NOTES" <<'PY'
import html, re, sys
path, ver, code, apk, notes = sys.argv[1:6]
s = open(path, encoding="utf-8").read()

# 下载链接与版本号
s = re.sub(r"huawei-buds-controller-v[0-9A-Za-z._-]+\.apk", apk, s)
s = re.sub(r'(<div class="ver">)v[^<·]*', lambda m: m.group(1) + "v" + ver + " ", s, count=1)
s = re.sub(r"versionCode\s+\d+", "versionCode " + code, s)

# 首屏说明段落
safe = html.escape(notes.strip()).replace("\n", " ")
s = re.sub(r'(<div class="hero">\s*<p>).*?(</p>)', lambda m: m.group(1) + safe + m.group(2), s, count=1, flags=re.S)

# “本次新增”列表
items = [i.strip() for i in re.split(r"(?<=[。！？!?])\s*|\n+", notes.strip()) if i.strip()]
lis = "\n".join("      <li>" + html.escape(i) + "</li>" for i in items)
s = re.sub(r"(<h2>本次新增</h2>\s*)<ul>.*?</ul>",
           lambda m: m.group(1) + "<ul>\n" + lis + "\n    </ul>",
           s, count=1, flags=re.S)

open(path, "w", encoding="utf-8").write(s)
PY
fi

echo "==> 发布页文件已更新：$SITE_DIR（update.json / index.html / $APK_NAME）"

# 同步 README 中的版本号与下载链接
if [ -f README.md ]; then
  python3 - "$version_name" "$version_code" "$APK_NAME" <<'PY'
import re, sys
ver, code, apk = sys.argv[1:4]
p = "README.md"
s = open(p, encoding="utf-8").read()
s = re.sub(r"huawei-buds-controller-v[0-9A-Za-z._-]+\.apk", apk, s)
s = re.sub(r"(当前版本：)[0-9A-Za-z._-]+（versionCode \d+）",
           lambda m: m.group(1) + ver + "（versionCode " + code + "）", s)
open(p, "w", encoding="utf-8").write(s)
PY
  echo "==> README 版本号与下载链接已同步"
fi

if [ "$NO_UPLOAD" -eq 1 ] && [ -z "${VERIFY_SITE:-}" ]; then
  VERIFY_SITE=0
fi

# 发布页生效校验：默认在使用默认站点目录时开启，也可用 VERIFY_SITE=1/0 强制开关
if [ -z "${VERIFY_SITE:-}" ]; then
  if [ "$SITE_DIR" = "/workspace/clip-download-site" ]; then VERIFY_SITE=1; else VERIFY_SITE=0; fi
fi
if [ "$VERIFY_SITE" -eq 1 ]; then
  live_ok=0
  for _ in 1 2 3 4 5; do
    if curl -fsS -m 20 "$download_url" -o "$TMP_DIR/live.apk" 2>/dev/null \
      && [ "$(sha256sum "$TMP_DIR/live.apk" | awk '{print $1}')" = "$sha" ] \
      && curl -fsS -m 20 "https://${UPDATE_HOST}/update.json?sharecode=${SHARECODE}" -o "$TMP_DIR/live-update.json" 2>/dev/null \
      && [ "$(jq -r '.versionCode' "$TMP_DIR/live-update.json" 2>/dev/null)" = "$version_code" ] \
      && [ "$(jq -r '.sha256' "$TMP_DIR/live-update.json" 2>/dev/null)" = "$sha" ]; then
      live_ok=1
      break
    fi
    sleep 3
  done
  [ "$live_ok" -eq 1 ] || die "发布页线上校验失败：${download_url} 或 update.json 与本次构建不一致，请检查站点目录是否已对外提供。"
  echo "==> 发布页线上校验通过（update.json 与 APK 摘要一致）"
fi

if [ "$NO_UPLOAD" -eq 1 ]; then
  echo "==> 已跳过上传（--no-upload）。APK：$APK_PATH"
  exit 0
fi

# ---------- 提交并推送源码 ----------
branch="$(git rev-parse --abbrev-ref HEAD)"
git add -A
if ! git diff --cached --quiet; then
  git commit -m "Release ${TAG}"
  echo "==> 已提交：$(git rev-parse --short HEAD)"
else
  echo "==> 工作区无需要提交的改动"
fi

git tag -f "$TAG" >/dev/null
AUTH_B64="$(printf 'x-access-token:%s' "$TOKEN" | base64 | tr -d '\n')"
push_git() {
  git -c "http.https://github.com/.extraheader=AUTHORIZATION: basic ${AUTH_B64}" \
    push "https://github.com/${REPO}.git" "$@"
}
push_git "HEAD:refs/heads/${branch}"
push_git --force "refs/tags/${TAG}"
echo "==> 源码与标签已推送：branch=${branch}, tag=${TAG}"

# ---------- GitHub Release ----------
api="https://api.github.com/repos/${REPO}"
auth=(-H "Authorization: Bearer ${TOKEN}" -H "Accept: application/vnd.github+json" -H "X-GitHub-Api-Version: 2022-11-28")

release_json="$TMP_DIR/release.json"
http_code="$(curl -sS -m 60 -o "$release_json" -w '%{http_code}' "${auth[@]}" "${api}/releases/tags/${TAG}" || true)"
if [ "$http_code" = "200" ]; then
  release_id="$(jq -r '.id' "$release_json")"
  jq -n --arg body "$NOTES" '{body: $body}' > "$TMP_DIR/patch.json"
  curl -sS -m 60 -o /dev/null -X PATCH "${auth[@]}" -H 'Content-Type: application/json' \
    --data-binary @"$TMP_DIR/patch.json" "${api}/releases/${release_id}" \
    || die "更新 Release 说明失败"
  echo "==> 复用已有 Release（id=${release_id}）"
else
  jq -n --arg tag "$TAG" --arg name "$TAG" --arg body "$NOTES" \
    '{tag_name: $tag, name: $name, body: $body, draft: false, prerelease: false}' > "$TMP_DIR/release-new.json"
  new_code="$(curl -sS -m 60 -o "$release_json" -w '%{http_code}' -X POST "${auth[@]}" \
    -H 'Content-Type: application/json' --data-binary @"$TMP_DIR/release-new.json" "${api}/releases" || true)"
  [ "$new_code" = "201" ] || { echo "Release 响应：$(cat "$release_json")" >&2; die "创建 Release 失败（HTTP ${new_code}）"; }
  release_id="$(jq -r '.id' "$release_json")"
  echo "==> 已创建 Release（id=${release_id}）"
fi

asset_name="WatchBudsController-${TAG}.apk"
# 同名附件已存在时先删除，保证重发幂等
old_asset_id="$(jq -r --arg n "$asset_name" '.assets[]? | select(.name == $n) | .id' "$release_json" | head -1)"
if [ -n "$old_asset_id" ]; then
  curl -sS -m 60 -o /dev/null -X DELETE "${auth[@]}" "${api}/releases/assets/${old_asset_id}" \
    || die "删除旧附件失败"
fi

upload_json="$TMP_DIR/upload.json"
upload_code="$(curl -sS -m 600 --retry 3 --retry-delay 5 -o "$upload_json" -w '%{http_code}' -X POST \
  -H "Authorization: Bearer ${TOKEN}" -H "Accept: application/vnd.github+json" \
  -H "Content-Type: application/vnd.android.package-archive" \
  --data-binary @"$APK_PATH" \
  "https://uploads.github.com/repos/${REPO}/releases/${release_id}/assets?name=${asset_name}" || true)"
if [ "$upload_code" != "201" ]; then
  echo "上传响应：$(cat "$upload_json")" >&2
  [ "$upload_code" = "000" ] && die "上传 APK 超时，可重试脚本（同名附件会自动覆盖）"
  die "上传 APK 失败（HTTP ${upload_code}）"
fi

# 校验远端附件大小与摘要（GitHub 提供 digest 字段时一并比对）
remote_size="$(jq -r '.size' "$upload_json")"
remote_digest="$(jq -r '.digest // empty' "$upload_json")"
[ "$remote_size" = "$size" ] || die "远端附件大小不符：${remote_size}，期望 ${size}"
if [ -n "$remote_digest" ] && [ "sha256:${sha}" != "$remote_digest" ]; then
  die "远端附件摘要不符：${remote_digest}，期望 sha256:${sha}"
fi
echo "==> Release 附件校验通过：${asset_name}（${remote_size} 字节）"

echo
echo "发布完成：${TAG}"
echo "  APK       : ${APK_PATH}"
echo "  交付副本  : ${DELIVER_DIR}/手表耳机控制器-${TAG}.apk"
echo "  下载页    : https://${UPDATE_HOST}/?sharecode=${SHARECODE}"
echo "  Release   : https://github.com/${REPO}/releases/tag/${TAG}"
