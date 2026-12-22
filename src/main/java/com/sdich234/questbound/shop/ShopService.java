package com.sdich234.questbound.shop;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Server-authoritative, per-player shop stock and online-world timers. */
public final class ShopService {
    private static final String ROOT = "questbound";
    private static final String INITIALIZED = "shop_initialized";
    private static final String STOCK = "shop_stock";
    private static final String ELAPSED = "shop_elapsed_ticks";
    private static final String MANUAL_REFRESH_COUNT = "shop_manual_refresh_count";
    private static final String MANUAL_REFRESH_ELAPSED = "shop_manual_refresh_elapsed_ticks";
    private static final String PINNED_ITEM = "shop_pinned_item";
    private static final String PINNED_SLOT = "shop_pinned_slot";
    private static final String RECENT_ITEMS = "shop_recent_items";
    private static final int RECENT_HISTORY_SIZE = 18;
    private static final String SLOT_LOCK_PREFIX = "shop_slot_lock_";
    public static final int PURCHASE_REPLACEMENT_LOCK_TICKS = 40;
    private static final Random RANDOM = new Random();

    private ShopService() {
    }

    private static CompoundTag data(ServerPlayer player) {
        CompoundTag persistent = player.getPersistentData();
        if (!persistent.contains(ROOT, Tag.TAG_COMPOUND)) {
            persistent.put(ROOT, new CompoundTag());
        }
        return persistent.getCompound(ROOT);
    }

    public static void ensureInitialized(ServerPlayer player) {
        CompoundTag tag = data(player);
        if (!tag.getBoolean(INITIALIZED)) {
            generateStock(tag);
            tag.putBoolean(INITIALIZED, true);
            tag.putInt(ELAPSED, 0);
            tag.putInt(MANUAL_REFRESH_COUNT, 0);
            tag.putInt(MANUAL_REFRESH_ELAPSED, 0);
        }
    }

    /** Called once per server player tick; offline time is therefore naturally paused. */
    public static void tick(ServerPlayer player) {
        CompoundTag tag = data(player);
        if (!tag.getBoolean(INITIALIZED)) return;

        int elapsed = tag.getInt(ELAPSED) + 1;
        if (elapsed >= ShopCatalog.REFRESH_TICKS) {
            generateStock(tag);
            elapsed = 0;
        }
        tag.putInt(ELAPSED, elapsed);

        for (int slot = 0; slot < ShopCatalog.STOCK_SIZE; slot++) {
            String key = SLOT_LOCK_PREFIX + slot;
            int remaining = Math.max(0, tag.getInt(key) - 1);
            if (remaining == 0) tag.remove(key);
            else tag.putInt(key, remaining);
        }

        int manualElapsed = tag.getInt(MANUAL_REFRESH_ELAPSED) + 1;
        if (manualElapsed >= ShopCatalog.MANUAL_REFRESH_RESET_TICKS) {
            tag.putInt(MANUAL_REFRESH_COUNT, 0);
            manualElapsed = 0;
        }
        tag.putInt(MANUAL_REFRESH_ELAPSED, manualElapsed);
    }

