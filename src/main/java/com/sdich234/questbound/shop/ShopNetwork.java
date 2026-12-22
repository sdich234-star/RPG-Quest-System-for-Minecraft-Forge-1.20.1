package com.sdich234.questbound.shop;

import com.sdich234.questbound.Questbound;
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

/** Server-authoritative shop packets, separate from quest-tree synchronization. */
public final class ShopNetwork {
    private static final String PROTOCOL = "4";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            Questbound.id("shop"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static boolean registered;

    private ShopNetwork() {
    }

    public static void register() {
        if (registered) return;
        registered = true;
        CHANNEL.registerMessage(0, RequestShop.class,
                (message, buffer) -> { }, buffer -> new RequestShop(), RequestShop::handle);
        CHANNEL.registerMessage(1, ShopSnapshot.class,
                ShopSnapshot::encode, ShopSnapshot::decode, ShopSnapshot::handle);
        CHANNEL.registerMessage(2, PurchaseRequest.class,
                PurchaseRequest::encode, PurchaseRequest::decode, PurchaseRequest::handle);
        CHANNEL.registerMessage(3, ManualRefreshRequest.class,
                (message, buffer) -> { }, buffer -> new ManualRefreshRequest(), ManualRefreshRequest::handle);
        CHANNEL.registerMessage(4, PinRequest.class,
                PinRequest::encode, PinRequest::decode, PinRequest::handle);
    }

    public static void requestShop() {
        CHANNEL.sendToServer(new RequestShop());
    }

    public static void purchase(int slot) {
        CHANNEL.sendToServer(new PurchaseRequest(slot));
    }

    public static void manualRefresh() {
        CHANNEL.sendToServer(new ManualRefreshRequest());
    }

    public static void togglePin(int slot) {
        CHANNEL.sendToServer(new PinRequest(slot));
    }

    private static void sendSnapshot(ServerPlayer player) {
        ShopService.ensureInitialized(player);
        List<ShopItem> items = new ArrayList<>();
        for (ResourceLocation id : ShopService.stock(player)) {
            ShopCatalog.Entry entry = ShopCatalog.find(id);
            if (entry != null) {
                items.add(new ShopItem(id.toString(), entry.rarity(), entry.price(),
                        ShopService.isPinned(player, id), ShopService.slotLockTicks(player, items.size())));
            }
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new ShopSnapshot(
                        com.sdich234.questbound.quest.QuestPlayerData.getKsury(player),
                        ShopService.remainingTicks(player), items,
                        ShopService.manualRefreshPrice(player),
                        ShopService.manualRefreshResetRemainingTicks(player)));
    }

    private static final class RequestShop {
        private static void handle(RequestShop message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player != null) sendSnapshot(player);
            });
            context.setPacketHandled(true);
        }
    }

    private static final class PurchaseRequest {
        private final int slot;
        private PurchaseRequest(int slot) { this.slot = slot; }
        private void encode(FriendlyByteBuf buffer) { buffer.writeVarInt(slot); }
        private static PurchaseRequest decode(FriendlyByteBuf buffer) {
            return new PurchaseRequest(buffer.readVarInt());
        }
        private void handle(Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player != null) {
                    boolean bought = ShopService.purchase(player, slot);
                    if (bought) {
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§aПокупка совершена!"));
                    } else {
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§cНе хватает Ксуров или товар недоступен."));
                    }
                    sendSnapshot(player);
                }
            });
            context.setPacketHandled(true);
        }
    }

    private static final class ManualRefreshRequest {
        private static void handle(ManualRefreshRequest message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player != null) {
                    int price = ShopService.manualRefreshPrice(player);
                    boolean refreshed = ShopService.manualRefresh(player);
                    if (refreshed) {
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "§aАссортимент обновлён за " + price + " Ксуров."));
                    } else {
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "§cНедостаточно Ксуров для обновления. Нужно: " + price + "."));
                    }
                    sendSnapshot(player);
                }
            });
            context.setPacketHandled(true);
        }
    }

    private static final class PinRequest {
        private final int slot;
        private PinRequest(int slot) { this.slot = slot; }
        private void encode(FriendlyByteBuf buffer) { buffer.writeVarInt(slot); }
        private static PinRequest decode(FriendlyByteBuf buffer) { return new PinRequest(buffer.readVarInt()); }
        private void handle(Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player != null) {
                    if (!ShopService.togglePinned(player, slot)) {
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§cНе удалось закрепить товар."));
                    }
                    sendSnapshot(player);
                }
            });
            context.setPacketHandled(true);
        }
    }

    public static final class ShopSnapshot {
        private final int balance;
        private final int remainingTicks;
        private final List<ShopItem> items;
        private final int manualRefreshPrice;
        private final int manualRefreshResetRemainingTicks;

        private ShopSnapshot(int balance, int remainingTicks, List<ShopItem> items,
                             int manualRefreshPrice, int manualRefreshResetRemainingTicks) {
            this.balance = balance;
            this.remainingTicks = remainingTicks;
            this.items = List.copyOf(items);
            this.manualRefreshPrice = manualRefreshPrice;
            this.manualRefreshResetRemainingTicks = manualRefreshResetRemainingTicks;
        }

        public int balance() { return balance; }
        public int remainingTicks() { return remainingTicks; }
        public List<ShopItem> items() { return items; }
        public int manualRefreshPrice() { return manualRefreshPrice; }
        public int manualRefreshResetRemainingTicks() { return manualRefreshResetRemainingTicks; }

        private void encode(FriendlyByteBuf buffer) {
            buffer.writeVarInt(balance);
            buffer.writeVarInt(remainingTicks);
            buffer.writeVarInt(items.size());
            for (ShopItem item : items) {
                buffer.writeUtf(item.id(), 256);
                buffer.writeUtf(item.rarity(), 32);
                buffer.writeVarInt(item.price());
                buffer.writeBoolean(item.pinned());
                buffer.writeVarInt(item.lockTicks());
            }
            buffer.writeVarInt(manualRefreshPrice);
            buffer.writeVarInt(manualRefreshResetRemainingTicks);
        }

        private static ShopSnapshot decode(FriendlyByteBuf buffer) {
            int balance = Math.max(0, buffer.readVarInt());
            int remaining = Math.max(0, buffer.readVarInt());
            int size = buffer.readVarInt();
            if (size < 0 || size > ShopCatalog.STOCK_SIZE) {
                throw new IllegalArgumentException("Invalid shop stock size: " + size);
            }
            List<ShopItem> items = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                items.add(new ShopItem(buffer.readUtf(256), buffer.readUtf(32),
                        Math.max(0, buffer.readVarInt()), buffer.readBoolean(),
                        Math.max(0, buffer.readVarInt())));
            }
            int manualPrice = Math.max(0, buffer.readVarInt());
            int manualReset = Math.max(0, buffer.readVarInt());
            return new ShopSnapshot(balance, remaining, items, manualPrice, manualReset);
        }

        private void handle(Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ShopScreen.acceptSnapshot(this)));
            context.setPacketHandled(true);
        }
    }

    public record ShopItem(String id, String rarity, int price, boolean pinned, int lockTicks) {
    }
}