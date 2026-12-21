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
    public static final int REFRESH_TICKS = 20 * 60 * 60;

    private static final List<Entry> ENTRIES = List.of(
            new Entry("mowziesmobs:dart", "common", 80, 20),
            new Entry("aquamirae:esca", "common", 90, 18),
            new Entry("aquamirae:cooked_spinefish", "common", 120, 18),
            new Entry("mowziesmobs:foliaath_seed", "uncommon", 260, 13),
            new Entry("aquamirae:fin", "uncommon", 320, 12),
            new Entry("mowziesmobs:spear", "uncommon", 420, 11),
            new Entry("mowziesmobs:blowgun", "rare", 760, 8),
            new Entry("mowziesmobs:glowing_jelly", "rare", 680, 9)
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