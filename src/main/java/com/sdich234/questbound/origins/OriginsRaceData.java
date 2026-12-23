package com.sdich234.questbound.origins;

import com.sdich234.questbound.Questbound;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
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
import java.util.stream.Stream;

/**
 * Reflection-only bridge to the Origins Forge 1.20.1 API.
 * This version of Origins uses Holder<Origin> and ResourceKey<Origin> in its API.
 * Origins remains optional: no Origins classes are linked at compile time.
 */
public final class OriginsRaceData {
    private static volatile boolean apiFailureLogged;
    private static volatile boolean emptyRegistryLogged;

    private OriginsRaceData() {}

    public record Entry(String id, String name, String iconId, String impact, int order, List<String> players) {}
    public record Snapshot(boolean available, List<Entry> entries) {}

    public static Snapshot collect(MinecraftServer server) {
        boolean originsLoaded = net.minecraftforge.fml.ModList.get().isLoaded("origins");
        try {
            Class<?> apiClass = loadOriginsClass("io.github.edwinmindcraft.origins.api.OriginsAPI");
            Class<?> layerClass = loadOriginsClass("io.github.edwinmindcraft.origins.api.origin.OriginLayer");
            Class<?> originClass = loadOriginsClass("io.github.edwinmindcraft.origins.api.origin.Origin");
            Class<?> containerClass = loadOriginsClass("io.github.edwinmindcraft.origins.api.capabilities.IOriginContainer");

            Object layersRegistry = apiClass.getMethod("getLayersRegistry", MinecraftServer.class).invoke(null, server);
            Object originsRegistry = apiClass.getMethod("getOriginsRegistry", MinecraftServer.class).invoke(null, server);

            Method layerOrigins = layerClass.getMethod("origins");
            Method layerOrder = layerClass.getMethod("order");
            Method layerName = layerClass.getMethod("name");
            Method holderValue = net.minecraft.core.Holder.class.getMethod("value");
            Method holderUnwrapKey = net.minecraft.core.Holder.class.getMethod("unwrapKey");
            Method keyLocation = ResourceKey.class.getMethod("location");
            Method getOptional = Registry.class.getMethod("getOptional", ResourceLocation.class);
            Method registryGetResourceKey = Registry.class.getMethod("getResourceKey", Object.class);
            Method originName = originClass.getMethod("getName");
            Method originImpact = originClass.getMethod("getImpact");
            Method originOrder = originClass.getMethod("getOrder");
            Method originIcon = originClass.getMethod("getIcon");

            List<Object> layers = registryValues(layersRegistry);
            Map<String, MutableEntry> entries = new HashMap<>();
            int originReferences = 0;

            // Origins Forge 1.20.1 returns Set<Holder<Origin>> here, not resource IDs.
            for (Object layer : layers) {
                Object layerNameObject = layerName.invoke(layer);
                String layerLabel = layerNameObject instanceof net.minecraft.network.chat.Component component
                        ? component.getString() : String.valueOf(layerNameObject);
                Object idsObject = layerOrigins.invoke(layer);
                if (!(idsObject instanceof Collection<?> holders)) continue;

                for (Object holder : holders) {
                    Object originObject = holderValue.invoke(holder);
                    ResourceLocation id = holderLocation(holder, holderUnwrapKey, keyLocation);
                    if (id == null) id = registryLocation(originsRegistry, originObject, registryGetResourceKey, keyLocation);
                    if (id == null || isEmptyOrigin(id)) continue;

                    originReferences++;
                    addOrigin(entries, id.toString(), originObject, originName, originImpact,
                            originOrder, originIcon, layerLabel);
                }
            }

            // If layer data is empty, fall back to all registered Origins.
            if (entries.isEmpty()) {
                for (Object origin : registryValues(originsRegistry)) {
                    ResourceLocation id = registryLocation(originsRegistry, origin, registryGetResourceKey, keyLocation);
                    if (id == null || isEmptyOrigin(id)) continue;
                    addOrigin(entries, id.toString(), origin, originName, originImpact,
                            originOrder, originIcon, "");
                }
                if (!entries.isEmpty() && !emptyRegistryLogged) {
                    emptyRegistryLogged = true;
                    Questbound.LOGGER.warn("Origins layers contained no usable origin entries; populated Questbound's race list from the Origins origin registry instead ({} entries). Check Origins datapacks/layers if this was unexpected.",
                            entries.size());
                }
            }

            // In Origins Forge 1.20.1 getOrigins() maps ResourceKey<OriginLayer> to ResourceKey<Origin>.
            // A capability failure must not erase the race directory.
            Method getContainer = containerClass.getMethod("get", Entity.class);
            Method resolve = net.minecraftforge.common.util.LazyOptional.class.getMethod("resolve");
            Method getPlayerOrigins = containerClass.getMethod("getOrigins");
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                try {
                    Object lazyOptional = getContainer.invoke(null, player);
                    Object resolved = resolve.invoke(lazyOptional);
                    if (!(resolved instanceof Optional<?> containerOptional) || containerOptional.isEmpty()) continue;
                    Object chosenObject = getPlayerOrigins.invoke(containerOptional.get());
                    if (!(chosenObject instanceof Map<?, ?> chosen)) continue;

                    for (Object selectedOriginKey : chosen.values()) {
                        if (!(selectedOriginKey instanceof ResourceKey<?> resourceKey)) continue;
                        Object locationObject = keyLocation.invoke(resourceKey);
                        if (!(locationObject instanceof ResourceLocation id) || isEmptyOrigin(id)) continue;

                        MutableEntry entry = entries.get(id.toString());
                        if (entry == null) {
                            Object optionalObject = getOptional.invoke(originsRegistry, id);
                            if (!(optionalObject instanceof Optional<?> optional) || optional.isEmpty()) continue;
                            entry = addOrigin(entries, id.toString(), optional.get(), originName, originImpact,
                                    originOrder, originIcon, "");
                        }
                        String nickname = player.getGameProfile().getName();
                        if (!entry.players.contains(nickname)) entry.players.add(nickname);
                    }
                } catch (ReflectiveOperationException | RuntimeException playerException) {
                    Questbound.LOGGER.debug("Could not read the Origins selection for player {}. The race directory will still be shown.",
                            player.getGameProfile().getName(), playerException);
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

            if (result.isEmpty() && originsLoaded && !emptyRegistryLogged) {
                emptyRegistryLogged = true;
                Questbound.LOGGER.warn("Origins is loaded, but its server registries returned no race entries. Layers found: {}, origin references: {}. Check Origins datapack loading and the server latest.log.",
                        layers.size(), originReferences);
            } else {
                Questbound.LOGGER.debug("Origins integration read {} layers, {} origin references and {} distinct races.",
                        layers.size(), originReferences, result.size());
            }
            return new Snapshot(originsLoaded, List.copyOf(result));
        } catch (ClassNotFoundException exception) {
            if (!apiFailureLogged) {
                apiFailureLogged = true;
                Questbound.LOGGER.warn("Origins mod is loaded={}, but its expected Forge API class is missing: {}",
                        originsLoaded, exception.getMessage());
            }
            return new Snapshot(originsLoaded, List.of());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            if (!apiFailureLogged) {
                apiFailureLogged = true;
                Questbound.LOGGER.error("Questbound could not read the Origins Forge 1.20.1 API. The full cause is logged below.", exception);
            }
            return new Snapshot(originsLoaded, List.of());
        }
    }

    private static Class<?> loadOriginsClass(String name) throws ClassNotFoundException {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            return Class.forName(name, true, loader == null ? OriginsRaceData.class.getClassLoader() : loader);
        } catch (ClassNotFoundException ignored) {
            return Class.forName(name, true, OriginsRaceData.class.getClassLoader());
        }
    }

