package com.sdich234.questbound.quest;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Objects;

public final class QuestDefinition {
    private final ResourceLocation id;
    private final String title;
    private final String description;
    private final String category;
    private final String rarity;
    private final boolean hidden;
    private final int ksuryReward;
    private final List<ResourceLocation> prerequisites;
    private final List<QuestObjective> objectives;

    public QuestDefinition(
            ResourceLocation id,
            String title,
            String description,
            String category,
            String rarity,
            boolean hidden,
            int ksuryReward,
            List<ResourceLocation> prerequisites,
            List<QuestObjective> objectives
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.title = Objects.requireNonNull(title, "title");
        this.description = Objects.requireNonNull(description, "description");
        this.category = Objects.requireNonNull(category, "category");
        this.rarity = Objects.requireNonNull(rarity, "rarity");
        this.hidden = hidden;
        this.ksuryReward = ksuryReward;
        this.prerequisites = List.copyOf(prerequisites);
        this.objectives = List.copyOf(objectives);
    }

    public ResourceLocation id() { return id; }
    public String title() { return title; }
    public String description() { return description; }
    public String category() { return category; }
    public String rarity() { return rarity; }
    public boolean hidden() { return hidden; }
    public int ksuryReward() { return ksuryReward; }
    public List<ResourceLocation> prerequisites() { return prerequisites; }
    public List<QuestObjective> objectives() { return objectives; }
}
