import io
import os
import tempfile
import unittest
from pathlib import Path

from PIL import Image
from sanitize import sanitize


class PhotoTest(unittest.TestCase):
    def test_orientation_is_applied_and_metadata_removed(self):
        with tempfile.TemporaryDirectory() as tmp:
            source, dest = Path(tmp)/'source', Path(tmp)/'output'
            metadata = Image.Exif()
            metadata[274] = 6
            metadata[270] = 'private-location-test'
            Image.new('RGB', (12, 8)).save(source, 'JPEG', exif=metadata)
            sanitize(source, dest)
            with Image.open(dest) as result:
                self.assertEqual(result.size, (8, 12))
                self.assertEqual(result.format, 'WEBP')
                self.assertFalse(result.getexif())
            self.assertNotIn(b'private-location-test', dest.read_bytes())

    def test_invalid_input_is_rejected(self):
        with self.assertRaises(OSError):
            sanitize(io.BytesIO(b'ordinary text'), io.BytesIO())
