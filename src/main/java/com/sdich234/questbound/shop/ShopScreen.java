package com.sdich234.questbound.shop;

import com.sdich234.questbound.client.QuestTreeScreen;
import net.minecraft.client.Minecraft;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.List;

/** Six-slot dark-fantasy storefront with rarity-colored frames and safe purchases. */
public final class ShopScreen extends Screen {
    private static volatile ShopNetwork.ShopSnapshot snapshot;
    private static long snapshotReceivedAt;
    private static int pendingSlot = -1;
    private static boolean refreshPending;
    private static String notice = "";
    private static long noticeStartedAt;
    private static final long NOTICE_TOTAL_MS = 2000L;
    private static final long NOTICE_FADE_MS = 250L;
    private final long screenTransitionStartedAt = System.currentTimeMillis();

    public ShopScreen() { super(Component.literal("Лавка Ксуров")); }

    public static void acceptSnapshot(ShopNetwork.ShopSnapshot value) {
        snapshot = value;
        notice = value.notice();
        noticeStartedAt = notice.isBlank() ? 0L : System.currentTimeMillis();
        snapshotReceivedAt = System.currentTimeMillis();
        pendingSlot = -1;
        refreshPending = false;
    }

    @Override
    protected void init() {
        snapshot = null;
        pendingSlot = -1;
        refreshPending = false;
        ShopNetwork.requestShop();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xD90B0C12);
        drawPanel(g, 14, 12, width - 28, height - 24, 0xFF78618E);
        g.drawCenteredString(font, "Лавка Ксуров", width / 2, 22, 0xFFE7D6F4);

        ShopNetwork.ShopSnapshot data = snapshot;
        if (data == null) {
            g.drawCenteredString(font, "Загрузка ассортимента...", width / 2, height / 2, 0xFFB8B0BF);
            g.drawString(font, "Esc — назад", 24, height - 27, 0xFFAAA3B0);
            drawScreenTransition(g);
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }

        g.drawString(font, "Баланс: " + data.balance() + " Ксуров", 28, 42, 0xFFE4C8FF);
        List<ShopNetwork.ShopItem> items = data.items();
        int gap = 10;
        int cardW = Math.max(100, (width - 72 - gap * 2) / 3);
        int cardH = Math.max(156, (height - 208) / 2);
        int startX = (width - (cardW * 3 + gap * 2)) / 2;
        int startY = 62;
        int elapsedTicks = (int) Math.max(0, (System.currentTimeMillis() - snapshotReceivedAt) / 50L);

