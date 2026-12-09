# Kumoe

Client-side Hypixel SkyBlock mod for Fabric.

## Usage

Open the menu with **Right Shift** or `/kumoe` (alias `/km`).

| Command | Opens |
| --- | --- |
| `/kumoe` | Main menu |
| `/kumoe help` | Every command with its arguments (click one to type it) |
| `/kumoe config` / `/kumoe settings` | Settings |
| `/kumoe config export [file]` / `/kumoe config import [file <name>]` | Copy your settings to the clipboard (or a file) and back |
| `/kumoe hud` | HUD editor |
| `/kumoe pv [player]` | Profile viewer (3D model, gear, wardrobe preview, skills) |
| `/kumoe pets [player]` | Profile viewer on the pets tab (stats and abilities at the pet's level) |
| `/kumoe setup` | Setup wizard: pick what you play, the HUD arranges itself |
| `/kumoe flips` | Bazaar flips by profit per hour |
| `/kumoe flips craft\|forge\|npc\|kat\|ah` | Money makers: craft, Forge, NPC shop, Kat upgrade and auction flips |
| `/kumoe accessories` | Missing accessories, cheapest magical power first (open your accessory bag once) |
| `/kumoe session` | Every profit tracker side by side for this session |
| `/kumoe watch above\|below <price> <item>` | Price alert; `/kumoe watch` lists, `/kumoe watch remove <n>` removes |
| `/kumoe price [item]` | Price history of the held or named item |
| `/kumoe export [player] [profile]` | Writes a whole SkyBlock profile to a JSON file |
| `/kumoe menus preview pf\|ah\|bazaar` | Custom Party Finder / Auction House / Bazaar screen with sample items (layout check, clicks do nothing) |
| `/kumoe showcase` | UI widget showcase |
| `/kumoe debug location` | Prints detected Hypixel / SkyBlock island / area |
| `/kumoe debug item` | Prints SkyBlock data of the held item |

Every command also works with `/km`.

With **Custom Menus** on (settings, *Custom Menus* category), the Party Finder, Auction House browser and Bazaar open in Kumoe's own screens with search, filters and sorting. Each click still sends one click to the real menu. The **Vanilla** button switches back to the chest view until the menu closes, and **Custom view** switches back again.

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
├── chat/              ChatHooks: regex hooks for chat / action bar lines
├── command/           client commands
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

## License

MIT
