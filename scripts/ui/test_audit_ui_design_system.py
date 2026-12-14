from collections import Counter
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from scripts.ui.audit_ui_design_system import audit_file, find_baseline_violations, write_allowlist


class DesignAuditTest(unittest.TestCase):
    def audit(self, source):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "Example.kt"
            path.write_text(source, encoding="utf-8")
            return audit_file(path)

    def test_material_widgets_and_current_adapters_are_allowed(self):
        self.assertFalse(self.audit("Card()\nElevatedCard()\nSurface()\nButton()\nWtaButton()\nWtaTextField()"))

    def test_retired_components_cannot_be_reintroduced_or_baselined(self):
        findings = self.audit("EnhancedElevatedCard()\nPremiumButton()\nPremiumOutlinedButton()\nPremiumTextField()")
        self.assertEqual([1, 2, 3, 4], findings["retired_component"])
        counts = {"Example.kt": Counter(retired_component=4)}
        self.assertEqual([("Example.kt", "retired_component", 4, 0)], find_baseline_violations(counts, counts))
        with TemporaryDirectory() as directory:
            path = Path(directory) / "baseline.txt"
            write_allowlist(path, counts)
            self.assertNotIn("retired_component", path.read_text(encoding="utf-8"))

    def test_direct_color_and_corner_values_are_still_checked(self):
        findings = self.audit("Card(shape = RoundedCornerShape(12.dp))\nSurface(color = Color(0xff121212))")
        self.assertEqual({"raw_corner_shape": [1], "hardcoded_color": [2]}, findings)
