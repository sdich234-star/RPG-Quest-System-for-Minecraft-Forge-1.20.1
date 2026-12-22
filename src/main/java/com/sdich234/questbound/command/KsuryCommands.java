package com.sdich234.questbound.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.sdich234.questbound.Questbound;
import com.sdich234.questbound.quest.QuestPlayerData;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;

@Mod.EventBusSubscriber(modid = Questbound.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class KsuryCommands {
    private KsuryCommands() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("ksur")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.literal("clear")
                                        .executes(context -> {
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
                                            for (ServerPlayer target : targets) {
                                                QuestPlayerData.setKsury(target, 0);
                                            }
                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    "Баланс Ксуров обнулён у игроков: " + targets.size()), true);
                                            return targets.size();
                                        }))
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
                                        })))
        );
    }
}
