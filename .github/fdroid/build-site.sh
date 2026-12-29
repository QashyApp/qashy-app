#!/usr/bin/env bash
# Builds what GitHub Pages serves: the F-Droid repository, with the APKs of the three newest
# published releases, and the page behind the ObtainX badge.
#
# Usage: build-site.sh <folder to build into>
# Needs: GH_TOKEN, GITHUB_REPOSITORY, ANDROID_HOME, fdroid on PATH, and the repository's key in
# QASHY_FDROID_KEYSTORE_BASE64 and QASHY_FDROID_PASSWORD.
set -euo pipefail

site=$1
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# The certificate Qashy's APKs are signed with, as Android 13 to 16 and F-Droid see it.
signer=016baca7e2af9dd680d3c8ddc7df5ece9b741a927762ee6e655353d7b2229454

if [ -z "${QASHY_FDROID_KEYSTORE_BASE64:-}" ] || [ -z "${QASHY_FDROID_PASSWORD:-}" ]; then
  echo "::error::Add the QASHY_FDROID_KEYSTORE_BASE64 and QASHY_FDROID_PASSWORD repository secrets."
  exit 1
fi

cp -r "$here/config.yml" "$here/metadata" "$work/"
mkdir "$work/repo"
# The repository's own icon: the app's.
cp "$here/metadata/com.qashyapp.qashy/en-US/icon.png" "$work/icon.png"

urls=$(gh api "repos/$GITHUB_REPOSITORY/releases?per_page=30" \
  --jq '[.[] | select((.draft or .prerelease) | not)][:3][].assets[] | select(.name | endswith(".apk")) | .browser_download_url')
count=0
for url in $urls; do
  curl -sSfL --retry 3 -o "$work/repo/${url##*/}" "$url"
  count=$((count + 1))
done

printf '%s' "$QASHY_FDROID_KEYSTORE_BASE64" | base64 -d > "$work/keystore.p12"
chmod 600 "$work/keystore.p12" "$work/config.yml"
(cd "$work" && fdroid update)

# An installed Qashy only updates from a repository that names its certificate. Publish nothing otherwise.
if ! jq -e --arg signer "$signer" --argjson count "$count" \
  '.packages["com.qashyapp.qashy"] | .metadata.preferredSigner == $signer and (.versions | length) == $count and $count > 0' \
  "$work/repo/index-v2.json" >/dev/null; then
  echo "::error::The repository does not list the $count released APKs under Qashy's certificate."
  exit 1
fi

mkdir -p "$site/fdroid" "$site/obtainx"
rm -rf "$work/repo/status"
cp -r "$work/repo" "$site/fdroid/"
cp "$here/obtainx.html" "$site/obtainx/index.html"
