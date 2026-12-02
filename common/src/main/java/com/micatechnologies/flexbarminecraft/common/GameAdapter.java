package com.micatechnologies.flexbarminecraft.common;

/**
 * What each Minecraft version provides to the link. One implementation per {@code versions/<mc>/}.
 *
 * <p>Every method is called on the game's client thread only: {@link FlexbarLink} queues actions
 * that arrive on socket threads and runs them from {@link FlexbarLink#onClientTick()}, which each
 * version calls from its client tick event.
 *
 * <p>Action methods return null on success or a short human-readable error. They are only called
 * while {@link #isInWorld()} is true, with arguments already range-checked.
 */
public interface GameAdapter {

    /** Minecraft version string, such as "1.12.2". */
    String minecraftVersion();

    /** Mod loader name, such as "forge" or "neoforge". */
    String loader();

    boolean isInWorld();

    /** Fills a snapshot. Must not throw for ordinary states; leave unknown fields at their defaults. */
    GameState snapshot();

    /**
     * Runs a chat command ({@code text} starts with "/") or sends a chat message, the way the chat
     * box would: client-side commands first, then the server.
     */
    String sendChat(String text);

    /**
     * Presses a key. {@code key} is one of the {@link Protocol} named keys, or a keybinding
     * description id such as "key.jump" which the version presses on a best-effort basis.
     */
    String pressKey(String key);

    /** Selects hotbar slot 0-8. */
    String selectHotbar(int slot);

    /** Swaps main-inventory slot 9-35 with the selected hotbar slot. */
    String swapIntoHotbar(int inventorySlot);

    /** The selected hotbar slot, 0-8. */
    int selectedHotbarSlot();
}
