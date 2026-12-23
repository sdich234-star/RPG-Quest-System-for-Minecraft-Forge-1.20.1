package com.sdich234.questbound.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Animated, category-colored quest completion notification. */
@Mod.EventBusSubscriber(modid = "questbound", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class QuestCompletionToast {
    private static String title = "";
    private static String category = "story";
    private static String rarity = "common";
    private static int reward;
    private static long shownAt;
    private static String lastQuestKey = "";
    private static long lastShownAt;
    private static final long TOTAL_MS = 7000L;
    private static final long FADE_MS = 250L;

    private QuestCompletionToast() {}

    public static void show(String questTitle, String questCategory, String questRarity, int ksuryReward) {
        long now = System.currentTimeMillis();
        String key = questCategory + ":" + questTitle;
        if (key.equals(lastQuestKey) && now - lastShownAt < TOTAL_MS + 3000L) return;
        lastQuestKey = key;
        lastShownAt = now;
        title = questTitle;
        category = questCategory;
        rarity = questRarity;
        reward = Math.max(0, ksuryReward);
        shownAt = now;
    }

    @SubscribeEvent
    public static void render(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || shownAt == 0L) return;

        long elapsed = System.currentTimeMillis() - shownAt;
        if (elapsed >= TOTAL_MS) {
            shownAt = 0L;
            title = "";
            return;
        }

        float fade = Math.min(1.0F, Math.min(elapsed / (float) FADE_MS,
                (TOTAL_MS - elapsed) / (float) FADE_MS));
        int alpha = Math.max(0, Math.min(255, (int) (fade * 245.0F)));
        GuiGraphics g = event.getGuiGraphics();
        int accent = categoryColor(category);
        int panelWidth = Math.min(mc.getWindow().getGuiScaledWidth() - 24,
                Math.max(250, mc.font.width(title) + 52));
        int x = (mc.getWindow().getGuiScaledWidth() - panelWidth) / 2;
        int y = 12;
        int h = 76;

        g.fill(x + 2, y + 2, x + panelWidth - 2, y + h - 2, color(0xE5101118, alpha));
        g.fill(x + 3, y, x + panelWidth - 3, y + 2, color(accent, alpha));
        g.fill(x + 3, y + h - 2, x + panelWidth - 3, y + h, color(accent, alpha));
        g.fill(x, y + 3, x + 2, y + h - 3, color(accent, alpha));
        g.fill(x + panelWidth - 2, y + 3, x + panelWidth, y + h - 3, color(accent, alpha));
        g.fill(x + 10, y + 19, x + panelWidth - 10, y + 20, color(0x66888888, alpha));

        g.drawCenteredString(mc.font, Component.literal("КВЕСТ ВЫПОЛНЕН"),
                x + panelWidth / 2, y + 7, color(0xFFE5D8C6, alpha));

        int titleY = y + 26;
        int titleX = x + panelWidth / 2;
        int outline = color(0xFF090A0E, alpha);
        g.drawCenteredString(mc.font, title, titleX - 1, titleY, outline);
        g.drawCenteredString(mc.font, title, titleX + 1, titleY, outline);
        g.drawCenteredString(mc.font, title, titleX, titleY - 1, outline);
        g.drawCenteredString(mc.font, title, titleX, titleY + 1, outline);
        g.drawCenteredString(mc.font, title, titleX - 1, titleY - 1, outline);
        g.drawCenteredString(mc.font, title, titleX + 1, titleY + 1, outline);
        g.drawCenteredString(mc.font, title, titleX, titleY, color(0xFFF4EFE8, alpha));

        g.drawCenteredString(mc.font,
                Component.literal(rarityName(rarity)),
                titleX, y + 43, color(rarityColor(rarity), alpha));
        g.drawCenteredString(mc.font,
                Component.literal("Награда: " + reward + " Ксуров"),
                titleX, y + 59, color(0xFFE4C8FF, alpha));
    }

    private static int color(int rgb, int alpha) {
        return (alpha << 24) | (rgb & 0x00FFFFFF);
    }

    private static int categoryColor(String id) {
        return switch (id) {
            case "monster_hunt" -> 0xFFB94343;
            case "combat" -> 0xFFD87932;
            case "magic" -> 0xFF9A65D6;
            case "exploration" -> 0xFF65A96A;
            case "crafting" -> 0xFFC5A36B;
            case "legacy" -> 0xFFE0A33C;
            case "ice_abyss" -> 0xFF5ABCEB;
            case "born_of_chaos" -> 0xFFB63A3A;
            case "fantastic_beasts" -> 0xFFD8DDE4;
            default -> 0xFFD6B64C;
        };
    }

    private static int rarityColor(String id) {
        return switch (id) {
            case "uncommon" -> 0xFF63B96B;
            case "rare" -> 0xFF5799E8;
            case "epic" -> 0xFFB36BFF;
            case "legendary" -> 0xFFFFC83D;
            case "mythical" -> 0xFF555A64;
            case "sacred" -> 0xFFE5E8EF;
            default -> 0xFFB8B8B8;
        };
    }

    private static String rarityName(String id) {
        return switch (id) {
            case "uncommon" -> "Необычный";
            case "rare" -> "Редкий";
            case "epic" -> "Эпический";
            case "legendary" -> "Легендарный";
            case "mythical" -> "Мифический";
            case "sacred" -> "Священный";
            default -> "Обычный";
        };
    }
}