        for (int i = 0; i < items.size(); i++) {
            int col = i % 3, row = i / 3;
            int x = startX + col * (cardW + gap);
            int y = startY + row * (cardH + 8);
            boolean hovered = mouseX >= x && mouseX <= x + cardW && mouseY >= y && mouseY <= y + cardH;
            ShopNetwork.ShopItem item = items.get(i);
            drawCardFrame(g, x, y, cardW, cardH, item.rarity(), hovered);

            ResourceLocation id = ResourceLocation.tryParse(item.id());
            ItemStack stack = id == null ? ItemStack.EMPTY
                    : BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
            if (!stack.isEmpty()) {
                int iconX = x + (cardW - 54) / 2;
                g.pose().pushPose();
                g.pose().translate(iconX, y + 4, 0);
                g.pose().scale(3.35F, 3.35F, 1.0F);
                g.renderItem(stack, 0, 0);
                g.pose().popPose();
                if (hovered) g.renderTooltip(font, stack, mouseX, mouseY);
            }

            String name = stack.isEmpty() ? item.id() : stack.getHoverName().getString();
            g.pose().pushPose();
            g.pose().translate(x + cardW / 2.0, y + 66, 0);
            g.pose().scale(1.20F, 1.20F, 1.0F);
            g.drawCenteredString(font, trim(name, Math.max(1, (int) ((cardW - 16) / 1.20F))), 0, 0, 0xFFE8E1EA);
            g.pose().popPose();

            g.pose().pushPose();
            g.pose().translate(x + cardW / 2.0, y + 87, 0);
            g.pose().scale(1.16F, 1.16F, 1.0F);
            g.drawCenteredString(font, rarityName(item.rarity()), 0, 0, rarityColor(item.rarity(), System.currentTimeMillis()));
            g.pose().popPose();
            g.drawCenteredString(font, item.price() + " Ксуров", x + cardW / 2, y + 108, 0xFFE4C8FF);

            boolean locked = item.lockTicks() > elapsedTicks;
            boolean cannotBuy = locked || data.balance() < item.price() || pendingSlot == i;
            int buyY = y + cardH - 34;
            int buttonColor = cannotBuy ? 0x80302E35 : hovered ? 0xFF70538E : 0xFF514067;
            g.fill(x + 8, buyY, x + cardW - 8, buyY + 20, buttonColor);
            String buyText = locked ? "Подождите..."
                    : pendingSlot == i ? "Покупка..."
                    : data.balance() >= item.price() ? "Купить" : "Недостаточно";
            g.drawCenteredString(font, buyText, x + cardW / 2, buyY + 6,
                    cannotBuy ? 0xFF77737C : 0xFFFFFFFF);

            int pinX = x + 7, pinY = y + 7;
            drawPin(g, pinX, pinY, item.pinned());
            boolean pinHovered = mouseX >= pinX - 3 && mouseX <= pinX + 20
                    && mouseY >= pinY - 3 && mouseY <= pinY + 20;
            if (pinHovered) {
                String hint = item.pinned() ? "Открепить" : "Закрепить";
                int tw = font.width(hint) + 12;
                int tx = Math.min(width - tw - 8, pinX + 23);
                int ty = pinY + 1;
                g.fill(tx, ty, tx + tw, ty + 18, 0xF018171E);
                g.fill(tx, ty, tx + tw, ty + 1, 0xFFE2C58A);
                g.fill(tx, ty + 17, tx + tw, ty + 18, 0xFFE2C58A);
                g.fill(tx, ty, tx + 1, ty + 18, 0xFFE2C58A);
                g.fill(tx + tw - 1, ty, tx + tw, ty + 18, 0xFFE2C58A);
                g.drawCenteredString(font, hint, tx + tw / 2, ty + 5, 0xFFFFE9B8);
            }
        }

        int autoRemaining = Math.max(0, data.remainingTicks() - elapsedTicks);
        int autoSeconds = autoRemaining / 20;
        g.drawCenteredString(font, String.format("Автообновление через %02d:%02d",
                autoSeconds / 60, autoSeconds % 60), width / 2, height - 28, 0xFFD8C9E5);

        int resetSeconds = Math.max(0, data.manualRefreshResetRemainingTicks() - elapsedTicks) / 20;
        g.drawCenteredString(font, String.format("Сброс цены через %02d:%02d",
                resetSeconds / 120, (resetSeconds / 2) % 60), width / 2, height - 43, 0xFFAAA0B5);

