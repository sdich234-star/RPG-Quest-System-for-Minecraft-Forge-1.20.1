package com.sdich234.questbound.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sdich234.questbound.network.QuestNetwork;
import com.sdich234.questbound.shop.ShopScreen;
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
import java.util.Set;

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
            "monster_hunt", "magic", "exploration", "crafting",
            "ice_abyss", "born_of_chaos", "fantastic_beasts", "legacy"
    );
    private static final Map<String, String> CATEGORY_KEYS = Map.of(
            "monster_hunt", "questbound.category.monster_hunt",
            "magic", "questbound.category.magic",
            "exploration", "questbound.category.exploration",
            "crafting", "questbound.category.crafting",
            "ice_abyss", "questbound.category.ice_abyss",
            "born_of_chaos", "questbound.category.born_of_chaos",
            "fantastic_beasts", "questbound.category.fantastic_beasts",
            "legacy", "questbound.category.legacy"
    );

    private static volatile QuestNetwork.TreeSnapshot latestSnapshot;
    private String selectedCategory = "monster_hunt";
    private String previousCategory = "monster_hunt";
    private String selectedQuestId;
    private double scrollOffset;
    private double targetScrollOffset;
    private long categoryChangedAt = System.currentTimeMillis();
    private long screenTransitionStartedAt = System.currentTimeMillis();
    private QuestNetwork.TreeSnapshot cachedSnapshot;
    private String cachedCategory;
    private List<QuestNetwork.QuestView> cachedQuests = List.of();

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
        if (snapshot == cachedSnapshot && selectedCategory.equals(cachedCategory)) return cachedQuests;

        List<QuestNetwork.QuestView> result = new ArrayList<>();
        for (QuestNetwork.QuestView quest : snapshot.quests()) {
            if (quest.category().equals(selectedCategory)) result.add(quest);
        }
        result.sort(Comparator
                .comparingInt((QuestNetwork.QuestView quest) -> quest.completed() ? 2 : quest.active() ? 0 : 1)
                .thenComparingInt(quest -> rarityOrder(quest.rarity()))
                .thenComparing(QuestNetwork.QuestView::id));
        cachedSnapshot = snapshot;
        cachedCategory = selectedCategory;
        cachedQuests = List.copyOf(result);
        return cachedQuests;
    }

    /**
     * Quest cards are ordered from the lowest rarity at the top
     * to the highest rarity at the bottom of each category.
     */
    private int rarityOrder(String rarity) {
        return switch (rarity) {
            case "common" -> 0;
            case "uncommon" -> 1;
            case "rare" -> 2;
            case "epic" -> 3;
            case "legendary" -> 4;
            case "mythical" -> 5;
            case "sacred" -> 6;
            default -> 7;
        };
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long elapsed = System.currentTimeMillis() - categoryChangedAt;
        int transition = (int) Math.min(255, elapsed * 255L / 420L);
        if (transition < 255) {
            drawCategoryScene(graphics, previousCategory, 255);
            drawCategoryScene(graphics, selectedCategory, transition);
        } else {
            drawCategoryScene(graphics, selectedCategory, 255);
        }
        drawSceneOverlay(graphics);

        graphics.drawString(font, title, 22, 22, GOLD, false);
        QuestNetwork.TreeSnapshot snapshot = latestSnapshot;
        String balance = snapshot == null ? "…" : Integer.toString(snapshot.ksury());
        int currencyX = width - 164;
        int currencyY = 14;
        boolean currencyHovered = mouseX >= currencyX && mouseX <= currencyX + 148
                && mouseY >= currencyY && mouseY <= currencyY + 25;
        drawCurrencyFrame(graphics, currencyX, currencyY, 148, 25);
        if (currencyHovered) drawCurrencyHover(graphics, currencyX, currencyY, 148);
        drawKsuryIcon(graphics, currencyX + 8, currencyY + 8, 1);
        graphics.drawString(font, Component.literal("Ксуры: " + balance),
                currencyX + 25, currencyY + 9, currencyHovered ? 0xFFFFFFFF : 0xFFF0D9FF, false);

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
            boolean locked = isLockedCategory(category);
            if (selected) drawDungeonPanel(graphics, sideX + 5, y - 4, sideW - 10, 23, category, true);
            drawCategoryEmblem(graphics, category, sideX + 10, y + 1, 1);
            if (locked) {
                // Darken the entire locked row, then restore its emblem above the overlay.
                drawLockedCategoryOverlay(graphics, sideX + 5, y - 4, sideW - 10, 23);
                drawCategoryEmblem(graphics, category, sideX + 10, y + 1, 1);
            } else {
                String categoryLabel = Component.translatable(CATEGORY_KEYS.get(category)).getString();
                categoryLabel = trim(categoryLabel, Math.max(1, (int) ((sideW - 48) / 1.08F)));
                drawCategoryOutlinedText(graphics, Component.literal(categoryLabel),
                        sideX + 30, y + 2, selected ? categoryAccent(category) : TEXT,
                        selected ? 0xFF241A29 : 0xFF17191D, categoryAccent(category));
            }
        }

        int centerX = 166;
        int centerY = 48;
        int detailsW = 218;
        int detailsX = width - detailsW - 16;
        int centerW = Math.max(150, detailsX - centerX - 10);
        drawDungeonPanel(graphics, centerX, centerY, centerW, height - 22 - centerY, selectedCategory, false);
        drawDungeonPanel(graphics, detailsX, centerY, width - 16 - detailsX, height - 22 - centerY, selectedCategory, false);
        drawCategoryEmblem(graphics, selectedCategory, centerX + 10, centerY + 8, 1);
        String selectedCategoryLabel = Component.translatable(CATEGORY_KEYS.get(selectedCategory)).getString();
        selectedCategoryLabel = trim(selectedCategoryLabel, Math.max(1, (int) ((centerW - 44) / 1.08F)));
        drawCategoryOutlinedText(graphics, Component.literal(selectedCategoryLabel),
                centerX + 30, centerY + 10, categoryAccent(selectedCategory), 0xFF211B25,
                categoryAccent(selectedCategory));

        if (snapshot == null) {
            graphics.drawCenteredString(font, Component.translatable("screen.questbound.loading"),
                    centerX + centerW / 2, height / 2, MUTED);
            drawScreenTransition(graphics);
            super.render(graphics, mouseX, mouseY, partialTick);
            return;
        }

        List<QuestNetwork.QuestView> quests = categoryQuests();
        if (quests.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("screen.questbound.empty_category"),
                    centerX + centerW / 2, centerY + 58, MUTED);
        } else {
            int listTop = centerY + 34;
            int listBottom = Math.max(listTop + 1, height - 34);
            int cardX = centerX + 12;
            int cardW = centerW - 24;
            int cardH = 58;
            int stride = 74;

            updateScrollAnimation();
            graphics.enableScissor(cardX, listTop, cardX + cardW, listBottom);
            for (int i = 0; i < quests.size(); i++) {
                QuestNetwork.QuestView quest = quests.get(i);
                int y = listTop + i * stride - (int) Math.round(scrollOffset);
                if (y + cardH < listTop || y > listBottom) continue;

                boolean selected = quest.id().equals(selectedQuestId);
                int background = quest.completed() ? 0xFF28352A
                        : quest.active() ? 0xFF403322 : 0xFF292521;
                if (selected) background = 0xFF59432B;
                graphics.fill(cardX + 2, y + 2, cardX + cardW - 2, y + cardH - 2,
                        selected ? 0xFF3B3027 : 0xFF211F20);
                drawCategoryFrame(graphics, cardX, y, cardW, cardH, quest.rarity(), selected);
                if (quest.completed()) graphics.fill(cardX, y, cardX + cardW, y + cardH, 0x66000000);
                if (!quest.active() && !quest.completed()) {
                    drawLockedCardOverlay(graphics, cardX, y, cardW, cardH);
                }
                drawOutlinedText(graphics, Component.literal(trim(quest.title(), cardW - 46)),
                        cardX + 22, y + 8, quest.completed() ? 0xFF9A9A9A : TEXT,
                        0xFF151219, 1.08F);
                String state = quest.completed()
                        ? Component.translatable("screen.questbound.completed").getString()
                        : quest.active()
                        ? Component.translatable("screen.questbound.active").getString()
                        : Component.translatable("screen.questbound.locked").getString();
                graphics.drawString(font, state, cardX + 22, y + 25,
                        quest.completed() ? 0xFF929292 : MUTED, false);
                String rarityLabel = Component.translatable("questbound.rarity." + quest.rarity()).getString();
                graphics.drawString(font, rarityLabel, cardX + 22, y + 42, quest.completed() ? darken(rarityColor(quest.rarity(), System.currentTimeMillis()), 105) : rarityColor(quest.rarity(), System.currentTimeMillis()), false);
            }
            graphics.disableScissor();
        }

        renderDetails(graphics, snapshot, detailsX, centerY, detailsW);
        graphics.drawString(font, Component.translatable("screen.questbound.close_hint"),
                20, height - 25, MUTED, false);
        drawScreenTransition(graphics);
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
        cursorY += 14;
        String rarityLabel = Component.translatable("questbound.rarity." + selected.rarity()).getString();
        graphics.drawString(font, rarityLabel, textX, cursorY,
                rarityColor(selected.rarity(), System.currentTimeMillis()), false);
        cursorY += 17;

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
            boolean killObjective = "minecraft:kill_entity".equals(objective.type());
            Component entityName = targetId == null ? null
                    : BuiltInRegistries.ENTITY_TYPE.getOptional(targetId)
                            .map(type -> Component.translatable(type.getDescriptionId())).orElse(null);

            // For mob objectives, use the matching spawn-egg texture as the compact in-game mob icon.
            if (targetStack.isEmpty() && killObjective && targetId != null) {
                ResourceLocation eggId = new ResourceLocation(targetId.getNamespace(),
                        targetId.getPath() + "_spawn_egg");
                targetStack = BuiltInRegistries.ITEM.getOptional(eggId)
                        .map(ItemStack::new).orElse(ItemStack.EMPTY);
            }

            String specialTarget = switch (objective.type()) {
                case "questbound:travel_distance" -> "Пройденное расстояние";
                case "questbound:visit_biome" -> "Разные биомы";
                case "questbound:activate_waystone" -> "Путевой камень";
                case "questbound:cast_spell" -> "irons_spellbooks:fireball".equals(objective.target())
                        ? "Огненный шар" : "Лечение";
                default -> null;
            };
            Component targetName;
            if (specialTarget != null) {
                graphics.drawString(font, specialTarget, textX, cursorY, TEXT, false);
            } else if (!targetStack.isEmpty()) {
                targetName = killObjective && entityName != null ? entityName : targetStack.getHoverName();
                graphics.renderItem(targetStack, textX, cursorY - 4);
                graphics.drawString(font, trim(targetName.getString(), panelWidth - 42),
                        textX + 22, cursorY, TEXT, false);
            } else {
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
        int rewardW = Math.min(150, panelWidth - 20), rewardH = 30;
        int rewardX = x + panelWidth - 10 - rewardW, rewardY = height - 58;
        graphics.fill(rewardX + 2, rewardY + 2, rewardX + rewardW - 2, rewardY + rewardH - 2, 0xF018121F);
        graphics.fill(rewardX + 3, rewardY, rewardX + rewardW - 3, rewardY + 2, 0xFF9B6BC0);
        graphics.fill(rewardX + 3, rewardY + rewardH - 2, rewardX + rewardW - 3, rewardY + rewardH, 0xFF4A355D);
        graphics.fill(rewardX, rewardY + 3, rewardX + 2, rewardY + rewardH - 3, 0xFF9B6BC0);
        graphics.fill(rewardX + rewardW - 2, rewardY + 3, rewardX + rewardW, rewardY + rewardH - 3, 0xFF4A355D);
        drawKsuryIcon(graphics, rewardX + 9, rewardY + 10, 1);
        graphics.drawString(font, reward, rewardX + 25, rewardY + 11, 0xFFE4C8FF, false);
    }


    /**
     * Darkens only the card interior and draws a bright iron lock with four
     * short chain runs. The rarity/category frame is deliberately left untouched.
     */
    private void drawLockedCardOverlay(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xD8000000);
        int cx=x+w/2, cy=y+h/2;
        int shadow=0xFF07090D, dark=0xFF202630, metal=0xFF46515F, edge=0xFF778493, glint=0xFFADB8C5;
        for(int px=x+7,n=0;px<cx-13;px+=8,n++){int yy=cy-2+(n%2);g.fill(px,yy-2,px+7,yy+3,shadow);g.fill(px+1,yy-1,px+6,yy+2,metal);g.fill(px+1,yy-1,px+5,yy,edge);g.fill(px+2,yy-1,px+4,yy,glint);g.fill(px+2,yy+1,px+5,yy+2,dark);}
        for(int px=cx+13,n=0;px<x+w-8;px+=8,n++){int yy=cy-2+(n%2);g.fill(px,yy-2,px+7,yy+3,shadow);g.fill(px+1,yy-1,px+6,yy+2,metal);g.fill(px+1,yy-1,px+5,yy,edge);g.fill(px+2,yy-1,px+4,yy,glint);g.fill(px+2,yy+1,px+5,yy+2,dark);}
        for(int py=y+6,n=0;py<cy-14;py+=7,n++){int xx=cx-2+(n%2);g.fill(xx-2,py,xx+3,py+6,shadow);g.fill(xx-1,py+1,xx+2,py+5,metal);g.fill(xx-1,py+1,xx,py+4,edge);g.fill(xx-1,py+1,xx,py+3,glint);g.fill(xx+1,py+2,xx+2,py+5,dark);}
        for(int py=cy+14,n=0;py<y+h-6;py+=7,n++){int xx=cx-2+(n%2);g.fill(xx-2,py,xx+3,py+6,shadow);g.fill(xx-1,py+1,xx+2,py+5,metal);g.fill(xx-1,py+1,xx,py+4,edge);g.fill(xx-1,py+1,xx,py+3,glint);g.fill(xx+1,py+2,xx+2,py+5,dark);}
        g.fill(cx-12,cy-13,cx+13,cy+13,0x99000000);
        g.fill(cx-8,cy-14,cx+8,cy+1,shadow);g.fill(cx-6,cy-13,cx-4,cy-3,0xFF9AA5B2);g.fill(cx+4,cy-13,cx+6,cy-3,0xFF303A47);g.fill(cx-4,cy-12,cx+4,cy-4,0xFF667383);g.fill(cx-2,cy-11,cx+2,cy-5,0xFF252D38);g.fill(cx-5,cy-13,cx-3,cy-10,glint);
        g.fill(cx-11,cy-3,cx+11,cy+12,shadow);g.fill(cx-9,cy-2,cx+9,cy+10,metal);g.fill(cx-8,cy-2,cx+7,cy,0xFF9AA6B3);g.fill(cx-8,cy,cx+8,cy+8,0xFF566170);g.fill(cx-7,cy+1,cx+6,cy+7,0xFF3A4350);g.fill(cx+7,cy,cx+9,cy+9,0xFF202833);g.fill(cx-6,cy+1,cx-5,cy+6,0xFFB7C1CC);
        g.fill(cx-2,cy+2,cx+3,cy+7,0xFF11151B);g.fill(cx-1,cy+2,cx+2,cy+4,0xFF080A0E);g.fill(cx,cy+5,cx+1,cy+7,0xFF080A0E);
        g.fill(cx-7,cy+1,cx-5,cy+3,0xFFD0D7E0);g.fill(cx+5,cy+1,cx+7,cy+3,0xFF202833);g.fill(cx-7,cy+6,cx-5,cy+8,0xFF202833);g.fill(cx+5,cy+6,cx+7,cy+8,0xFF9AA6B3);
    }

    private boolean isLockedCategory(String category) {
        QuestNetwork.TreeSnapshot snapshot = latestSnapshot;
        return Set.of("ice_abyss", "born_of_chaos", "fantastic_beasts", "legacy").contains(category)
                && (snapshot == null || !snapshot.specialCategoriesUnlocked());
    }

    private void drawCurrencyHover(GuiGraphics g, int x, int y, int w) {
        g.fill(x - 2, y - 2, x + w + 2, y, 0xFFCFA2F2);
        g.fill(x - 2, y + 25, x + w + 2, y + 27, 0xFFCFA2F2);
        g.fill(x - 2, y, x, y + 25, 0xFFCFA2F2);
        g.fill(x + w, y, x + w + 2, y + 25, 0xFFCFA2F2);
    }

    /**
     * Draws a detailed iron chain and padlock over a locked category title.
     * The title itself is darkened by the caller; this overlay stays crisp and legible.
     */
    private void drawLockedCategoryOverlay(GuiGraphics g, int x, int y, int w, int h) {
        // A deep charcoal fill separates locked rows from the brighter category panel.
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF090B10);
        int cx = x + w / 2;
        int cy = y + h / 2;
        int shadow = 0xFF080A0E;
        int dark = 0xFF252D38;
        int metal = 0xFF586575;
        int edge = 0xFF9BA8B8;
        int glint = 0xFFD1D9E3;

        // Hide every pixel of the title area before drawing the lock and chains.
        g.fill(x + 25, y + 2, x + w - 3, y + h - 2, 0xFF15171D);

        // Two separate iron chains extend from the centered lock to opposite edges.
        for (int px = x + 28, n = 0; px < cx - 10; px += 7, n++) {
            int py = cy - 3 + (n % 2);
            g.fill(px, py - 2, px + 7, py + 4, shadow);
            g.fill(px + 1, py - 1, px + 6, py + 3, metal);
            g.fill(px + 2, py - 1, px + 5, py + 2, dark);
            g.fill(px + 2, py - 1, px + 4, py, glint);
            g.fill(px + 1, py, px + 2, py + 2, edge);
        }
        for (int px = cx + 10, n = 0; px < x + w - 5; px += 7, n++) {
            int py = cy - 3 + (n % 2);
            g.fill(px, py - 2, px + 7, py + 4, shadow);
            g.fill(px + 1, py - 1, px + 6, py + 3, metal);
            g.fill(px + 2, py - 1, px + 5, py + 2, dark);
            g.fill(px + 2, py - 1, px + 4, py, glint);
            g.fill(px + 1, py, px + 2, py + 2, edge);
        }

        // Centered beveled padlock.
        g.fill(cx - 6, y + 1, cx + 6, y + 13, shadow);
        g.fill(cx - 4, y + 3, cx - 2, y + 9, edge);
        g.fill(cx - 1, y + 2, cx + 3, y + 9, metal);
        g.fill(cx + 3, y + 4, cx + 5, y + 9, dark);
        g.fill(cx - 2, y + 4, cx + 2, y + 8, 0xFF11151B);
        g.fill(cx - 8, y + 9, cx + 8, y + 22, shadow);
        g.fill(cx - 7, y + 10, cx + 7, y + 20, metal);
        g.fill(cx - 6, y + 10, cx + 5, y + 12, glint);
        g.fill(cx - 6, y + 12, cx + 6, y + 19, 0xFF3B4654);
        g.fill(cx - 5, y + 13, cx - 4, y + 18, edge);
        g.fill(cx + 5, y + 13, cx + 6, y + 19, dark);
        g.fill(cx - 1, y + 13, cx + 2, y + 16, 0xFF11151B);
        g.fill(cx, y + 16, cx + 1, y + 19, 0xFF11151B);
    }

    private void drawScreenTransition(GuiGraphics graphics) {
        long elapsed = System.currentTimeMillis() - screenTransitionStartedAt;
        if (elapsed < 260L) {
            int alpha = (int) (190.0F * (1.0F - elapsed / 260.0F));
            graphics.fill(0, 0, width, height, (alpha << 24));
        }
    }

    private void updateScrollAnimation() {
        double difference = targetScrollOffset - scrollOffset;
        if (Math.abs(difference) < 0.12) {
            scrollOffset = targetScrollOffset;
        } else {
            scrollOffset += difference * 0.28;
        }
    }

    private int rarityColor(String rarity, long time) {
        return switch (rarity) {
            case "uncommon" -> 0xFF63B96B;
            case "rare" -> 0xFF5799E8;
            case "epic" -> 0xFFB36BFF;
            case "legendary" -> animatedBlend(0xFFFFB928, 0xFFFFFF55, time);
            case "mythical" -> 0xFF555A64;
            case "sacred" -> animatedBlend(0xFFE5E8EF, 0xFF858D9C, time);
            default -> 0xFFB8B8B8;
        };
    }

    private int animatedBlend(int first, int second, long time) {
        double wave = (Math.sin(time / 420.0) + 1.0) * 0.5;
        int r = (int) (((first >> 16) & 255) * (1 - wave) + ((second >> 16) & 255) * wave);
        int g = (int) (((first >> 8) & 255) * (1 - wave) + ((second >> 8) & 255) * wave);
        int b = (int) ((first & 255) * (1 - wave) + (second & 255) * wave);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void drawCategoryFrame(GuiGraphics g, int x, int y, int w, int h, String rarity, boolean selected) {
        int color = rarityColor(rarity, System.currentTimeMillis());
        int thickness = selected ? 3 : 1;
        for (int i = 0; i < thickness; i++) {
            g.fill(x + i + 1, y + i, x + w - i - 1, y + i + 1, color);
            g.fill(x + i + 1, y + h - i - 1, x + w - i - 1, y + h - i, color);
            g.fill(x + i, y + i + 1, x + i + 1, y + h - i - 1, color);
            g.fill(x + w - i - 1, y + i + 1, x + w - i, y + h - i - 1, color);
        }
        if (selected) g.fill(x + 4, y + 4, x + w - 4, y + 5, 0x66FFFFFF);
    }

    /**
     * Clean dark-fantasy panels. The old faux-brick texture is intentionally
     * removed; category artwork now fills the screen behind these restrained overlays.
     */
    private void drawDungeonPanel(GuiGraphics g, int x, int y, int w, int h, String motif, boolean selected) {
        if (w <= 4 || h <= 4) return;
        int accent = categoryAccent(motif);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xB9101118);
        g.fill(x, y + 3, x + 2, y + h - 3, selected ? accent : 0xE0202028);
        g.fill(x + w - 2, y + 3, x + w, y + h - 3, selected ? accent : 0xE0202028);
        g.fill(x + 3, y, x + w - 3, y + 2, selected ? accent : 0xAA777780);
        g.fill(x + 3, y + h - 2, x + w - 3, y + h, selected ? accent : 0xAA171820);
        if (selected) {
            g.fill(x + 5, y + 3, x + w - 5, y + 4, 0x66888888);
        }
    }

    private static final ResourceLocation BACKGROUND_MAGIC =
            new ResourceLocation("questbound", "textures/gui/backgrounds/magic.png");
    private static final ResourceLocation BACKGROUND_EXPLORATION =
            new ResourceLocation("questbound", "textures/gui/backgrounds/adventure.png");
    private static final ResourceLocation BACKGROUND_CRAFTING =
            new ResourceLocation("questbound", "textures/gui/backgrounds/remeslo.png");
    private static final ResourceLocation BACKGROUND_LEGACY =
            new ResourceLocation("questbound", "textures/gui/backgrounds/fallen.png");

    /** Draws the uploaded category artwork, with the old scene as a safe fallback. */
    private void drawCategoryScene(GuiGraphics g, String category, int alpha) {
        ResourceLocation background = switch (category) {
            case "magic" -> BACKGROUND_MAGIC;
            case "exploration" -> BACKGROUND_EXPLORATION;
            case "crafting" -> BACKGROUND_CRAFTING;
            case "legacy" -> BACKGROUND_LEGACY;
            default -> null;
        };

        if (background == null) {
            drawProceduralCategoryScene(g, category, alpha);
            return;
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, Math.max(0, Math.min(255, alpha)) / 255.0F);
        try {
            // Uploaded artwork is 1280x720; scale to the current GUI viewport.
            g.blit(background, 0, 0, 0, 0, width, height, 1280, 720);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

    }

    private void drawProceduralCategoryScene(GuiGraphics g, String category, int alpha) {
        int sky = sceneColor(category, 0);
        int far = sceneColor(category, 1);
        int mid = sceneColor(category, 2);
        int ground = sceneColor(category, 3);
        g.fill(0, 0, width, height, withAlpha(sky, alpha));
        g.fill(0, height / 3, width, height * 2 / 3, withAlpha(far, alpha));
        g.fill(0, height * 2 / 3, width, height, withAlpha(ground, alpha));
        switch (category) {
            case "monster_hunt" -> drawHuntScene(g, alpha, far, mid, ground);
            case "legacy" -> drawLegacyScene(g, alpha, far, mid, ground);
            case "ice_abyss" -> drawIceAbyssScene(g, alpha);
            case "born_of_chaos" -> drawChaosScene(g, alpha);
            case "fantastic_beasts" -> drawFantasticBeastsScene(g, alpha);
            default -> drawHuntScene(g, alpha, far, mid, ground);
        }
    }

    private void drawIceAbyssScene(GuiGraphics g, int a) {
        int horizon = height * 2 / 3;
        for (int i = 0; i < 10; i++) {
            int x = i * width / 9 - 18;
            int peak = height / 3 + (i % 3) * 17;
            g.fill(x, peak + 24, x + width / 6, horizon + 16, withAlpha(0xFF17445F, a));
            g.fill(x + 12, peak, x + 20, peak + 35, withAlpha(0xFF6FC5E8, a));
            g.fill(x + 5, peak + 18, x + 28, peak + 25, withAlpha(0xFF347F9F, a));
        }
        for (int i = 0; i < 8; i++) {
            int x = (i * 97 + 23) % Math.max(1, width);
            int y = height / 5 + (i * 31) % Math.max(1, height / 2);
            g.fill(x, y, x + 2, y + 9, withAlpha(0xFFBDEEFF, a));
            g.fill(x - 3, y + 3, x + 5, y + 6, withAlpha(0xFF79C9EA, a));
        }
        g.fill(0, horizon + 10, width, height, withAlpha(0xFFB7DCEB, a));
        g.fill(width / 3, horizon + 25, width * 2 / 3, horizon + 32, withAlpha(0xFF6FAFCB, a));
    }

    private void drawChaosScene(GuiGraphics g, int a) {
        int horizon = height * 2 / 3;
        for (int i = 0; i < 8; i++) {
            int x = i * width / 7 - 20;
            int peak = height / 3 + (i % 3) * 15;
            g.fill(x, peak + 25, x + width / 5, horizon + 18, withAlpha(0xFF241316, a));
            g.fill(x + 20, peak + 7, x + 28, peak + 31, withAlpha(0xFF8F302C, a));
            g.fill(x + 10, peak + 30, x + 42, peak + 37, withAlpha(0xFF5C211F, a));
        }
        g.fill(0, horizon + 10, width, height, withAlpha(0xFF1B1114, a));
        for (int i = 0; i < 15; i++) {
            int x = (i * 61 + 17) % Math.max(1, width);
            int y = horizon + 12 + (i * 19) % Math.max(1, height / 3);
            g.fill(x, y, x + 8, y + 2, withAlpha(0xFFE04A32, a));
            g.fill(x + 2, y - 3, x + 5, y + 4, withAlpha(0xFFFF9A42, a));
        }
        g.fill(width / 2 - 24, horizon - 40, width / 2 + 24, horizon + 22, withAlpha(0xFF090A0E, a));
        g.fill(width / 2 - 8, horizon - 22, width / 2 - 3, horizon - 12, withAlpha(0xFFFF4B35, a));
        g.fill(width / 2 + 4, horizon - 22, width / 2 + 9, horizon - 12, withAlpha(0xFFFF4B35, a));
    }

    private void drawFantasticBeastsScene(GuiGraphics g, int a) {
        int horizon = height * 2 / 3;
        for (int i = 0; i < 11; i++) {
            int x = i * width / 10 - 12;
            int top = height / 5 + (i % 4) * 12;
            g.fill(x + 8, top + 32, x + 17, height, withAlpha(0xFF303A43, a));
            g.fill(x, top + 18, x + 25, top + 44, withAlpha(0xFF65727B, a));
            g.fill(x + 4, top, x + 21, top + 27, withAlpha(0xFF9AA5AD, a));
        }
        int cx = width / 2;
        g.fill(cx - 65, horizon - 42, cx + 65, horizon + 22, withAlpha(0xFF252C33, a));
        g.fill(cx - 42, horizon - 64, cx - 18, horizon - 26, withAlpha(0xFF89949D, a));
        g.fill(cx + 18, horizon - 64, cx + 42, horizon - 26, withAlpha(0xFF89949D, a));
        g.fill(cx - 22, horizon - 8, cx - 10, horizon + 2, withAlpha(0xFFE9F0F4, a));
        g.fill(cx + 10, horizon - 8, cx + 22, horizon + 2, withAlpha(0xFFE9F0F4, a));
        g.fill(0, horizon + 26, width, height, withAlpha(0xFFB6C0C7, a));
    }

    private void drawSceneOverlay(GuiGraphics g) {
        // Draw one fixed contrast veil after the crossfade to prevent stacked darkening.
        g.fill(0, 0, width, height, 0x52080A10);
        g.fill(0, 0, width, 18, 0x55080A10);
        g.fill(0, height - 24, width, height, 0x66080A10);
    }

    private int withAlpha(int color, int alpha) {
        return ((Math.max(0, Math.min(255, alpha)) & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    private int sceneColor(String category, int layer) {
        return switch (category) {
            case "story" -> new int[]{0xFF49354B, 0xFF6D4A45, 0xFF473B3B, 0xFF292B32}[layer];
            case "monster_hunt" -> new int[]{0xFF18252A, 0xFF263B35, 0xFF1B302B, 0xFF101D1C}[layer];
            case "combat" -> new int[]{0xFF51403A, 0xFF78604A, 0xFF514638, 0xFF292A2B}[layer];
            case "magic" -> new int[]{0xFF292344, 0xFF493B68, 0xFF302A50, 0xFF17182C}[layer];
            case "exploration" -> new int[]{0xFF243B3B, 0xFF41634B, 0xFF294B3A, 0xFF172B27}[layer];
            case "crafting" -> new int[]{0xFF44302B, 0xFF704538, 0xFF493027, 0xFF241D1B}[layer];
            case "legacy" -> new int[]{0xFF49331F, 0xFF76502B, 0xFF51351E, 0xFF261A12}[layer];
            case "ice_abyss" -> new int[]{0xFF183D59, 0xFF28688A, 0xFF1E526F, 0xFF102A3D}[layer];
            case "born_of_chaos" -> new int[]{0xFF301417, 0xFF672326, 0xFF42191D, 0xFF180C10}[layer];
            case "fantastic_beasts" -> new int[]{0xFF41464D, 0xFF7C8790, 0xFF59636D, 0xFF262C33}[layer];
            default -> 0xFF25252B;
        };
    }

    private void drawStoryScene(GuiGraphics g, int a, int far, int mid, int ground) {
        int horizon = height * 2 / 3;
        // Sunset, distant mountain chain, winding road and castle silhouette.
        g.fill(width * 3 / 4, height / 5, width * 3 / 4 + 30, height / 5 + 30, withAlpha(0xFFE6A75C, a));
        for (int i = 0; i < 7; i++) {
            int x = i * width / 6 - 20;
            g.fill(x, horizon - 45 - (i % 3) * 18, x + width / 5, horizon + 8, withAlpha(i % 2 == 0 ? 0xFF514253 : 0xFF393747, a));
        }
        int cx = width / 2, base = horizon - 10;
        g.fill(cx - 45, base - 75, cx + 45, base, withAlpha(0xFF292832, a));
        g.fill(cx - 28, base - 104, cx - 10, base - 75, withAlpha(0xFF292832, a));
        g.fill(cx + 12, base - 112, cx + 30, base - 75, withAlpha(0xFF292832, a));
        g.fill(cx - 54, base - 78, cx - 36, base - 94, withAlpha(0xFF292832, a));
        g.fill(cx + 36, base - 78, cx + 54, base - 94, withAlpha(0xFF292832, a));
        g.fill(cx - 4, base - 32, cx + 5, base, withAlpha(0xFFE0B36B, a));
        g.fill(cx - 12, base - 58, cx + 12, base - 38, withAlpha(0xFFB88A57, a));
        g.fill(width / 2 - 12, horizon, width / 2 + 12, height, withAlpha(0xFF806044, a));
        g.fill(width / 2 - 40, horizon + 25, width / 2 + 40, height, withAlpha(0xFF594536, a));
    }

    private void drawHuntScene(GuiGraphics g, int a, int far, int mid, int ground) {
        int horizon = height * 2 / 3;
        // Dense black pines, marsh pools, a campfire and distant creature eyes.
        for (int i = 0; i < 13; i++) {
            int x = i * width / 12 - 12;
            int top = height / 5 + (i % 4) * 13;
            g.fill(x + 8, top + 32, x + 17, height, withAlpha(0xFF101C1B, a));
            g.fill(x, top + 18, x + 25, top + 44, withAlpha(0xFF172925, a));
            g.fill(x + 4, top, x + 21, top + 27, withAlpha(0xFF20352C, a));
        }
        g.fill(width / 3, horizon + 18, width / 3 + 75, horizon + 27, withAlpha(0xFF243C39, a));
        g.fill(width / 3 + 14, horizon + 20, width / 3 + 58, horizon + 24, withAlpha(0xFF38534A, a));
        g.fill(width * 3 / 4, height / 2, width * 3 / 4 + 5, height / 2 + 3, withAlpha(0xFFFF5145, a));
        g.fill(width * 3 / 4 + 14, height / 2, width * 3 / 4 + 19, height / 2 + 3, withAlpha(0xFFFF5145, a));
        g.fill(width / 2 - 3, horizon - 8, width / 2 + 4, horizon + 8, withAlpha(0xFFFF9A42, a));
        g.fill(width / 2 - 8, horizon + 4, width / 2 + 9, horizon + 9, withAlpha(0xFF9D4331, a));
    }

    private void drawCombatScene(GuiGraphics g, int a, int far, int mid, int ground) {
        int floor = height * 2 / 3;
        // Mountain monastery, training posts, crossed weapons and stone steps.
        for (int i = 0; i < 5; i++) {
            int x = i * width / 4 - 20;
            g.fill(x, floor - 55 - (i % 2) * 20, x + width / 3, floor, withAlpha(0xFF62574D, a));
        }
        g.fill(width / 2 - 95, floor - 58, width / 2 + 95, floor - 45, withAlpha(0xFF92765A, a));
        for (int i = 0; i < 4; i++) {
            int x = width / 4 + i * width / 7;
            g.fill(x, floor - 38, x + 8, floor + 14, withAlpha(0xFF49382D, a));
            g.fill(x - 9, floor - 30, x + 17, floor - 23, withAlpha(0xFFB58A58, a));
            g.fill(x - 5, floor - 50, x + 13, floor - 36, withAlpha(0xFF76513C, a));
        }
        g.fill(width / 2 - 80, floor + 20, width / 2 + 80, floor + 28, withAlpha(0xFF88745F, a));
        g.fill(width / 2 - 55, floor + 34, width / 2 + 55, floor + 42, withAlpha(0xFF665747, a));
    }

    private void drawMagicScene(GuiGraphics g, int a, int far, int mid, int ground) {
        // Arcane tower, shelves, floating spellbooks and crystalline runes.
        int tx = width * 3 / 4;
        g.fill(tx - 32, height / 4, tx + 32, height * 3 / 4, withAlpha(0xFF29243F, a));
        g.fill(tx - 43, height / 4 + 12, tx + 43, height / 4 + 22, withAlpha(0xFF75639A, a));
        g.fill(tx - 18, height / 4 - 20, tx + 18, height / 4 + 12, withAlpha(0xFF40365F, a));
        g.fill(tx - 7, height / 4 - 34, tx + 7, height / 4 - 18, withAlpha(0xFF9A7AD0, a));
        for (int i = 0; i < 5; i++) {
            int x = width / 4 + (i % 2) * 54;
            int y = height / 3 + i * 19;
            g.fill(x, y, x + 26, y + 5, withAlpha(0xFFB28AD9, a));
            g.fill(x + 3, y - 7, x + 23, y, withAlpha(0xFF594B78, a));
        }
        for (int i = 0; i < 9; i++) {
            int x = (i * 73 + 31) % Math.max(1, width);
            int y = height / 5 + (i * 37) % Math.max(1, height / 2);
            g.fill(x + 3, y, x + 6, y + 12, withAlpha(0xFFD4B7FF, a));
            g.fill(x, y + 4, x + 9, y + 8, withAlpha(0xFF9C75D8, a));
        }
    }

    private void drawExplorationScene(GuiGraphics g, int a, int far, int mid, int ground) {
        // Overgrown ruins, stepped waterfall and broad leaves.
        int ruinX = width / 4;
        g.fill(ruinX, height / 3, ruinX + 105, height * 2 / 3, withAlpha(0xFF6D7256, a));
        for (int i = 0; i < 4; i++) {
            g.fill(ruinX + i * 28, height / 3 - 13, ruinX + i * 28 + 17, height / 3 + 5, withAlpha(0xFF9A9870, a));
        }
        g.fill(width * 3 / 4, height / 3, width * 3 / 4 + 30, height, withAlpha(0xFF4E9D9A, a));
        g.fill(width * 3 / 4 + 6, height / 3, width * 3 / 4 + 24, height, withAlpha(0xFF8AC9B9, a));
        for (int i = 0; i < 11; i++) {
            int x = (i * 67 + 13) % Math.max(1, width);
            int y = height / 4 + (i * 29) % Math.max(1, height / 2);
            g.fill(x, y, x + 22, y + 6, withAlpha(0xFF294E35, a));
            g.fill(x + 7, y - 5, x + 15, y + 11, withAlpha(0xFF527A45, a));
        }
        g.fill(width / 2 - 15, height * 3 / 4, width / 2 + 15, height * 3 / 4 + 13, withAlpha(0xFFD1B46D, a));
    }

    private void drawCraftingScene(GuiGraphics g, int a, int far, int mid, int ground) {
        // Smithy interior with forge glow, anvil, hanging tools and stacked ingots.
        g.fill(width / 4, height / 3, width * 3 / 4, height * 3 / 4, withAlpha(0xFF302321, a));
        g.fill(width / 4 + 18, height / 3 + 20, width / 4 + 72, height / 3 + 73, withAlpha(0xFF8C3828, a));
        g.fill(width / 4 + 28, height / 3 + 29, width / 4 + 61, height / 3 + 63, withAlpha(0xFFFF9A43, a));
        g.fill(width / 4 + 36, height / 3 + 39, width / 4 + 54, height / 3 + 57, withAlpha(0xFFFFD16A, a));
        int anvil = width * 2 / 3;
        g.fill(anvil - 28, height * 2 / 3, anvil + 28, height * 2 / 3 + 10, withAlpha(0xFF85878C, a));
        g.fill(anvil - 17, height * 2 / 3 - 12, anvil + 17, height * 2 / 3, withAlpha(0xFFB4B6B8, a));
        for (int i = 0; i < 4; i++) {
            int x = width / 3 + i * 23;
            g.fill(x, height / 4, x + 4, height / 4 + 35, withAlpha(0xFF9B8B76, a));
            g.fill(x - 4, height / 4 + 28, x + 10, height / 4 + 34, withAlpha(0xFFB2A18B, a));
        }
    }

    private void drawLegacyScene(GuiGraphics g, int a, int far, int mid, int ground) {
        // Ancient throne hall, tall columns, relics and a gilded central throne.
        for (int i = 0; i < 6; i++) {
            int x = i * width / 5;
            g.fill(x + 8, height / 5, x + 24, height * 4 / 5, withAlpha(0xFF77717A, a));
            g.fill(x, height / 5 - 8, x + 32, height / 5 + 5, withAlpha(0xFFB2A17D, a));
            g.fill(x, height * 4 / 5 - 3, x + 32, height * 4 / 5 + 8, withAlpha(0xFF9A8B70, a));
        }
        int cx = width / 2;
        g.fill(cx - 42, height / 3, cx + 42, height * 3 / 4, withAlpha(0xFF5D493C, a));
        g.fill(cx - 30, height / 3 - 22, cx - 18, height / 3 + 5, withAlpha(0xFFD6B66C, a));
        g.fill(cx + 18, height / 3 - 22, cx + 30, height / 3 + 5, withAlpha(0xFFD6B66C, a));
        g.fill(cx - 26, height / 3 + 8, cx + 26, height / 3 + 18, withAlpha(0xFFC9A85F, a));
        g.fill(cx - 8, height / 2, cx + 8, height / 2 + 22, withAlpha(0xFFE5D49C, a));
        g.fill(cx - 3, height / 2 + 4, cx + 3, height / 2 + 18, withAlpha(0xFF8D6EC0, a));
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
            case "legacy" -> 0xFF76502B;
            case "ice_abyss" -> 0xFF28688A;
            case "born_of_chaos" -> 0xFF672326;
            case "fantastic_beasts" -> 0xFF7C8790;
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
            case "legacy" -> 0xFF382314;
            case "ice_abyss" -> 0xFF143149;
            case "born_of_chaos" -> 0xFF2A1014;
            case "fantastic_beasts" -> 0xFF343A41;
            default -> 0xFF2C292F;
        };
    }

    private int categoryMortar(String category) {
        return switch (category) {
            case "exploration" -> 0xFF536E48;
            case "crafting" -> 0xFF755137;
            case "magic" -> 0xFF665080;
            case "legacy" -> 0xFF95632D;
            case "ice_abyss" -> 0xFF397A9C;
            case "born_of_chaos" -> 0xFF853337;
            case "fantastic_beasts" -> 0xFF89939C;
            case "monster_hunt", "combat" -> 0xFF75474A;
            case "travel" -> 0xFF496B73;
            default -> 0xFF625B65;
        };
    }

    private int categoryHighlight(String category) {
        return switch (category) {
            case "exploration" -> 0xFF91B77A;
            case "crafting" -> 0xFFD39A62;
            case "magic" -> 0xFFB18AE0;
            case "legacy" -> 0xFFE7B24C;
            case "ice_abyss" -> 0xFF7CCCF0;
            case "born_of_chaos" -> 0xFFE34A4A;
            case "fantastic_beasts" -> 0xFFE2E6EC;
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
            case "story" -> 0xFFD5A64A;
            case "monster_hunt" -> 0xFFB94B45;
            case "combat" -> 0xFFE58A42;
            case "magic" -> 0xFFA66BE0;
            case "exploration" -> 0xFF63A85C;
            case "crafting" -> 0xFFD2B48C;
            case "legacy" -> 0xFFE0A33C;
            case "ice_abyss" -> 0xFF5ABCEB;
            case "born_of_chaos" -> 0xFFE32626;
            case "fantastic_beasts" -> 0xFFD8DDE4;
            default -> 0xFFE5E1DA;
        };
    }

    /** Detailed Minecraft-style pixel emblems for the four newly added categories. */
    private void drawDetailedSpecialEmblem(GuiGraphics g, String category, int x, int y, int scale) {
        int outline = 0xFF11151B;
        int panel = 0xFF292B30;
        int accent = categoryAccent(category);
        int shade = darken(accent, 75);
        int mid = darken(accent, 30);
        int light = lighten(accent, 55);
        g.fill(x, y + scale, x + 20 * scale, y + 19 * scale, outline);
        g.fill(x + scale, y, x + 19 * scale, y + 20 * scale, outline);
        g.fill(x + 2 * scale, y + 2 * scale, x + 18 * scale, y + 18 * scale, panel);

        switch (category) {
            case "born_of_chaos" -> {
                // Hornless crimson skull: rounded cranium, deep empty sockets, nasal cavity and teeth.
                g.fill(x+5*scale,y+2*scale,x+15*scale,y+4*scale,outline);
                g.fill(x+3*scale,y+5*scale,x+17*scale,y+11*scale,outline);
                g.fill(x+4*scale,y+4*scale,x+16*scale,y+12*scale,mid);
                g.fill(x+6*scale,y+3*scale,x+14*scale,y+5*scale,accent);
                g.fill(x+5*scale,y+5*scale,x+7*scale,y+10*scale,light);
                g.fill(x+13*scale,y+5*scale,x+15*scale,y+10*scale,shade);
                g.fill(x+6*scale,y+6*scale,x+10*scale,y+10*scale,outline);
                g.fill(x+11*scale,y+6*scale,x+15*scale,y+10*scale,outline);
                g.fill(x+7*scale,y+6*scale,x+9*scale,y+9*scale,0xFF08090D);
                g.fill(x+12*scale,y+6*scale,x+14*scale,y+9*scale,0xFF08090D);
                g.fill(x+7*scale,y+5*scale,x+9*scale,y+6*scale,0xFF7E171D);
                g.fill(x+12*scale,y+5*scale,x+14*scale,y+6*scale,0xFF7E171D);
                g.fill(x+9*scale,y+10*scale,x+12*scale,y+13*scale,outline);
                g.fill(x+10*scale,y+10*scale,x+11*scale,y+12*scale,0xFF08090D);
                g.fill(x+5*scale,y+10*scale,x+7*scale,y+13*scale,shade);
                g.fill(x+13*scale,y+10*scale,x+15*scale,y+13*scale,mid);
                g.fill(x+7*scale,y+12*scale,x+13*scale,y+18*scale,outline);
                g.fill(x+8*scale,y+12*scale,x+12*scale,y+16*scale,mid);
                g.fill(x+8*scale,y+13*scale,x+9*scale,y+15*scale,light);
                g.fill(x+10*scale,y+13*scale,x+11*scale,y+15*scale,0xFFE45A50);
                g.fill(x+12*scale,y+13*scale,x+13*scale,y+15*scale,shade);
                g.fill(x+8*scale,y+16*scale,x+12*scale,y+17*scale,0xFF08090D);
                g.fill(x+8*scale,y+16*scale,x+9*scale,y+18*scale,light);
                g.fill(x+10*scale,y+16*scale,x+11*scale,y+18*scale,light);
                g.fill(x+12*scale,y+16*scale,x+13*scale,y+18*scale,light);
                g.fill(x+6*scale,y+8*scale,x+7*scale,y+10*scale,0xFFB63A35);
                g.fill(x+14*scale,y+8*scale,x+15*scale,y+10*scale,0xFF6D171E);
            }
            case "ice_abyss" -> {
                // Layered frozen shard with branching ice spikes and bright facets.
                g.fill(x+8*scale,y+1*scale,x+12*scale,y+5*scale,outline);
                g.fill(x+7*scale,y+3*scale,x+13*scale,y+15*scale,outline);
                g.fill(x+4*scale,y+7*scale,x+8*scale,y+13*scale,outline);
                g.fill(x+12*scale,y+6*scale,x+16*scale,y+13*scale,outline);
                g.fill(x+9*scale,y+2*scale,x+11*scale,y+15*scale,accent);
                g.fill(x+8*scale,y+5*scale,x+12*scale,y+15*scale,mid);
                g.fill(x+5*scale,y+8*scale,x+8*scale,y+12*scale,shade);
                g.fill(x+12*scale,y+8*scale,x+15*scale,y+12*scale,shade);
                g.fill(x+9*scale,y+4*scale,x+10*scale,y+12*scale,light);
                g.fill(x+10*scale,y+3*scale,x+12*scale,y+5*scale,light);
                g.fill(x+6*scale,y+8*scale,x+7*scale,y+10*scale,light);
                g.fill(x+13*scale,y+8*scale,x+14*scale,y+10*scale,mid);
                g.fill(x+7*scale,y+13*scale,x+13*scale,y+16*scale,outline);
                g.fill(x+8*scale,y+14*scale,x+12*scale,y+15*scale,light);
                g.fill(x+3*scale,y+5*scale,x+5*scale,y+7*scale,light);
                g.fill(x+15*scale,y+4*scale,x+17*scale,y+6*scale,light);
            }
            case "fantastic_beasts" -> {
                // Pale fantasy beast mask with swept ears, brow ridges and a luminous central crest.
                g.fill(x+2*scale,y+3*scale,x+6*scale,y+8*scale,outline);
                g.fill(x+14*scale,y+3*scale,x+18*scale,y+8*scale,outline);
                g.fill(x+3*scale,y+4*scale,x+5*scale,y+7*scale,light);
                g.fill(x+15*scale,y+4*scale,x+17*scale,y+7*scale,shade);
                g.fill(x+5*scale,y+5*scale,x+15*scale,y+14*scale,outline);
                g.fill(x+6*scale,y+6*scale,x+14*scale,y+13*scale,mid);
                g.fill(x+7*scale,y+3*scale,x+13*scale,y+7*scale,light);
                g.fill(x+8*scale,y+2*scale,x+12*scale,y+5*scale,0xFFFFFFFF);
                g.fill(x+7*scale,y+7*scale,x+9*scale,y+9*scale,outline);
                g.fill(x+11*scale,y+7*scale,x+13*scale,y+9*scale,outline);
                g.fill(x+8*scale,y+7*scale,x+9*scale,y+8*scale,0xFFEAF2F6);
                g.fill(x+11*scale,y+7*scale,x+12*scale,y+8*scale,0xFFEAF2F6);
                g.fill(x+9*scale,y+9*scale,x+11*scale,y+12*scale,shade);
                g.fill(x+7*scale,y+12*scale,x+13*scale,y+15*scale,outline);
                g.fill(x+8*scale,y+12*scale,x+12*scale,y+14*scale,light);
                g.fill(x+9*scale,y+14*scale,x+11*scale,y+16*scale,mid);
                g.fill(x+4*scale,y+9*scale,x+6*scale,y+12*scale,light);
                g.fill(x+14*scale,y+9*scale,x+16*scale,y+12*scale,shade);
            }
            case "legacy" -> {
                // Ancient titan helm and crown, with orange-gold plates and dark eye slit.
                g.fill(x+3*scale,y+5*scale,x+6*scale,y+11*scale,outline);
                g.fill(x+14*scale,y+5*scale,x+17*scale,y+11*scale,outline);
                g.fill(x+4*scale,y+6*scale,x+16*scale,y+15*scale,outline);
                g.fill(x+5*scale,y+7*scale,x+15*scale,y+14*scale,mid);
                g.fill(x+4*scale,y+3*scale,x+6*scale,y+8*scale,light);
                g.fill(x+9*scale,y+1*scale,x+11*scale,y+7*scale,0xFFFFE08A);
                g.fill(x+14*scale,y+3*scale,x+16*scale,y+8*scale,light);
                g.fill(x+6*scale,y+5*scale,x+14*scale,y+8*scale,accent);
                g.fill(x+7*scale,y+8*scale,x+13*scale,y+10*scale,outline);
                g.fill(x+8*scale,y+8*scale,x+12*scale,y+9*scale,0xFFFFD16A);
                g.fill(x+6*scale,y+10*scale,x+14*scale,y+13*scale,shade);
                g.fill(x+7*scale,y+11*scale,x+9*scale,y+13*scale,light);
                g.fill(x+11*scale,y+11*scale,x+13*scale,y+13*scale,light);
                g.fill(x+8*scale,y+15*scale,x+12*scale,y+17*scale,outline);
            }
        }
    }

    /** Detailed 16x16 pixel emblems with layered shading and dark pixel outlines. */
    private void drawCategoryEmblem(GuiGraphics g, String category, int x, int y, int scale) {
        if (Set.of("ice_abyss", "born_of_chaos", "fantastic_beasts", "legacy").contains(category)) {
            drawDetailedSpecialEmblem(g, category, x - 2 * scale, y - 2 * scale, scale);
            return;
        }
        int a = categoryAccent(category);
        int shadow = 0xFF17191D;
        int shade = darken(a, 65);
        int light = lighten(a, 48);
        // Small framed tile gives each symbol a readable silhouette on busy artwork.
        g.fill(x, y + scale, x + 16 * scale, y + 15 * scale, shadow);
        g.fill(x + scale, y, x + 15 * scale, y + 16 * scale, shadow);
        g.fill(x + 2 * scale, y + 2 * scale, x + 14 * scale, y + 14 * scale, 0xFF292B30);
        switch (category) {
            case "story" -> {
                // Crown and shield.
                g.fill(x+4*scale,y+3*scale,x+12*scale,y+6*scale,shade);
                g.fill(x+3*scale,y+2*scale,x+5*scale,y+5*scale,light);
                g.fill(x+7*scale,y+1*scale,x+9*scale,y+5*scale,light);
                g.fill(x+11*scale,y+2*scale,x+13*scale,y+5*scale,light);
                g.fill(x+4*scale,y+6*scale,x+12*scale,y+11*scale,a);
                g.fill(x+5*scale,y+11*scale,x+11*scale,y+13*scale,shade);
                g.fill(x+7*scale,y+7*scale,x+9*scale,y+10*scale,light);
            }
            case "monster_hunt" -> {
                // Layered horned beast mask with a jaw, cheek plates and glowing eyes.
                g.fill(x+3*scale,y+2*scale,x+6*scale,y+7*scale,shadow);
                g.fill(x+10*scale,y+2*scale,x+13*scale,y+7*scale,shadow);
                g.fill(x+4*scale,y+2*scale,x+5*scale,y+6*scale,light);
                g.fill(x+11*scale,y+2*scale,x+12*scale,y+6*scale,light);
                g.fill(x+5*scale,y+4*scale,x+11*scale,y+12*scale,shadow);
                g.fill(x+6*scale,y+4*scale,x+10*scale,y+11*scale,shade);
                g.fill(x+6*scale,y+5*scale,x+10*scale,y+9*scale,a);
                g.fill(x+5*scale,y+7*scale,x+7*scale,y+9*scale,0xFFFFD47A);
                g.fill(x+9*scale,y+7*scale,x+11*scale,y+9*scale,0xFFFFD47A);
                g.fill(x+6*scale,y+7*scale,x+7*scale,y+8*scale,shadow);
                g.fill(x+10*scale,y+7*scale,x+11*scale,y+8*scale,shadow);
                g.fill(x+4*scale,y+9*scale,x+6*scale,y+12*scale,shade);
                g.fill(x+10*scale,y+9*scale,x+12*scale,y+12*scale,shade);
                g.fill(x+6*scale,y+10*scale,x+10*scale,y+14*scale,shadow);
                g.fill(x+7*scale,y+11*scale,x+9*scale,y+13*scale,light);
                g.fill(x+7*scale,y+13*scale,x+8*scale,y+14*scale,0xFFE9DCC4);
                g.fill(x+9*scale,y+13*scale,x+10*scale,y+14*scale,0xFFE9DCC4);
            }
            case "combat" -> {
                // Crossed blades with bright edges and dark grips.
                g.fill(x+3*scale,y+3*scale,x+5*scale,y+12*scale,light);
                g.fill(x+4*scale,y+2*scale,x+7*scale,y+5*scale,a);
                g.fill(x+10*scale,y+3*scale,x+12*scale,y+12*scale,light);
                g.fill(x+9*scale,y+2*scale,x+12*scale,y+5*scale,a);
                g.fill(x+2*scale,y+10*scale,x+7*scale,y+12*scale,shade);
                g.fill(x+9*scale,y+10*scale,x+14*scale,y+12*scale,shade);
                g.fill(x+7*scale,y+6*scale,x+9*scale,y+9*scale,a);
            }
            case "magic" -> {
                // Faceted arcane crystal, rune core and orbiting sparks.
                g.fill(x+7*scale,y+1*scale,x+9*scale,y+3*scale,shadow);
                g.fill(x+5*scale,y+3*scale,x+11*scale,y+11*scale,shadow);
                g.fill(x+6*scale,y+3*scale,x+10*scale,y+10*scale,shade);
                g.fill(x+7*scale,y+2*scale,x+9*scale,y+4*scale,0xFFE8D8FF);
                g.fill(x+6*scale,y+4*scale,x+10*scale,y+9*scale,a);
                g.fill(x+7*scale,y+4*scale,x+8*scale,y+9*scale,light);
                g.fill(x+9*scale,y+5*scale,x+10*scale,y+8*scale,0xFFD9B8FF);
                g.fill(x+6*scale,y+9*scale,x+10*scale,y+12*scale,shade);
                g.fill(x+7*scale,y+12*scale,x+9*scale,y+14*scale,shadow);
                g.fill(x+2*scale,y+5*scale,x+4*scale,y+7*scale,light);
                g.fill(x+12*scale,y+5*scale,x+14*scale,y+7*scale,light);
                g.fill(x+3*scale,y+3*scale,x+4*scale,y+4*scale,0xFFFFFFFF);
                g.fill(x+12*scale,y+10*scale,x+13*scale,y+11*scale,0xFFD9B8FF);
                g.fill(x+7*scale,y+6*scale,x+9*scale,y+8*scale,0xFFF4E8FF);
            }
            case "exploration" -> {
                // Ornate compass rose with a metal rim, cardinal points and split needle.
                g.fill(x+6*scale,y+3*scale,x+10*scale,y+13*scale,shadow);
                g.fill(x+3*scale,y+6*scale,x+13*scale,y+10*scale,shadow);
                g.fill(x+5*scale,y+5*scale,x+11*scale,y+11*scale,shade);
                g.fill(x+6*scale,y+6*scale,x+10*scale,y+10*scale,a);
                g.fill(x+7*scale,y+1*scale,x+9*scale,y+6*scale,light);
                g.fill(x+7*scale,y+10*scale,x+9*scale,y+15*scale,shade);
                g.fill(x+1*scale,y+7*scale,x+6*scale,y+9*scale,shade);
                g.fill(x+10*scale,y+7*scale,x+15*scale,y+9*scale,light);
                g.fill(x+7*scale,y+5*scale,x+9*scale,y+9*scale,0xFFE8F0D8);
                g.fill(x+8*scale,y+8*scale,x+10*scale,y+12*scale,0xFF2C4930);
                g.fill(x+7*scale,y+2*scale,x+8*scale,y+5*scale,0xFFFFFFFF);
                g.fill(x+11*scale,y+7*scale,x+14*scale,y+8*scale,0xFFC7E0A7);
                g.fill(x+4*scale,y+4*scale,x+5*scale,y+5*scale,light);
                g.fill(x+11*scale,y+11*scale,x+12*scale,y+12*scale,shade);
            }
            case "crafting" -> {
                // Heavy blacksmith hammer above a layered anvil, with a bright steel edge.
                g.fill(x+3*scale,y+2*scale,x+12*scale,y+6*scale,shadow);
                g.fill(x+4*scale,y+3*scale,x+11*scale,y+5*scale,light);
                g.fill(x+4*scale,y+2*scale,x+7*scale,y+4*scale,0xFFFFE0B0);
                g.fill(x+9*scale,y+3*scale,x+12*scale,y+6*scale,shade);
                g.fill(x+8*scale,y+5*scale,x+10*scale,y+11*scale,shadow);
                g.fill(x+7*scale,y+6*scale,x+9*scale,y+11*scale,0xFF8A5A36);
                g.fill(x+8*scale,y+7*scale,x+9*scale,y+10*scale,0xFFD7B18A);
                g.fill(x+3*scale,y+10*scale,x+13*scale,y+13*scale,shadow);
                g.fill(x+2*scale,y+10*scale,x+14*scale,y+12*scale,light);
                g.fill(x+4*scale,y+12*scale,x+12*scale,y+14*scale,shade);
                g.fill(x+5*scale,y+12*scale,x+11*scale,y+13*scale,0xFFE8C99D);
                g.fill(x+6*scale,y+14*scale,x+10*scale,y+15*scale,shadow);
            }
            case "legacy" -> {
                // Gilded titan crown.
                g.fill(x+4*scale,y+5*scale,x+12*scale,y+12*scale,a);
                g.fill(x+3*scale,y+3*scale,x+5*scale,y+8*scale,light);
                g.fill(x+7*scale,y+1*scale,x+9*scale,y+7*scale,light);
                g.fill(x+11*scale,y+3*scale,x+13*scale,y+8*scale,light);
                g.fill(x+5*scale,y+7*scale,x+11*scale,y+10*scale,shade);
            }
            case "ice_abyss" -> {
                g.fill(x+7*scale,y+1*scale,x+9*scale,y+15*scale,light);
                g.fill(x+3*scale,y+5*scale,x+13*scale,y+11*scale,a);
                g.fill(x+5*scale,y+3*scale,x+11*scale,y+13*scale,shade);
                g.fill(x+7*scale,y+4*scale,x+9*scale,y+12*scale,light);
            }
            case "born_of_chaos" -> {
                g.fill(x+5*scale,y+3*scale,x+11*scale,y+12*scale,a);
                g.fill(x+2*scale,y+2*scale,x+6*scale,y+7*scale,shade);
                g.fill(x+10*scale,y+2*scale,x+14*scale,y+7*scale,shade);
                g.fill(x+6*scale,y+6*scale,x+8*scale,y+8*scale,light);
                g.fill(x+9*scale,y+6*scale,x+11*scale,y+8*scale,light);
                g.fill(x+6*scale,y+10*scale,x+10*scale,y+12*scale,shadow);
            }
            case "fantastic_beasts" -> {
                g.fill(x+5*scale,y+4*scale,x+11*scale,y+12*scale,a);
                g.fill(x+3*scale,y+2*scale,x+6*scale,y+6*scale,light);
                g.fill(x+10*scale,y+2*scale,x+13*scale,y+6*scale,light);
                g.fill(x+7*scale,y+2*scale,x+9*scale,y+5*scale,light);
                g.fill(x+6*scale,y+8*scale,x+10*scale,y+10*scale,shade);
            }
            default -> g.fill(x+4*scale,y+4*scale,x+12*scale,y+12*scale,a);
        }
    }

    private void drawCurrencyFrame(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y + 2, x + w, y + h - 2, 0xE5101018);
        g.fill(x + 2, y, x + w - 2, y + h, 0xE5101018);
        g.fill(x + 3, y + 1, x + w - 3, y + 2, 0xFF6D527C);
        g.fill(x + 3, y + h - 2, x + w - 3, y + h - 1, 0xFF302438);
        g.fill(x + 1, y + 4, x + 2, y + h - 4, 0xFF6D527C);
        g.fill(x + w - 2, y + 4, x + w - 1, y + h - 4, 0xFF302438);
        g.fill(x + 5, y + 4, x + 6, y + h - 4, 0x557F5A91);
    }

    private void drawCategoryOutlinedText(GuiGraphics g, Component value, int x, int y,
                                                  int color, int outline, int categoryColor) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(1.08F, 1.08F, 1.0F);
        g.drawString(font, value, 2, 2, 0x99000000, false);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                if (Math.max(Math.abs(dx), Math.abs(dy)) == 3) {
                    g.drawString(font, value, dx, dy, categoryColor, false);
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx == 0 && dy == 0) continue;
                if (Math.max(Math.abs(dx), Math.abs(dy)) == 2 || dx == 0 || dy == 0) {
                    g.drawString(font, value, dx, dy, outline, false);
                }
            }
        }
        g.drawString(font, value, 0, 0, color, false);
        g.pose().popPose();
    }

    private void drawOutlinedText(GuiGraphics g, Component value, int x, int y, int color, int outline) {
        drawOutlinedText(g, value, x, y, color, outline, 1.08F);
    }

    private void drawOutlinedText(GuiGraphics g, Component value, int x, int y,
                                  int color, int outline, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, value, 2, 2, 0x99000000, false);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx == 0 && dy == 0) continue;
                if (Math.max(Math.abs(dx), Math.abs(dy)) == 2 || dx == 0 || dy == 0) {
                    g.drawString(font, value, dx, dy, outline, false);
                }
            }
        }
        g.drawString(font, value, 0, 0, color, false);
        g.pose().popPose();
    }

    private int darken(int color, int amount) {
        int r = Math.max(0, ((color >>> 16) & 0xFF) - amount);
        int gr = Math.max(0, ((color >>> 8) & 0xFF) - amount);
        int b = Math.max(0, (color & 0xFF) - amount);
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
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

        int currencyX = width - 164;
        int currencyY = 14;
        if (mouseX >= currencyX && mouseX <= currencyX + 148
                && mouseY >= currencyY && mouseY <= currencyY + 25) {
            Minecraft.getInstance().setScreen(new ShopScreen());
            return true;
        }

        int sideX = 16;
        int sideY = 48;
        for (int i = 0; i < CATEGORY_IDS.size(); i++) {
            int y = sideY + 34 + i * 27;
            if (mouseX >= sideX + 5 && mouseX <= sideX + 137
                    && mouseY >= y - 4 && mouseY <= y + 19) {
                String category = CATEGORY_IDS.get(i);
                if (isLockedCategory(category)) return true;
                previousCategory = selectedCategory;
                selectedCategory = category;
                categoryChangedAt = System.currentTimeMillis();
                scrollOffset = 0;
                targetScrollOffset = 0;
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
            int y = listTop + i * stride - (int) Math.round(scrollOffset);
            if (mouseX >= cardX && mouseX <= cardX + cardW
                    && mouseY >= listTop && mouseY <= height - 34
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
        int listTop = 82;
        int listBottom = height - 34;
        if (mouseX >= centerX + 12 && mouseX <= detailsX - 12
                && mouseY >= listTop && mouseY <= listBottom) {
            List<QuestNetwork.QuestView> quests = categoryQuests();
            int contentHeight = quests.isEmpty() ? 0 : (quests.size() - 1) * 74 + 58;
            int viewportHeight = Math.max(1, listBottom - listTop);
            int max = Math.max(0, contentHeight - viewportHeight);
            targetScrollOffset = Math.max(0, Math.min(max, targetScrollOffset - delta * 56.0));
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
