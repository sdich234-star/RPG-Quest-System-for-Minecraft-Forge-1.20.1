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
    private static final int PANEL = 0xF02A211B;
    private static final int PANEL_DARK = 0xF0191512;
    private static final int GOLD = 0xFFE0BD78;
    private static final int TEXT = 0xFFE8DDC7;
    private static final int MUTED = 0xFFAA9B82;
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
        graphics.fill(0, 0, width, height, 0xD90C0A08);
        graphics.fill(8, 8, width - 8, height - 8, PANEL);
        graphics.fill(10, 10, width - 10, 13, 0xFF9B7745);
        graphics.fill(10, height - 13, width - 10, height - 10, 0xFF9B7745);

        graphics.drawString(font, title, 22, 22, GOLD, false);
        QuestNetwork.TreeSnapshot snapshot = latestSnapshot;
        String balance = snapshot == null ? "…" : Integer.toString(snapshot.ksury());
        graphics.drawString(font, Component.literal("Ксуры: " + balance), width - 126, 22, GOLD, false);

        int sideX = 16;
        int sideY = 48;
        int sideW = 142;
        graphics.fill(sideX, sideY, sideX + sideW, height - 22, PANEL_DARK);
        graphics.drawString(font, Component.translatable("screen.questbound.categories"),
                sideX + 10, sideY + 10, GOLD, false);

        for (int i = 0; i < CATEGORY_IDS.size(); i++) {
            String category = CATEGORY_IDS.get(i);
            int y = sideY + 34 + i * 27;
            boolean selected = category.equals(selectedCategory);
            graphics.fill(sideX + 5, y - 4, sideX + sideW - 5, y + 19,
                    selected ? 0xFF59432B : 0x00000000);
            graphics.drawString(font, Component.translatable(CATEGORY_KEYS.get(category)),
                    sideX + 11, y + 2, selected ? GOLD : TEXT, false);
        }

        int centerX = 166;
        int centerY = 48;
        int detailsW = 218;
        int detailsX = width - detailsW - 16;
        int centerW = Math.max(150, detailsX - centerX - 10);
        graphics.fill(centerX, centerY, centerX + centerW, height - 22, PANEL_DARK);
        graphics.fill(detailsX, centerY, width - 16, height - 22, PANEL_DARK);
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
                graphics.fill(cardX, y, cardX + cardW, y + cardH, background);
                graphics.fill(cardX, y, cardX + 3, y + cardH,
                        quest.completed() ? 0xFF78A66B : quest.active() ? GOLD : 0xFF665D50);
                graphics.fill(lineX - 4, y + 9, lineX + 5, y + 18, GOLD);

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
            graphics.fill(textX, cursorY + 11, textX + barW, cursorY + 15, 0xFF4A4033);
            graphics.fill(textX, cursorY + 11, textX + filled, cursorY + 15, 0xFFC49A57);
            cursorY += 25;
        }

        String reward = Component.translatable("screen.questbound.reward", selected.reward()).getString();
        graphics.drawString(font, reward, textX, height - 48, GOLD, false);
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
