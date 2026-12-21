#!/usr/bin/env python3
"""Build a synthetic, two-profile openScale 3.1.5 test archive using upstream's Room schema."""

import argparse
import hashlib
import json
import sqlite3
import zipfile
from datetime import date, datetime, time, timedelta
from pathlib import Path
from zoneinfo import ZoneInfo


SCHEMA_SHA256 = "78cb33e6527b20867be5d9ff1f48eae01481435cc9d24949599ed6ec386fdc45"
TYPES = (
    ("weight", "KG"), ("body_fat", "PERCENT"), ("water", "PERCENT"),
    ("lbm", "KG"), ("bone", "KG"), ("bmr", "KCAL"),
)
# Days relative to the Monday without a weight. The final row belongs only to QA Beta.
MEASUREMENTS = (
    (-19, 7, 82), (-17, 7, 82.5), (-14, 7, 81), (-12, 7, 80.8), (-11, 7, 80.6),
    (-9, 7, 80.2), (-7, 7, 80), (-7, 20, 81), (-5, 7, 79.5), (-4, 7, 80),
    (-1, 7, 79.2), (0, 7, 57),
)


def build_database(source: bytes, reference: date) -> bytes:
    # Validate the unmodified upstream file before executing schema statements.
    if hashlib.sha256(source).hexdigest() != SCHEMA_SHA256:
        raise ValueError("Use the original openScale 3.1.5 Room 20.json from revision 30c30c3c.")
    schema = json.loads(source)["database"]
    zone = ZoneInfo("Europe/Berlin")
    db = sqlite3.connect(":memory:")
    try:
        db.execute("PRAGMA foreign_keys=on")
        db.execute("PRAGMA user_version=20")
        for table in schema["entities"]:
            for item in [table] + table.get("indices", []):
                db.execute(item["createSql"].replace("${TABLE_NAME}", table["tableName"]))
        for statement in schema["setupQueries"]:
            db.execute(statement)
        for index, name in [(1, "QA Alpha"), (2, "QA Beta")]:
            db.execute("INSERT INTO User VALUES(?,?,'IC_DEFAULT',631152000000,'MALE',180,'MODERATE',0,'')",
                       (index, name))
        for index, (key, unit) in enumerate(TYPES, 1):
            db.execute("INSERT INTO MeasurementType VALUES(?,?,null,?,?,?,'FLOAT',?,?,1,1,0,0,null)",
                       (index, "builtin." + key, 0xFF28876B, "IC_" + key.upper(), unit, index, int(index == 6)))
        db.execute("INSERT INTO user_goals VALUES(1,1,75.5,null,1795000000000)")
        for index, (offset, hour, kg) in enumerate(MEASUREMENTS, 1):
            when = datetime.combine(reference + timedelta(days=offset), time(hour), zone)
            db.execute("INSERT INTO Measurement VALUES(?,?,?,'manual')",
                       (index, 2 if offset == 0 else 1, int(when.timestamp() * 1000)))
            for type_id, value in enumerate([kg, 20 - 0.1 * index, 55, kg * 0.8, 3.2, 1700], 1):
                db.execute("INSERT INTO MeasurementValue(measurementId,typeId,floatValue,inherited) VALUES(?,?,?,0)",
                           (index, type_id, value))
        db.commit()
        if db.execute("PRAGMA integrity_check").fetchall() != [("ok",)] or db.execute("PRAGMA foreign_key_check").fetchall():
            raise ValueError("Inconsistent fixture")
        return db.serialize()
    finally:
        db.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("schema", type=Path, help="upstream 20.json")
    parser.add_argument("output", type=Path, help="new .zip file")
    parser.add_argument("--reference", type=date.fromisoformat, default=date(2026, 12, 21),
                        help="last date, YYYY-MM-DD (default 2026-12-21)")
    args = parser.parse_args()
    data = build_database(args.schema.read_bytes(), args.reference)
    with zipfile.ZipFile(args.output, "x", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("openScale.db", data)
    print(f"{args.output} created. Restore only in an isolated test profile.")
    print(f"QA Alpha on {args.reference}: no weigh-in, mean 79.57 kg (3/7). QA Beta: 57 kg.")


if __name__ == "__main__":
    main()
