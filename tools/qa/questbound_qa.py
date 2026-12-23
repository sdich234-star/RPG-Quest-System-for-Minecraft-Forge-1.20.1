#!/usr/bin/env python3
"""Read-only static QA checks for Grandfantasy quest datapack files."""
from __future__ import annotations
import json
import re
import sys
from pathlib import Path

ROOT = Path("src/main/resources/data/questbound/questbound/quests")
RARITIES = {"common", "uncommon", "rare", "epic", "legendary", "mythical", "sacred"}
OBJECTIVE_TYPES = {
    "minecraft:kill_entity", "minecraft:collect_item", "minecraft:craft_item",
    "questbound:travel_distance", "questbound:visit_biome",
    "questbound:activate_waystone", "questbound:cast_spell",
    "questbound:spell_max_level", "questbound:structure_discovered",
    "questbound:craft_armor_set",
}
RESOURCE_ID = re.compile(r"^[a-z0-9_.-]+:[a-z0-9/._-]+$")
errors = []

def fail(path, message):
    errors.append(f"{path}: {message}")
    print(f"::error file={path}::{message}")

def main():
    if not ROOT.is_dir():
        print(f"::error::Quest data directory not found: {ROOT}")
        return 1
    files = sorted(ROOT.rglob("*.json"))
    if not files:
        print("::error::No quest JSON files found.")
        return 1

    known_ids, parsed = set(), []
    for path in files:
        rel = path.relative_to(ROOT).with_suffix("")
        quest_id = "questbound:" + rel.as_posix()
        if quest_id in known_ids:
            fail(path, f"Duplicate quest ID: {quest_id}")
        known_ids.add(quest_id)
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError) as exc:
            fail(path, f"Invalid JSON: {exc}")
            continue
        if not isinstance(data, dict):
            fail(path, "Quest root must be a JSON object.")
            continue
        parsed.append((path, data))

        for key in ("title", "category"):
            if not isinstance(data.get(key), str) or not data[key].strip():
                fail(path, f"'{key}' must be a non-empty string.")
        if "description" in data and not isinstance(data["description"], str):
            fail(path, "'description' must be a string.")
        if "hidden" in data and not isinstance(data["hidden"], bool):
            fail(path, "'hidden' must be true or false.")

        rarity = data.get("rarity", "common")
        if not isinstance(rarity, str) or rarity.strip().lower() not in RARITIES:
            fail(path, f"Unknown rarity: {rarity!r}")

        reward = data.get("reward", {})
        if not isinstance(reward, dict):
            fail(path, "'reward' must be an object.")
        else:
            amount = reward.get("ksury", 0)
            if isinstance(amount, bool) or not isinstance(amount, int) or amount < 0:
                fail(path, "'reward.ksury' must be a non-negative integer.")

        prereqs = data.get("prerequisites", [])
        if not isinstance(prereqs, list):
            fail(path, "'prerequisites' must be an array.")
        else:
            for prereq in prereqs:
                if not isinstance(prereq, str) or not RESOURCE_ID.fullmatch(prereq):
                    fail(path, f"Invalid prerequisite resource ID: {prereq!r}")

        objectives = data.get("objectives")
        if not isinstance(objectives, list) or not objectives:
            fail(path, "'objectives' must be a non-empty array.")
            continue
        for index, obj in enumerate(objectives):
            label = f"objective #{index + 1}"
            if not isinstance(obj, dict):
                fail(path, f"{label} must be an object.")
                continue
            obj_type, target, count = obj.get("type"), obj.get("target"), obj.get("count", 1)
            if not isinstance(obj_type, str) or obj_type not in OBJECTIVE_TYPES:
                fail(path, f"{label} has unsupported type: {obj_type!r}")
            if not isinstance(target, str) or not RESOURCE_ID.fullmatch(target):
                fail(path, f"{label} target must be a namespaced resource ID; got {target!r}")
            if isinstance(count, bool) or not isinstance(count, int) or count < 1:
                fail(path, f"{label} count must be a positive integer.")

    for path, data in parsed:
        prereqs = data.get("prerequisites", [])
        if isinstance(prereqs, list):
            for prereq in prereqs:
                if isinstance(prereq, str) and RESOURCE_ID.fullmatch(prereq) and prereq not in known_ids:
                    fail(path, f"Prerequisite does not match a quest file: {prereq}")

    print(f"Grandfantasy QA: checked {len(files)} quest files.")
    print(f"Errors: {len(errors)}")
    if errors:
        print("Result: FAILED")
        return 1
    print("Result: PASSED")
    return 0

if __name__ == "__main__":
    sys.exit(main())
