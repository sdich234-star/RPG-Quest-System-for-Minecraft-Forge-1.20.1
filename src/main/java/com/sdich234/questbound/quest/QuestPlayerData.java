package com.sdich234.questbound.quest;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-authoritative persistent data for an individual player's Questbound progress.
 *
 * The data is stored in Forge's persistent player NBT, so it is saved with the player
 * and is not reset when the player dies.
 */
public final class QuestPlayerData {
    private static final String ROOT_KEY = "questbound";
    private static final String ACTIVE_KEY = "active";
    private static final String COMPLETED_KEY = "completed";
    private static final String PROGRESS_KEY = "progress";
    private static final String KSURY_KEY = "ksury";
    private static final String LOCKED_CONTENT_UNLOCKED_KEY = "locked_content_unlocked";

    private QuestPlayerData() {
    }

    private static CompoundTag root(ServerPlayer player) {
        CompoundTag persistentData = player.getPersistentData();
        if (!persistentData.contains(ROOT_KEY, Tag.TAG_COMPOUND)) {
            persistentData.put(ROOT_KEY, new CompoundTag());
        }
        return persistentData.getCompound(ROOT_KEY);
    }

    private static ListTag stringList(CompoundTag parent, String key) {
        if (!parent.contains(key, Tag.TAG_LIST)) {
            parent.put(key, new ListTag());
        }
        return parent.getList(key, Tag.TAG_STRING);
    }

    private static boolean containsId(ListTag list, ResourceLocation id) {
        String value = id.toString();
        for (int i = 0; i < list.size(); i++) {
            if (value.equals(list.getString(i))) {
                return true;
            }
        }
        return false;
    }

    private static void addId(ListTag list, ResourceLocation id) {
        if (!containsId(list, id)) {
            list.add(StringTag.valueOf(id.toString()));
        }
    }

    private static void removeId(ListTag list, ResourceLocation id) {
        String value = id.toString();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (value.equals(list.getString(i))) {
                list.remove(i);
            }
        }
    }

    private static List<ResourceLocation> readIds(ListTag list) {
        List<ResourceLocation> result = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
            if (id != null) {
                result.add(id);
            }
        }
        return List.copyOf(result);
    }

    public static boolean isActive(ServerPlayer player, ResourceLocation questId) {
        return containsId(stringList(root(player), ACTIVE_KEY), questId);
    }

    public static boolean isCompleted(ServerPlayer player, ResourceLocation questId) {
        return containsId(stringList(root(player), COMPLETED_KEY), questId);
    }

    public static void addActive(ServerPlayer player, ResourceLocation questId) {
        CompoundTag data = root(player);
        addId(stringList(data, ACTIVE_KEY), questId);
    }

    public static void removeActive(ServerPlayer player, ResourceLocation questId) {
        removeId(stringList(root(player), ACTIVE_KEY), questId);
    }

    public static void markCompleted(ServerPlayer player, ResourceLocation questId) {
        CompoundTag data = root(player);
        removeId(stringList(data, ACTIVE_KEY), questId);
        addId(stringList(data, COMPLETED_KEY), questId);
    }

    public static List<ResourceLocation> getActiveQuestIds(ServerPlayer player) {
        return readIds(stringList(root(player), ACTIVE_KEY));
    }

    public static List<ResourceLocation> getCompletedQuestIds(ServerPlayer player) {
        return readIds(stringList(root(player), COMPLETED_KEY));
    }

    public static int getObjectiveProgress(ServerPlayer player, ResourceLocation questId, int objectiveIndex) {
        if (objectiveIndex < 0) {
            return 0;
        }

        CompoundTag data = root(player);
        if (!data.contains(PROGRESS_KEY, Tag.TAG_COMPOUND)) {
            return 0;
        }

        CompoundTag allProgress = data.getCompound(PROGRESS_KEY);
        String questKey = questId.toString();
        if (!allProgress.contains(questKey, Tag.TAG_COMPOUND)) {
            return 0;
        }

        return allProgress.getCompound(questKey).getInt(Integer.toString(objectiveIndex));
    }

    public static void setObjectiveProgress(ServerPlayer player, ResourceLocation questId,
                                             int objectiveIndex, int value) {
        if (objectiveIndex < 0) {
            return;
        }

        CompoundTag data = root(player);
        if (!data.contains(PROGRESS_KEY, Tag.TAG_COMPOUND)) {
            data.put(PROGRESS_KEY, new CompoundTag());
        }

        CompoundTag allProgress = data.getCompound(PROGRESS_KEY);
        String questKey = questId.toString();
        if (!allProgress.contains(questKey, Tag.TAG_COMPOUND)) {
            allProgress.put(questKey, new CompoundTag());
        }

        allProgress.getCompound(questKey).putInt(Integer.toString(objectiveIndex), Math.max(0, value));
    }

    /**
     * Clears quest completion and objective progress without touching the player's Ksury balance.
     */
    public static void clearQuestProgress(ServerPlayer player) {
        CompoundTag data = root(player);
        data.remove(ACTIVE_KEY);
        data.remove(COMPLETED_KEY);
        data.remove(PROGRESS_KEY);
        data.putDouble("travel_fraction", 0.0D);
    }

    /** True when cheats were used to unlock all categories and quests for this player. */
    public static boolean isLockedContentUnlocked(ServerPlayer player) {
        return root(player).getBoolean(LOCKED_CONTENT_UNLOCKED_KEY);
    }

    public static void setLockedContentUnlocked(ServerPlayer player, boolean unlocked) {
        root(player).putBoolean(LOCKED_CONTENT_UNLOCKED_KEY, unlocked);
    }

    public static int getKsury(ServerPlayer player) {
        return root(player).getInt(KSURY_KEY);
    }

    public static void setKsury(ServerPlayer player, int amount) {
        root(player).putInt(KSURY_KEY, Math.max(0, amount));
    }

    public static int addKsury(ServerPlayer player, int amount) {
        CompoundTag data = root(player);
        long updated = (long) data.getInt(KSURY_KEY) + amount;
        int balance = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, updated));
        data.putInt(KSURY_KEY, balance);
        return balance;
    }

    /**
     * Atomically spends personal currency if the player has enough.
     * Returns false without changing the balance when the amount is invalid or unaffordable.
     */
    public static boolean trySpendKsury(ServerPlayer player, int amount) {
        if (amount < 0) {
            return false;
        }
        CompoundTag data = root(player);
        int balance = data.getInt(KSURY_KEY);
        if (balance < amount) {
            return false;
        }
        data.putInt(KSURY_KEY, balance - amount);
        return true;
    }

    /**
     * Copies only Questbound's own persistent data when Forge creates a replacement player.
     */
    public static void copyOnDeath(Player original, Player replacement) {
        CompoundTag originalData = original.getPersistentData();
        if (originalData.contains(ROOT_KEY, Tag.TAG_COMPOUND)) {
            replacement.getPersistentData().put(ROOT_KEY, originalData.getCompound(ROOT_KEY).copy());
        }
    }
}
