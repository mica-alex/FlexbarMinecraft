package com.micatechnologies.flexbarminecraft;

import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Flexbar Minecraft for NeoForge 1.21.1.
 *
 * <p>{@code dist = Dist.CLIENT} means NeoForge never constructs this class on a dedicated server,
 * and the mod registers no network payloads, so the client can join servers that lack it.
 */
@Mod(value = FlexbarMinecraft.MODID, dist = Dist.CLIENT)
public final class FlexbarMinecraft {

    public static final String MODID = "flexbarminecraft";
    public static final Logger LOGGER = LogUtils.getLogger();

    public FlexbarMinecraft(IEventBus modBus, ModContainer container) {
        com.micatechnologies.flexbarminecraft.client.ClientBootstrap.start(
            container.getModInfo().getVersion().toString());
    }
}