        int refreshX = width / 2 - 104, refreshY = height - 68;
        if (!notice.isBlank()) {
            long noticeElapsed = System.currentTimeMillis() - noticeStartedAt;
            if (noticeElapsed >= NOTICE_TOTAL_MS) {
                notice = "";
            } else {
                float fade = Math.min(1.0F, Math.min(noticeElapsed / (float) NOTICE_FADE_MS,
                        (NOTICE_TOTAL_MS - noticeElapsed) / (float) NOTICE_FADE_MS));
                int alpha = Math.max(0, Math.min(255, (int) (fade * 255.0F)));
                int noticeColor = notice.startsWith("Недостаточно") ? 0xFFFF7777 : 0xFF9BE0A1;
                g.drawCenteredString(font, notice, width / 2, refreshY - 14,
                        (alpha << 24) | (noticeColor & 0x00FFFFFF));
            }
        }
        boolean refreshHovered = mouseX >= refreshX && mouseX <= refreshX + 208
                && mouseY >= refreshY && mouseY <= refreshY + 20;
        boolean canAffordRefresh = data.balance() >= data.manualRefreshPrice();
        int refreshColor = refreshPending ? 0xFF38313F
                : refreshHovered ? 0xFF795B98 : canAffordRefresh ? 0xFF514067 : 0xFF35343A;
        g.fill(refreshX, refreshY, refreshX + 208, refreshY + 20, refreshColor);
        g.drawCenteredString(font, refreshPending ? "Обновление..."
                : "Обновить ассортимент — " + data.manualRefreshPrice() + " Ксуров",
                width / 2, refreshY + 6, canAffordRefresh ? 0xFFFFFFFF : 0xFFAAA4AA);
        g.drawString(font, "Esc — назад", 24, height - 27, 0xFFAAA3B0);
        drawScreenTransition(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawScreenTransition(GuiGraphics g) {
        long elapsed = System.currentTimeMillis() - screenTransitionStartedAt;
        if (elapsed < 260L) {
            int alpha = (int) (190.0F * (1.0F - elapsed / 260.0F));
            g.fill(0, 0, width, height, alpha << 24);
        }
    }

    private void drawPin(GuiGraphics g, int x, int y, boolean pinned) {
        int outline = 0xFF17151B;
        int metal = pinned ? 0xFFE0A947 : 0xFFB8C0CC;
        int shade = pinned ? 0xFF8A5728 : 0xFF626D7B;
        int highlight = pinned ? 0xFFFFE6A1 : 0xFFF0F4FA;

        // A shaded, angled metal thumbtack with a rounded head, narrow shaft and pointed tip.
        g.pose().pushPose();
        g.pose().translate(x + 8.0F, y + 8.0F, 0.0F);
        g.pose().mulPose(Axis.ZP.rotationDegrees(34.0F));
        g.pose().scale(1.15F, 1.15F, 1.0F);

        // Dark silhouette and soft offset shadow.
        g.fill(-4, -8, 4, -2, outline);
        g.fill(-3, -2, 3, 5, outline);
        g.fill(-2, 5, 2, 9, outline);
        g.fill(-3, -7, 3, -3, shade);
        g.fill(-2, -2, 2, 5, shade);
        g.fill(-1, 5, 1, 8, shade);
        g.fill(-5, -6, 5, -2, 0x66000000);

        // Head bevels and reflective face.
        g.fill(-4, -7, 4, -3, outline);
        g.fill(-3, -7, 3, -3, metal);
        g.fill(-2, -8, 2, -7, highlight);
        g.fill(-4, -5, -3, -3, shade);
        g.fill(3, -5, 4, -3, shade);
        g.fill(-2, -6, 1, -4, highlight);
        g.fill(1, -4, 3, -3, shade);
        g.fill(-1, -5, 1, -4, 0xFFFFFFFF);
        g.fill(-3, -3, 3, -2, outline);
        g.fill(-2, -2, 2, -1, metal);

        // Narrow shaft with a bright edge and a sharpened point.
        g.fill(-2, -2, 2, 5, metal);
        g.fill(-2, -1, -1, 4, highlight);
        g.fill(1, 0, 2, 5, shade);
        g.fill(-1, 5, 1, 8, metal);
        g.fill(-1, 7, 0, 9, highlight);
        g.pose().popPose();

        if (pinned) {
            g.fill(x + 5, y + 1, x + 11, y + 2, 0x66FFE5A1);
        }
    }

    private void drawCardFrame(GuiGraphics g, int x, int y, int w, int h, String rarity, boolean hovered) {
        int edge = rarityColor(rarity, System.currentTimeMillis());
        if (hovered) edge = brighten(edge);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xE51A1820);
        g.fill(x + 3, y, x + w - 3, y + 2, edge);
        g.fill(x + 3, y + h - 2, x + w - 3, y + h, edge);
        g.fill(x, y + 3, x + 2, y + h - 3, edge);
        g.fill(x + w - 2, y + 3, x + w, y + h - 3, edge);
    }

