package com.sdich234.questbound.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Initial screen entry point for the quest tree.
 * The full interactive parchment-style tree will be implemented in the UI milestone.
 */
public final class QuestTreeScreen extends Screen {
    public QuestTreeScreen() {
        super(Component.translatable("screen.questbound.quest_tree"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        graphics.fill(0, 0, this.width, this.height, 0xD9100D0B);
        graphics.fill(12, 12, this.width - 12, this.height - 12, 0xF02A211B);
        graphics.fill(14, 14, this.width - 14, 16, 0xFF9B7745);
        graphics.fill(14, this.height - 16, this.width - 14, this.height - 14, 0xFF9B7745);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 30, 0xFFE6D1A5);
        graphics.drawCenteredString(this.font,
                Component.translatable("screen.questbound.coming_soon"),
                this.width / 2, this.height / 2 - 4, 0xFFD0C1A5);
        graphics.drawCenteredString(this.font,
                Component.translatable("screen.questbound.close_hint"),
                this.width / 2, this.height - 32, 0xFF9B927F);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
