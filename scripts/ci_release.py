"""Publish versioned CI packages and keep the module manager's feed consistent."""
import argparse
import hashlib
import json
import os
import re
import subprocess
import tempfile
import time
import zipfile
from datetime import datetime, timedelta, timezone
from pathlib import Path


def pages_url(repo):
    owner, name = repo.split("/")
    return f"https://{owner}.github.io/{name}/ci.json"


def download_base(repo, tag):
    return f"https://github.com/{repo}/releases/download/{tag}/"


def check_bundle(root, repo, code):
    package, = root.glob("*.zip")
    feed = json.loads((root / "update.json").read_bytes())
    base = download_base(repo, f"ci-{code}")
    with zipfile.ZipFile(package) as archive:
        lines = archive.read("module.prop").decode().splitlines()
        props = dict(line.split("=", 1) for line in lines if "=" in line)
    if (props["versionCode"] != str(code) or props["updateJson"] != pages_url(repo)
            or feed["version"] != props["version"] or feed["versionCode"] != code
            or feed["zipUrl"] != base + package.name or feed["changelog"] != base + "changelog.md"
            or not (root / "changelog.md").read_text().strip()):
        raise ValueError("Module, update feed and release assets do not match")
    return package


def check_assets(root, assets):
    digests = {item["name"]: item["digest"] for item in assets}
    package, = root.glob("*.zip")
    for path in (package, root / "update.json", root / "changelog.md"):
        expected = "sha256:" + hashlib.sha256(path.read_bytes()).hexdigest()
        if digests.get(path.name) != expected:
            raise ValueError(f"Missing or incorrect release asset: {path.name}")


def bridge_feed(feed, repo, previous):
    base = download_base(repo, "ci")
    bridge = {**feed, "zipUrl": base + feed["zipUrl"].rsplit("/", 1)[1], "changelog": base + "changelog.md"}
    # An interrupted migration may have already switched the feed but not finalized the release.
    if previous != bridge and feed["versionCode"] <= previous["versionCode"]:
        raise ValueError("The migration build must be newer than the legacy CI build")
    return bridge