    private int brighten(int color) {
        int r = Math.min(255, ((color >> 16) & 255) + 45);
        int g = Math.min(255, ((color >> 8) & 255) + 45);
        int b = Math.min(255, (color & 255) + 45);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void drawPanel(GuiGraphics g, int x, int y, int w, int h, int accent) {
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xE51A1820);
        g.fill(x + 3, y, x + w - 3, y + 2, accent);
        g.fill(x + 3, y + h - 2, x + w - 3, y + h, 0xFF302A38);
        g.fill(x, y + 3, x + 2, y + h - 3, accent);
        g.fill(x + w - 2, y + 3, x + w, y + h - 3, 0xFF302A38);
    }

    private String rarityName(String rarity) {
        return switch (rarity) {
            case "uncommon" -> "Необычный";
            case "rare" -> "Редкий";
            case "epic" -> "Эпический";
            case "legendary" -> "Легендарный";
            case "mythical" -> "Мифический";
            default -> "Обычный";
        };
    }

    private int rarityColor(String rarity, long time) {
        return switch (rarity) {
            case "uncommon" -> 0xFF63B96B;
            case "rare" -> 0xFF5799E8;
            case "epic" -> 0xFFB36BFF;
            case "legendary" -> (Math.sin(time / 420.0) > 0 ? 0xFFFFD34D : 0xFFFFFF8A);
            case "mythical" -> 0xFF555A64;
            default -> 0xFFB8B8B8;
        };
    }

    private String trim(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        String result = value;
        while (!result.isEmpty() && font.width(result + "…") > maxWidth) result = result.substring(0, result.length() - 1);
        return result + "…";
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || snapshot == null) return super.mouseClicked(mouseX, mouseY, button);
        int refreshX = width / 2 - 104, refreshY = height - 68;
        if (!refreshPending && mouseX >= refreshX && mouseX <= refreshX + 208
                && mouseY >= refreshY && mouseY <= refreshY + 20) {
            refreshPending = true;
            ShopNetwork.manualRefresh();
            return true;
        }

        List<ShopNetwork.ShopItem> items = snapshot.items();
        int gap = 10;
        int cardW = Math.max(100, (width - 72 - gap * 2) / 3);
        int cardH = Math.max(142, (height - 208) / 2);
        int startX = (width - (cardW * 3 + gap * 2)) / 2;
        int startY = 62;
        int elapsedTicks = (int) Math.max(0, (System.currentTimeMillis() - snapshotReceivedAt) / 50L);
        for (int i = 0; i < items.size(); i++) {
            int col = i % 3, row = i / 3;
            int x = startX + col * (cardW + gap), y = startY + row * (cardH + 8);
            ShopNetwork.ShopItem item = items.get(i);
            int pinX = x + 7, pinY = y + 7;
            if (mouseX >= pinX - 3 && mouseX <= pinX + 20 && mouseY >= pinY - 3 && mouseY <= pinY + 20) {
                ShopNetwork.togglePin(i);
                return true;
            }
            int buyY = y + cardH - 34;
            boolean locked = item.lockTicks() > elapsedTicks || pendingSlot == i;
            if (!locked && mouseX >= x + 8 && mouseX <= x + cardW - 8
                    && mouseY >= buyY && mouseY <= buyY + 20) {
                if (snapshot.balance() < item.price()) {
                    notice = "Недостаточно Ксуров для покупки этого товара.";
                } else {
                    pendingSlot = i;
                    ShopNetwork.purchase(i);
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) {
            Minecraft.getInstance().setScreen(new QuestTreeScreen());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean isPauseScreen() { return false; }
}
