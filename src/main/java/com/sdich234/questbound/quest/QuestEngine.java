package com.sdich234.questbound.quest;

import com.sdich234.questbound.Questbound;
import com.sdich234.questbound.network.QuestNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Map;

/**
 * Server-side quest progression. Only server events may advance progress or grant rewards.
 */
public final class QuestEngine {
    private QuestEngine() {
    }

    public static void refreshAvailableQuests(ServerPlayer player) {
        boolean changed;
        do {
            changed = false;
            for (QuestDefinition quest : QuestRegistry.all()) {
                if (quest.hidden() || QuestPlayerData.isActive(player, quest.id())
                        || QuestPlayerData.isCompleted(player, quest.id())) {
                    continue;
                }

                boolean prerequisitesMet = quest.prerequisites().isEmpty();
                if (!prerequisitesMet) {
                    prerequisitesMet = true;
                    for (ResourceLocation prerequisite : quest.prerequisites()) {
                        if (!QuestPlayerData.isCompleted(player, prerequisite)) {
                            prerequisitesMet = false;
                            break;
                        }
                    }
                }

                if (prerequisitesMet) {
                    QuestPlayerData.addActive(player, quest.id());
                    changed = true;
                }
            }
        } while (changed);
    }

    public static void onEntityKilled(ServerPlayer player, ResourceLocation entityId) {
        advance(player, "minecraft:kill_entity", entityId, 1);
    }

    public static void onItemCollected(ServerPlayer player, ResourceLocation itemId, int count) {
        if (count > 0) {
            advance(player, "minecraft:collect_item", itemId, count);
        }
    }

    public static void onItemCrafted(ServerPlayer player, ResourceLocation itemId, int count) {
        if (count > 0) {
            advance(player, "minecraft:craft_item", itemId, count);
        }
    }

    public static void onTravelDistance(ServerPlayer player, int blocks) {
        if (blocks > 0) {
            advance(player, "questbound:travel_distance", new ResourceLocation("minecraft", "player"), blocks);
        }
    }

    public static void onSpellMastered(ServerPlayer player) {
        advance(player, "questbound:spell_max_level", new ResourceLocation("irons_spellbooks", "spell"), 1);
    }

    public static void onWizardTowerDiscovered(ServerPlayer player) {
        advance(player, "questbound:structure_discovered",
                new ResourceLocation("irons_spellbooks", "wizard_tower"), 1);
    }

    private static void advance(ServerPlayer player, String eventType, ResourceLocation target, int amount) {
        if (target == null || amount <= 0) {
            return;
        }

        boolean changedAny = false;
        for (ResourceLocation questId : QuestPlayerData.getActiveQuestIds(player)) {
            QuestDefinition quest = QuestRegistry.get(questId).orElse(null);
            if (quest == null) {
                continue;
            }

            List<QuestObjective> objectives = quest.objectives();
            for (int i = 0; i < objectives.size(); i++) {
                QuestObjective objective = objectives.get(i);
                if (!eventType.equals(objective.type()) || !target.toString().equals(objective.target())) {
                    continue;
                }

                int previous = QuestPlayerData.getObjectiveProgress(player, questId, i);
                int updated = (int) Math.min((long) objective.count(), (long) previous + amount);
                if (updated != previous) {
                    QuestPlayerData.setObjectiveProgress(player, questId, i, updated);
                    changedAny = true;
                }
            }

            if (isComplete(player, quest)) {
                complete(player, quest);
                changedAny = true;
            }
        }
        if (changedAny) QuestNetwork.sync(player);
    }

    private static boolean isComplete(ServerPlayer player, QuestDefinition quest) {
        for (int i = 0; i < quest.objectives().size(); i++) {
            if (QuestPlayerData.getObjectiveProgress(player, quest.id(), i) < quest.objectives().get(i).count()) {
                return false;
            }
        }
        return true;
    }

    private static void complete(ServerPlayer player, QuestDefinition quest) {
        if (QuestPlayerData.isCompleted(player, quest.id())) {
            return;
        }

        QuestPlayerData.markCompleted(player, quest.id());
        if (quest.ksuryReward() > 0) {
            QuestPlayerData.addKsury(player, quest.ksuryReward());
        }
        QuestNetwork.notifyQuestCompleted(player, quest);

        Questbound.LOGGER.debug("Player {} completed quest {}",
                player.getGameProfile().getName(), quest.id());
        refreshAvailableQuests(player);
    }
}
