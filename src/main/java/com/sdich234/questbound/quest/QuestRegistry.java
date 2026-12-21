package com.sdich234.questbound.quest;

import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class QuestRegistry {
    private static Map<ResourceLocation, QuestDefinition> quests = Map.of();

    private QuestRegistry() {}

    public static synchronized void replaceAll(Map<ResourceLocation, QuestDefinition> loaded) {
        quests = Collections.unmodifiableMap(new LinkedHashMap<>(loaded));
    }

    public static Optional<QuestDefinition> get(ResourceLocation id) {
        return Optional.ofNullable(quests.get(id));
    }

    public static Collection<QuestDefinition> all() {
        return quests.values();
    }

    public static int size() {
        return quests.size();
    }
}
