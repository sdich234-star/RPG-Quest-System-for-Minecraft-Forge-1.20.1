package com.sdich234.questbound.client;

import com.sdich234.questbound.Questbound;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Opens the tree from the configurable key mapping while in the game.
 * Closing while the screen is open is handled by QuestTreeScreen.keyPressed.
 */
@Mod.EventBusSubscriber(modid = Questbound.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class QuestClientEvents {
    private QuestClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft minecraft = Minecraft.getInstance();
        while (QuestKeyMappings.OPEN_QUEST_TREE.consumeClick()) {
            if (minecraft.screen == null && minecraft.player != null) {
                minecraft.setScreen(new QuestTreeScreen());
            }
        }
    }
}
