package com.sdich234.questbound;

import com.mojang.logging.LogUtils;
import com.sdich234.questbound.network.QuestNetwork;
import com.sdich234.questbound.quest.QuestReloadListener;
import com.sdich234.questbound.quest.QuestEvents;
import com.sdich234.questbound.shop.ShopNetwork;
import com.sdich234.questbound.origins.RaceNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.lang.reflect.Method;
import java.util.function.Consumer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(Questbound.MOD_ID)
public final class Questbound {
    public static final String MOD_ID = "questbound";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Questbound() {
        FMLJavaModLoadingContext.get().getModEventBus()
                .addListener(this::commonSetup);

        MinecraftForge.EVENT_BUS.register(this);
        LOGGER.info("Questbound is initializing.");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            QuestNetwork.register();
            ShopNetwork.register();
            RaceNetwork.register();
            registerOptionalSpellCastListener();
        });
        LOGGER.info("Questbound common setup complete.");
    }

    private void registerOptionalSpellCastListener() {
        try {
            Class<?> eventType = Class.forName("io.redspace.ironsspellbooks.api.events.SpellOnCastEvent");
            Method addListener = MinecraftForge.EVENT_BUS.getClass().getMethod(
                    "addListener", EventPriority.class, boolean.class, Class.class, Consumer.class);
            Consumer<Object> listener = QuestEvents::onOptionalSpellCast;
            addListener.invoke(MinecraftForge.EVENT_BUS, EventPriority.NORMAL, false, eventType, listener);
            LOGGER.info("Questbound registered Iron's Spells spell-cast tracking.");
        } catch (ClassNotFoundException ignored) {
            LOGGER.debug("Iron's Spells 'n Spellbooks is not installed; spell-cast quests will remain inactive.");
        } catch (ReflectiveOperationException exception) {
            LOGGER.warn("Could not register optional Iron's Spells spell-cast tracking.", exception);
        }
    }

    @SubscribeEvent
    public void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new QuestReloadListener());
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
