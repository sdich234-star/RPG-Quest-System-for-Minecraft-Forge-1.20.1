package com.sdich234.questbound.quest;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.sdich234.questbound.network.QuestNetwork;

import java.util.Collection;

/**
 * Questbound commands.
 *
 * Player information:
 * /grandfantasy balance
 * /grandfantasy progress
 *
 * Operator-only administration:
 * /grandfantasy ksur clear <targets>
 * /grandfantasy ksur add <targets> <amount>
 * /grandfantasy quest <targets> clear
 * /grandfantasy quest <targets> full
 * /grandfantasy locked unlock (cheats/operator only)
 */
@Mod.EventBusSubscriber(modid = "questbound", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class QuestboundCommands {
    private QuestboundCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("grandfantasy")
                .then(Commands.literal("balance")
                        .executes(context -> showBalance(context.getSource())))
                .then(Commands.literal("progress")
                        .executes(context -> showProgress(context.getSource())))
                .then(Commands.literal("locked")
                        .then(Commands.literal("unlock")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    QuestPlayerData.setLockedContentUnlocked(player, true);
                                    QuestEngine.refreshAvailableQuests(player);
                                    QuestNetwork.sync(player);
                                    context.getSource().sendSuccess(() -> Component.literal(
                                            "Все категории и заблокированные квесты открыты. Прогресс сохранён."), false);
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("ksur")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("clear")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> {
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
                                            for (ServerPlayer target : targets) {
                                                QuestPlayerData.setKsury(target, 0);
                                            }
                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    "Баланс Ксуров обнулён у игроков: " + targets.size()), true);
                                            return targets.size();
                                        })))
                        .then(Commands.literal("add")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                                .executes(context -> {
                                                    Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
                                                    int amount = IntegerArgumentType.getInteger(context, "amount");
                                                    for (ServerPlayer target : targets) {
                                                        QuestPlayerData.addKsury(target, amount);
                                                    }
                                                    context.getSource().sendSuccess(() -> Component.literal(
                                                            "Выдано " + amount + " Ксуров игрокам: " + targets.size()), true);
                                                    return targets.size();
                                                })))))
                .then(Commands.literal("quest")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.literal("clear")
                                        .requires(source -> source.hasPermission(2))
                                        .executes(context -> {
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
                                            for (ServerPlayer target : targets) {
                                                QuestPlayerData.clearQuestProgress(target);
                                                QuestEngine.refreshAvailableQuests(target);
                                                QuestNetwork.sync(target);
                                            }
                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    "Прогресс квестов сброшен у игроков: " + targets.size()), true);
                                            return targets.size();
                                        }))
                                .then(Commands.literal("full")
                                        .requires(source -> source.hasPermission(2))
                                        .executes(context -> {
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
                                            int completedCount = QuestRegistry.all().size();
                                            for (ServerPlayer target : targets) {
                                                for (QuestDefinition quest : QuestRegistry.all()) {
                                                    for (int i = 0; i < quest.objectives().size(); i++) {
                                                        QuestPlayerData.setObjectiveProgress(target, quest.id(), i,
                                                                quest.objectives().get(i).count());
                                                    }
                                                    // Mark directly: this administrative command must not award Ksury.
                                                    QuestPlayerData.markCompleted(target, quest.id());
                                                }
                                                QuestEngine.refreshAvailableQuests(target);
                                                QuestNetwork.sync(target);
                                            }
                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    "Все квесты (" + completedCount + ") отмечены выполненными у игроков: "
                                                            + targets.size() + ". Баланс Ксуров не изменён."), true);
                                            return targets.size();
                                        }))));


        event.getDispatcher().register(root);
    }

    private static int showBalance(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        int balance = QuestPlayerData.getKsury(player);
        source.sendSuccess(() -> Component.literal("Ваш баланс: §6" + balance + " Ксуров"), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int showProgress(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var active = QuestPlayerData.getActiveQuestIds(player);
        var completed = QuestPlayerData.getCompletedQuestIds(player);

        source.sendSuccess(() -> Component.literal("§6Grandfantasy §7— активных: §f"
                + active.size() + "§7, завершено: §f" + completed.size()), false);

        if (active.isEmpty()) {
            source.sendSuccess(() -> Component.literal("Активных заданий пока нет."), false);
            return Command.SINGLE_SUCCESS;
        }

        for (ResourceLocation questId : active) {
            QuestDefinition quest = QuestRegistry.get(questId).orElse(null);
            if (quest == null) {
                continue;
            }

            source.sendSuccess(() -> Component.literal("§e" + quest.title()), false);
            for (int i = 0; i < quest.objectives().size(); i++) {
                final int index = i;
                QuestObjective objective = quest.objectives().get(i);
                int progress = QuestPlayerData.getObjectiveProgress(player, questId, index);
                source.sendSuccess(() -> Component.literal("  §7" + objective.type() + " §f"
                        + progress + "/" + objective.count()), false);
            }
        }
        return Command.SINGLE_SUCCESS;
    }
}
