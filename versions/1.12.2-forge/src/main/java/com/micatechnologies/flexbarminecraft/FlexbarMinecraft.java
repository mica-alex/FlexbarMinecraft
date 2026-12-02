package com.micatechnologies.flexbarminecraft;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Flexbar Minecraft for Forge 1.12.2.
 *
 * <p>Client only. {@code clientSideOnly} makes Forge skip the mod on a dedicated server, and
 * {@code acceptableRemoteVersions = "*"} lets the client join servers that do not have it. The
 * side check in {@link #preInit} is a second guard: the client classes are only touched on a
 * client.
 */
@Mod(modid = Tags.MODID, name = Tags.MODNAME, version = Tags.VERSION, clientSideOnly = true,
    acceptableRemoteVersions = "*", acceptedMinecraftVersions = "[1.12.2]")
public class FlexbarMinecraft {

    public static final Logger LOGGER = LogManager.getLogger(Tags.MODID);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        if (event.getSide().isClient()) {
            com.micatechnologies.flexbarminecraft.client.ClientBootstrap.start(event.getModConfigurationDirectory());
        } else {
            LOGGER.info("Flexbar Minecraft is client-only; doing nothing on this server");
        }
    }
}
