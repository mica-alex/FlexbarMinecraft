package com.micatechnologies.flexbarminecraft.client;

import com.micatechnologies.flexbarminecraft.FlexbarMinecraft;
import com.micatechnologies.flexbarminecraft.common.GameAdapter;
import com.micatechnologies.flexbarminecraft.common.GameState;
import com.micatechnologies.flexbarminecraft.common.Protocol;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** {@link GameAdapter} for Minecraft 1.12.2. Client thread only. */
@SideOnly(Side.CLIENT)
final class ClientGameAdapter implements GameAdapter {

    // KeyBinding keeps its press state in private fields with no setters. Looked up by MCP name
    // (dev) and SRG name (release jar), as MCMCP's KeyBindingPress does.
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
            } catch (NoSuchFieldException | RuntimeException ignored) {
                // Try the other name.
            }
        }
        FlexbarMinecraft.LOGGER.warn("Cannot find KeyBinding.{}; keybinding presses are unavailable", names[0]);
        return null;
    }

    /** Called every client tick before the link runs actions. */
    void tick() {
        for (KeyBinding b : toRelease) {
            setPressed(b, false);
        }
        toRelease.clear();
    }

    @Override
    public String minecraftVersion() {
        return "1.12.2";
    }

    @Override
    public String loader() {
        return "forge";
    }

    @Override
    public boolean isInWorld() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.player != null && mc.world != null;
    }

    @Override
    public GameState snapshot() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.player;
        WorldClient w = mc.world;
        GameState s = new GameState();
        s.inWorld = true;
        s.screenOpen = mc.currentScreen != null;

        GameState.Player pl = new GameState.Player();
        pl.name = p.getName();
        pl.health = p.getHealth();
        pl.maxHealth = p.getMaxHealth();
        pl.absorption = p.getAbsorptionAmount();
        pl.food = p.getFoodStats().getFoodLevel();
        pl.saturation = p.getFoodStats().getSaturationLevel();
        pl.armor = p.getTotalArmorValue();
        pl.xpLevel = p.experienceLevel;
        pl.xpProgress = p.experience;
        pl.air = p.getAir();
        pl.maxAir = 300;
        if (mc.playerController != null && mc.playerController.getCurrentGameType() != null) {
            pl.gameMode = mc.playerController.getCurrentGameType().getName();
        }
        s.player = pl;

        GameState.World wd = new GameState.World();
        wd.x = p.posX;
        wd.y = p.posY;
        wd.z = p.posZ;
        wd.yaw = p.rotationYaw;
        wd.pitch = p.rotationPitch;
        BlockPos pos = new BlockPos(p);
        Biome biome = w.getBiome(pos);
        ResourceLocation biomeId = Biome.REGISTRY.getNameForObject(biome);
        wd.biome = biomeId != null ? biomeId.toString() : biome.getBiomeName();
        wd.dimension = w.provider.getDimensionType().getName();
        long time = w.getWorldTime();
        wd.timeOfDay = Math.floorMod(time, 24000L);
        wd.day = Math.max(0L, time / 24000L);
        wd.raining = w.isRaining();
        wd.thundering = w.isThundering();
        s.world = wd;

        GameState.Inventory inv = new GameState.Inventory();
        inv.selected = p.inventory.currentItem;
        for (int i = 0; i < GameState.INVENTORY_SLOTS && i < p.inventory.mainInventory.size(); i++) {
            inv.slots[i] = item(p.inventory.mainInventory.get(i));
        }
        inv.offhand = item(p.inventory.offHandInventory.get(0));
        s.inventory = inv;
        return s;
    }

    private static GameState.Item item(ItemStack st) {
        if (st == null || st.isEmpty()) {
            return null;
        }
        ResourceLocation id = st.getItem().getRegistryName();
        boolean damageable = st.isItemStackDamageable();
        return new GameState.Item(id != null ? id.toString() : "unknown", st.getDisplayName(), st.getCount(),
            damageable ? st.getItemDamage() : 0, damageable ? st.getMaxDamage() : 0);
    }

    @Override
    public String sendChat(String text) {
        Minecraft mc = Minecraft.getMinecraft();
        // Mirrors GuiScreen.sendChatMessage: the Forge event lets mods rewrite or cancel the
        // message, and the client command handler is the only place client-side commands run.
        String out = ForgeEventFactory.onClientSendMessage(text);
        if (out == null || out.isEmpty()) {
            return "cancelled";
        }
        mc.ingameGUI.getChatGUI().addToSentMessages(out);
        if (ClientCommandHandler.instance.executeCommand(mc.player, out) != 0) {
            return null;
        }
        mc.player.sendChatMessage(out);
        return null;
    }

    @Override
    public String pressKey(String key) {
        Minecraft mc = Minecraft.getMinecraft();
        if (Protocol.KEY_TOGGLE_PERSPECTIVE.equals(key)) {
            // What Minecraft.processKeyBinds does for the perspective key.
            mc.gameSettings.thirdPersonView = (mc.gameSettings.thirdPersonView + 1) % 3;
            if (mc.gameSettings.thirdPersonView == 0) {
                mc.entityRenderer.loadEntityShader(mc.getRenderViewEntity());
            } else if (mc.gameSettings.thirdPersonView == 1) {
                mc.entityRenderer.loadEntityShader(null);
            }
            mc.renderGlobal.setDisplayListEntitiesDirty();
            return null;
        }
        if (Protocol.KEY_SCREENSHOT.equals(key)) {
            // F2 is read straight from the keyboard, not through its binding, so call it directly.
            ITextComponent msg = ScreenShotHelper.saveScreenshot(mc.gameDir, mc.displayWidth, mc.displayHeight,
                mc.getFramebuffer());
            mc.ingameGUI.getChatGUI().printChatMessage(msg);
            return null;
        }
        if (Protocol.KEY_HIDE_GUI.equals(key)) {
            mc.gameSettings.hideGUI = !mc.gameSettings.hideGUI;
            return null;
        }
        String id = key;
        if (Protocol.KEY_INVENTORY.equals(key)) {
            id = mc.gameSettings.keyBindInventory.getKeyDescription();
        } else if (Protocol.KEY_CHAT.equals(key)) {
            id = mc.gameSettings.keyBindChat.getKeyDescription();
        } else if (Protocol.KEY_DROP.equals(key)) {
            id = mc.gameSettings.keyBindDrop.getKeyDescription();
        } else if (Protocol.KEY_SWAP_HANDS.equals(key)) {
            id = mc.gameSettings.keyBindSwapHands.getKeyDescription();
        }
        return pressBinding(id);
    }

    /** Presses a binding by its description id, as if its key went down for one tick. */
    private String pressBinding(String id) {
        if (PRESSED == null || PRESS_TIME == null) {
            return "keybinds_unavailable";
        }
        KeyBinding found = null;
        for (KeyBinding b : Minecraft.getMinecraft().gameSettings.keyBindings) {
            if (b.getKeyDescription().equals(id)) {
                found = b;
                break;
            }
        }
        if (found == null) {
            return "unknown_key";
        }
        try {
            PRESSED.setBoolean(found, true);
            PRESS_TIME.setInt(found, PRESS_TIME.getInt(found) + 1);
        } catch (IllegalAccessException e) {
            return "keybinds_unavailable";
        }
        toRelease.add(found);
        return null;
    }

    private static void setPressed(KeyBinding b, boolean pressed) {
        try {
            if (PRESSED != null) {
                PRESSED.setBoolean(b, pressed);
            }
        } catch (IllegalAccessException ignored) {
            // Logged once at lookup.
        }
    }

    @Override
    public String selectHotbar(int slot) {
        // PlayerControllerMP.syncCurrentPlayItem sends the held-item packet on the next tick.
        Minecraft.getMinecraft().player.inventory.currentItem = slot;
        return null;
    }

    @Override
    public String swapIntoHotbar(int inventorySlot) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.player;
        if (p.openContainer != p.inventoryContainer) {
            return "container_open";
        }
        // ContainerPlayer numbers main-inventory slots 9-35 the same as InventoryPlayer, and a SWAP
        // click with button n exchanges the slot with hotbar slot n, as pressing 1-9 over it would.
        mc.playerController.windowClick(p.inventoryContainer.windowId, inventorySlot, p.inventory.currentItem,
            ClickType.SWAP, p);
        return null;
    }

    @Override
    public int selectedHotbarSlot() {
        return Minecraft.getMinecraft().player.inventory.currentItem;
    }
}
