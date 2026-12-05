# Kumoe

Client-side Hypixel SkyBlock mod for Fabric.

## Usage

Open the menu with **Right Shift** or `/kumoe` (alias `/km`).

| Command | Opens |
| --- | --- |
| `/kumoe` | Main menu |
| `/kumoe config` / `/kumoe settings` | Settings |
| `/kumoe hud` | HUD editor |
| `/kumoe showcase` | UI widget showcase |
| `/kumoe debug location` | Prints detected Hypixel / SkyBlock island / area |
| `/kumoe debug item` | Prints SkyBlock data of the held item |

Every command also works with `/km`.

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

CC0-1.0
