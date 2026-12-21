package com.sdich234.questbound.shop;

import com.sdich234.questbound.Questbound;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Questbound.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShopEvents {
    private ShopEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.side.isServer()
                && event.player instanceof ServerPlayer player) {
            ShopService.tick(player);
        }
    }
}