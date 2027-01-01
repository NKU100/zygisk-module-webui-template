#!/usr/bin/env bash
set -euo pipefail

repository_root=$(git rev-parse --show-toplevel)
cd "$repository_root"

template_repository=${TEMPLATE_REPOSITORY:-https://github.com/NKU100/zygisk-module-webui-template.git}
template_ref=${TEMPLATE_REF:-master}
template_remote=${TEMPLATE_REMOTE:-template}

fail() {
  echo "template-sync: $*" >&2
  exit 1
}

# Newline-delimited lookup keeps exact file matching compatible with Bash 3.2.
preserved_paths=$'\n'
if [[ -n "${TEMPLATE_PRESERVE_PATHS:-}" ]]; then
  while IFS= read -r preserved_path || [[ -n "$preserved_path" ]]; do
    preserved_path=${preserved_path%$'\r'}
    [[ -n "$preserved_path" ]] || continue
    if [[ "$preserved_path" == /* || "$preserved_path" == */ || "$preserved_path" == "." || "$preserved_path" == ".." \
      || "/$preserved_path/" == *"/../"* || "/$preserved_path/" == *"/./"* ]]; then
      fail "invalid TEMPLATE_PRESERVE_PATHS entry: $preserved_path"
    fi
    preserved_paths+="${preserved_path}"$'\n'
  done <<< "$TEMPLATE_PRESERVE_PATHS"
fi

git diff --quiet --ignore-cr-at-eol --ignore-submodules=all -- \
  || fail "working tree has unstaged changes; commit or stash local changes before synchronizing"
git diff --cached --quiet --ignore-cr-at-eol --ignore-submodules=all -- \
  || fail "working tree has staged changes; commit or stash local changes before synchronizing"
[[ -z "$(git ls-files --others --exclude-standard)" ]] \
  || fail "working tree has untracked files; remove or move them before synchronizing"

if ! git remote get-url "$template_remote" >/dev/null 2>&1; then
  git remote add "$template_remote" "$template_repository"
fi

remote_ref=$template_ref
case "$remote_ref" in
  refs/heads/*)
    remote_ref=${remote_ref#refs/heads/}
    ;;
esac

git fetch --no-tags "$template_remote" \
  "+refs/heads/$remote_ref:refs/remotes/$template_remote/$remote_ref" \
  || fail "could not fetch template ref '$template_ref' from '$template_repository'"

template_commit_ref="$template_remote/$remote_ref"
git rev-parse --verify "$template_commit_ref^{commit}" >/dev/null 2>&1 \
  || fail "template ref '$template_ref' was not found"

target_tree=$(git rev-parse "HEAD^{tree}")
template_tree=$(git rev-parse "$template_commit_ref^{tree}")
if [[ "$target_tree" == "$template_tree" ]]; then
  echo "template-sync: no content changes"
  exit 0
fi

start_commit=$(git rev-parse HEAD)

is_preserved_path() {
  case "$preserved_paths" in
    *$'\n'"$1"$'\n'*) return 0 ;;
    *) return 1 ;;
  esac
}

resolve_preserved_conflicts() {
  local path
  local conflicted_paths
  local unresolved=false

  [[ "$preserved_paths" != $'\n' ]] || return 1

  # git diff can refresh the index after printing paths. Wait for it to release the lock.
  conflicted_paths=$(git diff --name-only --diff-filter=U) || return 1
  [[ -n "$conflicted_paths" ]] || return 1
  while IFS= read -r path; do
    [[ -n "$path" ]] || continue
    if is_preserved_path "$path"; then
      git checkout --ours -- ":(literal)$path" || return 1
      git add -- ":(literal)$path" || return 1
      echo "template-sync: preserved downstream version of $path"
    else
      unresolved=true
      echo "template-sync: unresolved conflict in $path" >&2
    fi
  done <<< "$conflicted_paths"

  [[ "$unresolved" == false ]] || return 1
  git commit --no-edit
}

# A merge can succeed without changing files when template commits were already applied by an
# earlier squash merge. Dropping that merge prevents an empty synchronization Pull Request.
merge_template() {
  if ! git merge --no-edit "$template_commit_ref"; then
    resolve_preserved_conflicts || return 1
  fi
  if [[ "$(git rev-parse "HEAD^{tree}")" == "$target_tree" ]]; then
    git reset --quiet --hard "$start_commit"
    echo "template-sync: template changes are already present; no content changes"
  fi
}

if git merge-base HEAD "$template_commit_ref" >/dev/null 2>&1; then
  merge_template
  exit 0
fi

target_root=$(git rev-list --max-parents=0 --reverse HEAD | tail -n 1)
target_root_tree=$(git show -s --format=%T "$target_root")
template_seed=

while IFS= read -r commit; do
  commit_tree=$(git show -s --format=%T "$commit")
  if [[ "$commit_tree" == "$target_root_tree" ]]; then
    template_seed=$commit
  fi
done < <(git rev-list --reverse "$template_commit_ref")

[[ -n "$template_seed" ]] \
  || fail "could not find a template seed with tree $target_root_tree; the initial snapshot may have changed"

echo "template-sync: using seed $template_seed for target root $target_root"
git replace --graft "$target_root" "$template_seed"

cleanup_replace_ref() {
  git replace -d "$target_root" >/dev/null 2>&1 || true
}
trap cleanup_replace_ref EXIT

merge_template
