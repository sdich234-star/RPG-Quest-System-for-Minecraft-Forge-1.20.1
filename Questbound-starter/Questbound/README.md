# Questbound

RPG quest system for Minecraft Forge 1.20.1.

## Project status

**Milestone 1 — project foundation and data-driven quest definitions.**

This initial codebase provides:
- Forge 1.20.1 mod bootstrap;
- Java 17 / ForgeGradle build configuration;
- datapack quest-definition loader;
- basic quest definition and objective models;
- in-memory quest registry;
- example Russian quest;
- GitHub Actions build workflow.

Not implemented yet: player progress persistence, objective event handlers, networking, quest GUI, currency transactions, parties, Guardian NPC, and mod integrations. These are subsequent milestones.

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

The objective `type` values are data identifiers at this stage. Their gameplay handlers will be implemented in a later milestone.

## Currency

The in-game currency is **Ксуры**. The internal JSON field is `reward.ksury`.
