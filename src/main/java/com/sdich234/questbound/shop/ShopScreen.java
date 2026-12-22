package com.sdich234.questbound.shop;

import com.sdich234.questbound.client.QuestTreeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.List;

/** Six-slot dark-fantasy storefront with larger item artwork and paid refresh. */
public final class ShopScreen extends Screen {
    private static volatile ShopNetwork.ShopSnapshot snapshot;
    private static long snapshotReceivedAt;
    private static int pendingSlot = -1;
    private static boolean refreshPending;

    public ShopScreen() {
        super(Component.literal("Лавка Ксуров"));
    }

    public static void acceptSnapshot(ShopNetwork.ShopSnapshot value) {
        snapshot = value;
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
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }

        g.drawString(font, "Баланс: " + data.balance() + " Ксуров", 28, 42, 0xFFE4C8FF);
        List<ShopNetwork.ShopItem> items = data.items();
        int columns = 3;
        int gap = 10;
        int cardW = Math.max(100, (width - 72 - gap * 2) / columns);
        int cardH = Math.max(118, (height - 208) / 2);
        int startX = (width - (cardW * columns + gap * 2)) / 2;
        int startY = 62;

        for (int i = 0; i < items.size(); i++) {
            int col = i % columns;
            int row = i / columns;
            int x = startX + col * (cardW + gap);
            int y = startY + row * (cardH + 8);
            boolean hovered = mouseX >= x && mouseX <= x + cardW
                    && mouseY >= y && mouseY <= y + cardH;
            ShopNetwork.ShopItem item = items.get(i);
            drawPanel(g, x, y, cardW, cardH, hovered ? 0xFFC9A5E8 : 0xFF5C5365);
            if (hovered) {
                int glow = 0xFFE6C8FF;
                g.fill(x - 1, y - 1, x + cardW + 1, y + 1, glow);
                g.fill(x - 1, y + cardH - 1, x + cardW + 1, y + cardH + 1, glow);
                g.fill(x - 1, y, x + 1, y + cardH, glow);
                g.fill(x + cardW - 1, y, x + cardW + 1, y + cardH, glow);
            }

            ResourceLocation id = ResourceLocation.tryParse(item.id());
            ItemStack stack = id == null ? ItemStack.EMPTY
                    : BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
            if (!stack.isEmpty()) {
                int iconX = x + (cardW - 32) / 2;
                g.pose().pushPose();
                g.pose().translate(iconX, y + 8, 0);
                g.pose().scale(2.0F, 2.0F, 1.0F);
                g.renderItem(stack, 0, 0);
                g.pose().popPose();
                if (hovered) g.renderTooltip(font, stack, mouseX, mouseY);
            }

            String name = stack.isEmpty() ? item.id() : stack.getHoverName().getString();
            g.pose().pushPose();
            g.pose().translate(x + cardW / 2.0, y + 51, 0);
            g.pose().scale(1.12F, 1.12F, 1.0F);
            g.drawCenteredString(font, trim(name, cardW - 16), 0, 0, 0xFFE8E1EA);
            g.pose().popPose();

            String rarity = rarityName(item.rarity());
            g.pose().pushPose();
            g.pose().translate(x + cardW / 2.0, y + 71, 0);
            g.pose().scale(1.08F, 1.08F, 1.0F);
            g.drawCenteredString(font, rarity, 0, 0,
                    rarityColor(item.rarity(), System.currentTimeMillis()));
            g.pose().popPose();
            g.drawCenteredString(font, item.price() + " Ксуров", x + cardW / 2, y + 91, 0xFFE4C8FF);

            int buyY = y + cardH - 42;
            int buttonColor = data.balance() >= item.price() ? 0xFF514067 : 0xFF35343A;
            g.fill(x + 8, buyY, x + cardW - 8, buyY + 18, hovered ? 0xFF70538E : buttonColor);
            g.drawCenteredString(font, data.balance() >= item.price() ? "Купить" : "Недостаточно",
                    x + cardW / 2, buyY + 5, data.balance() >= item.price() ? 0xFFFFFFFF : 0xFFAAA4AA);
            int pinY = y + cardH - 21;
            g.fill(x + 8, pinY, x + cardW - 8, pinY + 16, item.pinned() ? 0xFF80602E : 0xFF37323E);
            g.drawCenteredString(font, item.pinned() ? "Закреплён" : "Закрепить",
                    x + cardW / 2, pinY + 4, item.pinned() ? 0xFFFFE6A3 : 0xFFD8CFE0);
        }

