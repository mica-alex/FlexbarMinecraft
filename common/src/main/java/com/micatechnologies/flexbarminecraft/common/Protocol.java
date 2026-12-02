package com.micatechnologies.flexbarminecraft.common;

/**
 * Message types and names of the Flexbar link protocol. The README's "Protocol" section is the
 * human-readable reference; keep the two in step.
 *
 * <p>Bump {@link #VERSION} on any change a peer cannot ignore. Adding a field is not such a change:
 * both sides ignore fields they do not know.
 */
public final class Protocol {

    public static final int VERSION = 1;
    public static final String MOD_ID = "flexbarminecraft";

    // Message "type" values.
    public static final String HELLO = "hello";
    public static final String STATE = "state";
    public static final String ACTION = "action";
    public static final String RESULT = "result";
    public static final String GET_STATE = "get_state";
    public static final String ERROR = "error";

    // Action names ("action" field of an action message).
    /** {"command": "/time set day"}; text without a leading slash is sent as chat. */
    public static final String ACTION_CHAT = "chat";
    /** {"key": "togglePerspective" | "screenshot" | ... | "key.jump"}. */
    public static final String ACTION_KEY = "key";
    /** {"slot": 0-8}. */
    public static final String ACTION_HOTBAR = "hotbar";
    /** {"delta": -1 | 1}: moves the hotbar selection like the scroll wheel. */
    public static final String ACTION_HOTBAR_SCROLL = "hotbar_scroll";
    /** {"slot": 0-35}: 0-8 select that hotbar slot; 9-35 swap that item into the selected hotbar slot. */
    public static final String ACTION_SLOT = "slot";

    // Named keys every version implements directly (not through keybinding simulation).
    public static final String KEY_TOGGLE_PERSPECTIVE = "togglePerspective";
    public static final String KEY_SCREENSHOT = "screenshot";
    public static final String KEY_HIDE_GUI = "hideGui";
    public static final String KEY_INVENTORY = "inventory";
    public static final String KEY_CHAT = "chat";
    public static final String KEY_DROP = "drop";
    public static final String KEY_SWAP_HANDS = "swapHands";

    private Protocol() {
    }
}
