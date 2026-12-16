import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import server_apply


class SiteDeploymentTest(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        self.live = self.root / "dist"
        self.site = self.root / "site"
        for folder in (self.site, self.live):
            folder.mkdir()
            (folder / "queue-client-version.json").write_text('{"version":"1.4.3"}')
        self.guide = self.live / "phone" / "index.html"
        self.guide.parent.mkdir()
        self.undo = []

    def deploy(self):
        with patch.object(server_apply, "say"):
            server_apply.deploy_site(
                {"SITE_DIR": str(self.live), "KEEP_PREVIOUS_SITES": "2"},
                str(self.root), {"components": {"website": {"version": "1.4.3"}}}, None, self.undo,
            )

    def test_only_the_venue_guide_is_preserved_and_undo_restores_the_directory(self):
        self.guide.write_text("venue")
        extra = self.guide.with_name("extra")
        extra.write_text("ignored")
        self.deploy()
        self.assertEqual("venue", self.guide.read_text())
        self.assertFalse(extra.exists())
        self.undo[0][1]()
        self.assertEqual("ignored", extra.read_text())

    def test_a_packaged_guide_takes_precedence(self):
        self.guide.write_text("venue")
        (self.site / "phone").mkdir()
        (self.site / "phone" / "index.html").write_text("package")
        self.deploy()
        self.assertEqual("package", self.guide.read_text())

    def test_does_not_follow_a_link_to_a_file_outside_the_site(self):
        target = self.root / "other"
        target.write_text("not for deployment")
        self.guide.symlink_to(target)
        self.deploy()
        self.assertFalse(self.guide.exists())
