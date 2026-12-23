package com.sdich234.questbound.origins;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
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
 * Reflection-only bridge to the current Origins Forge API.
 * Questbound does not hard-link Origins classes, so it remains optional.
 */
public final class OriginsRaceData {
    private OriginsRaceData() {}

    public record Entry(String id, String name, String iconId, String impact, int order, List<String> players) {}
    public record Snapshot(boolean available, List<Entry> entries) {}

    public static Snapshot collect(MinecraftServer server) {
        try {
            Class<?> apiClass = Class.forName("io.github.edwinmindcraft.origins.api.OriginsAPI");
            Class<?> layerClass = Class.forName("io.github.edwinmindcraft.origins.api.origin.OriginLayer");
            Class<?> originClass = Class.forName("io.github.edwinmindcraft.origins.api.origin.Origin");
            Class<?> containerClass = Class.forName("io.github.edwinmindcraft.origins.api.capabilities.IOriginContainer");

            Object layersRegistry = apiClass.getMethod("getLayersRegistry", MinecraftServer.class).invoke(null, server);
            Object originsRegistry = apiClass.getMethod("getOriginsRegistry", MinecraftServer.class).invoke(null, server);
            Method streamMethod = net.minecraft.core.Registry.class.getMethod("stream");
            Object layersObject = streamMethod.invoke(layersRegistry);
            if (!(layersObject instanceof java.util.stream.Stream<?> layerStream)) {
                return new Snapshot(true, List.of());
            }

            Map<String, MutableEntry> entries = new HashMap<>();
            Method layerOrigins = layerClass.getMethod("origins");
            Method layerOrder = layerClass.getMethod("order");
            Method layerName = layerClass.getMethod("name");
            Method getOptional = net.minecraft.core.Registry.class.getMethod("getOptional", ResourceLocation.class);
            Method originName = originClass.getMethod("getName");
            Method originImpact = originClass.getMethod("getImpact");
            Method originOrderMethod = originClass.getMethod("getOrder");
            Method originIcon = originClass.getMethod("getIcon");
            Method getRegistryName = originClass.getMethod("getRegistryName");

            try (layerStream) {
                for (Object layer : layerStream.toList()) {
                    int order = ((Number) layerOrder.invoke(layer)).intValue();
                    Object layerNameObject = layerName.invoke(layer);
                    String layerLabel = layerNameObject instanceof net.minecraft.network.chat.Component component
                            ? component.getString() : String.valueOf(layerNameObject);
                    Object idsObject = layerOrigins.invoke(layer);
                    if (!(idsObject instanceof Collection<?> ids)) continue;
                    for (Object idObject : ids) {
                        if (!(idObject instanceof ResourceLocation id) || "origins:empty".equals(id.toString())) continue;
                        Object optionalObject = getOptional.invoke(originsRegistry, id);
                        if (!(optionalObject instanceof Optional<?> optional) || optional.isEmpty()) continue;
                        Object origin = optional.get();
                        Object nameObject = originName.invoke(origin);
                        String name = nameObject instanceof net.minecraft.network.chat.Component component
                                ? component.getString() : String.valueOf(nameObject);
                        String impact = String.valueOf(originImpact.invoke(origin));
                        int orderValue = ((Number) originOrderMethod.invoke(origin)).intValue();
                        String iconId = "";
                        try {
                            Object stackObject = originIcon.invoke(origin);
                            if (stackObject instanceof net.minecraft.world.item.ItemStack stack && !stack.isEmpty()) {
                                ResourceLocation icon = ForgeRegistries.ITEMS.getKey(stack.getItem());
                                if (icon != null) iconId = icon.toString();
                            }
                        } catch (ReflectiveOperationException ignored) {
                            // Icons are optional; names remain visible.
                        }
                        entries.putIfAbsent(id.toString(),
                                new MutableEntry(id.toString(), name, iconId, impact, orderValue, layerLabel));
                    }
                }
            }

            Method getContainer = containerClass.getMethod("get", Entity.class);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                Object lazyOptional = getContainer.invoke(null, player);
                Object resolved = net.minecraftforge.common.util.LazyOptional.class.getMethod("resolve").invoke(lazyOptional);
                if (!(resolved instanceof Optional<?> containerOptional) || containerOptional.isEmpty()) continue;
                Object container = containerOptional.get();
                Object chosenObject = containerClass.getMethod("getOrigins").invoke(container);
                if (!(chosenObject instanceof Map<?, ?> chosen)) continue;
                for (Object origin : chosen.values()) {
                    if (origin == null) continue;
                    Object idObject = getRegistryName.invoke(origin);
                    if (!(idObject instanceof ResourceLocation id) || "origins:empty".equals(id.toString())) continue;
                    MutableEntry entry = entries.get(id.toString());
                    if (entry == null) {
                        Object nameObject = originName.invoke(origin);
                        String name = nameObject instanceof net.minecraft.network.chat.Component component
                                ? component.getString() : String.valueOf(nameObject);
                        String impact = String.valueOf(originImpact.invoke(origin));
                        int order = ((Number) originOrderMethod.invoke(origin)).intValue();
                        entry = new MutableEntry(id.toString(), name, "", impact, order, "");
                        entries.put(id.toString(), entry);
                    }
                    String nickname = player.getGameProfile().getName();
                    if (!entry.players.contains(nickname)) entry.players.add(nickname);
                }
            }

            List<Entry> result = new ArrayList<>();
            for (MutableEntry entry : entries.values()) {
                entry.players.sort(String.CASE_INSENSITIVE_ORDER);
                result.add(new Entry(entry.id, entry.name, entry.iconId, entry.impact, entry.order,
                        List.copyOf(entry.players)));
            }
            result.sort(Comparator.comparingInt(Entry::order)
                    .thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
            return new Snapshot(true, List.copyOf(result));
        } catch (ClassNotFoundException exception) {
            // Distinguish an absent mod from a loaded mod with an unexpected API.
            boolean loaded = net.minecraftforge.fml.ModList.get().isLoaded("origins");
            return new Snapshot(loaded, List.of());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            return new Snapshot(net.minecraftforge.fml.ModList.get().isLoaded("origins"), List.of());
        }
    }

    private static final class MutableEntry {
        private final String id;
        private final String name;
        private final String iconId;
        private final String impact;
        private final int order;
        @SuppressWarnings("unused")
        private final String layerName;
        private final List<String> players = new ArrayList<>();

        private MutableEntry(String id, String name, String iconId, String impact, int order, String layerName) {
            this.id = id;
            this.name = name;
            this.iconId = iconId;
            this.impact = impact;
            this.order = order;
            this.layerName = layerName;
        }
    }
}
