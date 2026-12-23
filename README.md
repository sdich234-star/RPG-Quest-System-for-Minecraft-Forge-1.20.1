# Grandfantasy

RPG quest system for Minecraft Forge 1.20.1.

## Project status

**Milestone 0.4.0 — initial interactive quest-tree interface.**

Implemented:
- Forge 1.20.1 mod bootstrap and Java 17 build;
- datapack quest-definition loader and in-memory registry;
- persistent per-player active/completed quest state and objective counters;
- persistent personal balance of Ксуры;
- automatic activation of visible quests when prerequisites are met;
- server-side progress events for entity kills, item pickup, and crafting;
- one-time quest completion and currency rewards;
- configurable quest-tree keybind (default J), reassignable in Minecraft Controls;
- client screen with nine quest categories, selectable quest nodes, objective progress bars, rewards, and Ksury balance;
- server-to-client quest snapshot packet; the server remains authoritative for quest progress and rewards;
- progress and currency inspection commands:
  - `/grandfantasy balance`
  - `/grandfantasy progress`
- GitHub Actions build workflow.

The current bundled datapack contains the initial "Первые шаги" story quest. The interface automatically displays additional quest definitions added through datapacks. The full authored campaign, branching content, HUD, parties, Guardian NPC and shop, offline group rewards, and optional integrations with other mods remain planned.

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
data/<namespace>/grandfantasy/quests/<quest-path>.json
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
