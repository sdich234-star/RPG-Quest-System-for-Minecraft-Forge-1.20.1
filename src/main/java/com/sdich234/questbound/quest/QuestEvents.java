package com.sdich234.questbound.quest;

import com.sdich234.questbound.Questbound;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Bridges Forge gameplay events to the server-authoritative quest engine.
 */
@Mod.EventBusSubscriber(modid = Questbound.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class QuestEvents {
    private QuestEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !event.side.isServer()
                || !(event.player instanceof ServerPlayer player)) return;

        CompoundTag persistent = player.getPersistentData();
        if (!persistent.contains("questbound", Tag.TAG_COMPOUND)) {
            persistent.put("questbound", new CompoundTag());
        }
        CompoundTag data = persistent.getCompound("questbound");
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();

        if (!data.getBoolean("travel_initialized")) {
            data.putBoolean("travel_initialized", true);
            data.putDouble("travel_x", x);
            data.putDouble("travel_y", y);
            data.putDouble("travel_z", z);
            return;
        }

        double dx = x - data.getDouble("travel_x");
        double dy = y - data.getDouble("travel_y");
        double dz = z - data.getDouble("travel_z");
        data.putDouble("travel_x", x);
        data.putDouble("travel_y", y);
        data.putDouble("travel_z", z);

        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        // Ignore teleports and dimension transitions rather than granting free travel progress.
        if (distance <= 8.0 && distance > 0.001) {
            double accumulated = data.getDouble("travel_fraction") + distance;
            int wholeBlocks = (int) accumulated;
            data.putDouble("travel_fraction", accumulated - wholeBlocks);
            if (wholeBlocks > 0) QuestEngine.onTravelDistance(player, wholeBlocks);
        }

        // Iron's Spells stores spell levels in the ISB_Spells item tag.
        // Check at one-second intervals and use reflection so the mod remains optional.
        if (player.tickCount % 20 == 0) {
            QuestEngine.onInventoryContents(player);
            if (hasMaxLevelSpell(player)) QuestEngine.onSpellMastered(player);
            if (isInsideWizardTower(player)) QuestEngine.onWizardTowerDiscovered(player);
        }
    }

    private static boolean isInsideWizardTower(ServerPlayer player) {
        var structures = player.serverLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        String[] towerIds = {"irons_spellbooks:mountain_tower", "irons_spellbooks:pyromancer_tower"};
        for (String idText : towerIds) {
            ResourceLocation id = ResourceLocation.tryParse(idText);
            Structure structure = id == null ? null : structures.get(id);
            if (structure == null) continue;
            StructureStart start = player.serverLevel().structureManager()
                    .getStructureWithPieceAt(player.blockPosition(), structure);
            if (start != null && start.isValid()) return true;
        }
        return false;
    }

    private static boolean hasMaxLevelSpell(ServerPlayer player) {
        for (ItemStack stack : player.getInventory().items) {
            if (hasMaxLevelSpell(stack)) return true;
        }
        for (ItemStack stack : player.getInventory().armor) {
            if (hasMaxLevelSpell(stack)) return true;
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (hasMaxLevelSpell(stack)) return true;
        }
        return false;
    }

    private static boolean hasMaxLevelSpell(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CompoundTag container = stack.getTagElement("ISB_Spells");
        if (container == null) return false;
        ListTag spells = container.getList("data", Tag.TAG_COMPOUND);
        for (int i = 0; i < spells.size(); i++) {
            CompoundTag spellData = spells.getCompound(i);
            String spellId = spellData.getString("id");
            int level = spellData.getInt("level");
            if (level > 0 && isMaxLevel(spellId, level)) return true;
        }
        return false;
    }

    private static boolean isMaxLevel(String spellId, int level) {
        try {
            Class<?> registry = Class.forName("io.redspace.ironsspellbooks.api.registry.SpellRegistry");
            Class<?> abstractSpell = Class.forName("io.redspace.ironsspellbooks.api.spells.AbstractSpell");
            Object spell = registry.getMethod("getSpell", String.class).invoke(null, spellId);
            String registeredId = (String) abstractSpell.getMethod("getSpellId").invoke(spell);
            if (!spellId.equals(registeredId)) return false;
            int maximum = ((Number) abstractSpell.getMethod("getMaxLevel").invoke(spell)).intValue();
            return maximum > 0 && level >= maximum;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            QuestEngine.refreshAvailableQuests(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            QuestPlayerData.copyOnDeath(event.getOriginal(), event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }

        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(event.getEntity().getType());
        if (entityId != null) {
            QuestEngine.onEntityKilled(player, entityId);
        }
    }

    @SubscribeEvent
    public static void onItemPickup(EntityItemPickupEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        ItemEntity itemEntity = event.getItem();
        ItemStack stack = itemEntity.getItem();
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId != null) {
            QuestEngine.onItemCollected(player, itemId, stack.getCount());
        }
    }

    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        ItemStack crafted = event.getCrafting();
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(crafted.getItem());
        if (itemId != null) {
            QuestEngine.onItemCrafted(player, itemId, crafted.getCount());
            QuestEngine.onCraftedArmorPiece(player, itemId);
        }
    }
}
