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
    "bodyweight_time": ("durationSeconds", {"load"}),
    "distance_weight": ("distanceMeters", {"load"}),
    "distance_time": ("distanceMeters", {"durationSeconds"}),
    "attempts_time": ("reps", {"durationSeconds"}),
}
CATALOG = {
    "athlete:ab-wheel-rollout": "bodyweight_reps",
    "athlete:active-hang": "bodyweight_time",
    "athlete:advanced-tuck-front-lever": "attempts_time",
    "athlete:advanced-tuck-planche": "attempts_time",
    "athlete:archer-pull-up": "bodyweight_reps",
    "athlete:archer-push-up": "bodyweight_reps",
    "athlete:arnold-press": "weight_reps",
    "athlete:back-extension": "bodyweight_reps",
    "athlete:backward-treadmill-walk": "time",
    "athlete:band-assisted-dip": "bodyweight_reps",
    "athlete:band-assisted-muscle-up": "bodyweight_reps",
    "athlete:band-assisted-pull-up": "bodyweight_reps",
    "athlete:band-crunch": "reps",
    "athlete:band-curl": "reps",
    "athlete:band-external-rotation": "reps",
    "athlete:band-hip-abduction": "reps",
    "athlete:band-lateral-raise": "reps",
    "athlete:band-leg-curl": "reps",
    "athlete:band-pallof-press": "reps",
    "athlete:band-pull-apart": "reps",
    "athlete:band-reverse-fly": "reps",
    "athlete:band-row": "reps",
    "athlete:band-triceps-pushdown": "reps",
    "athlete:barbell-curl": "weight_reps",
    "athlete:barbell-row": "weight_reps",
    "athlete:barbell-shrug": "weight_reps",
    "athlete:battle-rope": "time",
    "athlete:belt-squat": "weight_reps",
    "athlete:bench-dip": "bodyweight_reps",
    "athlete:bench-press": "weight_reps",
    "athlete:biceps-curl": "weight_reps",
    "athlete:bicycle-crunch": "reps",
    "athlete:bird-dog": "reps",
    "athlete:bodyweight-squat": "bodyweight_reps",
    "athlete:box-jump": "reps",
    "athlete:box-squat": "weight_reps",
    "athlete:bridge-hold": "attempts_time",
    "athlete:broad-jump": "reps",
    "athlete:bulgarian-split-squat": "weight_reps",
    "athlete:burpee": "reps",
    "athlete:cable-chest-fly": "weight_reps",
    "athlete:cable-crunch": "weight_reps",
    "athlete:cable-curl": "weight_reps",
    "athlete:cable-external-rotation": "weight_reps",
    "athlete:cable-glute-kickback": "weight_reps",
    "athlete:cable-lateral-raise": "weight_reps",
    "athlete:cable-overhead-extension": "weight_reps",
    "athlete:cable-pallof-press": "weight_reps",
    "athlete:cable-pull-through": "weight_reps",
    "athlete:cable-reverse-fly": "weight_reps",
    "athlete:cable-torso-rotation": "weight_reps",
    "athlete:calf-press": "weight_reps",
    "athlete:calf-raise": "weight_reps",
    "athlete:captains-chair-leg-raise": "bodyweight_reps",
    "athlete:chest-fly-machine": "weight_reps",
    "athlete:chest-supported-row": "weight_reps",
    "athlete:chest-to-wall-handstand": "attempts_time",
    "athlete:chin-up": "bodyweight_reps",
    "athlete:clean-and-jerk": "weight_reps",
    "athlete:close-grip-bench-press": "weight_reps",
    "athlete:close-grip-lat-pulldown": "weight_reps",
    "athlete:commando-pull-up": "bodyweight_reps",
    "athlete:concentration-curl": "weight_reps",
    "athlete:copenhagen-plank": "time",
    "athlete:cossack-squat": "bodyweight_reps",
    "athlete:crunch": "bodyweight_reps",
    "athlete:curl-press": "weight_reps",
    "athlete:curved-treadmill-walk": "time",
    "athlete:dead-bug": "reps",
    "athlete:dead-hang": "bodyweight_time",
    "athlete:deadlift": "weight_reps",
    "athlete:decline-bench-press": "weight_reps",
    "athlete:decline-dumbbell-press": "weight_reps",
    "athlete:decline-push-up": "bodyweight_reps",
    "athlete:diamond-push-up": "bodyweight_reps",
    "athlete:dip": "bodyweight_reps",
    "athlete:donkey-kick": "weight_reps",
    "athlete:dragon-flag": "bodyweight_reps",
    "athlete:dragon-squat": "bodyweight_reps",
    "athlete:dumbbell-bench-press": "weight_reps",
    "athlete:dumbbell-chest-fly": "weight_reps",
    "athlete:dumbbell-deadlift": "weight_reps",
    "athlete:dumbbell-pullover": "weight_reps",
    "athlete:dumbbell-reverse-fly": "weight_reps",
    "athlete:dumbbell-romanian-deadlift": "weight_reps",
    "athlete:dumbbell-row": "weight_reps",
    "athlete:dumbbell-shoulder-press": "weight_reps",
    "athlete:dumbbell-shrug": "weight_reps",
    "athlete:elbow-lever": "attempts_time",
    "athlete:elevated-side-plank-hip-lift": "bodyweight_reps",
    "athlete:elliptical": "time",
    "athlete:face-pull": "weight_reps",
    "athlete:false-grip-pull-up": "bodyweight_reps",
    "athlete:farmers-carry": "distance_weight",
    "athlete:floor-press": "weight_reps",
    "athlete:forward-step-down": "bodyweight_reps",
    "athlete:freestanding-handstand": "attempts_time",
    "athlete:freestanding-handstand-push-up": "bodyweight_reps",
    "athlete:frog-stand": "attempts_time",
    "athlete:frog-stand-to-handstand": "bodyweight_reps",
    "athlete:front-raise": "weight_reps",
    "athlete:front-squat": "weight_reps",
    "athlete:full-back-lever": "attempts_time",
    "athlete:full-front-lever": "attempts_time",
    "athlete:full-planche": "attempts_time",
    "athlete:glute-bridge": "bodyweight_reps",
    "athlete:goblet-squat": "weight_reps",
    "athlete:good-morning": "weight_reps",
    "athlete:hack-squat": "weight_reps",
    "athlete:hammer-curl": "weight_reps",
    "athlete:handstand-push-up": "bodyweight_reps",
    "athlete:hanging-knee-raise": "reps",
    "athlete:hanging-leg-raise": "bodyweight_reps",
    "athlete:high-pull-up": "bodyweight_reps",
    "athlete:hip-abduction-machine": "weight_reps",
    "athlete:hip-adduction-machine": "weight_reps",
    "athlete:hip-airplane": "reps",
    "athlete:hip-hike": "reps",
    "athlete:hip-thrust": "weight_reps",
    "athlete:hollow-body-hold": "time",
    "athlete:hopping": "reps",
    "athlete:horn-grip-muscle-up": "bodyweight_reps",
    "athlete:hula-hoop": "time",
    "athlete:human-flag": "attempts_time",
    "athlete:ice-bath": "time",
    "athlete:ice-cream-maker": "bodyweight_reps",
    "athlete:incline-bench-press": "weight_reps",
    "athlete:incline-curl": "weight_reps",
    "athlete:incline-dumbbell-fly": "weight_reps",
    "athlete:incline-dumbbell-press": "weight_reps",
    "athlete:incline-push-up": "bodyweight_reps",
    "athlete:internal-rotation": "weight_reps",
    "athlete:inverted-row": "bodyweight_reps",
    "athlete:kettlebell-row": "weight_reps",
    "athlete:kettlebell-swing": "weight_reps",
    "athlete:knee-push-up": "bodyweight_reps",
    "athlete:l-sit": "attempts_time",
    "athlete:l-sit-pull-up": "bodyweight_reps",
    "athlete:l-sit-to-handstand": "bodyweight_reps",
    "athlete:landmine-press": "weight_reps",
    "athlete:lat-pulldown": "weight_reps",
    "athlete:lateral-lunge": "weight_reps",
    "athlete:lateral-raise": "weight_reps",
    "athlete:leg-curl": "weight_reps",
    "athlete:leg-extension": "weight_reps",
    "athlete:leg-press": "weight_reps",
    "athlete:leg-raise": "bodyweight_reps",
    "athlete:lying-hip-raise": "bodyweight_reps",
    "athlete:lying-leg-curl": "weight_reps",
    "athlete:machine-assisted-dip": "bodyweight_reps",
    "athlete:machine-assisted-pull-up": "bodyweight_reps",
    "athlete:machine-chest-press": "weight_reps",
    "athlete:machine-crunch": "weight_reps",
    "athlete:machine-curl": "weight_reps",
    "athlete:machine-hip-thrust": "weight_reps",
    "athlete:machine-lateral-raise": "weight_reps",
    "athlete:machine-row": "weight_reps",
    "athlete:machine-shoulder-press": "weight_reps",
    "athlete:monster-walk": "distance_time",
    "athlete:mountain-climber": "reps",
    "athlete:muscle-up": "bodyweight_reps",
    "athlete:negative-pull-up": "bodyweight_reps",
    "athlete:neutral-grip-pull-up": "bodyweight_reps",
    "athlete:nordic-curl": "bodyweight_reps",
    "athlete:one-arm-cable-row": "weight_reps",
    "athlete:one-arm-dumbbell-row": "weight_reps",
    "athlete:one-arm-handstand": "attempts_time",
    "athlete:one-arm-hang": "bodyweight_time",
    "athlete:one-arm-kettlebell-press": "weight_reps",
    "athlete:one-arm-lat-pulldown": "weight_reps",
    "athlete:one-arm-pull-up": "bodyweight_reps",
    "athlete:one-arm-push-up": "bodyweight_reps",
    "athlete:one-leg-dragon-flag": "bodyweight_reps",
    "athlete:one-leg-front-lever": "attempts_time",
    "athlete:one-leg-l-sit": "attempts_time",
    "athlete:overhead-carry": "distance_weight",
    "athlete:overhead-press": "weight_reps",
    "athlete:overhead-squat": "weight_reps",
    "athlete:overhead-triceps-extension": "weight_reps",
    "athlete:pendlay-row": "weight_reps",
    "athlete:pike-push-up": "bodyweight_reps",
    "athlete:pistol-squat": "bodyweight_reps",
    "athlete:plank": "time",
    "athlete:plate-front-raise": "weight_reps",
    "athlete:power-clean": "weight_reps",
    "athlete:preacher-curl": "weight_reps",
    "athlete:press-to-handstand": "bodyweight_reps",
    "athlete:pseudo-planche-push-up": "bodyweight_reps",
    "athlete:pull-up": "bodyweight_reps",
    "athlete:push-press": "weight_reps",
    "athlete:push-up": "bodyweight_reps",
    "athlete:rack-pull": "weight_reps",
    "athlete:renegade-row": "weight_reps",
    "athlete:reverse-crunch": "bodyweight_reps",
    "athlete:reverse-curl": "weight_reps",
    "athlete:reverse-fly-machine": "weight_reps",
    "athlete:reverse-lunge": "weight_reps",
    "athlete:reverse-nordic-curl": "bodyweight_reps",
    "athlete:reverse-wrist-curl": "weight_reps",
    "athlete:ring-dip": "bodyweight_reps",
    "athlete:ring-muscle-up": "bodyweight_reps",
    "athlete:ring-pull-up": "bodyweight_reps",
    "athlete:ring-push-up": "bodyweight_reps",
    "athlete:ring-support-hold": "bodyweight_time",
    "athlete:romanian-deadlift": "weight_reps",
    "athlete:rope-jump": "time",
    "athlete:rowing-machine": "distance_time",
    "athlete:runner": "reps",
    "athlete:russian-dip": "bodyweight_reps",
    "athlete:russian-twist": "bodyweight_reps",
    "athlete:sauna": "time",
    "athlete:scapular-pull-up": "bodyweight_reps",
    "athlete:seated-barbell-press": "weight_reps",
    "athlete:seated-cable-row": "weight_reps",
    "athlete:seated-calf-raise": "weight_reps",
    "athlete:seated-leg-curl": "weight_reps",
    "athlete:shrimp-squat": "bodyweight_reps",
    "athlete:side-bend": "weight_reps",
    "athlete:side-lying-leg-raise": "reps",
    "athlete:side-plank": "time",
    "athlete:side-plank-hip-lift": "bodyweight_reps",
    "athlete:single-leg-calf-raise": "weight_reps",
    "athlete:single-leg-curl": "weight_reps",
    "athlete:single-leg-deadlift": "weight_reps",
    "athlete:single-leg-extension": "weight_reps",
    "athlete:single-leg-glute-bridge": "bodyweight_reps",
    "athlete:single-leg-hip-thrust": "weight_reps",
    "athlete:single-leg-hopping": "reps",
    "athlete:single-leg-press": "weight_reps",
    "athlete:single-leg-stand": "time",
    "athlete:sissy-squat": "bodyweight_reps",
    "athlete:sit-up": "bodyweight_reps",
    "athlete:ski-ergometer": "time",
    "athlete:skin-the-cat": "bodyweight_reps",
    "athlete:skull-crusher": "weight_reps",
    "athlete:sled-pull": "distance_weight",
    "athlete:sled-push": "distance_weight",
    "athlete:smith-bench-press": "weight_reps",
    "athlete:smith-incline-press": "weight_reps",
    "athlete:smith-seated-press": "weight_reps",
    "athlete:smith-squat": "weight_reps",
    "athlete:smith-standing-press": "weight_reps",
    "athlete:snatch": "weight_reps",
    "athlete:split-squat": "weight_reps",
    "athlete:squat": "weight_reps",
    "athlete:squat-jump": "bodyweight_reps",
    "athlete:stair-climber": "time",
    "athlete:standing-dumbbell-press": "weight_reps",
    "athlete:standing-scale": "reps",
    "athlete:step-up": "weight_reps",
    "athlete:straddle-back-lever": "attempts_time",
    "athlete:straddle-front-lever": "attempts_time",
    "athlete:straddle-human-flag": "attempts_time",
    "athlete:straddle-planche": "attempts_time",
    "athlete:straight-arm-pulldown": "weight_reps",
    "athlete:straight-bar-dip": "bodyweight_reps",
    "athlete:suitcase-carry": "distance_weight",
    "athlete:sumo-deadlift": "weight_reps",
    "athlete:superman-hold": "time",
    "athlete:support-hold": "bodyweight_time",
    "athlete:suspended-glute-bridge": "bodyweight_reps",
    "athlete:suspended-rollout": "bodyweight_reps",
    "athlete:t-bar-row": "weight_reps",
    "athlete:thruster": "weight_reps",
    "athlete:tibialis-raise": "bodyweight_reps",
    "athlete:timed-suitcase-carry": "weight_time",
    "athlete:toes-to-bar": "bodyweight_reps",
    "athlete:trap-bar-deadlift": "weight_reps",
    "athlete:triceps-kickback": "weight_reps",
    "athlete:triceps-pushdown": "weight_reps",
    "athlete:tuck-back-lever": "attempts_time",
    "athlete:tuck-dragon-flag": "bodyweight_reps",
    "athlete:tuck-front-lever": "attempts_time",
    "athlete:tuck-human-flag": "attempts_time",
    "athlete:tuck-l-sit": "attempts_time",
    "athlete:tuck-planche": "attempts_time",
    "athlete:turkish-get-up": "weight_reps",
    "athlete:typewriter-pull-up": "bodyweight_reps",
    "athlete:underhand-lat-pulldown": "weight_reps",
    "athlete:upright-row": "weight_reps",
    "athlete:v-sit": "attempts_time",
    "athlete:v-up": "bodyweight_reps",
    "athlete:walking-lunge": "weight_reps",
    "athlete:walking-plank": "reps",
    "athlete:wall-ball": "weight_reps",
    "athlete:wall-handstand": "attempts_time",
    "athlete:weighted-plank": "weight_time",
    "athlete:wide-grip-pull-up": "bodyweight_reps",
    "athlete:windshield-wiper": "bodyweight_reps",
    "athlete:wood-chop": "weight_reps",
    "athlete:wrist-curl": "weight_reps",
    "athlete:y-balance": "reps",
    "athlete:y-raise": "weight_reps",
    "athlete:zercher-squat": "weight_reps",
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
            if profile and amount < 0 and profile not in ("bodyweight_reps", "bodyweight_time"):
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
        for index, definition in objects(document.get("exercises")):
            base = definition.get("variantOf")
            if not isinstance(base, str):
                continue
            path = ("exercises", index, "variantOf")
            if base == definition.get("ref"):
                report(path, "an exercise cannot be a variant of itself")
            elif base not in profiles and base.startswith("local:"):
                warnings.add(f"{field_path(path)}: {base!r} must exist in the app")
            elif base not in profiles:
                report(path, f"unknown exercise {base!r}")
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
