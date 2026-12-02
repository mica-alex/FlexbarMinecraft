package com.micatechnologies.flexbarminecraft;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Flexbar Minecraft for Forge 1.7.10.
 *
 * <p>Client only. 1.7.10 has no {@code clientSideOnly} flag, so the side check in {@link #preInit}
 * is what keeps a dedicated server from touching client classes, and
 * {@code acceptableRemoteVersions = "*"} lets the client join servers that lack the mod.
 */
@Mod(modid = FlexbarMinecraft.MODID, name = "Flexbar Minecraft", version = Tags.VERSION,
    acceptableRemoteVersions = "*", acceptedMinecraftVersions = "[1.7.10]")
public class FlexbarMinecraft {

    public static final String MODID = "flexbarminecraft";
    public static final Logger LOGGER = LogManager.getLogger(MODID);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        if (event.getSide().isClient()) {
            com.micatechnologies.flexbarminecraft.client.ClientBootstrap.start(event.getModConfigurationDirectory());
        } else {
            LOGGER.info("Flexbar Minecraft is client-only; doing nothing on this server");
        }
    }
}
