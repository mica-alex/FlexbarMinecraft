package com.micatechnologies.flexbarminecraft.common;

/**
 * Runs the Flexbar link with a fake game, so the plugin can be developed and tested without
 * Minecraft. Not shipped in any mod jar.
 *
 * <pre>
 *   javac -d build/dev src/main/java/.../common/*.java src/test/java/.../common/DevServer.java
 *   java -cp build/dev com.micatechnologies.flexbarminecraft.common.DevServer [port]
 * </pre>
 *
 * The fake player's health, air and position change over time, and every action is applied to the
 * fake state and printed.
 */
public final class DevServer {

    private DevServer() {
    }

    public static void main(String[] args) throws Exception {
        final FlexbarConfig cfg = new FlexbarConfig();
        if (args.length > 0) {
            cfg.port = Integer.parseInt(args[0]);
        }
        final FakeGame game = new FakeGame();
        FlexbarLink link = new FlexbarLink(game, cfg, LinkLogger.STDERR, "dev");
        if (!link.start()) {
            System.exit(1);
        }
        System.err.println("[flexbar] dev server on port " + link.getPort() + "; Ctrl+C to stop");
        // Stand in for the 20 Hz client tick.
        while (true) {
            game.tick++;
            link.onClientTick();
            Thread.sleep(50);
        }
    }

    static final class FakeGame implements GameAdapter {
        int tick;
        int selected;
        boolean thirdPerson;
        final GameState.Item[] slots = new GameState.Item[GameState.INVENTORY_SLOTS];

        FakeGame() {
            slots[0] = new GameState.Item("minecraft:diamond_sword", "Diamond Sword", 1, 120, 1561);
            slots[1] = new GameState.Item("minecraft:bread", "Bread", 12, 0, 0);
            slots[2] = new GameState.Item("minecraft:torch", "Torch", 64, 0, 0);
            slots[9] = new GameState.Item("minecraft:cobblestone", "Cobblestone", 48, 0, 0);
            slots[20] = new GameState.Item("minecraft:ender_pearl", "Ender Pearl", 3, 0, 0);
        }

        @Override
        public String minecraftVersion() {
            return "dev";
        }

        @Override
        public String loader() {
            return "none";
        }

        @Override
        public boolean isInWorld() {
            return true;
        }

        @Override
        public GameState snapshot() {
            GameState s = new GameState();
            s.inWorld = true;
            GameState.Player p = new GameState.Player();
            p.name = "Dev";
            p.health = 10 + (tick / 20) % 11;
            p.maxHealth = 20;
            p.absorption = 0;
            p.food = 17;
            p.saturation = 3.5f;
            p.armor = 12;
            p.xpLevel = 7;
            p.xpProgress = ((tick / 4) % 100) / 100f;
            p.air = 300 - (tick / 2) % 301;
            p.maxAir = 300;
            p.gameMode = "survival";
            s.player = p;
            GameState.World w = new GameState.World();
            w.x = 100.5 + (tick / 20);
            w.y = 64;
            w.z = -20.25;
            w.yaw = (tick * 2) % 360;
            w.pitch = 10;
            w.biome = "minecraft:plains";
            w.dimension = "minecraft:overworld";
            w.timeOfDay = (tick * 10L) % 24000;
            w.day = 3;
            w.raining = (tick / 400) % 2 == 1;
            s.world = w;
            GameState.Inventory inv = new GameState.Inventory();
            inv.selected = selected;
            System.arraycopy(slots, 0, inv.slots, 0, slots.length);
            s.inventory = inv;
            return s;
        }

        @Override
        public String sendChat(String text) {
            System.err.println("[fake] chat: " + text);
            return null;
        }

        @Override
        public String pressKey(String key) {
            System.err.println("[fake] key: " + key);
            if (Protocol.KEY_TOGGLE_PERSPECTIVE.equals(key)) {
                thirdPerson = !thirdPerson;
            }
            return null;
        }

        @Override
        public String selectHotbar(int slot) {
            selected = slot;
            return null;
        }

        @Override
        public String swapIntoHotbar(int inventorySlot) {
            GameState.Item t = slots[selected];
            slots[selected] = slots[inventorySlot];
            slots[inventorySlot] = t;
            return null;
        }

        @Override
        public int selectedHotbarSlot() {
            return selected;
        }
    }
}
