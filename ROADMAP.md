# Roadmap

Items are roughly ordered by priority within each section. Check them off as they land.

## Foundation
Shared plumbing that most features below depend on.

- [x] Config system (`config/kumoe/config.json`)
- [x] UI library + HUD editor
- [x] SkyBlock detection: are we on Hypixel, in SkyBlock, and which island/area (scoreboard + tab list parsing)
- [x] Item helpers: read SkyBlock item ID, reforge, enchants, stars, recombobulated state from item NBT/components
- [x] Chat message hooks: a simple event bus for matching chat lines with regex
- [x] HTTP client with caching and rate limiting (Hypixel API, community price APIs)
- [x] Per-feature toggles in the settings screen, grouped by category
- [x] Settings search bar

## Start
- [x] Bazaar/bin/npc prices
  - [x] Fetch Bazaar prices (buy/sell order, instant buy/sell)
  - [x] Fetch lowest BIN prices for auction items
  - [x] NPC sell prices
  - [x] Price lines in item tooltips (scaled by stack size, toggle per price type)
  - [x] Show "craft cost" vs. market price for craftable items
  - [x] Configurable refresh interval and an "updated X min ago" note
- [x] Item value estimate: base price + enchants + reforge + recomb + stars, shown in tooltip
- [x] Inventory / chest total value overlay
- [x] Purse & bank tracker HUD widget (coins gained per hour)

## HUD widgets
- [x] Coordinates + current area
- [x] FPS / ping / TPS
- [x] Skill XP tracker (XP/hour, time to next level) from action bar messages
- [x] Ability cooldown timers
- [x] Active potion effects / God Potion & Booster Cookie timers
- [x] Pet display (current pet, level, XP progress)
- [x] Day/time on SkyBlock calendar, upcoming events (Dark Auction, Jerry's Workshop, mayor elections)

## Quality of life
- [x] Item protection: lock slots / items so they can't be dropped or sold
- [x] Hide or compact spammy chat messages (with a filter list in settings)
- [x] Copy chat message on click
- [x] Wiki lookup keybind for the hovered item
- [x] Highlight items in chests/AH that match a search
- [x] Reminder notifications (custom timers, cake, forge completion)
- [x] Bigger / scrollable tooltips

## Bazaar & Auction House
- [x] Bazaar order tracker: outbid/filled notifications
- [x] Flip helper: margin and profit-per-hour for Bazaar items
- [x] AH: show lowest BIN and estimated value next to listings
- [x] Price history graphs for an item (`/kumoe price <item>`)

## Dungeons
- [x] Party finder overlay: show cata level, secrets, class levels of applicants
- [x] Score calculator HUD
- [x] Secret counter / room tracker
- [x] Dungeon chest profit (cost of opening vs. value of contents)
- [ ] Terminal / device solvers for floor 7 (opt-in, check Hypixel rules first) (terminal highlights done, default off; devices and "Click the button on time!" missing)

## Mining
- [x] Commission tracker HUD
- [x] Powder (Mithril / Gemstone / Glacite) per hour
- [x] Forge timers
- [x] Crystal Hollows waypoints (manual + shared via chat coords)

## Farming
- [x] Garden visitor helper: show required items and their cost
- [x] Crop per hour / BPS tracker
- [x] Pest tracker and plot highlighting
- [ ] Jacob's contest timer and medal thresholds (timer done; medal thresholds missing)

## Slayer & Combat
- [x] Slayer quest progress HUD + boss spawn alert
- [x] Slayer profit tracker (drops, cost per boss)
- [x] Mob highlighting (starred mobs, minibosses)
- [x] Damage splash compacting

## Fishing
- [x] Bobber timer and "fish on!" alert
- [x] Sea creature catch tracker + rare catch notification
- [x] Trophy fish tracker

## Waypoints
- [x] Generic waypoint system (render beacon/box + label + distance)
- [x] Import/export waypoints as text
- [x] Per-island waypoint sets

## Profile viewer
- [x] `/kumoe pv <player>`: skills, slayers, cata, networth using the Hypixel API
- [x] Inventory/armor/pet preview using the existing `ItemSlot` widget

## Polish
- [ ] Theme presets and accent color picker
- [ ] Config migration between mod versions
- [ ] Update checker
- [ ] Performance pass: avoid per-frame allocations in HUD rendering

## Rules
Keep everything within Hypixel's allowed-modifications policy: no automation, no macros, no features that send packets or click on the player's behalf. Information display only.
