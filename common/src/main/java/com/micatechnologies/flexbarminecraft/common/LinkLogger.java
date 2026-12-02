package com.micatechnologies.flexbarminecraft.common;

/**
 * Logging seam for common code. Each Minecraft version passes one backed by its own logger; common
 * code never touches log4j directly so it compiles with no Minecraft dependencies.
 */
public interface LinkLogger {
    void info(String message);

    /** @param error may be null */
    void warn(String message, Throwable error);

    /** Writes to standard error. For tests and the standalone dev server. */
    LinkLogger STDERR = new LinkLogger() {
        @Override
        public void info(String message) {
            System.err.println("[flexbar] " + message);
        }

        @Override
        public void warn(String message, Throwable error) {
            System.err.println("[flexbar] WARN " + message);
            if (error != null) {
                error.printStackTrace();
            }
        }
    };
}
