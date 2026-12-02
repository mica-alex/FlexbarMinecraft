package com.micatechnologies.flexbarminecraft.client;

import com.micatechnologies.flexbarminecraft.common.GameAdapter;
import com.micatechnologies.flexbarminecraft.common.GameState;
import com.micatechnologies.flexbarminecraft.common.Protocol;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.settings.PointOfView;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.entity.player.ClientPlayerEntity;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.ResourceLocation;
import net.minecraft.inventory.container.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.world.biome.Biome;

/** {@link GameAdapter} for Minecraft 1.16.5 (Forge, MCP class names, official member names). Client thread only. */
final class ClientGameAdapter implements GameAdapter {

    /** Mappings pressed last tick, released on the next one so they do not stay held. */
    private final List<KeyBinding> toRelease = new ArrayList<>();

    void tick() {
        for (KeyBinding k : toRelease) {
            k.setDown(false);
        }
        toRelease.clear();
    }

    @Override
    public String minecraftVersion() {
        return "1.16.5";
    }

    @Override
    public String loader() {
        return "forge";
    }

    @Override
    public boolean isInWorld() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.level != null;
    }

    @Override
    public GameState snapshot() {
        Minecraft mc = Minecraft.getInstance();
        ClientPlayerEntity p = mc.player;
        ClientWorld w = mc.level;
        GameState s = new GameState();
        s.inWorld = true;
        s.screenOpen = mc.screen != null;

        GameState.Player pl = new GameState.Player();
        pl.name = p.getName().getString();
        pl.health = p.getHealth();
        pl.maxHealth = p.getMaxHealth();
        pl.absorption = p.getAbsorptionAmount();
        pl.food = p.getFoodData().getFoodLevel();
        pl.saturation = p.getFoodData().getSaturationLevel();
        pl.armor = p.getArmorValue();
        pl.xpLevel = p.experienceLevel;
        pl.xpProgress = p.experienceProgress;
        pl.air = Math.max(0, p.getAirSupply());
        pl.maxAir = p.getMaxAirSupply();
        if (mc.gameMode != null && mc.gameMode.getPlayerMode() != null) {
            pl.gameMode = mc.gameMode.getPlayerMode().getName();
        }
        s.player = pl;

        GameState.World wd = new GameState.World();
        wd.x = p.getX();
        wd.y = p.getY();
        wd.z = p.getZ();
        wd.yaw = p.yRot;
        wd.pitch = p.xRot;
        Biome biome = w.getBiome(p.blockPosition());
        ResourceLocation biomeId = w.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY).getKey(biome);
        wd.biome = biomeId != null ? biomeId.toString() : null;
        wd.dimension = w.dimension().location().toString();
        long time = w.getDayTime();
        wd.timeOfDay = Math.floorMod(time, 24000L);
        wd.day = Math.max(0L, time / 24000L);
        wd.raining = w.isRaining();
        wd.thundering = w.isThundering();
        s.world = wd;

        GameState.Inventory inv = new GameState.Inventory();
        inv.selected = p.inventory.selected;
        for (int i = 0; i < GameState.INVENTORY_SLOTS && i < p.inventory.items.size(); i++) {
            inv.slots[i] = item(p.inventory.items.get(i));
        }
        inv.offhand = item(p.inventory.offhand.get(0));
        s.inventory = inv;
        return s;
    }

    private static GameState.Item item(ItemStack st) {
        if (st == null || st.isEmpty()) {
            return null;
        }
        ResourceLocation id = Registry.ITEM.getKey(st.getItem());
        boolean damageable = st.isDamageableItem();
        return new GameState.Item(id.toString(), st.getHoverName().getString(), st.getCount(),
            damageable ? st.getDamageValue() : 0, damageable ? st.getMaxDamage() : 0);
    }

    @Override
    public String sendChat(String text) {
        Minecraft mc = Minecraft.getInstance();
        mc.gui.getChat().addRecentChat(text);
        // 1.16.5 sends commands and chat the same way; the server tells them apart by the slash.
        mc.player.chat(text);
        return null;
    }

    @Override
    public String pressKey(String key) {
        Minecraft mc = Minecraft.getInstance();
        if (Protocol.KEY_TOGGLE_PERSPECTIVE.equals(key)) {
            // What Minecraft.handleKeybinds does for the perspective key.
            PointOfView before = mc.options.getCameraType();
            mc.options.setCameraType(before.cycle());
            if (before.isFirstPerson() != mc.options.getCameraType().isFirstPerson()) {
                mc.gameRenderer.checkEntityPostEffect(mc.options.getCameraType().isFirstPerson() ? mc.getCameraEntity() : null);
            }
            mc.levelRenderer.needsUpdate();
            return null;
        }
        if (Protocol.KEY_SCREENSHOT.equals(key)) {
            // F2 is handled by KeyboardHandler directly, not through its mapping.
            ScreenShotHelper.grab(mc.gameDirectory, mc.getWindow().getWidth(), mc.getWindow().getHeight(),
                mc.getMainRenderTarget(), msg -> mc.execute(() -> mc.gui.getChat().addMessage(msg)));
            return null;
        }
        if (Protocol.KEY_HIDE_GUI.equals(key)) {
            mc.options.hideGui = !mc.options.hideGui;
            return null;
        }
        String id = key;
        if (Protocol.KEY_INVENTORY.equals(key)) {
            id = mc.options.keyInventory.getName();
        } else if (Protocol.KEY_CHAT.equals(key)) {
            id = mc.options.keyChat.getName();
        } else if (Protocol.KEY_DROP.equals(key)) {
            id = mc.options.keyDrop.getName();
        } else if (Protocol.KEY_SWAP_HANDS.equals(key)) {
            id = mc.options.keySwapOffhand.getName();
        }
        for (KeyBinding k : mc.options.keyMappings) {
            if (k.getName().equals(id)) {
                // Best effort: click() finds the mapping through the key it is bound to, so an
                // unbound mapping, or one sharing its key with another context, may not fire.
                KeyBinding.click(k.getKey());
                k.setDown(true);
                toRelease.add(k);
                return null;
            }
        }
        return "unknown_key";
    }

    @Override
    public String selectHotbar(int slot) {
        // MultiPlayerGameMode.tick sends the carried-item packet when the selection changes.
        Minecraft.getInstance().player.inventory.selected = slot;
        return null;
    }

    @Override
    public String swapIntoHotbar(int inventorySlot) {
        Minecraft mc = Minecraft.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p.containerMenu != p.inventoryMenu) {
            return "container_open";
        }
        // InventoryMenu numbers main-inventory slots 9-35 the same as Inventory, and a SWAP click
        // with button n exchanges the slot with hotbar slot n, as pressing 1-9 over it would.
        mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, inventorySlot,
            p.inventory.selected, ClickType.SWAP, p);
        return null;
    }

    @Override
    public int selectedHotbarSlot() {
        return Minecraft.getInstance().player.inventory.selected;
    }
}
