#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR=$(CDPATH='' cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)
NOTES="$SCRIPT_DIR/release-notes.sh"
TEST_ROOT=$(mktemp -d "${TMPDIR:-/tmp}/release-notes-test.XXXXXX")
trap 'rm -rf "$TEST_ROOT"' EXIT

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

cd "$TEST_ROOT"
git init -q
git config user.name 'Release Test'
git config user.email 'release-test@example.invalid'
git config tag.gpgSign false
git -c commit.gpgSign=false commit -q --allow-empty -m 'fix: internal' -m 'Private commit body'
export GITHUB_REPOSITORY=example/module
GITHUB_SHA=$(git rev-parse HEAD)
export GITHUB_SHA
unset RELEASE_AUTO_CHANGELOG CI_AUTO_CHANGELOG

notes=$'## 改进\n\n- 保留 **Markdown** 和 `$HOME`。  \n  第二行\n- $(touch injected)'
git tag -a v1 --cleanup=verbatim -m "v1

$notes"
git tag -a v2 --cleanup=verbatim -m "$notes"
git tag -a v3 -m ''
git tag -a v4 -m v4
git tag v5
git tag -a v6 --cleanup=verbatim -m $'v6\r\n\r\n \t\r\n'
git tag -a v7 --cleanup=verbatim -m $'\n  v7 \t\n\n'
git tag -a v8 --cleanup=verbatim -m "$notes
-----BEGIN SSH SIGNATURE-----
test
-----END SSH SIGNATURE-----"

for tag in v1 v2 v8; do
  for auto in true false; do
    actual=$(GITHUB_REF_NAME=$tag RELEASE_AUTO_CHANGELOG=$auto "$NOTES" tagged)
    [[ $actual == "$notes" ]] || fail "$tag should preserve the supplied notes"
  done
done
[[ ! -e injected ]] || fail 'tag content was evaluated'

for tag in v3 v4 v5 v6 v7; do
  actual=$(GITHUB_REF_NAME=$tag CI_AUTO_CHANGELOG=false "$NOTES" tagged)
  [[ -z $actual ]] || fail "$tag should fall back to git-cliff"
  if GITHUB_REF_NAME=$tag RELEASE_AUTO_CHANGELOG=false "$NOTES" tagged >out 2>err; then
    fail "$tag should require notes when automatic generation is disabled"
  fi
  [[ ! -s out && -s err ]] || fail "expected an error for $tag"
done

actual=$(GITHUB_REF_NAME=v1 RELEASE_AUTO_CHANGELOG=false "$NOTES" pre-release)
[[ -z $actual ]] || fail 'CI should use git-cliff by default even on an annotated commit'
actual=$(CI_AUTO_CHANGELOG=false "$NOTES" pre-release)
[[ $actual == *"https://github.com/example/module/commit/$GITHUB_SHA"* ]] ||
  fail 'CI without git-cliff should link to the exact commit'
if GITHUB_REF_NAME=missing "$NOTES" tagged >out 2>err; then
  fail 'a missing Git ref should not silently fall back to git-cliff'
fi
if CI_AUTO_CHANGELOG=invalid "$NOTES" pre-release >out 2>err; then
  fail 'an invalid setting should not silently select a release mode'
fi

echo 'Release notes tests passed'
