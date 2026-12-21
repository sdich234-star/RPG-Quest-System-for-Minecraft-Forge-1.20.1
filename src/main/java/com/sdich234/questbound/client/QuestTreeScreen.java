package com.sdich234.questbound.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.sdich234.questbound.network.QuestNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * First functional Questbound tree screen. Data is requested from the server;
 * this screen never decides quest completion or grants rewards locally.
 */
public final class QuestTreeScreen extends Screen {
    private static final int PANEL = 0xF0242529;
    private static final int PANEL_DARK = 0xF0101114;
    private static final int STONE = 0xFF55565B;
    private static final int STONE_LIGHT = 0xFF777980;
    private static final int PURPLE = 0xFFB36BFF;
    private static final int GOLD = 0xFFD0C3A8;
    private static final int TEXT = 0xFFE5E1DA;
    private static final int MUTED = 0xFFA5A2A0;
    private static final List<String> CATEGORY_IDS = List.of(
            "story", "monster_hunt", "combat", "magic", "exploration",
            "travel", "crafting", "survival", "legacy"
    );
    private static final Map<String, String> CATEGORY_KEYS = Map.of(
            "story", "questbound.category.story",
            "monster_hunt", "questbound.category.monster_hunt",
            "combat", "questbound.category.combat",
            "magic", "questbound.category.magic",
            "exploration", "questbound.category.exploration",
            "travel", "questbound.category.travel",
            "crafting", "questbound.category.crafting",
            "survival", "questbound.category.survival",
            "legacy", "questbound.category.legacy"
    );

    private static volatile QuestNetwork.TreeSnapshot latestSnapshot;
    private String selectedCategory = "story";
    private String selectedQuestId;
    private int scrollOffset;

    public QuestTreeScreen() {
        super(Component.translatable("screen.questbound.quest_tree"));
    }

    public static void acceptSnapshot(QuestNetwork.TreeSnapshot snapshot) {
        latestSnapshot = snapshot;
    }

    @Override
    protected void init() {
        latestSnapshot = null;
        QuestNetwork.requestTree();
    }

    private List<QuestNetwork.QuestView> categoryQuests() {
        QuestNetwork.TreeSnapshot snapshot = latestSnapshot;
        if (snapshot == null) return List.of();

        List<QuestNetwork.QuestView> result = new ArrayList<>();
        for (QuestNetwork.QuestView quest : snapshot.quests()) {
            if (quest.category().equals(selectedCategory)) result.add(quest);
        }
        result.sort(Comparator.comparing(QuestNetwork.QuestView::id));
        return result;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, categoryBackdrop(selectedCategory));
        drawDungeonPanel(graphics, 8, 8, width - 16, height - 16, selectedCategory, false);
        drawCobweb(graphics, 12, 12, 22);

        graphics.drawString(font, title, 22, 22, GOLD, false);
        QuestNetwork.TreeSnapshot snapshot = latestSnapshot;
        String balance = snapshot == null ? "…" : Integer.toString(snapshot.ksury());
        drawKsuryIcon(graphics, width - 145, 19, 1);
        graphics.drawString(font, Component.literal("Ксуры: " + balance), width - 126, 22, PURPLE, false);

        int sideX = 16;
        int sideY = 48;
        int sideW = 142;
        drawDungeonPanel(graphics, sideX, sideY, sideW, height - 22 - sideY, selectedCategory, false);
        graphics.drawString(font, Component.translatable("screen.questbound.categories"),
                sideX + 10, sideY + 10, GOLD, false);

        for (int i = 0; i < CATEGORY_IDS.size(); i++) {
            String category = CATEGORY_IDS.get(i);
            int y = sideY + 34 + i * 27;
            boolean selected = category.equals(selectedCategory);
            if (selected) drawDungeonPanel(graphics, sideX + 5, y - 4, sideW - 10, 23, category, true);
            drawCategoryEmblem(graphics, category, sideX + 10, y + 1, 1);
            graphics.drawString(font, Component.translatable(CATEGORY_KEYS.get(category)),
                    sideX + 30, y + 2, selected ? categoryAccent(category) : TEXT, false);
        }