        int elapsedClientTicks = (int) Math.max(0, (System.currentTimeMillis() - snapshotReceivedAt) / 50L);
        int autoRemaining = Math.max(0, data.remainingTicks() - elapsedClientTicks);
        int autoSeconds = autoRemaining / 20;
        String autoTimer = String.format("Автообновление через %02d:%02d",
                autoSeconds / 60, autoSeconds % 60);
        g.drawCenteredString(font, autoTimer, width / 2, height - 28, 0xFFD8C9E5);

        int resetRemaining = Math.max(0, data.manualRefreshResetRemainingTicks() - elapsedClientTicks);
        int resetSeconds = resetRemaining / 20;
        String resetTimer = String.format("Сброс цены через %02d:%02d",
                resetSeconds / 120, (resetSeconds / 2) % 60);
        g.drawCenteredString(font, resetTimer, width / 2, height - 43, 0xFFAAA0B5);

        int refreshX = width / 2 - 104;
        int refreshY = height - 68;
        boolean refreshHovered = mouseX >= refreshX && mouseX <= refreshX + 208
                && mouseY >= refreshY && mouseY <= refreshY + 20;
        boolean canAffordRefresh = data.balance() >= data.manualRefreshPrice();
        int refreshColor = refreshPending ? 0xFF38313F
                : refreshHovered ? 0xFF795B98 : canAffordRefresh ? 0xFF514067 : 0xFF35343A;
        g.fill(refreshX, refreshY, refreshX + 208, refreshY + 20, refreshColor);
        String refreshLabel = refreshPending ? "Обновление..."
                : "Обновить ассортимент — " + data.manualRefreshPrice() + " Ксуров";
        g.drawCenteredString(font, refreshLabel, width / 2, refreshY + 6,
                canAffordRefresh ? 0xFFFFFFFF : 0xFFAAA4AA);

        g.drawString(font, "Esc — назад", 24, height - 27, 0xFFAAA3B0);
        super.render(g, mouseX, mouseY, partialTick);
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
            default -> "Обычный";
        };
    }

    private int rarityColor(String rarity, long time) {
        return switch (rarity) {
            case "uncommon" -> 0xFF63B96B;
            case "rare" -> 0xFF5799E8;
            case "epic" -> 0xFFB36BFF;
            case "legendary" -> (Math.sin(time / 420.0) > 0 ? 0xFFFFD34D : 0xFFFFFF8A);
            default -> 0xFFB8B8B8;
        };
    }

    private String trim(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        String result = value;
        while (!result.isEmpty() && font.width(result + "…") > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "…";
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || snapshot == null) return super.mouseClicked(mouseX, mouseY, button);

        int refreshX = width / 2 - 104;
        int refreshY = height - 68;
        if (!refreshPending && mouseX >= refreshX && mouseX <= refreshX + 208
                && mouseY >= refreshY && mouseY <= refreshY + 20) {
            refreshPending = true;
            ShopNetwork.manualRefresh();
            return true;
        }

        List<ShopNetwork.ShopItem> items = snapshot.items();
        int gap = 10;
        int cardW = Math.max(100, (width - 72 - gap * 2) / 3);
        int cardH = Math.max(118, (height - 208) / 2);
        int startX = (width - (cardW * 3 + gap * 2)) / 2;
        int startY = 62;
        for (int i = 0; i < items.size(); i++) {
            int col = i % 3;
            int row = i / 3;
            int x = startX + col * (cardW + gap);
            int y = startY + row * (cardH + 8);
            int buyY = y + cardH - 42;
            int pinY = y + cardH - 21;
            if (mouseX >= x + 8 && mouseX <= x + cardW - 8
                    && mouseY >= buyY && mouseY <= buyY + 18) {
                pendingSlot = i;
                ShopNetwork.purchase(i);
                return true;
            }
            if (mouseX >= x + 8 && mouseX <= x + cardW - 8
                    && mouseY >= pinY && mouseY <= pinY + 16) {
                ShopNetwork.togglePin(i);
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

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}