    private static List<Object> registryValues(Object registry) throws ReflectiveOperationException {
        try {
            Object value = Registry.class.getMethod("stream").invoke(registry);
            if (value instanceof Stream<?> stream) {
                try (stream) {
                    return stream.map(element -> (Object) element).toList();
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Fall through to the Registry Iterable contract.
        }

        if (registry instanceof Iterable<?> iterable) {
            List<Object> values = new ArrayList<>();
            for (Object value : iterable) values.add(value);
            return values;
        }
        throw new IllegalStateException("Origins registry is neither streamable nor iterable: "
                + (registry == null ? "null" : registry.getClass().getName()));
    }

    private static ResourceLocation holderLocation(Object holder, Method holderUnwrapKey,
                                                    Method keyLocation) throws ReflectiveOperationException {
        Object keyObject = holderUnwrapKey.invoke(holder);
        if (!(keyObject instanceof Optional<?> optional) || optional.isEmpty()) return null;
        Object location = keyLocation.invoke(optional.get());
        return location instanceof ResourceLocation id ? id : null;
    }

    private static ResourceLocation registryLocation(Object registry, Object value,
                                                      Method registryGetResourceKey,
                                                      Method keyLocation) throws ReflectiveOperationException {
        Object keyObject = registryGetResourceKey.invoke(registry, value);
        if (!(keyObject instanceof Optional<?> optional) || optional.isEmpty()) return null;
        Object location = keyLocation.invoke(optional.get());
        return location instanceof ResourceLocation id ? id : null;
    }

    private static MutableEntry addOrigin(Map<String, MutableEntry> entries, String id, Object origin,
                                          Method originName, Method originImpact, Method originOrder,
                                          Method originIcon, String layerName) throws ReflectiveOperationException {
        MutableEntry existing = entries.get(id);
        if (existing != null) return existing;

        Object nameObject = originName.invoke(origin);
        String name = nameObject instanceof net.minecraft.network.chat.Component component
                ? component.getString() : String.valueOf(nameObject);
        String impact = String.valueOf(originImpact.invoke(origin));
        int order = ((Number) originOrder.invoke(origin)).intValue();
        String iconId = "";
        try {
            Object stackObject = originIcon.invoke(origin);
            if (stackObject instanceof ItemStack stack && !stack.isEmpty()) {
                ResourceLocation icon = ForgeRegistries.ITEMS.getKey(stack.getItem());
                if (icon != null) iconId = icon.toString();
            }
        } catch (ReflectiveOperationException | RuntimeException iconException) {
            Questbound.LOGGER.debug("Could not read icon for Origins race {}.", id, iconException);
        }

        MutableEntry created = new MutableEntry(id, name, iconId, impact, order, layerName);
        entries.put(id, created);
        return created;
    }

    private static boolean isEmptyOrigin(ResourceLocation id) {
        return "origins:empty".equals(id.toString());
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
