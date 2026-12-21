package com.sdich234.questbound.quest;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Small administrative/player-facing commands for testing the quest engine.
 *
 * /questbound balance
 * /questbound progress
 */
@Mod.EventBusSubscriber(modid = "questbound", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class QuestboundCommands {
    private QuestboundCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("questbound")
                .then(Commands.literal("balance")
                        .executes(context -> showBalance(context.getSource())))
                .then(Commands.literal("progress")
                        .executes(context -> showProgress(context.getSource())));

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

        source.sendSuccess(() -> Component.literal("§6Questbound §7— активных: §f"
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