    private static void generateStock(CompoundTag tag) {
        ResourceLocation pinned = ResourceLocation.tryParse(tag.getString(PINNED_ITEM));
        int pinnedSlot = tag.contains(PINNED_SLOT, Tag.TAG_INT) ? tag.getInt(PINNED_SLOT) : -1;
        if (pinned != null && pinnedSlot < 0) {
            ListTag oldStock = tag.getList(STOCK, Tag.TAG_STRING);
            for (int i = 0; i < oldStock.size(); i++) {
                if (pinned.toString().equals(oldStock.getString(i))) {
                    pinnedSlot = i;
                    break;
                }
            }
        }
        if (pinned == null || !ForgeRegistries.ITEMS.containsKey(pinned)) {
            pinned = null;
            tag.remove(PINNED_ITEM);
            tag.remove(PINNED_SLOT);
        } else if (pinnedSlot < 0 || pinnedSlot >= ShopCatalog.STOCK_SIZE) {
            pinnedSlot = 0;
        }

        ResourceLocation pinnedForPool = pinned;
        ResourceLocation[] selected = new ResourceLocation[ShopCatalog.STOCK_SIZE];
        if (pinned != null) selected[pinnedSlot] = pinned;

        List<ShopCatalog.Entry> pool = ShopCatalog.availableEntries();
        pool.removeIf(entry -> entry.id().equals(pinnedForPool));
        List<ResourceLocation> recent = recentItems(tag);
        List<ShopCatalog.Entry> freshPool = new ArrayList<>(pool);
        freshPool.removeIf(entry -> recent.contains(entry.id()));
        int slotsToFill = ShopCatalog.STOCK_SIZE - (pinned == null ? 0 : 1);
        if (freshPool.size() >= slotsToFill) pool = freshPool;

        for (int slot = 0; slot < selected.length; slot++) {
            if (selected[slot] != null) continue;
            if (pool.isEmpty()) {
                pool = ShopCatalog.availableEntries();
                for (ResourceLocation chosen : selected) {
                    if (chosen != null) pool.removeIf(entry -> entry.id().equals(chosen));
                }
            }
            if (pool.isEmpty()) break;
            ShopCatalog.Entry chosen = drawEntry(pool);
            selected[slot] = chosen.id();
            pool.remove(chosen);
        }

        ListTag stock = new ListTag();
        List<ResourceLocation> generated = new ArrayList<>();
        for (ResourceLocation id : selected) {
            if (id != null) {
                stock.add(StringTag.valueOf(id.toString()));
                generated.add(id);
            }
        }
        tag.put(STOCK, stock);
        if (pinned != null) tag.putInt(PINNED_SLOT, pinnedSlot);

        ListTag history = tag.getList(RECENT_ITEMS, Tag.TAG_STRING).copy();
        for (ResourceLocation id : generated) {
            history.add(StringTag.valueOf(id.toString()));
            while (history.size() > RECENT_HISTORY_SIZE) history.remove(0);
        }
        tag.put(RECENT_ITEMS, history);
    }

    private static List<ResourceLocation> recentItems(CompoundTag tag) {
        ListTag history = tag.getList(RECENT_ITEMS, Tag.TAG_STRING);
        List<ResourceLocation> result = new ArrayList<>();
        for (int i = 0; i < history.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(history.getString(i));
            if (id != null) result.add(id);
        }
        return result;
    }

    private static ShopCatalog.Entry drawEntry(List<ShopCatalog.Entry> pool) {
        int totalWeight = pool.stream().mapToInt(ShopCatalog.Entry::weight).sum();
        int roll = RANDOM.nextInt(Math.max(1, totalWeight));
        for (ShopCatalog.Entry entry : pool) {
            roll -= entry.weight();
            if (roll < 0) return entry;
        }
        return pool.get(pool.size() - 1);
    }

    private static ResourceLocation drawReplacement(List<ResourceLocation> current, ResourceLocation exclude,
                                                     CompoundTag tag) {
        List<ResourceLocation> recent = recentItems(tag);
        List<ShopCatalog.Entry> pool = ShopCatalog.availableEntries();
        pool.removeIf(entry -> entry.id().equals(exclude) || current.contains(entry.id())
                || recent.contains(entry.id()));
        if (pool.isEmpty()) {
            pool = ShopCatalog.availableEntries();
            pool.removeIf(entry -> entry.id().equals(exclude) || current.contains(entry.id()));
        }
        if (pool.isEmpty()) return null;
        return drawEntry(pool).id();
    }

