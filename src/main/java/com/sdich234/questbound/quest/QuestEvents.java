package com.sdich234.questbound.quest;

import com.sdich234.questbound.Questbound;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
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
    private static final TagKey<Biome> AQUAMIRAE_ICE_MAZE =
            TagKey.create(Registries.BIOME, new ResourceLocation("aquamirae", "ice_maze"));

    private QuestEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !event.side.isServer()
                || !(event.player instanceof ServerPlayer player)) return;

        trackSmithingArmorCrafting(player);

        CompoundTag persistent = player.getPersistentData();
        if (!persistent.contains("questbound", Tag.TAG_COMPOUND)) {
            persistent.put("questbound", new CompoundTag());
        }
        CompoundTag data = persistent.getCompound("questbound");
        trackBiome(player, data);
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


    private static void trackBiome(ServerPlayer player, CompoundTag data) {
        var biomeHolder = player.serverLevel().getBiome(player.blockPosition());
        if (biomeHolder.is(AQUAMIRAE_ICE_MAZE) && !data.getBoolean("visited_aquamirae_ice_maze")) {
            data.putBoolean("visited_aquamirae_ice_maze", true);
            QuestEngine.onBiomeVisited(player, new ResourceLocation("aquamirae", "ice_maze"));
        }

        ResourceLocation biomeId = biomeHolder.unwrapKey().map(key -> key.location()).orElse(null);
        if (biomeId == null) return;
        ListTag visited = data.getList("visited_biomes", Tag.TAG_STRING);
        String id = biomeId.toString();
        for (int i = 0; i < visited.size(); i++) if (id.equals(visited.getString(i))) return;
        visited.add(net.minecraft.nbt.StringTag.valueOf(id));
        data.put("visited_biomes", visited);
        QuestEngine.onBiomeVisited(player);
    }

    @SubscribeEvent
    public static void onWaystoneInteract(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer player)) return;
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(
                event.getLevel().getBlockState(event.getPos()).getBlock());
        if (blockId == null || !"waystones".equals(blockId.getNamespace())
                || !"waystone".equals(blockId.getPath())) return;
        CompoundTag persistent = player.getPersistentData();
        if (persistent.getBoolean("questbound_waystone_activated")) return;
        persistent.putBoolean("questbound_waystone_activated", true);
        QuestEngine.onWaystoneActivated(player);
    }

    /** Receives the optional Iron's Spells event without making that mod a hard dependency. */
    public static void onOptionalSpellCast(Object event) {
        try {
            Object entity = event.getClass().getMethod("getEntity").invoke(event);
            Object spellId = event.getClass().getMethod("getSpellId").invoke(event);
            if (entity instanceof ServerPlayer player && spellId != null) {
                QuestEngine.onSpellCast(player, spellId.toString());
            }
        } catch (ReflectiveOperationException exception) {
            Questbound.LOGGER.debug("Could not read Iron's Spells spell-cast event.", exception);
        }
    }

    /**
     * Forge 1.20.1 has no dedicated smithing-result event. Detect a taken smithing
     * result by comparing the player's carried/inventory count with the result
     * preview and requiring the smithing inputs to have changed.
     */
    private static void trackSmithingArmorCrafting(ServerPlayer player) {
        CompoundTag persistent = player.getPersistentData();
        final String key = "questbound_smithing_armor_tracking";
        if (!(player.containerMenu instanceof SmithingMenu menu)) {
            persistent.remove(key);
            return;
        }

        CompoundTag state = persistent.getCompound(key);
        ItemStack result = menu.getSlot(3).getItem();
        ResourceLocation previousId = ResourceLocation.tryParse(state.getString("result_id"));
        String inputSignature = smithingInputSignature(menu);
        boolean inputsChanged = state.contains("input_signature")
                && !inputSignature.equals(state.getString("input_signature"));

        if (previousId != null && inputsChanged) {
            var previousItem = ForgeRegistries.ITEMS.getValue(previousId);
            if (previousItem != null) {
                int currentCount = countItemIncludingCarried(player, previousItem);
                if (currentCount > state.getInt("result_count")) {
                    QuestEngine.onCraftedArmorPiece(player, previousId);
                }
            }
        }

        ResourceLocation currentId = result.isEmpty()
                ? null : ForgeRegistries.ITEMS.getKey(result.getItem());
        if (currentId == null) {
            state.putString("result_id", "");
            state.putInt("result_count", 0);
        } else {
            var currentItem = result.getItem();
            state.putString("result_id", currentId.toString());
            state.putInt("result_count", countItemIncludingCarried(player, currentItem));
        }
        state.putString("input_signature", inputSignature);
        persistent.put(key, state);
    }

    private static String smithingInputSignature(SmithingMenu menu) {
        StringBuilder signature = new StringBuilder();
        for (int slot = 0; slot < 3; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            ResourceLocation id = stack.isEmpty() ? null : ForgeRegistries.ITEMS.getKey(stack.getItem());
            signature.append(id == null ? "empty" : id.toString())
                    .append('*').append(stack.getCount()).append('|');
            if (stack.hasTag()) signature.append(stack.getTag());
            signature.append(';');
        }
        return signature.toString();
    }

    private static int countItemIncludingCarried(ServerPlayer player, net.minecraft.world.item.Item item) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) if (stack.is(item)) count += stack.getCount();
        for (ItemStack stack : player.getInventory().armor) if (stack.is(item)) count += stack.getCount();
        for (ItemStack stack : player.getInventory().offhand) if (stack.is(item)) count += stack.getCount();
        ItemStack carried = player.containerMenu.getCarried();
        if (carried.is(item)) count += carried.getCount();
        return count;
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
