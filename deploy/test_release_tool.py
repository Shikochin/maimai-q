import unittest

import release_tool


class InAppRecordTest(unittest.TestCase):
    def test_reads_the_first_entry_of_the_dialog_only(self):
        source = """
        val other = Triple("9.9.9", "", "")
        private fun VersionHistoryDialog(onDismiss: () -> Unit) {
            val releases = listOfNotNull(
                if (BuildConfig.CLOUD_SYNC_AVAILABLE) Triple("1.6.0", "", "") else Triple("1.6.0", "", ""),
                Triple("1.5.0", "", ""),
        """
        self.assertEqual(release_tool.newest_in_app_record(source), "1.6.0")

    def test_says_nothing_was_found(self):
        self.assertIsNone(release_tool.newest_in_app_record("fun Something() = Triple(\"1.6.0\", 1, 2)"))

    def test_finds_the_dialog_in_the_terminal(self):
        source = release_tool.TERMINAL_UI.read_text(encoding="utf-8")
        self.assertRegex(release_tool.newest_in_app_record(source) or "", r"^\d+\.\d+\.\d+$")


if __name__ == "__main__":
    unittest.main()
