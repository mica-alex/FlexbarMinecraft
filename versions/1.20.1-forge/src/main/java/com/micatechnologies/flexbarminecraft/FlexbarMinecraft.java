package com.micatechnologies.flexbarminecraft;

import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

/**
 * Flexbar Minecraft for Forge 1.20.1.
 *
 * <p>Client only: on a dedicated server the constructor does nothing, and {@code displayTest =
 * IGNORE_ALL_VERSION} in mods.toml lets the client join servers that lack the mod.
 */
@net.minecraftforge.fml.common.Mod(FlexbarMinecraft.MODID)
public final class FlexbarMinecraft {

    public static final String MODID = "flexbarminecraft";
    public static final Logger LOGGER = LogUtils.getLogger();

    public FlexbarMinecraft() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            String version = ModList.get().getModContainerById(MODID)
                .map(c -> c.getModInfo().getVersion().toString()).orElse("unknown");
            com.micatechnologies.flexbarminecraft.client.ClientBootstrap.start(version);
        } else {
            LOGGER.info("Flexbar Minecraft is client-only; doing nothing on this server");
        }
    }
}
