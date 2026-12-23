package com.sdich234.questbound.origins;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Optional, reflection-only bridge to Origins Forge. Questbound remains loadable
 * when Origins is not installed and does not add a hard dependency on it.
 */
public final class OriginsRaceData {
    private OriginsRaceData() {}

    public record Entry(String id, String name, String iconId, String impact, int order, List<String> players) {}
    public record Snapshot(boolean available, List<Entry> entries) {}

    public static Snapshot collect(MinecraftServer server) {
        try {
            Class<?> layersClass = Class.forName("io.github.apace100.origins.origin.OriginLayers");
            Class<?> originsApiClass = Class.forName("io.github.edwinmindcraft.origins.api.OriginsAPI");
            Class<?> originClass = Class.forName("io.github.apace100.origins.origin.Origin");

            Object layersObject = layersClass.getMethod("getLayers").invoke(null);
            if (!(layersObject instanceof Collection<?> layers)) return new Snapshot(true, List.of());

            Object registry = originsApiClass.getMethod("getOriginsRegistry").invoke(null);
            Method getOptional = net.minecraft.core.Registry.class.getMethod("getOptional", ResourceLocation.class);

            Map<String, MutableEntry> entries = new HashMap<>();
            for (Object layer : layers) {
                Object idsObject = layer.getClass().getMethod("getOrigins").invoke(layer);
                if (!(idsObject instanceof Collection<?> ids)) continue;
                for (Object value : ids) {
                    if (!(value instanceof ResourceLocation id) || "origins:empty".equals(id.toString())) continue;
                    Object optionalObject = getOptional.invoke(registry, id);
                    if (!(optionalObject instanceof Optional<?> optional) || optional.isEmpty()) continue;
                    Object origin = optional.get();

                    String name = ((net.minecraft.network.chat.Component) origin.getClass()
                            .getMethod("getName").invoke(origin)).getString();
                    String impact = String.valueOf(origin.getClass().getMethod("getImpact").invoke(origin));
                    int order = ((Number) origin.getClass().getMethod("getOrder").invoke(origin)).intValue();
                    String iconId = "";
                    try {
                        Object iconObject = origin.getClass().getMethod("getDisplayItem").invoke(origin);
                        if (iconObject instanceof ItemStack stack && !stack.isEmpty()) {
                            ResourceLocation icon = ForgeRegistries.ITEMS.getKey(stack.getItem());
                            if (icon != null) iconId = icon.toString();
                        }
                    } catch (ReflectiveOperationException ignored) {
                        // An origin without a display item still appears by name.
                    }
                    entries.putIfAbsent(id.toString(), new MutableEntry(id.toString(), name, iconId, impact, order));
                }
            }

            Method getPlayerOrigins = originClass.getMethod("get", Player.class);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                Object chosenObject = getPlayerOrigins.invoke(null, player);
                if (!(chosenObject instanceof Map<?, ?> chosen)) continue;
                for (Object origin : chosen.values()) {
                    if (origin == null) continue;
                    ResourceLocation id = (ResourceLocation) origin.getClass().getMethod("getIdentifier").invoke(origin);
                    if (id == null || "origins:empty".equals(id.toString())) continue;
                    MutableEntry entry = entries.get(id.toString());
                    if (entry == null) {
                        String name = ((net.minecraft.network.chat.Component) origin.getClass()
                                .getMethod("getName").invoke(origin)).getString();
                        String impact = String.valueOf(origin.getClass().getMethod("getImpact").invoke(origin));
                        int order = ((Number) origin.getClass().getMethod("getOrder").invoke(origin)).intValue();
                        entry = new MutableEntry(id.toString(), name, "", impact, order);
                        entries.put(id.toString(), entry);
                    }
                    if (!entry.players.contains(player.getGameProfile().getName())) {
                        entry.players.add(player.getGameProfile().getName());
                    }
                }
            }

            List<Entry> result = new ArrayList<>();
            for (MutableEntry entry : entries.values()) {
                entry.players.sort(String.CASE_INSENSITIVE_ORDER);
                result.add(new Entry(entry.id, entry.name, entry.iconId, entry.impact, entry.order,
                        List.copyOf(entry.players)));
            }
            result.sort(Comparator.comparingInt(Entry::order).thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
            return new Snapshot(true, List.copyOf(result));
        } catch (ClassNotFoundException exception) {
            return new Snapshot(false, List.of());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            return new Snapshot(true, List.of());
        }
    }

    private static final class MutableEntry {
        private final String id;
        private final String name;
        private final String iconId;
        private final String impact;
        private final int order;
        private final List<String> players = new ArrayList<>();

        private MutableEntry(String id, String name, String iconId, String impact, int order) {
            this.id = id;
            this.name = name;
            this.iconId = iconId;
            this.impact = impact;
            this.order = order;
        }
    }
}
