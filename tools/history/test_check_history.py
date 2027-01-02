# Test the history checker with synthetic data.
# 1. Load the bundled validator.
# 2. Write sample JSON to a temporary directory.
# 3. Check diagnostics, exercise definitions and exit codes.
# Run from tools/history as a regular user with python3 -B -m unittest -v
# Temporary files are removed automatically. Safe to repeat.

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import check_history


class HistoryTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        print("== 1/3 Load validator")
        cls.validator, cls.zones = check_history.setup()

    def setUp(self):
        print("== 2/3 Prepare temporary input")
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.filename = Path(directory.name) / "history.json"
        self.data = dict(format="athlete-history", schemaVersion=1, timeZone="Europe/Berlin", sessions=[])
        self.entry = dict(id="j1", date="2024-02-29", note='A "quoted" note')
        self.data["journal"] = [self.entry]

    def check(self, seen=None):
        self.filename.write_text(json.dumps(self.data, indent=2), encoding="utf-8")
        print("== 3/3 Check diagnostics")
        document, positions, errors = check_history.read_document(self.filename)
        issues, warnings = check_history.validate(
            document, positions, self.validator, self.zones, {} if seen is None else seen
        )
        return "\n".join(errors + issues), warnings

    def test_activities(self):
        session = dict(id="a1", date="2024-02-29", sport="other", sportName="Climbing")
        self.data.update(sessions=[session], activities=[dict(name="Climbing"), dict(name="Ice bath", countsAsTraining=False)])
        self.assertEqual(("", set()), self.check())
        self.data["activities"] += [dict(name="climbing "), dict(name="Sauna", countsAsTraining="no")]
        found, _ = self.check()
        self.assertIn("duplicate activity", found)
        self.assertIn("countsAsTraining", found)

    def test_journal_and_duplicate_across_files(self):
        seen = {}
        self.assertEqual(self.check(seen), ("", set()))
        self.filename = self.filename.with_name("second.json")
        self.assertIn("first at", self.check(seen)[0])

    def test_bad_dates_and_zone(self):
        self.entry["endDate"] = "2024-01-01"
        self.data["timeZone"] = "Europe/Missing"
        self.data["sessions"] = [dict(id="j1", sport="other", date="2023-02-29")]
        errors, _ = self.check()
        for message in ("duplicate ID", "sportName", "endDate", "timeZone", "is not a 'date'"):
            self.assertIn(message, errors)

    def test_sport_fields(self):
        self.data["sessions"] = [
            dict(id="a", sport="strength", date="2020-01-01", distanceMeters=123),
            dict(id="b", sport="cycling", date="2020-01-01", exercises=[]),
        ]
        errors, _ = self.check()
        self.assertIn("$.sessions[0].distanceMeters: field not allowed", errors)
        self.assertIn("$.sessions[1].exercises: field not allowed", errors)

    def test_profile(self):
        entry = dict(exercise="athlete:bench-press", sets=[dict(durationSeconds=5, load=dict(value=-0.1234, unit="kg"))])
        self.data["sessions"] = [dict(id="a", sport="strength", date="2020-01-01", exercises=[entry])]
        errors, _ = self.check()
        for message in (".sets[0].reps", "negative load", "three decimal", "durationSeconds: not allowed"):
            self.assertIn(message, errors)
        entry.update(exercise="local:custom", sets=[dict(reps=10)])
        errors, warnings = self.check()
        self.assertFalse(errors)
        self.assertTrue(warnings)

    def test_hang_with_optional_added_weight(self):
        sets = [dict(durationSeconds=30), *(dict(durationSeconds=30, load=dict(value=value, unit="kg")) for value in (10, -20))]
        entry = dict(exercise="athlete:dead-hang", sets=sets)
        self.data["sessions"] = [dict(id="s1", date="2024-02-29", sport="strength", exercises=[entry])]
        self.assertEqual(("", set()), self.check())
        entry["exercise"] = "athlete:weighted-plank"
        self.assertIn("negative load", self.check()[0])

    def test_local_profiles(self):
        definition = dict(ref="local:hold", name="Hold", profile="time")
        self.data["exercises"] = [definition]
        entry = dict(exercise="local:hold", sets=[dict(durationSeconds=30)])
        self.data["sessions"] = [dict(id="s", sport="strength", date="2020-01-01", exercises=[entry])]
        self.assertEqual(self.check(), ("", set()))
        entry["sets"] = [dict(reps=1, load=dict(value=2, unit="level"))]
        self.assertIn("durationSeconds: required", self.check()[0])
        definition["profile"] = "machine_level"
        self.assertEqual(self.check(), ("", set()))
        entry["sets"][0]["load"]["unit"] = "kg"
        self.assertIn("expected level", self.check()[0])

    def test_variant_category_and_muscles(self):
        definition = dict(ref="local:edge", name="Edge", profile="attempts_time", variantOf="athlete:muscle-up",
                          category="skill", primaryMuscles=["lats"], secondaryMuscles=["abs"])
        sets = [dict(reps=5, durationSeconds=12), dict(reps=3)]
        self.data.update(exercises=[definition], sessions=[dict(
            id="s1", date="2024-02-29", sport="strength", exercises=[dict(exercise="local:edge", sets=sets)])])
        self.assertEqual(("", set()), self.check())
        definition.update(variantOf="athlete:missing", primaryMuscles=["back"], category="hobby")
        found, _ = self.check()
        for expected in ("unknown exercise 'athlete:missing'", "'back' is not one of", "'hobby' is not one of"):
            self.assertIn(expected, found)

    def test_definition_conflicts(self):
        definition = dict(ref="local:hold", name="Hold", profile="time")
        self.data["exercises"] = [definition, definition]
        self.assertIn("duplicate exercise definition", self.check()[0])
        self.data["exercises"] = [definition]
        self.check()
        document, positions, _ = check_history.read_document(self.filename)
        definitions = {"local:hold": ("Hold", "reps", "total")}
        errors, _ = check_history.validate(document, positions, self.validator, self.zones, {}, definitions)
        self.assertIn("conflicting exercise definition", errors[0])
        for field, value in (("ref", "athlete:custom"), ("name", " "), ("profile", []), ("loadConvention", "both")):
            self.data["exercises"] = [{**definition, field: value}]
            self.assertTrue(self.check()[0])

    def test_invalid_shapes(self):
        for value in (None, [], 5, "invalid", {}, [None, 42]):
            self.data["journal"] = value
            self.assertTrue(self.check()[0])

    def test_cli(self):
        for source, expected in [('{"a":1,\n "a":2}', ':2:2 $.a: duplicate key'), ('{\n}', '$.sessions'),
                                 ('{\n "a":}', ':2:6 JSON syntax'), ('{"a":NaN}', '$.a: invalid JSON')]:
            self.filename.write_text(source, encoding="utf-8")
            print("== 3/3 Check CLI")
            result = subprocess.run([sys.executable, check_history.__file__, self.filename],
                                    capture_output=True, text=True)
            self.assertEqual(result.returncode, 1, result.stderr)
            self.assertIn(expected, result.stdout)
