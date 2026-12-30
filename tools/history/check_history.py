#!/usr/bin/env python3
# Validate Athlete history v1 files locally and locate errors in the original JSON.
# 1. Load the bundled schema and time zones.
# 2. Read each UTF-8 file and locate JSON values.
# 3. Check structure, dates, local definitions, exercise profiles and IDs across files.
# From the extracted checker directory as a regular user with Python 3.10+ and requirements.txt installed:
# python3 check_history.py beispiel.json
# Read-only and safe to repeat. Exit 0 for valid data, 1 for invalid data, 2 for setup or I/O errors.

import argparse
import bisect
import json
import re
import sys
import zoneinfo
from datetime import date
from decimal import Decimal
from pathlib import Path

SCHEMA_FILE = Path(__file__).with_name("athlete-history-v1.schema.json")
MAX_LOAD_MILLI = 2_000_000_000  # Maximum absolute load in grams or thousandths of a level.
MAX_LOAD_DECIMALS = 3  # Athlete stores thousandths of a weight unit.
# BuiltinCatalogue.kt, grouped by the required measurement and optional fields.
PROFILES = {
    "machine_level": ("reps", {"load"}),
    "weight_reps": ("reps", {"load"}),
    "bodyweight_reps": ("reps", {"load"}),
    "reps": ("reps", set()),
    "time": ("durationSeconds", set()),
    "weight_time": ("durationSeconds", {"load"}),
    "distance_weight": ("distanceMeters", {"load"}),
    "distance_time": ("distanceMeters", {"durationSeconds"}),
}
CATALOG = {
    "athlete:squat": "weight_reps",
    "athlete:front-squat": "weight_reps",
    "athlete:goblet-squat": "weight_reps",
    "athlete:deadlift": "weight_reps",
    "athlete:romanian-deadlift": "weight_reps",
    "athlete:bench-press": "weight_reps",
    "athlete:incline-dumbbell-press": "weight_reps",
    "athlete:push-up": "bodyweight_reps",
    "athlete:overhead-press": "weight_reps",
    "athlete:dumbbell-shoulder-press": "weight_reps",
    "athlete:lateral-raise": "weight_reps",
    "athlete:barbell-row": "weight_reps",
    "athlete:one-arm-dumbbell-row": "weight_reps",
    "athlete:pull-up": "bodyweight_reps",
    "athlete:chin-up": "bodyweight_reps",
    "athlete:inverted-row": "bodyweight_reps",
    "athlete:lat-pulldown": "weight_reps",
    "athlete:seated-cable-row": "weight_reps",
    "athlete:dip": "bodyweight_reps",
    "athlete:triceps-pushdown": "weight_reps",
    "athlete:biceps-curl": "weight_reps",
    "athlete:leg-press": "weight_reps",
    "athlete:walking-lunge": "weight_reps",
    "athlete:bulgarian-split-squat": "weight_reps",
    "athlete:step-up": "weight_reps",
    "athlete:hip-thrust": "weight_reps",
    "athlete:back-extension": "bodyweight_reps",
    "athlete:calf-raise": "weight_reps",
    "athlete:kettlebell-swing": "weight_reps",
    "athlete:hanging-knee-raise": "reps",
    "athlete:plank": "time",
    "athlete:side-plank": "time",
    "athlete:weighted-plank": "weight_time",
    "athlete:dead-hang": "time",
    "athlete:farmers-carry": "distance_weight",
    "athlete:sled-push": "distance_weight",
    "athlete:rowing-machine": "distance_time",
}


# 1/3 Load the schema and time zones.
def setup():
    from jsonschema import Draft202012Validator, FormatChecker

    schema = json.loads(SCHEMA_FILE.read_text(encoding="utf-8"), parse_float=Decimal)
    from jsonschema.exceptions import SchemaError

    try:
        Draft202012Validator.check_schema(schema)
    except SchemaError as error:
        raise ValueError(f"Invalid schema: {error.message}") from error
    zones = zoneinfo.available_timezones()
    if "Europe/Berlin" not in zones:
        raise RuntimeError("Missing IANA time zones. Install tzdata.")
    return Draft202012Validator(schema, format_checker=FormatChecker()), zones


# 2/3 Preserve repeated keys until their source locations have been recorded.
class ObjectPairs(list):
    pass


