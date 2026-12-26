#!/usr/bin/env bash
# Tags the version in VERSION and drafts its GitHub release, with the notes in release-notes/ and
# the APK the build uploaded. A version that already has a release is left alone. Nothing is
# published: the owner does that.
#
# Usage: draft-release.sh <artifact id of the APK> <its name, without .apk>
set -euo pipefail

artifact=$1
name=$2
version=$(tr -d '[:space:]' < VERSION)
tag="v$version"
notes="release-notes/$version.md"

released=$(gh api "repos/$GITHUB_REPOSITORY/releases?per_page=100" --jq '.[].tag_name')
if grep -qxF "$tag" <<< "$released"; then
  echo "::notice::$tag already has a release, so it is left as it is."
  exit 0
fi
if [ ! -s "$notes" ]; then
  echo "::error::Add $notes, the notes for this release."
  exit 1
fi

# The APK was uploaded without archiving, so this is the file itself and not a zip.
gh api "repos/$GITHUB_REPOSITORY/actions/artifacts/$artifact/zip" > "$RUNNER_TEMP/$name.apk"
# A tag already on another commit makes the push fail: a tag never moves.
git tag "$tag"
git push origin "refs/tags/$tag"
gh release create "$tag" "$RUNNER_TEMP/$name.apk" \
  --verify-tag --draft --title "Qashy $version" --notes-file "$notes"
