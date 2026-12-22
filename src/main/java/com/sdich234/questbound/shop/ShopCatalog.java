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
    // rare 70-100, epic 120-160, legendary 200-250 Ksury. Epic and legendary weights are boosted.
    private static final List<Entry> ENTRIES = List.of(
            new Entry("mowziesmobs:dart", "common", 15, 20),
            new Entry("aquamirae:esca", "common", 20, 18),
            new Entry("aquamirae:cooked_spinefish", "common", 30, 18),
            new Entry("mowziesmobs:foliaath_seed", "uncommon", 40, 13),
            new Entry("aquamirae:fin", "uncommon", 50, 12),
            new Entry("mowziesmobs:spear", "uncommon", 60, 11),
            new Entry("mowziesmobs:blowgun", "rare", 100, 8),
            new Entry("mowziesmobs:glowing_jelly", "rare", 80, 9),
            // High-tier vanilla goods are intentionally weighted more generously than before.
            new Entry("minecraft:diamond", "epic", 112, 12),
            new Entry("minecraft:totem_of_undying", "mythical", 150, 10),
            new Entry("minecraft:netherite_ingot", "legendary", 184, 8),
            new Entry("minecraft:enchanted_golden_apple", "legendary", 200, 7),

            // Cataclysm: rare materials and endgame crafting components.
            new Entry("cataclysm:ancient_metal_ingot", "uncommon", 42, 12),
            new Entry("cataclysm:essence_of_the_storm", "epic", 145, 7),
            new Entry("cataclysm:ignitium_ingot", "legendary", 205, 5),

            // Mowzie's Mobs: masks, relics and creature materials.
            new Entry("mowziesmobs:naga_fang", "common", 24, 16),
            new Entry("mowziesmobs:umvuthana_mask_fury", "rare", 92, 8),
            new Entry("mowziesmobs:ice_crystal", "rare", 105, 7),
            new Entry("mowziesmobs:earthrend_gauntlet", "legendary", 220, 4),

            // Iron's Spells 'n Spellbooks: arcane materials and equipment.
            new Entry("irons_spellbooks:arcane_essence", "common", 28, 16),
            new Entry("irons_spellbooks:blank_rune", "uncommon", 48, 12),
            new Entry("irons_spellbooks:arcane_ingot", "rare", 88, 8),
            new Entry("irons_spellbooks:amethyst_rapier", "epic", 152, 6),
            new Entry("irons_spellbooks:netherite_spell_book", "legendary", 235, 4),

            // Farmer's Delight: practical supplies and crafted materials.
            new Entry("farmersdelight:straw", "common", 12, 16),
            new Entry("farmersdelight:canvas", "uncommon", 36, 10),

            // Saint's Dragons: dragon scales, trophies and rare crafting relics.
            new Entry("saintsdragons:cindervane_scale", "common", 28, 16),
            new Entry("saintsdragons:raevyx_wingtalon", "uncommon", 58, 12),
            new Entry("saintsdragons:ancient_dragonite_fragment", "rare", 95, 8),
            new Entry("saintsdragons:ignivorus_heart", "epic", 158, 6),
            new Entry("saintsdragons:draconic_codex", "legendary", 248, 4)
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