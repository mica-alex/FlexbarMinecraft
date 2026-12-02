package com.micatechnologies.flexbarminecraft;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ExtensionPoint;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.network.FMLNetworkConstants;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Flexbar Minecraft for Forge 1.16.5.
 *
 * <p>Client only: on a dedicated server the constructor does nothing beyond the display test,
 * which tells Forge the mod does not need to be on the other side, so the client can join servers
 * that lack it.
 */
@Mod(FlexbarMinecraft.MODID)
public final class FlexbarMinecraft {

    public static final String MODID = "flexbarminecraft";
    public static final Logger LOGGER = LogManager.getLogger(MODID);

    public FlexbarMinecraft() {
        ModLoadingContext.get().registerExtensionPoint(ExtensionPoint.DISPLAYTEST,
            () -> Pair.of(() -> FMLNetworkConstants.IGNORESERVERONLY, (remote, isServer) -> true));
        if (FMLEnvironment.dist == Dist.CLIENT) {
            String version = ModList.get().getModContainerById(MODID)
                .map(c -> c.getModInfo().getVersion().toString()).orElse("unknown");
            com.micatechnologies.flexbarminecraft.client.ClientBootstrap.start(version);
        } else {
            LOGGER.info("Flexbar Minecraft is client-only; doing nothing on this server");
        }
    }
}
