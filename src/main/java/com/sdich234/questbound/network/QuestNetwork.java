package com.sdich234.questbound.network;

import com.sdich234.questbound.Questbound;
import com.sdich234.questbound.client.QuestTreeScreen;
import com.sdich234.questbound.client.QuestCompletionToast;
import com.sdich234.questbound.quest.QuestDefinition;
import com.sdich234.questbound.quest.QuestObjective;
import com.sdich234.questbound.quest.QuestPlayerData;
import com.sdich234.questbound.quest.QuestRegistry;
import com.sdich234.questbound.quest.QuestEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server-authoritative quest tree synchronization.
 */
public final class QuestNetwork {
    private static final String PROTOCOL = "3";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            Questbound.id("main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals
    );
    private static boolean registered;

    private QuestNetwork() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(0, RequestTree.class,
                (message, buffer) -> { },
                buffer -> new RequestTree(),
                RequestTree::handle);
        CHANNEL.registerMessage(1, TreeSnapshot.class,
                TreeSnapshot::encode,
                TreeSnapshot::decode,
                TreeSnapshot::handle);
        CHANNEL.registerMessage(2, CompletionToastPacket.class,
                CompletionToastPacket::encode,
                CompletionToastPacket::decode,
                CompletionToastPacket::handle);
    }

    public static void requestTree() {
        CHANNEL.sendToServer(new RequestTree());
    }

    public static void sync(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), createSnapshot(player));
    }

    public static void notifyQuestCompleted(ServerPlayer player, QuestDefinition quest) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new CompletionToastPacket(quest.title(), quest.category(), quest.rarity(), quest.ksuryReward()));
    }

    private static final class CompletionToastPacket {
        private final String title;
        private final String category;
        private final String rarity;
        private final int reward;

        private CompletionToastPacket(String title, String category, String rarity, int reward) {
            this.title = title;
            this.category = category;
            this.rarity = rarity;
            this.reward = reward;
        }

        private void encode(FriendlyByteBuf buffer) {
            buffer.writeUtf(title, 256);
            buffer.writeUtf(category, 64);
            buffer.writeUtf(rarity, 32);
            buffer.writeVarInt(Math.max(0, reward));
        }

        private static CompletionToastPacket decode(FriendlyByteBuf buffer) {
            return new CompletionToastPacket(buffer.readUtf(256), buffer.readUtf(64),
                    buffer.readUtf(32), Math.max(0, buffer.readVarInt()));
        }

        private void handle(Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> QuestCompletionToast.show(title, category, rarity, reward)));
            context.setPacketHandled(true);
        }
    }

    private static TreeSnapshot createSnapshot(ServerPlayer player) {
        List<QuestView> quests = new ArrayList<>();
        for (QuestDefinition quest : QuestRegistry.all()) {
            boolean completed = QuestPlayerData.isCompleted(player, quest.id());
            boolean active = QuestPlayerData.isActive(player, quest.id());

            // Hidden quests are not disclosed until the server has activated or completed them.
            if (quest.hidden() && !active && !completed) {
                continue;
            }

            List<ObjectiveView> objectives = new ArrayList<>();
            for (int i = 0; i < quest.objectives().size(); i++) {
                QuestObjective objective = quest.objectives().get(i);
                objectives.add(new ObjectiveView(
                        objective.type(),
                        objective.target(),
                        objective.count(),
                        QuestPlayerData.getObjectiveProgress(player, quest.id(), i)
                ));
            }

            quests.add(new QuestView(
                    quest.id().toString(),
                    quest.title(),
                    quest.description(),
                    quest.category(),
                    quest.rarity(),
                    quest.ksuryReward(),
                    active,
                    completed,
                    objectives
            ));
        }
        return new TreeSnapshot(QuestPlayerData.getKsury(player), QuestEngine.areSpecialCategoriesUnlocked(player), quests);
    }

    private static final class RequestTree {
        private static void handle(RequestTree message, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player != null) {
                    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), createSnapshot(player));
                }
            });
            context.setPacketHandled(true);
        }
    }

    public static final class TreeSnapshot {
        private final int ksury;
        private final boolean specialCategoriesUnlocked;
        private final List<QuestView> quests;

        private TreeSnapshot(int ksury, boolean specialCategoriesUnlocked, List<QuestView> quests) {
            this.ksury = ksury;
            this.specialCategoriesUnlocked = specialCategoriesUnlocked;
            this.quests = List.copyOf(quests);
        }

        public int ksury() {
            return ksury;
        }

        public boolean specialCategoriesUnlocked() {
            return specialCategoriesUnlocked;
        }

        public List<QuestView> quests() {
            return quests;
        }

        private void encode(FriendlyByteBuf buffer) {
            buffer.writeVarInt(ksury);
            buffer.writeBoolean(specialCategoriesUnlocked);
            buffer.writeVarInt(quests.size());
            for (QuestView quest : quests) {
                buffer.writeUtf(quest.id, 256);
                buffer.writeUtf(quest.title, 256);
                buffer.writeUtf(quest.description, 2048);
                buffer.writeUtf(quest.category, 128);
                buffer.writeUtf(quest.rarity, 32);
                buffer.writeVarInt(quest.reward);
                buffer.writeBoolean(quest.active);
                buffer.writeBoolean(quest.completed);
                buffer.writeVarInt(quest.objectives.size());
                for (ObjectiveView objective : quest.objectives) {
                    buffer.writeUtf(objective.type, 256);
                    buffer.writeUtf(objective.target, 256);
                    buffer.writeVarInt(objective.count);
                    buffer.writeVarInt(objective.progress);
                }
            }
        }

        private static TreeSnapshot decode(FriendlyByteBuf buffer) {
            int ksury = Math.max(0, buffer.readVarInt());
            boolean specialCategoriesUnlocked = buffer.readBoolean();
            int questCount = buffer.readVarInt();
            if (questCount < 0 || questCount > 4096) {
                throw new IllegalArgumentException("Invalid Questbound quest count: " + questCount);
            }

            List<QuestView> quests = new ArrayList<>(questCount);
            for (int i = 0; i < questCount; i++) {
                String id = buffer.readUtf(256);
                String title = buffer.readUtf(256);
                String description = buffer.readUtf(2048);
                String category = buffer.readUtf(128);
                String rarity = buffer.readUtf(32);
                int reward = Math.max(0, buffer.readVarInt());
                boolean active = buffer.readBoolean();
                boolean completed = buffer.readBoolean();
                int objectiveCount = buffer.readVarInt();
                if (objectiveCount < 0 || objectiveCount > 128) {
                    throw new IllegalArgumentException("Invalid Questbound objective count: " + objectiveCount);
                }

                List<ObjectiveView> objectives = new ArrayList<>(objectiveCount);
                for (int j = 0; j < objectiveCount; j++) {
                    String type = buffer.readUtf(256);
                    String target = buffer.readUtf(256);
                    int count = Math.max(1, buffer.readVarInt());
                    int progress = Math.max(0, Math.min(count, buffer.readVarInt()));
                    objectives.add(new ObjectiveView(type, target, count, progress));
                }
                quests.add(new QuestView(id, title, description, category, rarity, reward, active, completed, objectives));
            }
            return new TreeSnapshot(ksury, specialCategoriesUnlocked, quests);
        }

        private static void handle(TreeSnapshot message, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> QuestTreeScreen.acceptSnapshot(message)));
            context.setPacketHandled(true);
        }
    }

    public static final class QuestView {
        private final String id;
        private final String title;
        private final String description;
        private final String category;
        private final String rarity;
        private final int reward;
        private final boolean active;
        private final boolean completed;
        private final List<ObjectiveView> objectives;

        private QuestView(String id, String title, String description, String category, String rarity,
                          int reward, boolean active, boolean completed, List<ObjectiveView> objectives) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.category = category;
            this.rarity = rarity;
            this.reward = reward;
            this.active = active;
            this.completed = completed;
            this.objectives = List.copyOf(objectives);
        }

        public String id() { return id; }
        public String title() { return title; }
        public String description() { return description; }
        public String category() { return category; }
        public String rarity() { return rarity; }
        public int reward() { return reward; }
        public boolean active() { return active; }
        public boolean completed() { return completed; }
        public List<ObjectiveView> objectives() { return objectives; }
    }

    public static final class ObjectiveView {
        private final String type;
        private final String target;
        private final int count;
        private final int progress;

        private ObjectiveView(String type, String target, int count, int progress) {
            this.type = type;
            this.target = target;
            this.count = count;
            this.progress = progress;
        }

        public String type() { return type; }
        public String target() { return target; }
        public int count() { return count; }
        public int progress() { return progress; }
    }
}
