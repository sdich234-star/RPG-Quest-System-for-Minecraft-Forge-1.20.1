package com.sdich234.questbound.quest;

import java.util.Objects;

/**
 * Data-only objective definition. Objective handlers will be added in the quest-engine milestone.
 */
public final class QuestObjective {
    private final String type;
    private final String target;
    private final int count;

    public QuestObjective(String type, String target, int count) {
        this.type = Objects.requireNonNull(type, "type");
        this.target = Objects.requireNonNull(target, "target");
        this.count = count;
    }

    public String type() {
        return type;
    }

    public String target() {
        return target;
    }

    public int count() {
        return count;
    }
}
