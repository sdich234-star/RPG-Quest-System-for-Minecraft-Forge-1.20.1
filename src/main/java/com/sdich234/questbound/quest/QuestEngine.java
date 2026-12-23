package com.sdich234.questbound.quest;

import com.sdich234.questbound.Questbound;
import com.sdich234.questbound.network.QuestNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
        // If a category became locked in this update, suspend its active quests
        // without deleting progress. They become available again after unlock.
        for (ResourceLocation activeId : QuestPlayerData.getActiveQuestIds(player)) {
            QuestDefinition activeQuest = QuestRegistry.get(activeId).orElse(null);
            if (activeQuest != null && isLockedCategory(player, activeQuest.category())) {
                QuestPlayerData.removeActive(player, activeId);
            }
        }
        boolean changed;
        do {
            changed = false;
            for (QuestDefinition quest : QuestRegistry.all()) {
                if (quest.hidden() || QuestPlayerData.isActive(player, quest.id())
                        || QuestPlayerData.isCompleted(player, quest.id())
                        || isLockedCategory(player, quest.category())) {
                    continue;
                }

                boolean prerequisitesMet = QuestPlayerData.isLockedContentUnlocked(player)
                        || quest.prerequisites().isEmpty();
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

    public static boolean areBaseCategoriesComplete(ServerPlayer player) {
        for (String baseCategory : List.of("monster_hunt", "magic", "crafting", "exploration")) {
            boolean found = false;
            for (QuestDefinition candidate : QuestRegistry.all()) {
                if (!baseCategory.equals(candidate.category())) continue;
                found = true;
                // Legendary quests are optional for unlocking special categories.
                if ("legendary".equals(candidate.rarity())) continue;
                if (!QuestPlayerData.isCompleted(player, candidate.id())) return false;
            }
            if (!found) return false;
        }
        return true;
    }

    public static boolean areSpecialCategoriesUnlocked(ServerPlayer player) {
        return QuestPlayerData.isLockedContentUnlocked(player) || areBaseCategoriesComplete(player);
    }

    private static boolean isLockedCategory(ServerPlayer player, String category) {
        return List.of("ice_abyss", "born_of_chaos", "fantastic_beasts", "legacy").contains(category)
                && !areSpecialCategoriesUnlocked(player);
    }

    public static void onEntityKilled(ServerPlayer player, ResourceLocation entityId) {
        advance(player, "minecraft:kill_entity", entityId, 1);
    }


    /**
     * Reconciles collect-item objectives with the player's actual inventory.
     * This also covers items granted by commands and items already owned when
     * a quest becomes active, for which no pickup event is fired.
     */
    public static void onInventoryContents(ServerPlayer player) {
        boolean changedAny = false;

        for (ResourceLocation questId : QuestPlayerData.getActiveQuestIds(player)) {
            QuestDefinition quest = QuestRegistry.get(questId).orElse(null);
            if (quest == null) continue;

            for (int i = 0; i < quest.objectives().size(); i++) {
                QuestObjective objective = quest.objectives().get(i);
                if (!"minecraft:collect_item".equals(objective.type())) continue;

                ResourceLocation itemId = ResourceLocation.tryParse(objective.target());
                if (itemId == null) continue;
                Item item = ForgeRegistries.ITEMS.getValue(itemId);
                if (item == null || item == Items.AIR) continue;

                int owned = countItemInInventory(player, item);
                int previous = QuestPlayerData.getObjectiveProgress(player, questId, i);
                // Progress is monotonic: consuming or moving the item later does not undo collection.
                int updated = Math.min(objective.count(), Math.max(previous, owned));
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

    private static int countItemInInventory(ServerPlayer player, Item item) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item)) count += stack.getCount();
        }
        for (ItemStack stack : player.getInventory().armor) {
            if (stack.is(item)) count += stack.getCount();
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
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

    /** Tracks genuinely crafted pieces and advances set-crafting objectives only after one complete set exists. */
    public static void onCraftedArmorPiece(ServerPlayer player, ResourceLocation itemId) {
        if (itemId == null) return;
        String namespace = itemId.getNamespace();
        String path = itemId.getPath();
        String[] parts = {"helmet", "chestplate", "leggings", "boots"};
        String piece = null;
        String eventTarget = null;
        String setKey = null;
        int required = 4;

        if (namespace.equals("born_in_chaos_v1") && path.startsWith("nightmare_mantleofthe_night_")) {
            for (String part : parts) if (path.endsWith("_" + part)) piece = part;
            setKey = "born_in_chaos_v1:nightmare_mantleofthe_night";
            eventTarget = setKey;
        } else if (namespace.equals("cataclysm") && path.startsWith("bone_reptile_")) {
            for (String part : parts) if (path.endsWith("_" + part)) piece = part;
            setKey = "cataclysm:bone_reptile";
            eventTarget = "cataclysm:bone_reptile_armor_set";
            required = 2;
        } else if (namespace.equals("dungeons_and_combat") && path.startsWith("netherite_")) {
            for (String part : parts) if (path.equals("netherite_" + part)) piece = part;
            setKey = "dungeons_and_combat:netherite";
            eventTarget = "dungeons_and_combat:netherite_armor_set";
        } else if (namespace.equals("aquamirae") && path.startsWith("terrible_armor_")) {
            for (String part : parts) if (path.equals("terrible_armor_" + part)) piece = part;
            setKey = "aquamirae:terrible_armor";
            eventTarget = setKey;
        }

        if (piece == null || setKey == null || eventTarget == null) return;
        CompoundTag root = player.getPersistentData();
        if (!root.contains("questbound_crafted_armor_sets")) {
            root.put("questbound_crafted_armor_sets", new CompoundTag());
        }
        CompoundTag sets = root.getCompound("questbound_crafted_armor_sets");
        CompoundTag progress = sets.getCompound(setKey);
        progress.putBoolean(piece, true);
        sets.put(setKey, progress);

        boolean complete = progress.getBoolean("helmet") && progress.getBoolean("chestplate");
        if (required == 4) complete = complete && progress.getBoolean("leggings") && progress.getBoolean("boots");
        if (complete) {
            ResourceLocation target = ResourceLocation.tryParse(eventTarget);
            if (target != null) advance(player, "questbound:craft_armor_set", target, 1);
        }
    }

    public static void onTravelDistance(ServerPlayer player, int blocks) {
        if (blocks > 0) {
            advance(player, "questbound:travel_distance", new ResourceLocation("minecraft", "player"), blocks);
        }
    }

    public static void onBiomeVisited(ServerPlayer player) {
        advance(player, "questbound:visit_biome", new ResourceLocation("minecraft", "biome"), 1);
    }

    /** Advances a biome-tag objective, such as Aquamirae's Ice Maze tag. */
    public static void onBiomeVisited(ServerPlayer player, ResourceLocation biomeTagId) {
        if (biomeTagId != null) {
            advance(player, "questbound:visit_biome", biomeTagId, 1);
        }
    }

    public static void onWaystoneActivated(ServerPlayer player) {
        advance(player, "questbound:activate_waystone", new ResourceLocation("waystones", "waystone"), 1);
    }

    public static void onSpellCast(ServerPlayer player, String spellId) {
        ResourceLocation target = ResourceLocation.tryParse(spellId);
        if (target != null) advance(player, "questbound:cast_spell", target, 1);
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