def expired_tags(releases, current, now):
    cutoff = now - timedelta(days=1)
    expired = []
    for release in releases:
        match = re.fullmatch(r"ci-([1-9][0-9]*)", release["tag_name"])
        if (not match or not release["prerelease"] or release["draft"]
                or release["name"] != f"CI Build {match[1]}" or int(match[1]) >= current):
            continue
        names = {asset["name"] for asset in release["assets"]}
        if not {"update.json", "changelog.md"} <= names or len(names) != 3:
            continue
        package, = names - {"update.json", "changelog.md"}
        if not re.fullmatch(rf".+-ci-{match[1]}-[0-9a-f]+-release\.zip", package):
            continue
        published = datetime.strptime(release["published_at"], "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=timezone.utc)
        if published < cutoff:
            expired.append(int(match[1]))
    # Retain the last build from before the cache window even after a long publishing gap.
    for code in sorted(expired)[:-1]:
        yield f"ci-{code}"


def gh(*args):
    return subprocess.check_output(["gh", *args])


def api(repo, path, *args):
    return json.loads(gh("api", f"repos/{repo}/{path}", *args))


def check_release(release, tag):
    if release["tag_name"] != tag or release["draft"] or not release["prerelease"]:
        raise ValueError(f"{tag} is not a published pre-release")


def stage(root, repo, code, sha, release, output):
    tag = f"ci-{code}"
    check_release(release, tag)
    if api(repo, f"git/ref/tags/{tag}")["object"]["sha"] != sha:
        raise ValueError(f"{tag} already belongs to another commit")
    check_bundle(root, repo, code)
    check_assets(root, release["assets"])
    output.mkdir(parents=True, exist_ok=False)
    (output / "ci.json").write_bytes((root / "update.json").read_bytes())


def read_pages(repo):
    return subprocess.check_output(["curl", "-fsSL", "--proto", "=https", "--max-time", "10",
                                    "-H", "Cache-Control: no-cache", pages_url(repo)])


def verify_pages(repo, expected, attempts=6):
    for attempt in range(attempts):
        if attempt:
            time.sleep(3)
        try:
            if read_pages(repo) == expected:
                return
        except subprocess.CalledProcessError:
            continue
    raise ValueError("Pages is not serving the verified update feed")


def lookup(repo, path):
    try:
        return api(repo, path)
    except subprocess.CalledProcessError as err:
        # Only a confirmed 404 permits creating a missing tag or release.
        if json.loads(err.output).get("status") != "404":
            raise
        return None


def publish(repo, sha, code, root, output):
    tag = f"ci-{code}"
    ref = lookup(repo, f"git/ref/tags/{tag}")
    if ref and ref["object"]["sha"] != sha:
        raise ValueError(f"Refusing to reuse {tag} for a different commit")
    release = lookup(repo, f"releases/tags/{tag}") if ref else None
    if release:
        # A retry after a failed deployment must use the original immutable assets.
        with tempfile.TemporaryDirectory() as temp:
            gh("release", "download", tag, "--repo", repo, "--dir", temp)
            stage(Path(temp), repo, code, sha, release, output)
        return

    package = check_bundle(root, repo, code)
    gh("release", "create", tag, "--repo", repo, "--target", sha, "--prerelease", "--latest=false",
       "--title", f"CI Build {code}", "--notes-file", root / "changelog.md",
       package, root / "changelog.md", root / "update.json")
    stage(root, repo, code, sha, api(repo, f"releases/tags/{tag}"), output)


def prune(repo, code):
    tag = f"ci-{code}"
    feed = gh("release", "download", tag, "--repo", repo, "--pattern", "update.json", "--output", "-")
    if json.loads(feed)["versionCode"] != code:
        raise ValueError(f"Incorrect update feed for {tag}")
    verify_pages(repo, feed)
    pages = api(repo, "releases?per_page=100", "--paginate", "--slurp")
    releases = (release for page in pages for release in page)
    for old_tag in expired_tags(releases, code, datetime.now(timezone.utc)):
        print(f"Removing expired {old_tag}")
        gh("release", "delete", old_tag, "--repo", repo, "--yes", "--cleanup-tag")


def replace_legacy_asset(repo, path):
    def assets():
        return {a["name"]: a for a in api(repo, "releases/tags/ci")["assets"]}

    def rename(asset, name):
        api(repo, f"releases/assets/{asset['id']}", "--method", "PATCH", "-f", f"name={name}")

    current = assets()
    old = current.get(path.name)
    backup = "previous-" + path.name
    if old is None and backup in current and path.suffix != ".zip":
        # A stopped process may have moved the old asset without publishing its replacement.
        old = current[backup]
        rename(old, path.name)
    digest = "sha256:" + hashlib.sha256(path.read_bytes()).hexdigest()
    if old and old["digest"] == digest:
        return
    if old is None:
        gh("release", "upload", "ci", path, "--repo", repo)
        if assets().get(path.name, {}).get("digest") != digest:
            raise ValueError(f"Incorrect migration asset: {path.name}")
        return
    if path.suffix == ".zip":
        raise ValueError(f"Refusing to overwrite a different package named {path.name}")

    # --clobber deletes the live manifest before the replacement has uploaded.
    staged = path.with_name("next-" + path.name)
    staged.write_bytes(path.read_bytes())
    if staged.name not in current:
        gh("release", "upload", "ci", staged, "--repo", repo)
    replacement = assets()[staged.name]
    if replacement["digest"] != digest:
        raise ValueError(f"Unexpected staged asset: {staged.name}")
    rename(old, backup)
    try:
        rename(replacement, path.name)
    except subprocess.CalledProcessError:
        if path.name not in assets():
            rename(old, path.name)
        raise
    gh("release", "delete-asset", "ci", backup, "--yes", "--repo", repo)


def migrate(repo, code, apply):
    tag = f"ci-{code}"
    legacy = api(repo, "releases/tags/ci")
    check_release(legacy, "ci")
    if legacy["immutable"] or legacy["name"] == "CI channel migration":
        raise ValueError("The legacy ci release is already frozen")
    release = api(repo, f"releases/tags/{tag}")
    check_release(release, tag)
    sha = api(repo, f"git/ref/tags/{tag}")["object"]["sha"]
    with tempfile.TemporaryDirectory() as temp:
        root = Path(temp)
        gh("release", "download", tag, "--repo", repo, "--dir", temp)
        package = check_bundle(root, repo, code)
        check_assets(root, release["assets"])
        manifest = root / "update.json"
        verify_pages(repo, manifest.read_bytes())
        names = {asset["name"] for asset in legacy["assets"]}
        source = "update.json" if "update.json" in names else "previous-update.json"
        old = json.loads(gh("release", "download", "ci", "--repo", repo, "--pattern", source, "--output", "-"))
        if not old["zipUrl"].startswith(download_base(repo, "ci")):
            raise ValueError("Unrecognized legacy feed")
        bridge = bridge_feed(json.loads(manifest.read_bytes()), repo, old)
        manifest.write_text(json.dumps(bridge, indent=2) + "\n")
        if old == bridge:
            check_assets(root, legacy["assets"])
            if api(repo, "git/ref/tags/ci")["object"]["sha"] != sha:
                raise ValueError("The existing migration manifest belongs to a different commit")
        print(f"{repo}: migrate ci from {old['versionCode']} to {code} ({sha}) via {pages_url(repo)}")
        if not apply:
            return
        # Only fast-forward the existing ci tag. Editing the release itself can lock all assets.
        if old != bridge:
            api(repo, "git/refs/tags/ci", "--method", "PATCH", "-f", f"sha={sha}", "-F", "force=false")
            replace_legacy_asset(repo, package)
            replace_legacy_asset(repo, root / "changelog.md")
            replace_legacy_asset(repo, manifest)
            check_assets(root, api(repo, "releases/tags/ci")["assets"])
        gh("release", "edit", "ci", "--repo", repo, "--title", "CI channel migration",
           "--notes-file", root / "changelog.md")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    actions = parser.add_subparsers(dest="action", required=True)
    actions.add_parser("publish")
    actions.add_parser("prune")
    bridge = actions.add_parser("migrate", help="Preview or finalize the legacy ci release once")
    bridge.add_argument("repository", help="GitHub OWNER/REPO")
    bridge.add_argument("version_code", type=int, help="Current Pages build number")
    bridge.add_argument("--apply", action="store_true", help="Update the existing ci release")
    args = parser.parse_args()
    if args.action == "migrate":
        migrate(args.repository, args.version_code, args.apply)
        return
    repo = os.environ["GITHUB_REPOSITORY"]
    code = int(subprocess.check_output(["git", "rev-list", "--count", "HEAD"]))
    if args.action == "publish":
        publish(repo, os.environ["GITHUB_SHA"], code, Path("module/release"), Path("build/pages"))
    else:
        prune(repo, code)


if __name__ == "__main__":
    main()
