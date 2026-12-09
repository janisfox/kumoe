# Kumoe

Client-side Hypixel SkyBlock mod for Fabric, for Minecraft 26.2 and 26.3 (one jar per version).

## Usage

Open the menu with **Right Shift** or `/kumoe` (alias `/km`).

| Command | Opens |
| --- | --- |
| `/kumoe` | Main menu |
| `/kumoe help` | Every command with its arguments (click one to type it) |
| `/kumoe config` / `/kumoe settings` | Settings |
| `/kumoe config export [file]` / `/kumoe config import [file <name>]` | Copy your settings to the clipboard (or a file) and back |
| `/kumoe hud` | HUD editor |
| `/kumoe bugreport` | Report a bug: copy report data, then open a GitHub issue (also in the settings) |
| `/kumoe pv [player]` | Profile viewer (3D model, gear, wardrobe preview, skills) |
| `/kumoe pets [player]` | Profile viewer on the pets tab (stats and abilities at the pet's level) |
| `/kumoe progress [main]` | Progression helper: pick what you main (a dungeon class, slayer, Kuudra, mining, farming, fishing, foraging) and get levels, gear, pets, areas and tips per stage, checked against your profile |
| `/kumoe setup` | Setup wizard: pick what you play, the HUD arranges itself |
| `/kumoe flips` | Bazaar flips by profit per hour |
| `/kumoe flips craft\|forge\|npc\|kat\|ah` | Money makers: craft, Forge, NPC shop, Kat upgrade and auction flips |
| `/kumoe accessories` | Missing accessories, cheapest magical power first (open your accessory bag once) |
| `/kumoe session` | Every profit tracker side by side for this session |
| `/kumoe museum` | Missing museum donations, cheapest SkyBlock XP first |
| `/kumoe sblevel` | SkyBlock level, XP to the next one and the cheapest next levels and donations |
| `/kumoe history` | Your profile over time: networth, purse, bank and levels, one reading per day |
| `/kumoe cakes` | Missing New Year cake years and the cheapest ones seen in the Auction House |
| `/kumoe watch above\|below <price> <item>` | Price alert; `/kumoe watch` lists, `/kumoe watch remove <n>` removes |
| `/kumoe price [item]` | Price history of the held or named item |
| `/kumoe export [player] [profile]` | Writes a whole SkyBlock profile to a JSON file |
| `/kumoe showcase` | UI widget showcase |
| `/kumoe debug location` | Prints detected Hypixel / SkyBlock island / area |
| `/kumoe debug item` | Prints SkyBlock data of the held item |
| `/kumoe debug lines [save\|clear]` | Game text seen this session and the patterns that match it (debug mode) |
| `/kumoe debug patterns` | Named patterns and which ones use a fix from `patterns.json` |
| `/kumoe debug perf [reset]` | Time spent per tick handler, HUD widget, tooltip and chat hook (debug mode) |

Every command also works with `/km`.

## HUD layout

Widgets are docked to lists at the screen edges (left: current activity, right: info, top: boss/run timers,
bottom: next to the crosshair). Each list stacks its visible widgets with a fixed gap and a shared width, and keeps
clear of chat, status effects, the vanilla sidebar, boss bars and the hotbar. Hidden or empty widgets take no space.
In the HUD editor, drag a widget into a list (Shift to place it freely, with snapping) and limit it to islands from the
sidebar inspector. The default layout lives in `ui/hud/HudDefaults`.

## Project layout

```
dev.janisfox
├── Kumoe              shared constants (MOD_ID, LOGGER, id())
├── KumoeClient        client entrypoint (keybind, commands, HUD, config)
├── chat/              ChatHooks: regex hooks for chat / action bar lines; LineRecorder (debug)
├── command/           client commands
├── compat/            Compat, ParticlePackets, FileSound: API that differs per Minecraft version (versions/<mc>/)
├── config/            KumoeConfig → config/kumoe/config.json
├── feature/           Feature toggles + Category, shown in the settings screen
├── item/              SkyBlockItem: ID, reforge, enchants, stars, recomb from item data
├── net/               Http: cached, rate-limited async GET + file download
├── price/             Bazaar / lowest BIN / NPC prices, NEU recipes + craft cost, tooltip
├── skyblock/          SkyBlock: Hypixel / SkyBlock / island / area detection
├── screen/            mod screens (menu, settings, showcase)
├── mixin/             mixins (kumoe.mixins.json)
├── ui/                reusable UI library (components, widgets, HUD system)
└── util/              text helpers (strip formatting, parse "1.2M")
```

## Building

Each build targets one Minecraft version, 26.2 by default:

```
./gradlew build              # build/libs/kumoe-<version>+26.2.jar
./gradlew build -Pmc=26.3    # build/libs/kumoe-<version>+26.3.jar
./gradlew runClient -Pmc=26.3
./gradlew test               # unit tests in src/test (also part of build)
```

Unit tests cover code that runs without a game: number / price / duration parsing and formatting, API response
parsing, waypoint import, service status, bug report redaction, and resource checks (every mixin listed in a mixin
config exists, translations only use known keys). CI builds and tests every version in `versions/`.

Almost all code in `src/main` is shared. `versions/<mc>/version.properties` holds the Minecraft and Fabric API
versions, and `versions/<mc>/src/main/java` holds the classes whose code differs between versions: the `compat`
package and a few mixins whose target methods changed. Every version folder has the same set of classes. Use
`InputConstants.KEY_*` for key codes, never GLFW: 26.3 moved to SDL and its key codes have different values.

To add a version, copy a `versions/<mc>` folder, update its `version.properties`, add it to the CI matrix in
`.github/workflows/build.yml`, and fix whatever fails to compile or to apply with `-Pmc=<new version>`.

## License

MIT