def read_document(filename):
    source = filename.read_text(encoding="utf-8")
    parsed = json.loads(source, object_pairs_hook=ObjectPairs, parse_float=Decimal,
                        parse_constant=Decimal)
    # Syntax is already validated. Walk tokens alongside the parsed tree so even
    # identical values and escaped keys are located without searching by value.
    tokens = re.finditer(r'"(?:[^"\\]|\\.)*"|[{}\[\]]|[^\s,:{}\[\]"]+', source)
    lines = [0] + [match.end() for match in re.finditer("\n", source)]
    positions = {}
    errors = []

    def next_location():
        offset = next(tokens).start()
        line = bisect.bisect_right(lines, offset)
        return f"{filename}:{line}:{offset - lines[line - 1] + 1}"

    def visit(value, path):
        positions[path] = next_location()
        if isinstance(value, ObjectPairs):
            result = {}
            for key, child in value:
                location = next_location()
                if key in result:
                    errors.append(f"{location} {field_path(path + (key,))}: duplicate key")
                result[key] = visit(child, path + (key,))
            next(tokens)
            return result
        if isinstance(value, list):
            items = [visit(child, path + (index,)) for index, child in enumerate(value)]
            next(tokens)
            return items
        if isinstance(value, Decimal) and not value.is_finite():
            raise ValueError(f"{positions[path]} {field_path(path)}: invalid JSON number {value}")
        return value

    return visit(parsed, ()), positions, errors


def field_path(path):
    result = "$"
    for part in path:
        if isinstance(part, str) and part.isidentifier():
            result += "." + part
        else:
            result += f"[{json.dumps(part)}]"
    return result


# 3/3 Keep checking independent fields even when other parts have the wrong type.
def objects(value):
    if isinstance(value, list):
        for index, item in enumerate(value):
            if isinstance(item, dict):
                yield index, item


def check_exercise(entry, path, report, warnings, profiles):
    reference = entry.get("exercise")
    if not isinstance(reference, str):
        return
    profile = profiles.get(reference)
    if not profile and reference.startswith("local:"):
        warnings.add(f"{field_path(path)}: local exercise {reference!r}, profile unchecked")
    elif not profile:
        report(path + ("exercise",), f"unknown exercise {reference!r}, use a catalog ID or define a local: exercise")
    for index, values in objects(entry.get("sets")):
        current = path + ("sets", index)
        if profile:
            required, optional = PROFILES[profile]
            if required not in values:
                report(current + (required,), f"required for {reference}")
            for field in ("reps", "durationSeconds", "distanceMeters", "load"):
                if field in values and field != required and field not in optional:
                    report(current + (field,), f"not allowed for {reference}")
        load = values.get("load")
        if not isinstance(load, dict):
            continue
        if profile == "machine_level" and load.get("unit") != "level":
            report(current + ("load", "unit"), "expected level")
        elif profile and profile != "machine_level" and load.get("unit") == "level":
            report(current + ("load", "unit"), "expected kg or lb")
        amount = load.get("value")
        if isinstance(amount, (int, Decimal)):
            if profile and amount < 0 and profile != "bodyweight_reps":
                report(current + ("load", "value"), "negative load requires a bodyweight exercise")
            if Decimal(amount).normalize().as_tuple().exponent < -MAX_LOAD_DECIMALS:
                report(current + ("load", "value"), "at most three decimal places allowed")
            factor = Decimal("453.59237") if load.get("unit") == "lb" else 1000
            if abs(amount) * factor >= MAX_LOAD_MILLI + Decimal("0.5"):
                report(current + ("load", "value"), "load exceeds the storage limit")


