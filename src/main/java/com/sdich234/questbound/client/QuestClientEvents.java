package com.sdich234.questbound.client;

import com.sdich234.questbound.Questbound;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Handles client-only input without loading client classes on a dedicated server.
 */
@Mod.EventBusSubscriber(modid = Questbound.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class QuestClientEvents {
    private QuestClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        while (QuestKeyMappings.OPEN_QUEST_TREE.consumeClick()) {
            if (minecraft.screen instanceof QuestTreeScreen) {
                minecraft.setScreen(null);
            } else if (minecraft.player != null) {
                minecraft.setScreen(new QuestTreeScreen());
            }
        }
    }
}
