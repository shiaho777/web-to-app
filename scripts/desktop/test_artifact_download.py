import hashlib
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from artifact_download import download, pinned


class ArtifactDownloadTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.file = Path(folder.name, "archive")
        self.partial = self.file.with_name("archive.part")
        self.file.write_bytes(b"installed")
        self.digest = hashlib.sha256(b"expected").hexdigest()

    @patch("artifact_download.subprocess.run")
    @patch("artifact_download.subprocess.check_output")
    def test_github_resumes_from_partial(self, metadata, run):
        metadata.return_value = b'{"assets":[{"name":"archive","size":8,"id":42}]}'
        self.partial.write_bytes(b"exp")

        def finish(args, stdout, check):
            self.assertIn("Range: bytes=3-", args)
            self.assertEqual(self.file.read_bytes(), b"installed")
            stdout.write(b"ected")

        run.side_effect = finish
        pinned(self.file, dict(repo="org/project", tag="v1", sha256=self.digest))
        self.assertEqual(self.file.read_bytes(), b"expected")
        self.assertFalse(self.partial.exists())

    @patch("artifact_download.subprocess.run")
    def test_mirror_replaces_invalid_response(self, run):
        def transfer(args, stdout):
            self.assertFalse(self.partial.exists())
            self.partial.write_bytes(b"expected" if args[-1].endswith("mirror") else b"corrupt")
            return subprocess.CompletedProcess(args, 0, b"200")

        run.side_effect = transfer
        download(self.file, ["https://source", "https://mirror"], lambda path: path.read_bytes() == b"expected")
        self.assertEqual(run.call_count, 2)
        self.assertEqual(self.file.read_bytes(), b"expected")

    @patch("artifact_download.time.sleep")
    @patch("artifact_download.subprocess.run")
    def test_retries_preserve_installed_file(self, run, sleep):
        self.partial.write_bytes(b"old")
        run.return_value = subprocess.CompletedProcess([], 22, b"416")
        with self.assertRaises(RuntimeError):
            pinned(self.file, dict(url="https://source", sha256=self.digest))
        self.assertEqual(sleep.call_count, 2)
        self.assertEqual(run.call_count, 3)
        self.assertFalse(self.partial.exists())
        self.assertEqual(self.file.read_bytes(), b"installed")


if __name__ == "__main__":
    unittest.main()
