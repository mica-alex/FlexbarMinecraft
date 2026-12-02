package com.micatechnologies.flexbarminecraft.common;

/**
 * One snapshot of what the Flexbar shows, filled in by a version's {@link GameAdapter} on the
 * client thread and serialised by {@link FlexbarLink}.
 *
 * <p>When {@link #inWorld} is false the player, world and inventory sections are left null.
 * Fields a version cannot provide keep their "unknown" values (NaN, -1, null) and serialise as
 * {@code null}.
 */
public final class GameState implements Json.JsonWritable {

    /** Number of main inventory slots: 0-8 are the hotbar, 9-35 the three rows above it. */
    public static final int INVENTORY_SLOTS = 36;
    public static final int HOTBAR_SLOTS = 9;

    public boolean inWorld;
    /** True while a screen (inventory, chat, pause menu...) is open over the world. */
    public boolean screenOpen;
    public Player player;
    public World world;
    public Inventory inventory;

    public static final class Player implements Json.JsonWritable {
        public String name;
        public float health = Float.NaN;
        public float maxHealth = Float.NaN;
        public float absorption = Float.NaN;
        public int food = -1;
        public float saturation = Float.NaN;
        public int armor = -1;
        public int xpLevel = -1;
        /** Progress to the next level, 0-1. */
        public float xpProgress = Float.NaN;
        public int air = -1;
        public int maxAir = -1;
        public String gameMode;

        @Override
        public void writeJson(StringBuilder out) {
            Json.obj()
                .put("name", name)
                .put("health", round1(health))
                .put("maxHealth", round1(maxHealth))
                .put("absorption", round1(absorption))
                .put("food", intOrNull(food))
                .put("saturation", round1(saturation))
                .put("armor", intOrNull(armor))
                .put("xpLevel", intOrNull(xpLevel))
                .put("xpProgress", round3(xpProgress))
                .put("air", intOrNull(air))
                .put("maxAir", intOrNull(maxAir))
                .put("gameMode", gameMode)
                .writeJson(out);
        }
    }

    public static final class World implements Json.JsonWritable {
        public double x = Double.NaN;
        public double y = Double.NaN;
        public double z = Double.NaN;
        public float yaw = Float.NaN;
        public float pitch = Float.NaN;
        /** Registry id where the version has one (minecraft:plains), else the display name. */
        public String biome;
        /** Registry id (minecraft:overworld) or the provider name on versions without one. */
        public String dimension;
        /** Time of day in ticks, 0-23999 (0 = sunrise, 6000 = noon). -1 when unknown. */
        public long timeOfDay = -1;
        /** Day count since the world started. -1 when unknown. */
        public long day = -1;
        public boolean raining;
        public boolean thundering;

        @Override
        public void writeJson(StringBuilder out) {
            Json.obj()
                .put("x", round1(x))
                .put("y", round1(y))
                .put("z", round1(z))
                .put("blockX", Double.isNaN(x) ? null : Long.valueOf((long) Math.floor(x)))
                .put("blockY", Double.isNaN(y) ? null : Long.valueOf((long) Math.floor(y)))
                .put("blockZ", Double.isNaN(z) ? null : Long.valueOf((long) Math.floor(z)))
                .put("yaw", round1(yaw))
                .put("pitch", round1(pitch))
                .put("facing", Float.isNaN(yaw) ? null : facing(yaw))
                .put("biome", biome)
                .put("dimension", dimension)
                .put("timeOfDay", timeOfDay < 0 ? null : Long.valueOf(timeOfDay))
                .put("day", day < 0 ? null : Long.valueOf(day))
                .put("weather", thundering ? "thunder" : (raining ? "rain" : "clear"))
                .writeJson(out);
        }
    }

    public static final class Item implements Json.JsonWritable {
        /** Registry id, such as minecraft:diamond_sword. */
        public String id;
        /** Display name as the player sees it, including anvil renames. */
        public String name;
        public int count;
        /** Damage taken and the most it can take; both 0 for items without durability. */
        public int damage;
        public int maxDamage;

        public Item() {
        }

        public Item(String id, String name, int count, int damage, int maxDamage) {
            this.id = id;
            this.name = name;
            this.count = count;
            this.damage = damage;
            this.maxDamage = maxDamage;
        }

        @Override
        public void writeJson(StringBuilder out) {
            Json.Obj o = Json.obj().put("id", id).put("name", name).put("count", Integer.valueOf(count));
            if (maxDamage > 0) {
                o.put("damage", Integer.valueOf(damage)).put("maxDamage", Integer.valueOf(maxDamage));
            }
            o.writeJson(out);
        }
    }

    public static final class Inventory implements Json.JsonWritable {
        /** Selected hotbar slot, 0-8. */
        public int selected;
        /** Main inventory by slot index (0-35); null entries are empty slots. */
        public final Item[] slots = new Item[INVENTORY_SLOTS];
        /** Off-hand item on 1.9+, null when empty or not applicable. */
        public Item offhand;

        @Override
        public void writeJson(StringBuilder out) {
            Json.obj()
                .put("selected", Integer.valueOf(selected))
                .put("slots", slots)
                .put("offhand", offhand)
                .writeJson(out);
        }
    }

    @Override
    public void writeJson(StringBuilder out) {
        Json.obj()
            .put("inWorld", Boolean.valueOf(inWorld))
            .put("screenOpen", Boolean.valueOf(screenOpen))
            .put("player", player)
            .put("world", world)
            .put("inventory", inventory)
            .writeJson(out);
    }

    /** Compass direction for a Minecraft yaw (0 = south, 90 = west, 180 = north, 270 = east). */
    public static String facing(float yaw) {
        int quadrant = (int) Math.floor(((yaw % 360f) + 360f + 45f) / 90f) & 3;
        switch (quadrant) {
            case 0:
                return "south";
            case 1:
                return "west";
            case 2:
                return "north";
            default:
                return "east";
        }
    }

    static Object round1(double v) {
        return Double.isNaN(v) ? null : Double.valueOf(Math.round(v * 10.0) / 10.0);
    }

    static Object round3(double v) {
        return Double.isNaN(v) ? null : Double.valueOf(Math.round(v * 1000.0) / 1000.0);
    }

    static Object intOrNull(int v) {
        return v < 0 ? null : Integer.valueOf(v);
    }
}
