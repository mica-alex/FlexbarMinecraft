package com.micatechnologies.flexbarminecraft.common;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

/**
 * Settings for the Flexbar link, kept in {@code config/flexbarminecraft.properties}.
 *
 * <p>A plain properties file rather than each loader's own config system, so all five Minecraft
 * versions read and write the same file the same way. Missing keys take their defaults, and the
 * file is written back with every key present so it documents itself.
 */
public final class FlexbarConfig {

    public static final String FILE_NAME = "flexbarminecraft.properties";
    public static final int DEFAULT_PORT = 47110;

    /** Master switch. When false the mod loads but opens no socket. */
    public boolean enabled = true;
    /** TCP port on 127.0.0.1. The plugin's global settings must use the same one. */
    public int port = DEFAULT_PORT;
    /** Whether the plugin may run chat commands and send chat messages. */
    public boolean allowCommands = true;
    /** State snapshots per second at most (1-20). Snapshots are only sent when something changed. */
    public int updatesPerSecond = 4;
    /** Simultaneous plugin connections. */
    public int maxConnections = 4;
    /**
     * Origin header values to accept. Empty by default: the Flexbar plugin sends no Origin, and
     * every browser does, so this keeps web pages out.
     */
    public Set<String> allowedOrigins = Collections.emptySet();

    /** Loads the file in {@code configDir}, creating or completing it. Never throws. */
    public static FlexbarConfig load(File configDir, LinkLogger log) {
        FlexbarConfig c = new FlexbarConfig();
        File file = new File(configDir, FILE_NAME);
        Properties p = new Properties();
        if (file.isFile()) {
            InputStream in = null;
            try {
                in = new FileInputStream(file);
                p.load(in);
            } catch (IOException e) {
                log.warn("Could not read " + file + ", using defaults", e);
            } finally {
                closeQuietly(in);
            }
        }
        c.enabled = bool(p, "enabled", c.enabled);
        c.port = clamp(integer(p, "port", c.port), 1024, 65535);
        c.allowCommands = bool(p, "allowCommands", c.allowCommands);
        c.updatesPerSecond = clamp(integer(p, "updatesPerSecond", c.updatesPerSecond), 1, 20);
        c.maxConnections = clamp(integer(p, "maxConnections", c.maxConnections), 1, 16);
        String origins = p.getProperty("allowedOrigins", "").trim();
        if (!origins.isEmpty()) {
            Set<String> set = new HashSet<String>();
            for (String o : origins.split(",")) {
                if (!o.trim().isEmpty()) {
                    set.add(o.trim().toLowerCase(Locale.ROOT));
                }
            }
            c.allowedOrigins = Collections.unmodifiableSet(set);
        }
        c.save(file, log);
        return c;
    }

    private void save(File file, LinkLogger log) {
        Properties p = new Properties();
        p.setProperty("enabled", String.valueOf(enabled));
        p.setProperty("port", String.valueOf(port));
        p.setProperty("allowCommands", String.valueOf(allowCommands));
        p.setProperty("updatesPerSecond", String.valueOf(updatesPerSecond));
        p.setProperty("maxConnections", String.valueOf(maxConnections));
        StringBuilder origins = new StringBuilder();
        for (String o : allowedOrigins) {
            if (origins.length() > 0) {
                origins.append(',');
            }
            origins.append(o);
        }
        p.setProperty("allowedOrigins", origins.toString());
        OutputStream out = null;
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
                return;
            }
            out = new FileOutputStream(file);
            p.store(out, "Flexbar Minecraft: link between this game and the Flexbar plugin.\n"
                + " enabled          open the localhost socket at all\n"
                + " port             TCP port on 127.0.0.1 (set the same one in the plugin)\n"
                + " allowCommands    let Flexbar keys run chat commands\n"
                + " updatesPerSecond state pushes per second at most (1-20)\n"
                + " maxConnections   simultaneous plugin connections\n"
                + " allowedOrigins   comma-separated browser Origins to accept (empty = none)");
        } catch (IOException e) {
            log.warn("Could not write " + file, e);
        } finally {
            closeQuietly(out);
        }
    }

    private static boolean bool(Properties p, String key, boolean fallback) {
        String v = p.getProperty(key);
        return v == null ? fallback : Boolean.parseBoolean(v.trim());
    }

    private static int integer(Properties p, String key, int fallback) {
        String v = p.getProperty(key);
        if (v == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
                // Nothing to do.
            }
        }
    }
}
