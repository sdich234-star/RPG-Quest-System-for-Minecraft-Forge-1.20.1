package com.sdich234.questbound.shop;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * Curated shop pool. Only non-boss items are listed here; the legendary
 * "Highest Measure" axe is intentionally not present.
 */
public final class ShopCatalog {
    public static final int STOCK_SIZE = 6;
    public static final int REFRESH_TICKS = 20 * 60 * 30;
    public static final int MANUAL_REFRESH_RESET_TICKS = 20 * 60 * 60 * 2;
    public static final int MANUAL_REFRESH_PRICE_STEP = 70;

    // Prices are scaled to quest rewards: common 10-30, uncommon 35-60,
    // rare 70-100, epic 120-160, legendary 200-250 Ksury.
    private static final List<Entry> ENTRIES = List.of(
            new Entry("mowziesmobs:dart", "common", 15, 20),
            new Entry("aquamirae:esca", "common", 20, 18),
            new Entry("aquamirae:cooked_spinefish", "common", 30, 18),
            new Entry("mowziesmobs:foliaath_seed", "uncommon", 40, 13),
            new Entry("aquamirae:fin", "uncommon", 50, 12),
            new Entry("mowziesmobs:spear", "uncommon", 60, 11),
            new Entry("mowziesmobs:blowgun", "rare", 100, 8),
            new Entry("mowziesmobs:glowing_jelly", "rare", 80, 9)
    );

    private ShopCatalog() {
    }

    public static List<Entry> availableEntries() {
        List<Entry> result = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            if (entry.item() != null) {
                result.add(entry);
            }
        }
        return result;
    }

    public static Entry find(ResourceLocation id) {
        for (Entry entry : ENTRIES) {
            if (entry.id().equals(id)) return entry;
        }
        return null;
    }

    public record Entry(ResourceLocation id, String rarity, int price, int weight) {
        public Entry(String id, String rarity, int price, int weight) {
            this(new ResourceLocation(id), rarity, price, weight);
        }

        public Item item() {
            return ForgeRegistries.ITEMS.getValue(id);
        }
    }
}