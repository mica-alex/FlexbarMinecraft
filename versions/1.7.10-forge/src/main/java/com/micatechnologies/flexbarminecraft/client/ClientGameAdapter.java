package com.micatechnologies.flexbarminecraft.client;

import com.micatechnologies.flexbarminecraft.FlexbarMinecraft;
import com.micatechnologies.flexbarminecraft.common.GameAdapter;
import com.micatechnologies.flexbarminecraft.common.GameState;
import com.micatechnologies.flexbarminecraft.common.Protocol;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.client.ClientCommandHandler;

/** {@link GameAdapter} for Minecraft 1.7.10. Client thread only. */
@SideOnly(Side.CLIENT)
final class ClientGameAdapter implements GameAdapter {

    // KeyBinding keeps its press state in private fields with no setters. Looked up by MCP name
    // (dev) and SRG name (release jar).
    private static final Field PRESSED = field("pressed", "field_74513_e");
    private static final Field PRESS_TIME = field("pressTime", "field_151474_i");

    /** Bindings pressed last tick, released on the next one so they do not stay held. */
    private final List<KeyBinding> toRelease = new ArrayList<KeyBinding>();

    private static Field field(String... names) {
        for (String name : names) {
            try {
                Field f = KeyBinding.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                // Try the other name.
            } catch (RuntimeException e) {
                // Try the other name.
            }
        }
        FlexbarMinecraft.LOGGER.warn("Cannot find KeyBinding.{}; keybinding presses are unavailable", names[0]);
        return null;
    }

    void tick() {
        for (KeyBinding b : toRelease) {
            try {
                if (PRESSED != null) {
                    PRESSED.setBoolean(b, false);
                }
            } catch (IllegalAccessException ignored) {
                // Logged once at lookup.
            }
        }
        toRelease.clear();
    }

    @Override
    public String minecraftVersion() {
        return "1.7.10";
    }

    @Override
    public String loader() {
        return "forge";
    }