    public static boolean togglePinned(ServerPlayer player, int slot) {
        List<ResourceLocation> current = stock(player);
        if (slot < 0 || slot >= current.size()) return false;
        CompoundTag tag = data(player);
        String selected = current.get(slot).toString();
        if (selected.equals(tag.getString(PINNED_ITEM))) {
            tag.remove(PINNED_ITEM);
            tag.remove(PINNED_SLOT);
        } else {
            tag.putString(PINNED_ITEM, selected);
            tag.putInt(PINNED_SLOT, slot);
        }
        return true;
    }

    public static boolean isPinned(ServerPlayer player, ResourceLocation id) {
        return id != null && id.toString().equals(data(player).getString(PINNED_ITEM));
    }

    public static int slotLockTicks(ServerPlayer player, int slot) {
        if (slot < 0 || slot >= ShopCatalog.STOCK_SIZE) return 0;
        return Math.max(0, data(player).getInt(SLOT_LOCK_PREFIX + slot));
    }

    public static List<ResourceLocation> stock(ServerPlayer player) {
        ensureInitialized(player);
        ListTag list = data(player).getList(STOCK, Tag.TAG_STRING);
        List<ResourceLocation> result = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
            if (id != null && ForgeRegistries.ITEMS.containsKey(id)) result.add(id);
        }
        return List.copyOf(result);
    }

    public static int remainingTicks(ServerPlayer player) {
        ensureInitialized(player);
        return Math.max(0, ShopCatalog.REFRESH_TICKS - data(player).getInt(ELAPSED));
    }

    public static int manualRefreshPrice(ServerPlayer player) {
        ensureInitialized(player);
        int count = Math.max(0, data(player).getInt(MANUAL_REFRESH_COUNT));
        long price = (long) (count + 1) * ShopCatalog.MANUAL_REFRESH_PRICE_STEP;
        return (int) Math.min(Integer.MAX_VALUE, price);
    }

    public static int manualRefreshResetRemainingTicks(ServerPlayer player) {
        ensureInitialized(player);
        return Math.max(0, ShopCatalog.MANUAL_REFRESH_RESET_TICKS
                - data(player).getInt(MANUAL_REFRESH_ELAPSED));
    }

    public static boolean manualRefresh(ServerPlayer player) {
        ensureInitialized(player);
        int price = manualRefreshPrice(player);
        if (!com.sdich234.questbound.quest.QuestPlayerData.trySpendKsury(player, price)) {
            return false;
        }

        CompoundTag tag = data(player);
        generateStock(tag);
        tag.putInt(MANUAL_REFRESH_COUNT, tag.getInt(MANUAL_REFRESH_COUNT) + 1);
        return true;
    }

    public static boolean purchase(ServerPlayer player, int slot) {
        List<ResourceLocation> current = stock(player);
        if (slot < 0 || slot >= current.size()) return false;

        if (slotLockTicks(player, slot) > 0) return false;

        ResourceLocation id = current.get(slot);
        ShopCatalog.Entry entry = ShopCatalog.find(id);
        if (entry == null || entry.item() == null) return false;
        if (!com.sdich234.questbound.quest.QuestPlayerData.trySpendKsury(player, entry.price())) return false;

        ItemStack stack = new ItemStack(entry.item());
        Inventory inventory = player.getInventory();
        if (!inventory.add(stack)) player.drop(stack, false);

        CompoundTag tag = data(player);
        if (id.toString().equals(tag.getString(PINNED_ITEM))) {
            tag.remove(PINNED_ITEM);
            tag.remove(PINNED_SLOT);
        }
        ResourceLocation replacement = drawReplacement(current, id, tag);
        ListTag updated = new ListTag();
        for (int i = 0; i < current.size(); i++) {
            ResourceLocation value = i == slot && replacement != null ? replacement : current.get(i);
            updated.add(StringTag.valueOf(value.toString()));
        }
        tag.put(STOCK, updated);
        tag.putInt(SLOT_LOCK_PREFIX + slot, PURCHASE_REPLACEMENT_LOCK_TICKS);
        return true;
    }
}