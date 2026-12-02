package com.micatechnologies.flexbarminecraft.client;

import com.micatechnologies.flexbarminecraft.FlexbarMinecraft;
import com.micatechnologies.flexbarminecraft.Tags;
import com.micatechnologies.flexbarminecraft.common.FlexbarLink;
import com.micatechnologies.flexbarminecraft.common.LinkLogger;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.io.File;

/** Starts the link and drives it from the client tick. Client only. */
@SideOnly(Side.CLIENT)
public final class ClientBootstrap {

    private final ClientGameAdapter adapter;
    private final FlexbarLink link;

    private ClientBootstrap(ClientGameAdapter adapter, FlexbarLink link) {
        this.adapter = adapter;
        this.link = link;
    }

    public static void start(File configDir) {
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
        ClientGameAdapter adapter = new ClientGameAdapter();
        FlexbarLink link = FlexbarLink.startFromConfig(adapter, configDir, log, Tags.VERSION);
        if (link != null) {
            // In 1.7.10 tick events go to the FML bus, not MinecraftForge.EVENT_BUS.
            FMLCommonHandler.instance().bus().register(new ClientBootstrap(adapter, link));
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            adapter.tick();
            link.onClientTick();
        }
    }
}
