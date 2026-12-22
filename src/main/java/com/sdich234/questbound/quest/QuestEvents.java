package com.sdich234.questbound.quest;

import com.sdich234.questbound.Questbound;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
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
        }
    }
}
