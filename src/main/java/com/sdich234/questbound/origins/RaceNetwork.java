package com.sdich234.questbound.origins;

import com.sdich234.questbound.Questbound;
import com.sdich234.questbound.client.RaceListScreen;
import net.minecraft.network.FriendlyByteBuf;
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

/** Server-authoritative list of Origins and the players currently using each one. */
public final class RaceNetwork {
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            Questbound.id("races"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static boolean registered;

    private RaceNetwork() {}

    public static void register() {
        if (registered) return;
        registered = true;
        CHANNEL.registerMessage(0, RequestRaces.class, (message, buffer) -> {}, buffer -> new RequestRaces(),
                RequestRaces::handle);
        CHANNEL.registerMessage(1, RaceSnapshot.class, RaceSnapshot::encode, RaceSnapshot::decode,
                RaceSnapshot::handle);
    }

    public static void requestRaces() {
        CHANNEL.sendToServer(new RequestRaces());
    }

    private static final class RequestRaces {
        private static void handle(RequestRaces message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player == null) return;
                OriginsRaceData.Snapshot data = OriginsRaceData.collect(player.getServer());
                List<RaceView> views = new ArrayList<>();
                for (OriginsRaceData.Entry entry : data.entries()) {
                    views.add(new RaceView(entry.id(), entry.name(), entry.iconId(), entry.impact(), entry.players()));
                }
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new RaceSnapshot(data.available(), views));
            });
            context.setPacketHandled(true);
        }
    }

    public static final class RaceSnapshot {
        private final boolean originsAvailable;
        private final List<RaceView> races;

        private RaceSnapshot(boolean originsAvailable, List<RaceView> races) {
            this.originsAvailable = originsAvailable;
            this.races = List.copyOf(races);
        }

        public boolean originsAvailable() { return originsAvailable; }
        public List<RaceView> races() { return races; }

        private void encode(FriendlyByteBuf buffer) {
            buffer.writeBoolean(originsAvailable);
            buffer.writeVarInt(races.size());
            for (RaceView race : races) {
                buffer.writeUtf(race.id(), 256);
                buffer.writeUtf(race.name(), 256);
                buffer.writeUtf(race.iconId(), 256);
                buffer.writeUtf(race.impact(), 32);
                buffer.writeVarInt(race.players().size());
                for (String player : race.players()) buffer.writeUtf(player, 64);
            }
        }

        private static RaceSnapshot decode(FriendlyByteBuf buffer) {
            boolean available = buffer.readBoolean();
            int count = Math.max(0, Math.min(1024, buffer.readVarInt()));
            List<RaceView> races = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                String id = buffer.readUtf(256);
                String name = buffer.readUtf(256);
                String icon = buffer.readUtf(256);
                String impact = buffer.readUtf(32);
                int playerCount = Math.max(0, Math.min(256, buffer.readVarInt()));
                List<String> players = new ArrayList<>(playerCount);
                for (int j = 0; j < playerCount; j++) players.add(buffer.readUtf(64));
                races.add(new RaceView(id, name, icon, impact, players));
            }
            return new RaceSnapshot(available, races);
        }

        private void handle(Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> RaceListScreen.acceptSnapshot(this)));
            context.setPacketHandled(true);
        }
    }

    public record RaceView(String id, String name, String iconId, String impact, List<String> players) {
        public RaceView {
            players = List.copyOf(players);
        }
    }
}
