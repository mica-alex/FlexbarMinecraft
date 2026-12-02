# Flexbar Minecraft

A Minecraft mod plus a [FlexDesigner](https://flexdocumentation.readthedocs.io/en/latest/) plugin
that turn an ENIAC Flexbar into a Minecraft companion: health, hunger, armor, XP and air meters;
coordinates, facing, biome, dimension, time and weather; inventory slots you can tap to select;
and keys that run chat commands, press game keys or pick hotbar slots.

The mod runs on the **game client only**. It opens a WebSocket on `127.0.0.1` that the plugin
connects to. It does nothing on a dedicated server, and the client can join servers that don't
have it.

| Minecraft | Loader | Jar |
| --- | --- | --- |
| 1.7.10 | Forge 10.13.4.1614 | `flexbarminecraft-1.7.10-<version>.jar` |
| 1.12.2 | Forge 14.23.5 | `flexbarminecraft-1.12.2-<version>.jar` |
| 1.16.5 | Forge 36.x | `flexbarminecraft-1.16.5-<version>.jar` |
| 1.20.1 | Forge 47.x | `flexbarminecraft-1.20.1-<version>.jar` |
| 1.21.1 | NeoForge 21.1.x | `flexbarminecraft-1.21.1-<version>.jar` |

## Installing

1. Download the jar for your Minecraft version and the `.flexplugin` file from the
   [latest release](../../releases/latest). Every release carries all of them.
2. Put the jar in your client's `mods` folder. Servers don't need it.
3. In FlexDesigner, open **Plugins**, install the `.flexplugin` file, then drag the Minecraft keys
   onto a Flexbar page.
4. Start the game. The Connection key turns from *Offline* to *Menu*, then to *In world* once you
   join a world.

If you changed the mod's `port` (see [Configuration](#configuration)), set the same port on the
plugin's settings page.

**Updates.** The plugin's manifest points at this repository, so FlexDesigner's plugin page shows
when a newer full release is out and can install the new `.flexplugin` itself. The mod jar is
updated by hand. Pre-releases are not offered by FlexDesigner; download those from the
[releases page](../../releases).

## Releases

GitHub Actions builds and publishes everything; nothing is released by hand.

- **Every push to `main`** publishes a **pre-release** tagged
  `YYYY.MM.DD-pre.hhmm.UTC+0000+<commit>`. `cleanup-mod-pre-releases.yml` deletes pre-releases
  older than 90 days, but always keeps the newest three and any with five or more downloads.
- **A full release** comes from running *Build Mod Release/Pre-Release (Main Branch)* by hand
  (**Actions → Run workflow**) with `release` set to `true`. It is tagged `YYYY.MM.DD`, or
  `YYYY.MM.DD+N` for a later release on the same day.

One run builds all five versions in parallel, plus the plugin, and attaches the five jars and the
`.flexplugin` to one release, with their SHA-256, SHA-1 and MD5 hashes in the release notes. The
release is created as a draft and published only once every file is uploaded and checked, so a
release never shows up with a file missing.

The tag is the version everywhere: the workflow writes it into each build (and into the plugin's
`manifest.json`, where FlexDesigner's update check compares it with the latest release's tag)
before building, then refuses to publish if a jar reports any other version. Nothing in the repo
holds a version number to bump.

Pull requests run `test-mod-build-pr.yml`: all five versions compiled, the plugin's tests and
bundle, and a 1.12.2 dedicated server booted with the mod installed to prove it loads (and stays
idle) there.

## Layout

```
common/             Plain Java 8, no Minecraft dependencies: WebSocket server, JSON, state model,
                    config, and FlexbarLink (throttled snapshots, action queue)
versions/
  1.7.10-forge/     GTNH convention plugin (RetroFuturaGradle) on Gradle 9.7.1, Java 8 target
  1.12.2-forge/     GregTechCEu buildscript (RetroFuturaGradle) on Gradle 8.9, Java 8 target
  1.16.5-forge/     ForgeGradle 6.0.25 on Gradle 8.9, Java 8 target
  1.20.1-forge/     ForgeGradle 6.0.25 on Gradle 8.9, Java 17
  1.21.1-neoforge/  ModDevGradle 2.0.149 on Gradle 9.2.1, Java 21
flexbar-plugin/     The FlexDesigner plugin (Node)
build-all.sh        Builds everything, at most two Gradle builds at once
```

Each `versions/<mc>/` is its own Gradle build with its own wrapper. They never share a Gradle
daemon. Each one compiles `../../common/src/main/java` as a second source directory, so the
shared code goes into every jar with no shading. Each version adds one small adapter
(`client/ClientGameAdapter.java`) that reads the game and performs actions, and a bootstrap that
starts the link and calls it from the client tick.

## Building

There is no `java` on PATH on the dev machine, so set `JAVA_HOME` on every call. Gradle finds the
Java 8/17/21 toolchains through `org.gradle.java.installations.paths` (or downloads them through
foojay).

| Version | Gradle runs on | Mod compiles with | Command (from `versions/<mc>/`) |
| --- | --- | --- | --- |
| 1.7.10-forge | JDK 25 (gtnhconvention 2.x requires it) | Java 8 toolchain | `JAVA_HOME=~/.jdks/azul-25.0.1 ./gradlew build` |
| 1.12.2-forge | JDK 17 | Java 8 toolchain | `JAVA_HOME=~/.jdks/azul-17.0.18 ./gradlew build` |
| 1.16.5-forge | JDK 17 | Java 8 toolchain | `JAVA_HOME=~/.jdks/azul-17.0.18 ./gradlew build` |
| 1.20.1-forge | JDK 17 | Java 17 | `JAVA_HOME=~/.jdks/azul-17.0.18 ./gradlew build` |
| 1.21.1-neoforge | JDK 21 | Java 21 | `JAVA_HOME=~/.jdks/azul-21.0.12.1 ./gradlew build` |

Add `"-Porg.gradle.java.installations.paths=C:/Users/<you>/.jdks/azul-1.8.0_482,..."` when Gradle
can't find a toolchain on its own. Jars land in `versions/<mc>/build/libs/`.

To build everything:

```sh
./build-all.sh                  # common/ checked with javac 8, all five versions, then the plugin
./build-all.sh 1.12.2-forge     # just one version
```

`build-all.sh` finds the JDKs in `~/.jdks` (override with `JDKS_DIR` or `JDK8`/`JDK17`/`JDK21`/`JDK25`),
runs every Gradle build with `--no-daemon`, and **never runs more than two Gradle builds at once**.
Logs go to `build/logs/`.

`common/` must stay Java 8 source and API, because the 1.7.10, 1.12.2 and 1.16.5 builds compile it
with a Java 8 toolchain. Don't use `var`, records, `List.of` and the like. `build-all.sh` checks
this with a real JDK 8 `javac`.

### Plugin

Needs Node 20+ and FlexDesigner.

```sh
cd flexbar-plugin
npm install
npm test            # formatting and link tests
npm run preview     # render every key to ./preview/*.png
npm run build       # bundle src/ into com.micatechnologies.flexbarminecraft.plugin/backend
npm run dev         # link into FlexDesigner, rebuild and restart on change
npm run plugin:pack # build a .flexplugin
```

`@eniac/flexcli` 1.0.7 uses JSON import assertions, which Node 22+ rejects, so the `plugin:*`
scripts run it under Node 20 through `npx node@20`.

To work on the plugin without Minecraft, run the link against a fake game:

```sh
cd common
mkdir -p build/dev
javac -d build/dev $(find src -name '*.java')
java -cp build/dev com.micatechnologies.flexbarminecraft.common.DevServer 47110
```

## Configuration

The mod writes `config/flexbarminecraft.properties` in the game directory on first start:

| Key | Default | Meaning |
| --- | --- | --- |
| `enabled` | `true` | Open the socket at all |
| `port` | `47110` | TCP port on 127.0.0.1. Set the same port in the plugin's settings page |
| `allowCommands` | `true` | Let Flexbar keys run chat commands and send chat |
| `updatesPerSecond` | `4` | State pushes per second at most (1-20). Only sent when something changed |
| `maxConnections` | `4` | Simultaneous plugin connections |
| `allowedOrigins` | (empty) | Browser `Origin` values to accept. Leave it empty |

If the port is taken (say a second game client is running), the mod logs a warning and the game
carries on without the link. Give the second client a different port.

**Security.** The socket binds `127.0.0.1` only. Any handshake carrying an `Origin` header is
refused unless that origin is listed in `allowedOrigins`. Browsers always send one; the plugin's
`ws` client does not. Without that check, any web page could connect to the port and run commands
as you. Chat commands run with your own permissions on whatever server you are on. Nothing here
can raise them.

## Protocol (version 1)

JSON text frames over a WebSocket at `ws://127.0.0.1:<port>/`. Both sides ignore fields they don't
know. Bump `Protocol.VERSION` (`common/.../Protocol.java`) and `PROTOCOL` (`flexbar-plugin/src/link.js`)
for any change a peer can't ignore.

**Mod → plugin**

```jsonc
// once, on connect
{"type":"hello","protocol":1,"mod":"flexbarminecraft","modVersion":"0.1.0",
 "minecraft":"1.20.1","loader":"forge","allowCommands":true}

// on connect, on get_state, after each action, then at most updatesPerSecond times a second when
// something changed. seq counts up. player/world/inventory are null when not in a world. A field
// a version can't provide is null.
{"type":"state","seq":42,"inWorld":true,"screenOpen":false,
 "player":{"name":"Dev","health":18.5,"maxHealth":20,"absorption":0,"food":17,"saturation":3.2,
           "armor":12,"xpLevel":7,"xpProgress":0.43,"air":300,"maxAir":300,"gameMode":"survival"},
 "world":{"x":100.5,"y":64,"z":-20.3,"blockX":100,"blockY":64,"blockZ":-21,"yaw":181.2,"pitch":10,
          "facing":"north","biome":"minecraft:plains","dimension":"minecraft:overworld",
          "timeOfDay":6000,"day":3,"weather":"clear"},
 "inventory":{"selected":0,
              "slots":[{"id":"minecraft:diamond_sword","name":"Diamond Sword","count":1,"damage":12,"maxDamage":1561},null, "... 36 entries"],
              "offhand":null}}

// reply to each action
{"type":"result","id":"7","ok":true}
{"type":"result","id":"8","ok":false,"error":"container_open"}

// a message the mod could not use
{"type":"error","error":"bad_json","message":"..."}
```

`timeOfDay` is in ticks (0 = 06:00, 6000 = noon). `inventory.slots` holds slots 0-35: 0-8 are the
hotbar, 9-35 the three rows above it. On 1.7.10, `biome` and `dimension` are display names
(`Plains`, `Overworld`), not registry ids, and `offhand` is always null. On 1.12.2, `dimension`
is the dimension type's name without a namespace (`overworld`, `the_nether`), since 1.12 has no
namespaced dimension ids; `biome` is namespaced there as everywhere else. The plugin shows both
the same way.

**Plugin → mod**

```jsonc
{"type":"hello","protocol":1,"client":"flexbar-plugin"}           // optional; a mismatch gets an error back
{"type":"get_state"}                                               // resend the latest state now
{"type":"action","id":"7","action":"chat","command":"/time set day"} // no leading slash = chat message
{"type":"action","id":"8","action":"key","key":"togglePerspective"}
{"type":"action","id":"9","action":"hotbar","slot":3}              // 0-8
{"type":"action","id":"10","action":"hotbar_scroll","delta":1}     // -1 or 1, wraps like the wheel
{"type":"action","id":"11","action":"slot","slot":20}              // 0-8 select; 9-35 swap into the selected hotbar slot
```

Named keys: `togglePerspective`, `screenshot`, `hideGui`, `inventory`, `chat`, `drop`, `swapHands`.
Any other `key` value is treated as a keybinding description id such as `key.jump` and pressed for
one tick.

Errors: `not_in_world`, `commands_disabled`, `missing_command`, `bad_command`, `missing_key`,
`unknown_key`, `bad_slot`, `container_open`, `keybinds_unavailable`, `unsupported`, `busy`,
`unknown_action`, `cancelled`, `internal_error: <type>`.

### How actions run

Socket threads only parse and validate. Valid actions go into a bounded queue, and the version's
client tick handler runs up to eight per tick on the client thread, then takes the snapshot. An
action from a plugin that has since disconnected is dropped.

- **Chat/commands.** On 1.7.10 and 1.12.2, Forge's client command handler runs first and the rest
  goes to the server, the same way the chat box sends it (1.12.2 also fires `ClientChatEvent`). On
  1.20.1 and 1.21.1 a command goes through `connection.sendCommand`, which runs client commands
  too. On 1.16.5 everything goes through `player.chat`.
- **Perspective, screenshot, hide HUD** are done directly, the way the vanilla key handler does
  them. On some versions F2 and F5 are read straight from the keyboard, so simulating the binding
  would not reach them.
- **Other keys** are pressed through their binding for one tick and released on the next. On
  1.7.10 and 1.12.2 this sets the binding's own press state through reflection, so unbound and
  modifier bindings work. On 1.16.5 and later it uses `KeyMapping.click(key)`, which finds the
  binding by its bound key, so an unbound binding, or one sharing a key with a binding of another
  context, may not fire.
- **Inventory slots.** Tapping a hotbar slot (0-8) selects it. Tapping a main-inventory slot (9-35)
  **swaps that item with the selected hotbar slot**, as pressing the slot's number key over it in
  the inventory screen would. This is a SWAP window click on the player's own inventory container.
  The swap is refused with `container_open` while a chest or other container is open, because the
  click would go to the wrong container.

## Plugin keys

| Key | Shows | Press |
| --- | --- | --- |
| Connection | Offline / Menu / In world, player, Minecraft version | Reconnect now |
| Health, Hunger, Armor, Experience, Air | Value and bar | - |
| Coordinates, Facing, Biome, Dimension, Time of Day, Weather | Value | - |
| Game Action | Its label; flashes green or red with the result | Runs a chat command, presses a game key (named or by keybinding id), selects a hotbar slot, or moves to the next/previous slot |
| Inventory Slot | Item name and count in one slot (0-35), gold frame when selected, durability bar | Select (hotbar) or swap into the selected hotbar slot |
| Hotbar | All nine hotbar slots | Select the next slot |

The plugin reconnects with backoff from 1 s up to 15 s, so it can be running before the game.

## Status and follow-ups

- **Tested in game on 1.12.2 only.** On 1.12.2 every state field was checked against the running
  game, every action was tried on a real Flexbar, and a dedicated server boots with the mod
  installed (Forge disables it as client-only). The other four versions compile, and share the
  same tested `common/` core, but have not yet been run in a game client or on a server.
- **Item icons** are not drawn; slots show the item's name and count. Real icons would need the
  mod to render or export item textures and send them (for example a cached PNG per item id).
- **Tap a specific item in a wide key.** FlexDesigner's click payload has no touch position, so a
  wide key can't tell which item was tapped. That is why there is one key per slot. FlexDesigner's
  dynamic keys (`plugin.dynamickey`) could give the Hotbar key one sub-key per slot, but their press
  payload isn't documented. Try it on a real device.
- **Server smoke test in CI covers 1.12.2 only.** The other versions' `runServer` output and failure
  signatures haven't been checked yet.
- **Local version numbers.** Built locally, 1.7.10 and 1.12.2 take their version from git
  (`NO-GIT-TAG-SET` or a describe string), and 1.16.5, 1.20.1 and 1.21.1 report the placeholder
  `mod_version=0.1.0` from their `gradle.properties`. Only CI stamps real versions (see
  [Releases](#releases)).

## License

[MIT](LICENSE)
