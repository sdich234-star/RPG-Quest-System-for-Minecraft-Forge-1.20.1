# Questbound

RPG quest system for Minecraft Forge 1.20.1.

## Project status

**Milestone 0.2.0 — server-side quest engine foundation.**

Implemented:
- Forge 1.20.1 mod bootstrap and Java 17 build;
- datapack quest-definition loader and in-memory registry;
- persistent per-player active/completed quest state and objective counters;
- persistent personal balance of Ксуры;
- automatic activation of visible quests when prerequisites are met;
- server-side progress events for entity kills, item pickup, and crafting;
- one-time quest completion and currency rewards;
- progress and currency inspection commands:
  - `/questbound balance`
  - `/questbound progress`
- GitHub Actions build workflow.

Not implemented yet: quest-tree GUI, HUD, networking for a custom client interface, parties and shared challenges, Guardian NPC and shop, offline group rewards, and optional integrations with other mods. These remain planned milestones.

## Build

Requirements:
- Java 17
- Gradle 8.8 (or use a Gradle wrapper generated for this project)

Run:

```bash
gradle build
```

The mod JAR will be in `build/libs/`.

## Add quests with datapacks

Quest files use this path:

```text
data/<namespace>/questbound/quests/<quest-path>.json
```

Example:

```json
{
  "title": "Первые шаги",
  "description": "Осмотрись в новом мире.",
  "category": "story",
  "hidden": false,
  "reward": { "ksury": 10 },
  "prerequisites": [],
  "objectives": [
    {
      "type": "minecraft:craft_item",
      "target": "minecraft:crafting_table",
      "count": 1
    }
  ]
}
```

Supported objective event identifiers in this milestone:
- `minecraft:kill_entity` — `target` is an entity registry ID, for example `minecraft:zombie`;
- `minecraft:collect_item` — `target` is an item registry ID;
- `minecraft:craft_item` — `target` is an item registry ID.

The quest engine is server-authoritative: gameplay events and reward grants are processed on the logical server. Player progress and the currency balance are stored in persistent player data and copied when a player entity is replaced after death.

## Currency

The in-game currency is **Ксуры** (singular: **Ксур**). The internal JSON reward field is `reward.ksury`.
