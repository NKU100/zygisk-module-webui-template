# Template synchronization

This repository includes a workflow for receiving updates from the template repository through a reviewed Pull Request. It uses Git's three-way merge; it does not copy template files over the module repository.

## Normal operation

`.github/workflows/sync-template.yml` runs every day at 04:17 UTC and can also be started from the Actions page with **Run workflow**. It fetches complete histories, merges the configured template ref, and asks `peter-evans/create-pull-request` to create or update the fixed `chore/template-sync` branch and Pull Request.

Review and merge the Pull Request instead of allowing the workflow to update the default branch directly. Merge it with a merge commit, manually or through auto-merge, so the template commits become ancestors of the default branch. Do not squash or rebase these Pull Requests: the template commits never become ancestors, so every later run merges the same template commits again.

When the merge would not change any file, for example because earlier squash merges already applied the template changes, the script drops the merge and the workflow does not open a Pull Request.

The defaults are defined in the workflow environment:

```yaml
TEMPLATE_REPOSITORY: https://github.com/NKU100/zygisk-module-webui-template.git
TEMPLATE_REF: master
TEMPLATE_SYNC_BRANCH: chore/template-sync
```

Change these values when the template repository or its branch changes.

## Preserving downstream-only files

Some generated repositories replace files such as `README.md` with project-specific content that should not receive template updates. Set `TEMPLATE_PRESERVE_PATHS` in the downstream workflow environment to a newline-separated list of repository-relative file paths:

```yaml
env:
  TEMPLATE_PRESERVE_PATHS: |
    README.md
    docs/local-only.md
```

When a merge conflicts on one of these files, the script keeps the current branch's version and stages it before committing the merge. Other template changes in the same run are still merged. Conflicts outside this list continue to stop the workflow for manual resolution. If the only template changes were to preserved files, the resulting tree is unchanged and the script drops the merge without creating a Pull Request. When `TEMPLATE_PRESERVE_PATHS` is unset or empty, conflict handling is unchanged.

Use exact file paths only. Do not list files that should continue to receive template updates, because this setting intentionally keeps the downstream version on conflict. Set the same environment variable when running `scripts/template-sync.sh` locally.

## First synchronization

Repositories created with **Use this template** do not need an immediate manual graft. The workflow compares the target repository's initial root tree with the template history. If it finds the matching template seed, it creates a temporary local replace ref and lets Git perform a normal three-way merge. The replace ref is removed after both successful and failed merges; a successful merge commit stores the real history relationship.

This also handles a repository that has accumulated target-only commits after creation. Those commits remain in the merge result and are not overwritten.

If the initial tree cannot be found in the template history, the workflow fails without changing the target branch. This usually means the initial snapshot or template history was rewritten, or that the repository was changed during creation. Preserve a backup branch, inspect the workflow log, and perform the first migration manually before enabling later automatic synchronization.

## Conflicts

When the template and module both modify the same file, the synchronization uses Git's normal conflict behavior. It does not select the template side automatically and does not silently exclude module files.

The workflow stops before creating a Pull Request when Git reports a conflict. To resolve it locally:

1. Start from a clean branch based on the module's default branch.
2. Run `scripts/template-sync.sh` with the same `TEMPLATE_REPOSITORY`, `TEMPLATE_REF`, and `TEMPLATE_REMOTE` values.
3. Resolve the conflict, run `git add` on the resolved files, and commit the merge.
4. Push the synchronization branch and open or update the Pull Request.

Do not use a blanket template-wins merge option; it would discard module-specific changes.

## Token permissions

The workflow falls back to `GITHUB_TOKEN`. For ordinary source-file updates, the workflow-level `contents: write` and `pull-requests: write` permissions are sufficient when the repository's Actions settings allow workflows to create Pull Requests.

In the repository, open **Settings → Actions → General → Workflow permissions**, select **Read and write permissions**, and enable **Allow GitHub Actions to create and approve pull requests**. Without these repository-level settings, the workflow can merge template history and push its synchronization branch but cannot open the Pull Request.

Set the `TEMPLATE_SYNC_TOKEN` repository secret when the synchronization Pull Request must modify workflow files under `.github/workflows/`, or when repository policy does not grant the default token the required permissions. The replacement token must have write access to repository contents, Pull Requests, and workflow files according to its token type.

The script only fetches Git history and performs Git merges. It does not execute code from the template repository or import its secrets.