        int centerX = 166;
        int centerY = 48;
        int detailsW = 218;
        int detailsX = width - detailsW - 16;
        int centerW = Math.max(150, detailsX - centerX - 10);
        drawDungeonPanel(graphics, centerX, centerY, centerW, height - 22 - centerY, selectedCategory, false);
        drawDungeonPanel(graphics, detailsX, centerY, width - 16 - detailsX, height - 22 - centerY, selectedCategory, false);
        drawCategoryEmblem(graphics, selectedCategory, centerX + 10, centerY + 8, 1);
        graphics.drawString(font, Component.translatable(CATEGORY_KEYS.get(selectedCategory)),
                centerX + 12, centerY + 10, GOLD, false);

        if (snapshot == null) {
            graphics.drawCenteredString(font, Component.translatable("screen.questbound.loading"),
                    centerX + centerW / 2, height / 2, MUTED);
            super.render(graphics, mouseX, mouseY, partialTick);
            return;
        }

        List<QuestNetwork.QuestView> quests = categoryQuests();
        if (quests.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("screen.questbound.empty_category"),
                    centerX + centerW / 2, centerY + 58, MUTED);
        } else {
            int listTop = centerY + 34;
            int cardX = centerX + 12;
            int cardW = centerW - 24;
            int cardH = 58;
            int stride = 74;
            int lineX = cardX + 13;
            graphics.fill(lineX - 1, listTop + 8, lineX + 1,
                    Math.min(height - 35, listTop + quests.size() * stride - 12), 0xFF80613A);

            for (int i = 0; i < quests.size(); i++) {
                QuestNetwork.QuestView quest = quests.get(i);
                int y = listTop + i * stride - scrollOffset;
                if (y + cardH < listTop || y > height - 28) continue;

                boolean selected = quest.id().equals(selectedQuestId);
                int background = quest.completed() ? 0xFF28352A
                        : quest.active() ? 0xFF403322 : 0xFF292521;
                if (selected) background = 0xFF59432B;
                drawDungeonPanel(graphics, cardX, y, cardW, cardH, selectedCategory, selected);
                graphics.fill(cardX + 3, y + 9, cardX + 5, y + cardH - 9,
                        quest.completed() ? 0xFF78A66B : quest.active() ? categoryAccent(selectedCategory) : 0xFF777980);
                graphics.fill(lineX - 3, y + 10, lineX + 4, y + 17, categoryAccent(selectedCategory));

                graphics.drawString(font, trim(quest.title(), cardW - 34),
                        cardX + 22, y + 8, quest.completed() ? 0xFF9BC58D : TEXT, false);
                String state = quest.completed()
                        ? Component.translatable("screen.questbound.completed").getString()
                        : quest.active()
                        ? Component.translatable("screen.questbound.active").getString()
                        : Component.translatable("screen.questbound.locked").getString();
                graphics.drawString(font, state, cardX + 22, y + 25,
                        quest.completed() ? 0xFF9BC58D : MUTED, false);
                int objectiveDone = 0;
                for (QuestNetwork.ObjectiveView objective : quest.objectives()) {
                    if (objective.progress() >= objective.count()) objectiveDone++;
                }
                String progress = objectiveDone + "/" + quest.objectives().size();
                graphics.drawString(font, progress, cardX + cardW - font.width(progress) - 8,
                        y + 25, GOLD, false);
            }
        }

        renderDetails(graphics, snapshot, detailsX, centerY, detailsW);
        graphics.drawString(font, Component.translatable("screen.questbound.close_hint"),
                20, height - 25, MUTED, false);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void renderDetails(GuiGraphics graphics, QuestNetwork.TreeSnapshot snapshot,
                               int x, int y, int panelWidth) {
        graphics.drawString(font, Component.translatable("screen.questbound.details"),
                x + 10, y + 10, GOLD, false);
        QuestNetwork.QuestView selected = findSelected(snapshot);
        if (selected == null) {
            graphics.drawString(font, Component.translatable("screen.questbound.select_quest"),
                    x + 10, y + 38, MUTED, false);
            return;
        }

        int textX = x + 10;
        int cursorY = y + 34;
        graphics.drawString(font, trim(selected.title(), panelWidth - 20),
                textX, cursorY, TEXT, false);
        cursorY += 20;

        for (String line : wrap(selected.description(), panelWidth - 20)) {
            if (cursorY > height - 130) break;
            graphics.drawString(font, line, textX, cursorY, MUTED, false);
            cursorY += 11;
        }

        cursorY += 8;
        graphics.drawString(font, Component.translatable("screen.questbound.objectives"),
                textX, cursorY, GOLD, false);
        cursorY += 16;

        for (QuestNetwork.ObjectiveView objective : selected.objectives()) {
            if (cursorY > height - 92) break;
            ResourceLocation targetId = ResourceLocation.tryParse(objective.target());
            ItemStack targetStack = targetId == null ? ItemStack.EMPTY
                    : BuiltInRegistries.ITEM.getOptional(targetId).map(ItemStack::new).orElse(ItemStack.EMPTY);

            Component targetName;
            if (!targetStack.isEmpty()) {
                // Item names come from Minecraft's own language files, so they follow the player's language.
                targetName = targetStack.getHoverName();
                graphics.renderItem(targetStack, textX, cursorY - 4);
                graphics.drawString(font, trim(targetName.getString(), panelWidth - 42),
                        textX + 22, cursorY, TEXT, false);
            } else {
                Component entityName = targetId == null ? null
                        : BuiltInRegistries.ENTITY_TYPE.getOptional(targetId)
                                .map(type -> Component.translatable(type.getDescriptionId())).orElse(null);
                String fallback = targetId == null ? objective.target()
                        : targetId.getPath().replace('_', ' ');
                targetName = entityName == null ? Component.literal(fallback) : entityName;
                graphics.drawString(font, trim(targetName.getString(), panelWidth - 20),
                        textX, cursorY, TEXT, false);
            }
            cursorY += 18;
            String count = objective.progress() + " / " + objective.count();
            graphics.drawString(font, count, textX, cursorY, MUTED, false);
            int barW = panelWidth - 20;
            int filled = (int) (barW * (objective.progress() / (float) objective.count()));
            graphics.fill(textX, cursorY + 11, textX + barW, cursorY + 15, 0xFF303136);
            graphics.fill(textX, cursorY + 11, textX + filled, cursorY + 15, categoryAccent(selectedCategory));
            cursorY += 25;
        }

        String reward = Component.translatable("screen.questbound.reward", selected.reward()).getString();
        drawKsuryIcon(graphics, textX, height - 49, 1);
        graphics.drawString(font, reward, textX + 14, height - 48, PURPLE, false);
    }


    /**
     * Hand-drawn HD pixel-art dungeon panel: layered stone, uneven mortar,
     * chipped highlights and stepped corners. Kept procedural so it scales
     * cleanly at different GUI sizes without external texture dependencies.
     */
    private void drawDungeonPanel(GuiGraphics g, int x, int y, int w, int h, String motif, boolean selected) {
        if (w <= 4 || h <= 4) return;
        int base = categoryPanelBase(motif);
        int deep = categoryPanelDeep(motif);
        int mortar = categoryMortar(motif);
        int highlight = categoryHighlight(motif);
        int border = selected ? lighten(base, 22) : lighten(base, 7);
        int inner = selected ? lighten(deep, 15) : deep;
        g.fill(x + 3, y, x + w - 3, y + h, border);
        g.fill(x, y + 3, x + w, y + h - 3, border);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, inner);
        g.fill(x + 5, y + 5, x + w - 5, y + h - 5, base);
        // The category palette now colors the complete stone surface.
        for (int row = 0, yy = y + 9; yy < y + h - 8; row++, yy += 13) {
            g.fill(x + 6, yy, x + w - 6, yy + 1, mortar);
            int offset = (row % 2) * 9;
            for (int xx = x + 8 + offset; xx < x + w - 8; xx += 22) {
                g.fill(xx, yy + 2, Math.min(xx + 1, x + w - 6), Math.min(yy + 10, y + h - 5), mortar);
                if (((xx / 22 + row * 3) % 4) == 0) {
                    g.fill(xx + 3, yy + 4, xx + 7, yy + 5, highlight);
                    g.fill(xx + 4, yy + 5, xx + 6, yy + 6, deep);
                }
            }
        }
        for (int i = 0; i < Math.max(5, w / 30); i++) {
            int px = x + 8 + Math.floorMod(i * 37 + motif.hashCode(), Math.max(1, w - 18));
            int py = y + 8 + Math.floorMod(i * 19 + motif.length() * 7, Math.max(1, h - 18));
            g.fill(px, py, px + 2, py + 1, i % 3 == 0 ? highlight : lighten(base, 12));
        }
        if (motif.equals("exploration") || motif.equals("survival")) {
            for (int i = 0; i < Math.max(4, w / 38); i++) {
                int px = x + 8 + Math.floorMod(i * 31 + 7, Math.max(1, w - 20));
                int py = y + h - 10 - (i % 4) * 2;
                g.fill(px, py, px + 3, py + 2, highlight);
                g.fill(px + 2, py - 3, px + 4, py, categoryAccent(motif));
            }
        } else if (motif.equals("crafting")) {
            for (int i = 0; i < Math.max(3, w / 65); i++) {
                int px = x + 12 + Math.floorMod(i * 43, Math.max(1, w - 28));
                int py = y + 8 + (i % 3) * 4;
                g.fill(px, py, px + 4, py + 2, 0xFFFFA34A);
            }
        } else if (motif.equals("magic") || motif.equals("legacy")) {
            for (int i = 0; i < Math.max(3, w / 70); i++) {
                int px = x + 14 + Math.floorMod(i * 47, Math.max(1, w - 30));
                int py = y + 15 + (i % 4) * 17;
                g.fill(px + 2, py, px + 4, py + 6, highlight);
                g.fill(px, py + 2, px + 6, py + 4, categoryAccent(motif));
            }
        } else if (motif.equals("monster_hunt") || motif.equals("combat")) {
            for (int i = 0; i < Math.max(3, w / 75); i++) {
                int px = x + 12 + Math.floorMod(i * 53, Math.max(1, w - 26));
                int py = y + h / 2 + (i % 3) * 9;
                g.fill(px, py, px + 2, py + 8, highlight);
                g.fill(px + 3, py + 3, px + 5, py + 9, deep);
            }
        }
        // Pixel-stepped rounded corners and a worn highlight rim.
        g.fill(x + 5, y + 2, x + w - 5, y + 4, border);
        g.fill(x + 2, y + 5, x + 4, y + h - 5, border);
        g.fill(x + w - 4, y + 5, x + w - 2, y + h - 5, border);
        g.fill(x + 5, y + h - 4, x + w - 5, y + h - 2, border);
        g.fill(x + 7, y + 5, x + w - 7, y + 6, highlight);
        if (w > 90 && h > 70) drawCobweb(g, x + 5, y + 5, Math.min(17, w / 5));
    }

    private int categoryBackdrop(String category) {
        return switch (category) {
            case "crafting" -> 0xE82A1B12;
            case "exploration" -> 0xE8172A1B;
            case "monster_hunt", "combat" -> 0xE82A1719;
            case "magic", "legacy" -> 0xE8221730;
            case "travel" -> 0xE8162A32;
            case "survival" -> 0xE81D2A20;
            default -> 0xE8242228;
        };
    }

    private int categoryPanelBase(String category) {
        return switch (category) {
            case "crafting" -> 0xFF59402E;
            case "exploration" -> 0xFF40583A;
            case "monster_hunt" -> 0xFF593538;
            case "combat" -> 0xFF59412F;
            case "magic" -> 0xFF49345D;
            case "travel" -> 0xFF38535A;
            case "survival" -> 0xFF465640;
            case "legacy" -> 0xFF49435F;
            default -> 0xFF49464C;
        };
    }

    private int categoryPanelDeep(String category) {
        return switch (category) {
            case "crafting" -> 0xFF302016;
            case "exploration" -> 0xFF26351F;
            case "monster_hunt" -> 0xFF321C20;
            case "combat" -> 0xFF302015;
            case "magic" -> 0xFF281B3A;
            case "travel" -> 0xFF1D3036;
            case "survival" -> 0xFF283324;
            case "legacy" -> 0xFF28233A;
            default -> 0xFF2C292F;
        };
    }

    private int categoryMortar(String category) {
        return switch (category) {
            case "exploration", "survival" -> 0xFF536E48;
            case "crafting" -> 0xFF755137;
            case "magic", "legacy" -> 0xFF665080;
            case "monster_hunt", "combat" -> 0xFF75474A;
            case "travel" -> 0xFF496B73;
            default -> 0xFF625B65;
        };
    }

    private int categoryHighlight(String category) {
        return switch (category) {
            case "exploration", "survival" -> 0xFF91B77A;
            case "crafting" -> 0xFFD39A62;
            case "magic", "legacy" -> 0xFFB18AE0;
            case "monster_hunt", "combat" -> 0xFFD17C78;
            case "travel" -> 0xFF8AC0C9;
            default -> 0xFFA9A0AA;
        };
    }

    private int lighten(int color, int amount) {
        int a = (color >>> 24) & 0xFF;
        int r = Math.min(255, ((color >>> 16) & 0xFF) + amount);
        int g = Math.min(255, ((color >>> 8) & 0xFF) + amount);
        int b = Math.min(255, (color & 0xFF) + amount);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private void drawCobweb(GuiGraphics g, int x, int y, int size) {
        int c = 0xFF777A80;
        for (int i = 0; i < size; i += 4) {
            g.fill(x + i, y + 1, x + i + 1, y + size - i / 3, c);
            g.fill(x + 1, y + i, x + size - i / 3, y + i + 1, c);
        }
        for (int i = 4; i < size; i += 5) {
            g.fill(x + i, y + i / 2, x + i + 2, y + i / 2 + 1, 0xFF55585E);
        }
    }

    private int categoryAccent(String category) {
        return switch (category) {
            case "magic" -> 0xFFB36BFF;
            case "exploration", "travel", "survival" -> 0xFF83A875;
            case "monster_hunt" -> 0xFFB46B63;
            case "combat" -> 0xFFBE8B62;
            case "crafting" -> 0xFFC4A36E;
            case "legacy" -> 0xFF8C86B8;
            default -> 0xFF9D9AA4;
        };
    }

    /** Small pixel-art category emblems, intentionally not vanilla item icons. */
    private void drawCategoryEmblem(GuiGraphics g, String category, int x, int y, int scale) {
        int a = categoryAccent(category);
        int dark = 0xFF292B30;
        switch (category) {
            case "exploration", "survival", "travel" -> {
                g.fill(x + 4*scale, y, x + 7*scale, y + 3*scale, a);
                g.fill(x + 2*scale, y + 3*scale, x + 9*scale, y + 7*scale, a);
                g.fill(x + 4*scale, y + 7*scale, x + 7*scale, y + 10*scale, 0xFF52664A);
                g.fill(x + 1*scale, y + 4*scale, x + 3*scale, y + 6*scale, 0xFF52664A);
            }
            case "crafting" -> {
                g.fill(x + 2*scale, y + 2*scale, x + 10*scale, y + 5*scale, a);
                g.fill(x + 5*scale, y + 4*scale, x + 7*scale, y + 10*scale, 0xFFB5B0A8);
                g.fill(x + 3*scale, y + 9*scale, x + 10*scale, y + 11*scale, dark);
            }
            case "magic", "legacy" -> {
                g.fill(x + 5*scale, y, x + 7*scale, y + 3*scale, a);
                g.fill(x + 2*scale, y + 4*scale, x + 10*scale, y + 6*scale, a);
                g.fill(x + 5*scale, y + 7*scale, x + 7*scale, y + 10*scale, a);
                g.fill(x + 4*scale, y + 4*scale, x + 8*scale, y + 7*scale, 0xFF27212F);
            }
            case "monster_hunt" -> {
                g.fill(x + 2*scale, y + 2*scale, x + 10*scale, y + 9*scale, a);
                g.fill(x + 4*scale, y + 4*scale, x + 5*scale, y + 6*scale, 0xFF171719);
                g.fill(x + 8*scale, y + 4*scale, x + 9*scale, y + 6*scale, 0xFF171719);
                g.fill(x + 5*scale, y + 8*scale, x + 7*scale, y + 9*scale, 0xFF171719);
            }
            case "combat" -> {
                g.fill(x + 5*scale, y, x + 7*scale, y + 11*scale, a);
                g.fill(x + 1*scale, y + 4*scale, x + 11*scale, y + 6*scale, a);
                g.fill(x + 3*scale, y + 2*scale, x + 5*scale, y + 4*scale, 0xFFB8B8BE);
                g.fill(x + 7*scale, y + 7*scale, x + 9*scale, y + 9*scale, 0xFFB8B8BE);
            }
            default -> {
                g.fill(x + 3*scale, y + 2*scale, x + 9*scale, y + 9*scale, a);
                g.fill(x + 5*scale, y + 4*scale, x + 7*scale, y + 7*scale, dark);
            }
        }
    }

    private void drawKsuryIcon(GuiGraphics g, int x, int y, int scale) {
        int p = PURPLE;
        g.fill(x + 3*scale, y, x + 7*scale, y + 2*scale, 0xFFE3B8FF);
        g.fill(x + 1*scale, y + 2*scale, x + 9*scale, y + 7*scale, p);
        g.fill(x + 3*scale, y + 7*scale, x + 7*scale, y + 9*scale, 0xFF7541B2);
        g.fill(x + 3*scale, y + 2*scale, x + 5*scale, y + 5*scale, 0xFFD9A7FF);
        g.fill(x + 5*scale, y + 4*scale, x + 7*scale, y + 6*scale, 0xFF8B4CCB);
    }

    private QuestNetwork.QuestView findSelected(QuestNetwork.TreeSnapshot snapshot) {
        if (selectedQuestId != null) {
            for (QuestNetwork.QuestView quest : snapshot.quests()) {
                if (quest.id().equals(selectedQuestId) && quest.category().equals(selectedCategory)) {
                    return quest;
                }
            }
        }
        List<QuestNetwork.QuestView> quests = categoryQuests();
        if (!quests.isEmpty()) {
            selectedQuestId = quests.get(0).id();
            return quests.get(0);
        }
        return null;
    }

    private List<String> wrap(String value, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (value == null || value.isBlank()) return lines;
        StringBuilder line = new StringBuilder();
        for (String word : value.split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (font.width(candidate) > maxWidth && line.length() > 0) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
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
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        int sideX = 16;
        int sideY = 48;
        for (int i = 0; i < CATEGORY_IDS.size(); i++) {
            int y = sideY + 34 + i * 27;
            if (mouseX >= sideX + 5 && mouseX <= sideX + 137
                    && mouseY >= y - 4 && mouseY <= y + 19) {
                selectedCategory = CATEGORY_IDS.get(i);
                scrollOffset = 0;
                selectedQuestId = null;
                return true;
            }
        }

        int centerX = 166;
        int centerY = 48;
        int detailsX = width - 234;
        int centerW = Math.max(150, detailsX - centerX - 10);
        int listTop = centerY + 34;
        int cardX = centerX + 12;
        int cardW = centerW - 24;
        int cardH = 58;
        int stride = 74;
        List<QuestNetwork.QuestView> quests = categoryQuests();
        for (int i = 0; i < quests.size(); i++) {
            int y = listTop + i * stride - scrollOffset;
            if (mouseX >= cardX && mouseX <= cardX + cardW
                    && mouseY >= y && mouseY <= y + cardH) {
                selectedQuestId = quests.get(i).id();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int centerX = 166;
        int detailsX = width - 234;
        if (mouseX >= centerX && mouseX <= detailsX) {
            int max = Math.max(0, categoryQuests().size() * 74 - (height - 150));
            scrollOffset = Math.max(0, Math.min(max, scrollOffset - (int) (delta * 38)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (QuestKeyMappings.OPEN_QUEST_TREE.matches(keyCode, scanCode)) {
            Minecraft.getInstance().setScreen(null);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
