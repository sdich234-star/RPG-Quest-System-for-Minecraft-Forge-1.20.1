package com.sdich234.questbound.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sdich234.questbound.origins.RaceNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Origins race directory. Only race names and player nicknames are shown. */
public final class RaceListScreen extends Screen {
    private static volatile RaceNetwork.RaceSnapshot snapshot;
    private String selectedRaceId;
    private int scrollOffset;
    private int ticksSinceRefresh;
    private final long openedAt = System.currentTimeMillis();

    public RaceListScreen() {
        super(Component.literal("Список рас"));
    }

    public static void acceptSnapshot(RaceNetwork.RaceSnapshot value) {
        snapshot = value;
    }

    @Override
    protected void init() {
        snapshot = null;
        selectedRaceId = null;
        scrollOffset = 0;
        ticksSinceRefresh = 0;
        RaceNetwork.requestRaces();
    }

    @Override
    public void tick() {
        super.tick();
        if (++ticksSinceRefresh >= 40) {
            ticksSinceRefresh = 0;
            RaceNetwork.requestRaces();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xD90B0D13);
        drawFrame(g, 14, 12, width - 28, height - 24, 0xFF9B8FAE);
        g.drawCenteredString(font, "Список рас", width / 2, 22, 0xFFE7E0EF);

        RaceNetwork.RaceSnapshot data = snapshot;
        if (data == null) {
            g.drawCenteredString(font, "Загрузка данных Origins...", width / 2, height / 2, 0xFFB8B0BF);
            drawTransition(g);
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }
        if (!data.originsAvailable()) {
            g.drawCenteredString(font, "Мод Origins не найден.", width / 2, height / 2, 0xFFD0C7D8);
            g.drawString(font, "Esc — назад", 24, height - 27, 0xFFAAA3B0);
            drawTransition(g);
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }

        int leftX = 24, top = 48, leftW = Math.min(250, width / 3), panelH = height - 86;
        int rightX = leftX + leftW + 12, rightW = width - rightX - 24;
        drawFrame(g, leftX, top, leftW, panelH, 0xFF7C718E);
        drawFrame(g, rightX, top, rightW, panelH, 0xFF7C718E);
        g.drawString(font, "Расы из Origins", leftX + 10, top + 9, 0xFFE5D9EE);
        g.drawString(font, "Игроки с выбранной расой", rightX + 10, top + 9, 0xFFE5D9EE);

        List<RaceNetwork.RaceView> races = data.races();
        if (races.isEmpty()) {
            g.drawCenteredString(font, "Origins не предоставил список рас.", width / 2, height / 2, 0xFFB8B0BF);
        } else {
            int rowY = top + 31;
            int rowH = 25;
            int visible = Math.max(1, (panelH - 40) / rowH);
            scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, races.size() - visible)));
            g.enableScissor(leftX + 4, rowY, leftX + leftW - 4, top + panelH - 6);
            for (int i = scrollOffset; i < Math.min(races.size(), scrollOffset + visible); i++) {
                RaceNetwork.RaceView race = races.get(i);
                int y = rowY + (i - scrollOffset) * rowH;
                boolean selected = race.id().equals(selectedRaceId)
                        || (selectedRaceId == null && i == 0);
                int accent = impactColor(race.impact());
                g.fill(leftX + 7, y, leftX + leftW - 7, y + 22, selected ? 0xFF38313F : 0xFF211F28);
                g.fill(leftX + 7, y, leftX + 9, y + 22, accent);
                if (selected) {
                    g.fill(leftX + 10, y, leftX + leftW - 9, y + 1, accent);
                    selectedRaceId = race.id();
                }
                ResourceLocation iconId = ResourceLocation.tryParse(race.iconId());
                ItemStack icon = iconId == null ? ItemStack.EMPTY
                        : BuiltInRegistries.ITEM.getOptional(iconId).map(ItemStack::new).orElse(ItemStack.EMPTY);
                if (!icon.isEmpty()) g.renderItem(icon, leftX + 14, y + 3);
                g.drawString(font, trim(race.name(), leftW - 55), leftX + 36, y + 7, 0xFFEAE4ED, false);
            }
            g.disableScissor();

            RaceNetwork.RaceView selected = findSelected(races);
            if (selected != null) {
                int accent = impactColor(selected.impact());
                g.fill(rightX + 10, top + 31, rightX + rightW - 10, top + 33, accent);
                g.drawString(font, selected.name(), rightX + 12, top + 43, 0xFFF0EAF4, false);
                g.drawString(font, selected.id(), rightX + 12, top + 59, 0xFFAAA2B2, false);
                g.drawString(font, "Игроков: " + selected.players().size(), rightX + 12, top + 83, accent, false);
                int y = top + 105;
                if (selected.players().isEmpty()) {
                    g.drawString(font, "Пока никто не выбрал эту расу.", rightX + 12, y, 0xFFB8B0BF, false);
                } else {
                    for (String player : selected.players()) {
                        if (y > top + panelH - 18) break;
                        g.fill(rightX + 12, y - 2, rightX + rightW - 12, y + 15, 0x66202028);
                        g.drawString(font, player, rightX + 20, y + 2, 0xFFE2DCE8, false);
                        y += 21;
                    }
                }
            }
        }

        g.drawString(font, "Esc — назад", 24, height - 27, 0xFFAAA3B0);
        drawTransition(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private RaceNetwork.RaceView findSelected(List<RaceNetwork.RaceView> races) {
        if (races.isEmpty()) return null;
        for (RaceNetwork.RaceView race : races) {
            if (race.id().equals(selectedRaceId)) return race;
        }
        selectedRaceId = races.get(0).id();
        return races.get(0);
    }

    private int impactColor(String impact) {
        return switch (impact.toUpperCase()) {
            case "HIGH" -> 0xFFE16A62;
            case "MEDIUM" -> 0xFFE0B45E;
            case "LOW" -> 0xFF78B77A;
            default -> 0xFFD6D9E0;
        };
    }

    private void drawFrame(GuiGraphics g, int x, int y, int w, int h, int accent) {
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xE5181720);
        g.fill(x + 3, y, x + w - 3, y + 2, accent);
        g.fill(x + 3, y + h - 2, x + w - 3, y + h, 0xFF302A38);
        g.fill(x, y + 3, x + 2, y + h - 3, accent);
        g.fill(x + w - 2, y + 3, x + w, y + h - 3, 0xFF302A38);
    }

    private void drawTransition(GuiGraphics g) {
        long elapsed = System.currentTimeMillis() - openedAt;
        if (elapsed < 240L) {
            int alpha = (int) (170.0F * (1.0F - elapsed / 240.0F));
            g.fill(0, 0, width, height, alpha << 24);
        }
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
        if (button != 0 || snapshot == null || !snapshot.originsAvailable()) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int leftX = 24, top = 48, leftW = Math.min(250, width / 3), panelH = height - 86;
        int rowY = top + 31, rowH = 25;
        int visible = Math.max(1, (panelH - 40) / rowH);
        if (mouseX >= leftX + 7 && mouseX <= leftX + leftW - 7 && mouseY >= rowY
                && mouseY < rowY + visible * rowH) {
            int index = scrollOffset + (int) ((mouseY - rowY) / rowH);
            if (index >= 0 && index < snapshot.races().size()) {
                selectedRaceId = snapshot.races().get(index).id();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (snapshot == null || !snapshot.originsAvailable()) return super.mouseScrolled(mouseX, mouseY, delta);
        int leftX = 24, top = 48, leftW = Math.min(250, width / 3), panelH = height - 86;
        if (mouseX >= leftX && mouseX <= leftX + leftW && mouseY >= top && mouseY <= top + panelH) {
            int visible = Math.max(1, (panelH - 40) / 25);
            scrollOffset = Math.max(0, Math.min(Math.max(0, snapshot.races().size() - visible),
                    scrollOffset - (int) Math.signum(delta) * 2));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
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
    public boolean isPauseScreen() { return false; }
}
