package com.micatechnologies.flexbarminecraft.client;

import com.micatechnologies.flexbarminecraft.FlexbarMinecraft;
import com.micatechnologies.flexbarminecraft.common.FlexbarLink;
import com.micatechnologies.flexbarminecraft.common.LinkLogger;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.loading.FMLPaths;

/** Starts the link and drives it from the client tick. Client only. */
public final class ClientBootstrap {

    private ClientBootstrap() {
    }

    public static void start(String modVersion) {
        LinkLogger log = new LinkLogger() {
            @Override
            public void info(String message) {
                FlexbarMinecraft.LOGGER.info(message);
            }

            @Override
            public void warn(String message, Throwable error) {
                FlexbarMinecraft.LOGGER.warn(message, error);
            }
        };
        final ClientGameAdapter adapter = new ClientGameAdapter();
        final FlexbarLink link = FlexbarLink.startFromConfig(adapter, FMLPaths.CONFIGDIR.get().toFile(), log, modVersion);
        if (link == null) {
            return;
        }
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) {
                adapter.tick();
                link.onClientTick();
            }
        });
    }
}
