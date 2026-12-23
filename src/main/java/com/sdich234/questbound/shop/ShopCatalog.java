package com.sdich234.questbound.shop;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * Curated Grandfantasy shop pool. Boss drops and the Born in Chaos
 * "Highest Measure" axe are deliberately excluded.
 */
public final class ShopCatalog {
    public static final int STOCK_SIZE = 6;
    public static final int REFRESH_TICKS = 20 * 60 * 30;
    public static final int MANUAL_REFRESH_RESET_TICKS = 20 * 60 * 60 * 2;
    public static final int MANUAL_REFRESH_PRICE_STEP = 70;

    // Price bands scale with rarity; common items never exceed 30 Ksury.
    private static final List<Entry> ENTRIES = List.of(
            // Aquamirae and Mowzie's Mobs.
            new Entry("mowziesmobs:dart", "common", 15, 20),
            new Entry("aquamirae:esca", "common", 20, 18),
            new Entry("aquamirae:cooked_spinefish", "common", 30, 18),
            new Entry("mowziesmobs:naga_fang", "common", 24, 16),
            new Entry("mowziesmobs:foliaath_seed", "uncommon", 40, 13),
            new Entry("aquamirae:fin", "uncommon", 50, 12),
            new Entry("mowziesmobs:spear", "uncommon", 60, 11),
            new Entry("mowziesmobs:blowgun", "rare", 100, 8),
            new Entry("mowziesmobs:glowing_jelly", "rare", 80, 9),
            new Entry("mowziesmobs:umvuthana_mask_fury", "rare", 92, 8),
            new Entry("mowziesmobs:umvuthana_mask_fear", "rare", 90, 8),
            new Entry("mowziesmobs:umvuthana_mask_bliss", "rare", 90, 8),
            new Entry("mowziesmobs:umvuthana_mask_misery", "rare", 94, 8),
            new Entry("mowziesmobs:umvuthana_mask_faith", "rare", 96, 7),
            new Entry("mowziesmobs:elokosa_paw_full", "rare", 88, 8),
            new Entry("mowziesmobs:elokosa_paw_gibbous", "rare", 88, 8),
            new Entry("mowziesmobs:elokosa_paw_half", "rare", 88, 8),
            new Entry("mowziesmobs:elokosa_paw_crescent", "rare", 90, 7),
            new Entry("mowziesmobs:elokosa_paw_new", "rare", 92, 7),
            new Entry("mowziesmobs:ice_crystal", "legendary", 450, 3),
            new Entry("mowziesmobs:earthrend_gauntlet", "legendary", 450, 3),

            // Vanilla high-tier supplies.
            new Entry("minecraft:diamond", "epic", 120, 12),
            new Entry("minecraft:totem_of_undying", "mythical", 280, 5),
            new Entry("minecraft:netherite_ingot", "legendary", 220, 8),
            new Entry("minecraft:enchanted_golden_apple", "legendary", 250, 7),

            // Cataclysm: non-boss crafting material only. Boss relics are not sold.
            new Entry("cataclysm:ancient_metal_ingot", "uncommon", 42, 12),
            new Entry("born_in_chaos_v1:pieceofdarkmetal", "rare", 88, 8),

            // Iron's Spells 'n Spellbooks: inks, materials and equipment.
            new Entry("irons_spellbooks:arcane_essence", "common", 28, 16),
            new Entry("irons_spellbooks:common_ink", "common", 24, 16),
            new Entry("irons_spellbooks:blank_rune", "uncommon", 48, 12),
            new Entry("irons_spellbooks:rare_ink", "uncommon", 55, 11),
            new Entry("irons_spellbooks:arcane_ingot", "rare", 88, 8),
            new Entry("irons_spellbooks:epic_ink", "rare", 96, 7),
            new Entry("irons_spellbooks:amethyst_rapier", "epic", 152, 6),
            new Entry("irons_spellbooks:legendary_ink", "epic", 158, 5),
            new Entry("irons_spellbooks:netherite_spell_book", "legendary", 235, 4),

            // Farmer's Delight: useful ingredients and workshop supplies.
            new Entry("farmersdelight:tomato", "common", 10, 18),
            new Entry("farmersdelight:onion", "common", 10, 18),
            new Entry("farmersdelight:cabbage", "common", 12, 18),
            new Entry("farmersdelight:rice", "common", 14, 17),
            new Entry("farmersdelight:rope", "common", 18, 15),
            new Entry("farmersdelight:organic_compost", "common", 20, 14),
            new Entry("farmersdelight:pie_crust", "uncommon", 36, 12),
            new Entry("farmersdelight:ham", "uncommon", 45, 10),
            new Entry("farmersdelight:smoked_ham", "rare", 75, 8),
            new Entry("farmersdelight:straw", "common", 12, 16),
            new Entry("farmersdelight:canvas", "uncommon", 36, 10),

            // Saint's Dragons: materials and non-boss crafting relics.
            new Entry("saintsdragons:cindervane_scale", "common", 28, 16),
            new Entry("saintsdragons:ancient_dragonite_fragment", "rare", 95, 8),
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