    @Override
    public boolean isInWorld() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.thePlayer != null && mc.theWorld != null;
    }

    @Override
    public GameState snapshot() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityClientPlayerMP p = mc.thePlayer;
        WorldClient w = mc.theWorld;
        GameState s = new GameState();
        s.inWorld = true;
        s.screenOpen = mc.currentScreen != null;

        GameState.Player pl = new GameState.Player();
        pl.name = p.getCommandSenderName();
        pl.health = p.getHealth();
        pl.maxHealth = p.getMaxHealth();
        pl.absorption = p.getAbsorptionAmount();
        pl.food = p.getFoodStats().getFoodLevel();
        pl.saturation = p.getFoodStats().getSaturationLevel();
        pl.armor = p.getTotalArmorValue();
        pl.xpLevel = p.experienceLevel;
        pl.xpProgress = p.experience;
        pl.air = Math.max(0, p.getAir());
        pl.maxAir = 300;
        // PlayerControllerMP keeps the game type private in 1.7.10; creative is all it exposes.
        pl.gameMode = mc.playerController != null && mc.playerController.isInCreativeMode() ? "creative" : "survival";
        s.player = pl;

        GameState.World wd = new GameState.World();
        wd.x = p.posX;
        // posY of the client player in 1.7.10 is at eye level; subtract the offset for the feet.
        wd.y = p.posY - p.yOffset;
        wd.z = p.posZ;
        wd.yaw = p.rotationYaw;
        wd.pitch = p.rotationPitch;
        BiomeGenBase biome = w.getBiomeGenForCoords(MathHelper.floor_double(p.posX), MathHelper.floor_double(p.posZ));
        wd.biome = biome != null ? biome.biomeName : null;
        wd.dimension = w.provider.getDimensionName();
        long time = w.getWorldTime();
        wd.timeOfDay = ((time % 24000L) + 24000L) % 24000L;
        wd.day = Math.max(0L, time / 24000L);
        wd.raining = w.isRaining();
        wd.thundering = w.isThundering();
        s.world = wd;

        GameState.Inventory inv = new GameState.Inventory();
        inv.selected = p.inventory.currentItem;
        for (int i = 0; i < GameState.INVENTORY_SLOTS && i < p.inventory.mainInventory.length; i++) {
            inv.slots[i] = item(p.inventory.mainInventory[i]);
        }
        s.inventory = inv;
        return s;
    }

    private static GameState.Item item(ItemStack st) {
        if (st == null || st.getItem() == null) {
            return null;
        }
        String id = Item.itemRegistry.getNameForObject(st.getItem());
        boolean damageable = st.isItemStackDamageable();
        return new GameState.Item(id != null ? id : "unknown", st.getDisplayName(), st.stackSize,
            damageable ? st.getItemDamage() : 0, damageable ? st.getMaxDamage() : 0);
    }

    @Override
    public String sendChat(String text) {
        Minecraft mc = Minecraft.getMinecraft();
        // As GuiChat does: history, then client-side commands, then the server.
        mc.ingameGUI.getChatGUI().addToSentMessages(text);
        if (ClientCommandHandler.instance.executeCommand(mc.thePlayer, text) != 0) {
            return null;
        }
        mc.thePlayer.sendChatMessage(text);
        return null;
    }

    @Override
    public String pressKey(String key) {
        Minecraft mc = Minecraft.getMinecraft();
        if (Protocol.KEY_TOGGLE_PERSPECTIVE.equals(key)) {
            mc.gameSettings.thirdPersonView = (mc.gameSettings.thirdPersonView + 1) % 3;
            return null;
        }
        if (Protocol.KEY_SCREENSHOT.equals(key)) {
            // F2 is read straight from the keyboard, not through its binding, so call it directly.
            mc.ingameGUI.getChatGUI().printChatMessage(ScreenShotHelper.saveScreenshot(mc.mcDataDir,
                mc.displayWidth, mc.displayHeight, mc.getFramebuffer()));
            return null;
        }
        if (Protocol.KEY_HIDE_GUI.equals(key)) {
            mc.gameSettings.hideGUI = !mc.gameSettings.hideGUI;
            return null;
        }
        if (Protocol.KEY_SWAP_HANDS.equals(key)) {
            return "unsupported";
        }
        String id = key;
        if (Protocol.KEY_INVENTORY.equals(key)) {
            id = mc.gameSettings.keyBindInventory.getKeyDescription();
        } else if (Protocol.KEY_CHAT.equals(key)) {
            id = mc.gameSettings.keyBindChat.getKeyDescription();
        } else if (Protocol.KEY_DROP.equals(key)) {
            id = mc.gameSettings.keyBindDrop.getKeyDescription();
        }
        if (PRESSED == null || PRESS_TIME == null) {
            return "keybinds_unavailable";
        }
        for (KeyBinding b : mc.gameSettings.keyBindings) {
            if (b.getKeyDescription().equals(id)) {
                try {
                    PRESSED.setBoolean(b, true);
                    PRESS_TIME.setInt(b, PRESS_TIME.getInt(b) + 1);
                } catch (IllegalAccessException e) {
                    return "keybinds_unavailable";
                }
                toRelease.add(b);
                return null;
            }
        }
        return "unknown_key";
    }

    @Override
    public String selectHotbar(int slot) {
        // PlayerControllerMP.syncCurrentPlayItem sends the held-item packet on the next tick.
        Minecraft.getMinecraft().thePlayer.inventory.currentItem = slot;
        return null;
    }

    @Override
    public String swapIntoHotbar(int inventorySlot) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityClientPlayerMP p = mc.thePlayer;
        if (p.openContainer != p.inventoryContainer) {
            return "container_open";
        }
        // ContainerPlayer numbers main-inventory slots 9-35 the same as InventoryPlayer. Click mode
        // 2 with button n swaps the slot with hotbar slot n, as pressing 1-9 over it would.
        mc.playerController.windowClick(p.inventoryContainer.windowId, inventorySlot, p.inventory.currentItem, 2, p);
        return null;
    }

    @Override
    public int selectedHotbarSlot() {
        return Minecraft.getMinecraft().thePlayer.inventory.currentItem;
    }
}