def validate(document, positions, validator, zones, seen_ids, seen_definitions=None):
    errors = []
    warnings = set()

    def report(path, message):
        location = positions.get(path, positions.get(path[:-1], positions[()]))
        errors.append(f"{location} {field_path(path)}: {message}")

    for error in validator.iter_errors(document):
        path = tuple(error.absolute_path)
        message = error.message
        if error.validator == "type" and isinstance(error.instance, (dict, list)):
            message = f"expected {error.validator_value}, got {type(error.instance).__name__}"
        if error.validator == "anyOf":
            message = ("provide reps, durationSeconds or distanceMeters" if path
                       else "provide at least one session or journal entry")
        elif error.validator == "required":
            if message == "'sportName' is a required property" and "sport" not in error.instance:
                continue
            path += (message.split("'")[1],)
        elif error.validator == "additionalProperties":
            for key in error.instance.keys() - error.schema["properties"].keys():
                report(path + (key,), "unknown field")
            continue
        elif error.schema is False:
            field = "distanceMeters" if "then" in error.schema_path else "exercises"
            if field == "distanceMeters" and "sport" not in document["sessions"][path[1]]:
                continue
            if not path or path[-1] != field:
                path += (field,)
            message = "field not allowed for this sport"
        if error.validator == "pattern" and path and path[-1] == "startTime":
            message = "expected local time HH:MM:SS"
        report(path, message)

    def check_zone(item, path):
        zone = item.get("timeZone")
        if isinstance(zone, str) and zone not in zones:
            report(path + ("timeZone",), f"unknown IANA time zone {zone!r}")

    if isinstance(document, dict):
        check_zone(document, ())
        # Each file is imported individually. Do not silently rely on another file for its profiles.
        profiles = CATALOG.copy()
        definitions = {} if seen_definitions is None else seen_definitions
        for index, definition in objects(document.get("exercises")):
            path = ("exercises", index, "ref")
            reference = definition.get("ref")
            profile = definition.get("profile")
            if not isinstance(reference, str) or not reference.startswith("local:"):
                continue
            if not isinstance(profile, str) or profile not in PROFILES:
                continue
            signature = (definition.get("name"), profile, definition.get("loadConvention", "total"))
            if reference in profiles:
                report(path, f"duplicate exercise definition {reference!r}")
            elif reference in definitions and definitions[reference] != signature:
                report(path, f"conflicting exercise definition {reference!r}")
            else:
                definitions[reference] = signature
                profiles[reference] = profile
        names = set()
        for index, activity in objects(document.get("activities")):
            name = activity.get("name")
            if isinstance(name, str):
                if name.strip().lower() in names:
                    report(("activities", index, "name"), f"duplicate activity {name!r}")
                names.add(name.strip().lower())
        for section in ("sessions", "journal"):
            for index, item in objects(document.get(section)):
                path = (section, index)
                identifier = item.get("id")
                if isinstance(identifier, str):
                    key = path + ("id",)
                    if identifier in seen_ids:
                        report(key, f"duplicate ID {identifier!r}, first at {seen_ids[identifier]}")
                    else:
                        seen_ids[identifier] = f"{positions[key]} {field_path(key)}"
                if section == "journal":
                    try:
                        if date.fromisoformat(item["endDate"]) < date.fromisoformat(item["date"]):
                            report(path + ("endDate",), "must be on or after date")
                    except (KeyError, TypeError, ValueError):
                        pass  # Missing endDate is fine. Invalid dates are reported by the schema.
                else:
                    check_zone(item, path)
                    for number, entry in objects(item.get("exercises")):
                        check_exercise(entry, path + ("exercises", number), report, warnings, profiles)
    return errors, warnings


def main():
    parser = argparse.ArgumentParser(description="Check Athlete history v1 JSON files together.")
    parser.add_argument("files", nargs="+", type=Path)
    arguments = parser.parse_args()
    print("== 1/3 Load schema and time zones")
    try:
        validator, zones = setup()
    except ImportError:
        print("Install with python3 -m pip install 'jsonschema>=4.18'", file=sys.stderr)
        return 2
    except (OSError, RuntimeError, ValueError) as error:
        print(f"Setup failed: {error}", file=sys.stderr)
        return 2

    seen_ids = {}
    seen_definitions = {}
    total = 0
    status = 0
    for filename in arguments.files:
        print(f"== 2/3 Read {filename}")
        try:
            document, positions, errors = read_document(filename)
            print(f"== 3/3 Validate {filename}")
            problems, warnings = validate(document, positions, validator, zones, seen_ids, seen_definitions)
            errors.extend(problems)
            for warning in sorted(warnings):
                print(f"Warning: {filename} {warning}")
        except json.JSONDecodeError as error:
            errors = [f"{filename}:{error.lineno}:{error.colno} JSON syntax: {error.msg}"]
        except OSError as error:
            status = 2
            errors = [str(error)]
        except (ValueError, RecursionError, ArithmeticError) as error:
            errors = [f"{filename}: {error}"]
        for message in errors:
            print(f"Error: {message}")
        total += len(errors)
    print(f"{len(arguments.files)} file(s), {total} error(s)")
    return status or int(total > 0)


if __name__ == "__main__":
    sys.exit(main())
