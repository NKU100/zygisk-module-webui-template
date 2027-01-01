import hashlib
import json
import subprocess
import tempfile
import unittest
import zipfile
from datetime import datetime, timezone
from pathlib import Path
from unittest.mock import patch

import ci_release as ci


class ReleaseTests(unittest.TestCase):
    repo = "Example-Org/Driver_Kit.2"
    pages = "https://Example-Org.github.io/Driver_Kit.2/ci.json"

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.package = self.root / "Sample-ci-30-abcdef1-release.zip"
        self.feed = self.root / "update.json"
        self.notes = self.root / "changelog.md"
        self.notes.write_text("New version")
        self.write_package()
        base = "https://github.com/Example-Org/Driver_Kit.2/releases/download/ci-30/"
        self.data = dict(version="ci (30-abcdef1-release)", versionCode=30,
                         zipUrl=base + self.package.name, changelog=base + "changelog.md")
        self.feed.write_text(json.dumps(self.data))

    def write_package(self, url=pages, code=30):
        with zipfile.ZipFile(self.package, "w") as archive:
            archive.writestr("module.prop", "id=sample\nversion=ci (30-abcdef1-release)\n"
                             f"versionCode={code}\nupdateJson={url}\n")

    def test_package_and_both_links_must_belong_to_the_same_build(self):
        self.assertEqual(ci.check_bundle(self.root, self.repo, 30), self.package)
        for field, value in (("versionCode", 29), ("version", "wrong"),
                             ("zipUrl", self.data["zipUrl"].replace("ci-30/", "ci/")),
                             ("changelog", self.data["changelog"].replace("ci-30/", "ci-29/"))):
            self.feed.write_text(json.dumps({**self.data, field: value}))
            with self.subTest(field=field), self.assertRaises(ValueError):
                ci.check_bundle(self.root, self.repo, 30)

    def test_wrong_installed_feed_or_version_blocks_publication(self):
        for url, code in ((self.pages, 29), ("https://github.com/Example-Org/Driver_Kit.2/releases/download/ci/update.json", 30)):
            self.write_package(url, code)
            with self.assertRaises(ValueError):
                ci.check_bundle(self.root, self.repo, 30)

    def test_changed_asset_or_missing_notes_are_rejected(self):
        assets = [{"name": f.name, "digest": "sha256:" + hashlib.sha256(f.read_bytes()).hexdigest()}
                  for f in (self.package, self.notes, self.feed)]
        ci.check_assets(self.root, assets)
        with self.assertRaises(ValueError):
            ci.check_assets(self.root, assets[:1])
        self.notes.write_text("Another build")
        with self.assertRaises(ValueError):
            ci.check_assets(self.root, assets)

    def test_bridge_links_survive_removal_of_the_numbered_release(self):
        manifest = ci.bridge_feed(self.data, self.repo, {"versionCode": 29})
        prefix = "https://github.com/Example-Org/Driver_Kit.2/releases/download/ci/"
        self.assertEqual(manifest["zipUrl"], prefix + self.package.name)
        self.assertEqual(manifest["changelog"], prefix + "changelog.md")
        self.assertEqual(manifest["versionCode"], 30)
        self.assertEqual(ci.bridge_feed(self.data, self.repo, manifest), manifest)
        for installed in (30, 31):
            with self.assertRaises(ValueError):
                ci.bridge_feed(self.data, self.repo, {"versionCode": installed})

    def test_only_verified_matching_release_can_supply_the_pages_artifact(self):
        release = dict(tag_name="ci-30", prerelease=True, draft=False, immutable=True,
                       assets=[{"name": f.name, "digest": "sha256:" + hashlib.sha256(f.read_bytes()).hexdigest()}
                               for f in (self.package, self.notes, self.feed)])
        output = self.root / "site"
        with patch.object(ci, "api", return_value={"object": {"sha": "different"}}):
            with self.assertRaises(ValueError):
                ci.stage(self.root, self.repo, 30, "abcdef1", release, output)
        self.assertFalse(output.exists())
        with patch.object(ci, "api", return_value={"object": {"sha": "abcdef1"}}):
            with self.assertRaises(ValueError):
                ci.stage(self.root, self.repo, 30, "abcdef1", {**release, "draft": True}, output)
            self.assertFalse(output.exists())
            ci.stage(self.root, self.repo, 30, "abcdef1", release, output)
        self.assertEqual(list(output.iterdir()), [output / "ci.json"])
        self.assertEqual((output / "ci.json").read_bytes(), self.feed.read_bytes())

    def test_bad_feed_after_deployment_blocks_cleanup(self):
        with patch.object(ci, "read_pages", return_value=b'{"versionCode": 29}'):
            with self.assertRaises(ValueError):
                ci.verify_pages(self.repo, self.feed.read_bytes(), attempts=1)

    def test_failed_manifest_rename_restores_old_feed_and_allows_retry(self):
        original = b'{"versionCode":29}'
        files = {1: ("update.json", original), 2: ("next-update.json", self.feed.read_bytes())}

        def api(repo, path, *args):
            if path == "releases/tags/ci":
                return {"assets": [dict(id=i, name=name, digest="sha256:" + hashlib.sha256(data).hexdigest())
                                   for i, (name, data) in files.items()]}
            asset_id = int(path.split("/")[-1])
            if asset_id == 2 and fail:
                raise subprocess.CalledProcessError(1, "gh")
            files[asset_id] = (args[-1].split("=", 1)[1], files[asset_id][1])

        with patch.object(ci, "api", side_effect=api), patch.object(ci, "gh"):
            fail = True
            with self.assertRaises(subprocess.CalledProcessError):
                ci.replace_legacy_asset(self.repo, self.feed)
            self.assertEqual(files[1], ("update.json", original))
            fail = False
            ci.replace_legacy_asset(self.repo, self.feed)
            self.assertEqual(files[2], ("update.json", self.feed.read_bytes()))

    def test_retry_after_interruption_between_asset_renames(self):
        staged = dict(id=2, name="next-update.json",
                      digest="sha256:" + hashlib.sha256(self.feed.read_bytes()).hexdigest())
        backup = dict(id=1, name="previous-update.json", digest="sha256:old")
        assets = [backup, staged]

        def api(repo, path, *args):
            if path == "releases/tags/ci":
                return {"assets": assets}
            asset = assets[int(path.split("/")[-1]) - 1]
            asset["name"] = args[-1].split("=", 1)[1]

        with patch.object(ci, "api", side_effect=api), patch.object(ci, "gh") as gh:
            ci.replace_legacy_asset(self.repo, self.feed)
        self.assertEqual(staged["name"], "update.json")
        gh.assert_called_once_with("release", "delete-asset", "ci", "previous-update.json", "--yes", "--repo", self.repo)

    def test_legacy_package_upload_must_be_verified_before_manifest_switch(self):
        with patch.object(ci, "api", return_value={"assets": []}), patch.object(ci, "gh"):
            with self.assertRaises(ValueError):
                ci.replace_legacy_asset(self.repo, self.package)

    def test_cleanup_preserves_legacy_stable_unknown_and_recent_builds(self):
        def build(n, date="2026-12-20", **extra):
            assets = ["update.json", "changelog.md", f"Sample-ci-{n}-abcdef1-release.zip"]
            return dict({"tag_name": f"ci-{n}", "name": f"CI Build {n}", "prerelease": True,
                         "assets": [{"name": name} for name in assets],
                         "draft": False, "published_at": f"{date}T01:00:00Z"}, **extra)

        rows = [build(1, tag_name="ci"), build(2, tag_name="v2"), build(3, draft=True),
                build(12, assets=[]), build(13, assets=[{"name": "custom.zip"}]),
                build(4, prerelease=False), build(5, name="Manual test"), build(6, tag_name="ci-6-rc"),
                build(7), build(8, "2026-12-21"), build(9, "2027-01-01"), build(20), build(21)]
        now = datetime(2027, 1, 2, tzinfo=timezone.utc)
        # The previous feed can still be cached after a long gap between builds.
        self.assertEqual(list(ci.expired_tags(rows, 20, now)), ["ci-7"])


if __name__ == "__main__":
    unittest.main()
