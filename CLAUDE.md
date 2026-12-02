# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Purpose

Flexbar Minecraft: a client-only Minecraft mod (five Minecraft versions) that serves game state
over a localhost WebSocket, plus a FlexDesigner plugin (`flexbar-plugin/`) that shows that state
on an ENIAC Flexbar and sends actions back. The README has the protocol and the key list.

## Commands

No `java` on PATH: set `JAVA_HOME` on every Gradle call. Never run more than two Gradle builds at
once on this machine (hard rule), and use `--no-daemon` (each `gradle.properties` also sets
`org.gradle.daemon=false`).

```sh
# Everything (common/ via javac 8, all versions two at a time, the plugin); logs in build/logs/
./build-all.sh
./build-all.sh 1.20.1-forge            # one version

# One version, from versions/<mc>/ (Gradle JDK per version):
#   1.7.10-forge     azul-25 (gtnhconvention 2.x refuses older JVMs)
#   1.12.2-forge     azul-17
#   1.16.5-forge     azul-17
#   1.20.1-forge     azul-17
#   1.21.1-neoforge  azul-21
# JDKS = absolute path of ~/.jdks; Gradle on Windows wants the C:/... form, not /c/...
JAVA_HOME=~/.jdks/azul-17.0.18 ./gradlew build --no-daemon \
  "-Porg.gradle.java.installations.paths=$JDKS/azul-1.8.0_482,$JDKS/azul-17.0.18,$JDKS/azul-21.0.12.1"

# Plugin (Node 20+)
cd flexbar-plugin && npm install && npm test && npm run build
npm run preview                        # renders every key to preview/*.png

# Fake game for plugin work (no Minecraft needed)
cd common && mkdir -p build/dev && javac -d build/dev $(find src -name '*.java') \
  && java -cp build/dev com.micatechnologies.flexbarminecraft.common.DevServer 47110
```

There are no Java unit tests. The plugin tests are `node --test` (`npm test`).

## Architecture

- `common/src/main/java/.../common/` has no Minecraft imports. Every version build adds it as a
  second `srcDir` (in `addon.gradle` for the RFG builds, in `build.gradle` for the others), so it
  ends up inside every jar. `DevServer` lives in `common/src/test` and is never shipped.
- `FlexbarLink` owns the `WebSocketServer` (JDK only, RFC 6455, loopback, Origin check). Socket
  threads parse and validate actions into a queue. `onClientTick()` runs on the client thread: it
  drains the queue into the `GameAdapter`, then snapshots the state and broadcasts it if it
  changed, at most `updatesPerSecond` times a second.
- Each `versions/<mc>/src/main/java/.../` has `FlexbarMinecraft` (the `@Mod` class, guards
  sidedness), `client/ClientBootstrap` (starts the link and subscribes to the client tick) and
  `client/ClientGameAdapter` (everything version-specific). Keep the version layer thin: new
  behaviour goes in `common/` and the `GameAdapter` interface, then into each adapter.
- Plugin: `src/link.js` (ws client, backoff, request ids), `src/format.js` (pure state-to-text,
  tested), `src/render.js` (canvas drawing), `src/plugin.js` (FlexDesigner events). Each key is a
  `cid` in `manifest.json` with a page in `ui/<suffix>.vue`.

## Conventions & gotchas

- `common/` must compile as Java 8 source with Java 8 APIs: no `var`, records, `List.of`,
  `String.isBlank`. Jabel/modern syntax is deliberately off in the 1.7.10 and 1.12.2 builds so the
  Java 8 toolchain catches violations.
- 1.16.5 with official mappings keeps **MCP class names** (`ClientPlayerEntity`, `KeyBinding`,
  `PointOfView`) with official member names. Check names with `javap` against
  `~/.gradle/caches/forge_gradle/minecraft_user_repo/.../forge-1.16.5-*_mapped_official_1.16.5.jar`
  rather than guessing.
- 1.7.10 and 1.12.2 press keybindings through reflection on `pressed`/`pressTime` with SRG
  fallbacks (`field_74513_e`, `field_151474_i`); the modern versions use `KeyMapping.click`.
- Client-only: 1.12.2 `clientSideOnly`; 1.7.10 a side check in `preInit`; 1.16.5 an
  IGNORESERVERONLY display test; 1.20.1 `displayTest="IGNORE_ALL_VERSION"`; 1.21.1
  `@Mod(dist = Dist.CLIENT)`. Never reference client classes from the `@Mod` class except behind
  the side check.
- Bump `Protocol.VERSION` and `PROTOCOL` in `flexbar-plugin/src/link.js` together, and update
  the README's protocol section.
- `build.gradle` in `versions/1.12.2-forge` is the upstream GregTechCEu buildscript verbatim; put
  changes in `addon.gradle`. In `versions/1.7.10-forge`, `build.gradle.kts`/`settings.gradle.kts`
  follow the GTNH ExampleMod; changes go in `addon.gradle` and `gradle.properties`.
- Never build a version while its `runClient`/`runServer` is live. If you launch a client, mute
  it first (`soundCategory_master:0.0` in that run dir's `options.txt`).
- Releases are CI-only (`build-mod-release-pre-release-main.yml`: a pre-release on every push to
  `main`, a full release by dispatch). It pins the tag as the version per stack (1.7.10 `VERSION`
  env, 1.12.2 `modVersion` in `buildscript.properties`, the rest `mod_version`, the plugin's
  `manifest.json`), so never commit a real version into those files. The `printModVersion` and
  `printArchivesBaseName` tasks it calls must stay configuration-cache safe on 1.7.10.
