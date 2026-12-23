package com.sdich234.questbound.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sdich234.questbound.Questbound;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads quest definitions from the Questbound datapack directory.
 */
public final class QuestReloadListener extends SimpleJsonResourceReloadListener {
    private static final String DIRECTORY = "questbound/quests";

    public QuestReloadListener() {
        super(new com.google.gson.GsonBuilder().setPrettyPrinting().create(), DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources,
                         ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<ResourceLocation, QuestDefinition> loaded = new HashMap<>();

        for (Map.Entry<ResourceLocation, JsonElement> entry : resources.entrySet()) {
            ResourceLocation fileId = entry.getKey();
            try {
                ResourceLocation questId = toQuestId(fileId);
                QuestDefinition definition = parseQuest(questId, entry.getValue().getAsJsonObject());
                if (loaded.putIfAbsent(questId, definition) != null) {
                    throw new JsonParseException("Duplicate quest ID: " + questId);
                }
            } catch (Exception exception) {
                Questbound.LOGGER.error("Could not load Questbound quest file '{}': {}",
                        fileId, exception.getMessage());
            }
        }

        QuestRegistry.replaceAll(loaded);
        Questbound.LOGGER.info("Loaded {} Questbound quest definitions.", loaded.size());
    }

    private static ResourceLocation toQuestId(ResourceLocation resourceId) {
        // SimpleJsonResourceReloadListener strips the directory prefix and .json suffix.
        return new ResourceLocation(resourceId.getNamespace(), resourceId.getPath());
    }

    private static QuestDefinition parseQuest(ResourceLocation id, JsonObject json) {
        String title = requiredString(json, "title");
        String description = json.has("description") ? json.get("description").getAsString() : "";
        String category = requiredString(json, "category");
        String rarity = json.has("rarity") ? json.get("rarity").getAsString().trim().toLowerCase() : "common";
        if (!List.of("common", "uncommon", "rare", "epic", "legendary", "mythical", "sacred").contains(rarity)) {
            throw new JsonParseException("Unknown quest rarity: " + rarity);
        }
        boolean hidden = json.has("hidden") && json.get("hidden").getAsBoolean();

        JsonObject reward = json.has("reward") ? json.getAsJsonObject("reward") : new JsonObject();
        int configuredReward = reward.has("ksury") ? reward.get("ksury").getAsInt() : 0;
        if (configuredReward < 0) {
            throw new JsonParseException("Reward cannot be negative.");
        }
        // Fixed Grandfantasy reward scale for all standard quest rarities.
        // Mythical and Sacred rewards remain individually configured.
        int ksuryReward = switch (rarity) {
            case "common" -> 40;
            case "rare" -> 80;
            case "epic" -> 140;
            case "legendary" -> 210;
            default -> configuredReward;
        };

        List<ResourceLocation> prerequisites = new ArrayList<>();
        if (json.has("prerequisites")) {
            for (JsonElement element : json.getAsJsonArray("prerequisites")) {
                prerequisites.add(new ResourceLocation(element.getAsString()));
            }
        }

        List<QuestObjective> objectives = new ArrayList<>();
        JsonArray objectiveArray = json.has("objectives")
                ? json.getAsJsonArray("objectives") : new JsonArray();

        for (JsonElement element : objectiveArray) {
            JsonObject objective = element.getAsJsonObject();
            String type = requiredString(objective, "type");
            String target = requiredString(objective, "target");
            int count = objective.has("count") ? objective.get("count").getAsInt() : 1;
            if (count < 1) {
                throw new JsonParseException("Objective count must be at least 1.");
            }
            objectives.add(new QuestObjective(type, target, count));
        }

        if (objectives.isEmpty()) {
            throw new JsonParseException("A quest must contain at least one objective.");
        }

        return new QuestDefinition(id, title, description, category, rarity, hidden,
                ksuryReward, prerequisites, objectives);
    }

    private static String requiredString(JsonObject json, String key) {
        if (!json.has(key) || json.get(key).isJsonNull()) {
            throw new JsonParseException("Missing required field '" + key + "'.");
        }
        String value = json.get(key).getAsString().trim();
        if (value.isEmpty()) {
            throw new JsonParseException("Field '" + key + "' cannot be empty.");
        }
        return value;
    }
}
