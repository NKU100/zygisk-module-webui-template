#!/usr/bin/env bash
set -euo pipefail

# Print Markdown for the release. Empty output requests the git-cliff fallback.
case "$1" in
  tagged)
    ref="refs/tags/$GITHUB_REF_NAME"
    kind=$(git cat-file -t "$ref")
    # For lightweight tags, Git's contents field would expose the commit message.
    if [[ $kind == tag ]]; then
      message=$(git for-each-ref --format='%(contents)' "$ref")
      signature=$(git for-each-ref --format='%(contents:signature)' "$ref")
      # Keep the first Markdown paragraph unless it is just the version heading.
      notes=$(printf '%s\n' "${message%"$signature"}" | awk -v tag="$GITHUB_REF_NAME" '
        { sub(/\r$/, "") }
        !body && /^[[:space:]]*$/ { next }
        !body && NF == 1 && $1 == tag { tag = ""; next }
        { body = 1; print }
      ')
      if [[ -n $notes ]]; then
        printf '%s\n' "$notes"
        exit 0
      fi
    fi
    auto=${RELEASE_AUTO_CHANGELOG:-true}
    ;;
  pre-release)
    auto=${CI_AUTO_CHANGELOG:-true}
    ;;
  *)
    echo "Unknown release type: $1" >&2
    exit 1
    ;;
esac

shopt -s nocasematch
case "$auto" in
  true) exit 0 ;;
  false) ;;
  *)
    echo "Expected true or false for automatic changelog generation, got '$auto'." >&2
    exit 1
    ;;
esac

if [[ $1 == tagged ]]; then
  echo "Tag $GITHUB_REF_NAME has no release notes. Supply an annotation or enable RELEASE_AUTO_CHANGELOG." >&2
  exit 1
fi

printf 'CI build for [%.7s](https://github.com/%s/commit/%s).\n' \
  "$GITHUB_SHA" "$GITHUB_REPOSITORY" "$GITHUB_SHA"
