# Roadmap

Items are roughly ordered by priority within each section. Check them off as they land.
Sections up to **Profile viewer** are the original scope; everything unchecked below them was added after comparing
Kumoe with the mods in `REFERENCES/` (behaviour reference only, see `ROADMAP-PLAN.md` §5).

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
- [x] Repo data: download and refresh the NEU item repo (items, recipes, NPC shops, mob drops, constants) once, shared by every feature that needs item names, recipes or locations
- [x] Profile state: current profile name, profile type (ironman / stranded / bingo), co-op members, purse, bits, motes, per-profile data folders
- [x] Storage cache: remember backpacks, ender chest, sacks, wardrobe, accessory bag, pets, vault and museum when their menus are opened (per profile, persisted)
- [x] Generic profit tracker: item/coin gains → price, session and total, per hour, AFK pause, hide/sort lines, reset; HUD + shared look (used by slayer, fishing, Diana, mining, foraging, ...)
- [x] SkyBlock mob detection: match nametag armor stands to their entity, read mob name, level, HP, starred/corrupted, owner
- [x] Party tracker: party members and leader from chat and `/p list`
- [x] Keybind framework: rebindable keys per feature, shown in a "Keybinds" settings page
- [x] Custom sounds per alert (pick vanilla sound or `.ogg` from `config/kumoe/sounds/`, volume per event)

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
- [x] Item value screen: keybind on a hovered item opens a full breakdown by source (stars, enchants, gems, recomb, upgrades)
- [x] More value sources: gemstones and unlocked slots, Art of War / Art of Peace, Jalapeño, Wood Singularity, Polarvoid, drill parts, rod parts, pet items, dyes, skins, Midas bid (slot unlock costs from the Hypixel items endpoint)
- [x] Price basis setting: lowest BIN, 3-day / 7-day average, or median
- [x] Ironman / stranded mode: NPC prices only
- [x] Sack value: price per item in sack menus, total value, hide worthless items
- [x] Average BIN and sales volume line in tooltips
- [x] Networth HUD for your own profile (inventory + storage cache + purse + bank)
- [x] Accessory helper: missing accessories by coins per magical power, upgrade-line aware (`/kumoe accessories`)
- [x] Session profit screen: every profit tracker side by side with the total (`/kumoe session`)
- [x] Museum helper: missing donations (items and armor sets) by coins per SkyBlock XP, from the API and the museum menus (`/kumoe museum`)

## HUD widgets
- [x] Coordinates + current area
- [x] FPS / ping / TPS
- [x] Skill XP tracker (XP/hour, time to next level) from action bar messages
- [x] Ability cooldown timers
- [x] Active potion effects / God Potion & Booster Cookie timers
- [x] Pet display (current pet, level, XP progress)
- [x] Day/time on SkyBlock calendar, upcoming events (Dark Auction, Jerry's Workshop, mayor elections)
- [x] Status bars: health, mana, overflow mana, defense, speed, SkyBlock XP as themed bars replacing the action bar text
- [x] Movable vanilla HUD parts: action bar, hotbar, XP bar, held item name
- [x] Mayor & minister overlay with active perks
- [x] Quiver display (arrow type + count) and low arrows warning
- [x] Item pickup log (items added to / removed from inventory and sacks)
- [x] Magical power, soulflow and bits display
- [x] Movement speed display
- [x] Legion / Bobbin' Time player counter
- [x] Custom text HUD (user text with placeholders like `{purse}`, `{area}`)
- [x] Custom to-do list widget (daily tasks, reset times)
- [x] Booster Cookie and God Potion low-time warnings

## Scoreboard & tab list
- [x] Custom scoreboard: replaces the sidebar with configurable, reorderable lines (purse, bank, bits, gems, motes, mayor & minister, cookie, god potion, pet, powder, cold, heat, slayer, party, events, lobby code, IRL time)
- [x] Event lines: dungeons, Kuudra, Dojo, Jacob's contest, Dark Auction, mining events, garden, Rift, winter, Spooky, Carnival, Safari, ... with unknown lines passed through
- [ ] Hide the scoreboard while chat, F3 or the tab list is open; hover/click actions on lines (hide done; hover/click actions missing)
- [x] Compact tab list: tab widgets as themed cards, hide empty and boring widgets, keep player list optional
- [x] Tab widgets as movable HUD elements (any tab widget pinned on screen)

## Quality of life
- [x] Item protection: lock slots / items so they can't be dropped or sold
- [x] Hide or compact spammy chat messages (with a filter list in settings)
- [x] Copy chat message on click
- [x] Wiki lookup keybind for the hovered item
- [x] Highlight items in chests/AH that match a search
- [x] Reminder notifications (custom timers, cake, forge completion)
- [x] Bigger / scrollable tooltips
- [x] Slot text: numbers on items (pet level, enchant level, collection/skill level, minion tier, dungeon floor, potion level, crop milestone, bestiary tier)
- [x] Rarity backgrounds behind items in inventories and hotbar
- [x] Storage overlay: all backpacks and ender chest pages in one scrollable screen, with search
- [x] Storage preview: backpack / ender chest contents in the tooltip from the storage cache
- [x] Global item search: find an item across storage, sacks, wardrobe, accessory bag, forge, vault, museum, island chests
- [x] Inventory buttons: customizable buttons around the inventory that run a command (editor screen)
- [x] Command / warp keybinds: one key press runs one command
- [ ] Wardrobe, pet and loadout keybinds (number keys pick the slot in the open menu) (loadout missing)
- [x] Slot binding: bind a hotbar slot to an inventory slot, shift-click swaps them
- [x] Inventory full warning while gathering (opt-in)
- [x] Hotkey profiles with contexts (island, dungeon class, holding item), sharable as text
- [x] Hide non-clickable items in SkyBlock menus (glass panes, locked items)
- [x] Extra tooltip lines: museum donated, dungeon quality, dye hex, pet XP to next level, skill progress (XP left and time at your XP/h), Midas bid, prehistoric egg blocks walked, compactor / deletor contents, missing enchantments, date obtained
- [x] Consumable protection: confirm before using rare consumables (e.g. Kismet, Recombobulator) on the wrong item
- [x] Middle-click fix for SkyBlock menus, no cursor reset when switching menus
- [x] Tab completion: `/warp`, `/gfs` sack items, `/viewrecipe`, player names, `/joininstance`
- [x] `/kumoe calc <expression>` with SkyBlock suffixes (k, m, b, stacks)
- [x] `/kumoe sendcoords` and a keybind to share your coordinates in chat
- [x] Open last storage page command / keybind
- [x] Anvil combine helper and reforge helper (highlight the reforge you want)
- [ ] Shift-click NPC sell and equipment helpers (NPC sell helper done: outlines items worth more on the market in NPC shops; equipment helper missing)

## Chat
- [x] Chat rules: user rules (regex → hide, replace, sound, title, toast), limited to islands, with an editor screen
- [ ] Player chat formatting: profile type icons (ironman / stranded / bingo), consistent colors, shorter rank tags, level colors (icons and short ranks done in PlayerFormat; colors only via level colors)
- [x] Rare drop messages with price, compact sack change messages with value
- [x] Chat peek key (show chat while it's closed) and longer chat history
- [x] Chat translation (opt-in, sends message text to a translation API, off by default)
- [x] Mark players (highlight chosen names in chat and in the world)
- [x] Party chat commands like `!warp`, `!ptme`, `!allinvite` for party leaders (opt-in, off by default)
- [x] Shorten coin numbers in chat (`1,234,567` → `1.23M`)
- [x] Server restart alert

## Recipes & item list
- [x] Item list overlay next to inventories (search all SkyBlock items from the repo, item tooltips with prices)
- [ ] Recipe screen: crafting, forge, NPC shop, mob drops, essence upgrades, reforges, Kat upgrades, garden mutations (garden mutations missing: no repo data)
- [x] "Uses" view (recipes that need this item), keybinds R / U on hovered items, `/kumoe recipe <item>`
- [x] Craft helper: pick an item and amount, HUD lists missing materials (checks inventory and sacks)
- [x] Recipe tree: total raw materials and cost for a craft tree

## Bazaar & Auction House
- [x] Bazaar order tracker: outbid/filled notifications
- [x] Flip helper: margin and profit-per-hour for Bazaar items
- [x] AH: show lowest BIN and estimated value next to listings
- [x] Price history graphs for an item (`/kumoe price <item>`)
- [x] Misclick guard: block buying a BIN far above lowest BIN and listing far below it (thresholds, Shift to confirm)
- [x] Auction price card HUD in the BIN view (price, market price, verdict, coin difference)
- [x] AH / Bazaar search autocomplete in the sign editor
- [x] Text box instead of the sign editor for Hypixel menu input (Bazaar/AH search, amounts, party finder)
- [x] Bazaar: best sell method (instant vs. offer), daily sell limit tracker, copy cancelled order amount, order tooltips (sell limit is a self-set threshold, not Hypixel's real limit)
- [x] AH: outbid warning, copy underbid price, open item on a price website
- [x] Trade window value: both sides' value and a warning when it's lopsided
- [x] NPC shops: max affordable amount, cost per item in shop tooltips
- [x] Money makers: craft, Forge, NPC shop, Kat and auction (BIN vs. average) flips (`/kumoe flips craft|forge|npc|kat|ah`)
- [x] Price watchlist: alert when an item goes above / below a price (`/kumoe watch`)
- [x] Coins per Bit / Pelt / North Star / Fossil Dust in currency shops, best offer outlined
- [x] Auction listing totals in Manage Auctions (running, sold, expired)

## Scam protection
- [x] Chat risk check: flag messages that match scam patterns (fake trades, "lend me", fake giveaways, Discord / link bait, urgency) with a warning line
- [x] Blacklist / whitelist with commands, a manager screen and a warning when a listed player messages, trades or parties you
- [x] Trade warnings: lopsided trade, unknown player, items in the trade that are worth far more than what you get
- [x] Review queue: past flagged messages with "safe" / "scam" tags

## Dungeons
- [x] Party finder overlay: show cata level, secrets, class levels of applicants
- [x] Score calculator HUD
- [x] Secret counter / room tracker
- [x] Dungeon chest profit (cost of opening vs. value of contents)
- [ ] Terminal / device solvers for floor 7 (opt-in, check Hypixel rules first) (terminal highlights, Simon Says and timing done, default off; arrows and lights need data that only exists in other mods' code)
- [x] Dungeon map: rooms, doors, checkmarks, player heads, room names, secrets per room, mimic and score info
- [x] Puzzle solvers (highlight only): Quiz, Three Weirdos, Creeper Beams, Higher or Lower (Blaze), Boulder, Ice Fill, Ice Path, Teleport Maze, Water Board, Tic Tac Toe (all done; downloaded from Odin at runtime)
- [x] Secret waypoints per room (room detection + room data), secret routes with a recorder
- [x] Spirit leap overlay: bigger leap menu with class, name and status
- [x] Score alerts (270 / 300), crypt reminder, mimic / prince killed message, death counter
- [x] Teammate features: low health alert, class color outlines, leap announce, missing teammate warning
- [x] Wither / blood door and key highlight, blood camp timers, starred mob and Fel highlight
- [ ] Boss helpers: Livid finder, Spirit Bear timer, Terracotta timers, wither dragon spawn timers and priority (M7), Goldor terminal waypoints, Sadan / Necron tick timers (Livid, Spirit Bear, Terracotta and Watcher done; M7 dragons, Goldor and Sadan/Necron timers missing)
- [x] Terminal times, terminal status HUD and terminal tracker per player
- [x] Croesus helper: opened chests, best chest per run, Kismet hint; splits / run timer
- [x] Sellable item and salvage highlighter after runs
- [x] Party join info: cata level and secrets of players joining your party (chat line)

## Kuudra & Crimson Isle
- [x] Kuudra: phase tracker, supply and pearl waypoints, build progress, Kuudra HP and danger warnings, arrow poison warning
- [x] Kuudra chest profit and run tracker (profit per run, per hour, key cost)
- [x] Crimson Isle reputation helper: daily quests with location, progress and items needed
- [x] Miniboss respawn timers, Ashfang helpers, Vanquisher alert and share
- [x] Dojo rank and score display, Matriarch and volcano explosivity displays

## Mining
- [x] Commission tracker HUD
- [x] Powder (Mithril / Gemstone / Glacite) per hour
- [x] Forge timers
- [x] Crystal Hollows waypoints (manual + shared via chat coords)
- [x] HOTM tree helper: level as stack size, total progress, next level cost, powder needed to max, powder reminders
- [x] Commission highlights: commission mobs and blocks, completed commissions in the menu
- [ ] Mining events tracker: upcoming / active events per lobby (Goblin Raid, Raffle, Mithril Gourmand, ...) (active events in your lobby only)
- [x] Glacite Mineshaft: mineshaft detection, pity counter, corpse waypoints, corpse loot and key count
- [ ] Fossil excavator solver (highlight the likely fossil tiles) and excavation profit (skipped: fossil shapes only exist inside other mods' code)
- [x] Metal detector solver (Mines of Divan) and wishing compass solver
- [ ] Fetchur and Puzzler solvers (skipped: answers only exist inside other mods' code)
- [x] Crystal Hollows: chest highlight, nucleus run tracker and profit, area labels, walls
- [x] Gemstone / mining profit per hour, powder chest timer and highlight
- [x] Sky Mall buff display and ability ready alert
- [x] Cold overlay and warnings (Glacite Tunnels)
- [x] Scatha: worm spawn cooldown, pet drop title
- [ ] Golden goblin and precision mining highlights, block strength guide (block strength data is in the SkyHanni repo, not downloaded yet)

## Farming
- [x] Garden visitor helper: show required items and their cost
- [x] Crop per hour / BPS tracker
- [x] Pest tracker and plot highlighting
- [x] Jacob's contest timer and medal thresholds
- [x] Contest summary, personal best gains, farming fortune needed for each medal
- [x] Crop milestone display, garden level, farming fortune display, crop money per hour, best crop time
- [x] Visitor extras: shopping list HUD, visitor timer, reward warning (rare / copper value), visitor highlight, compact visitor chat
- [x] Pest extras: pest finder (plot + waypoint), pest profit tracker, spray timers, bait type info, pest warning at 4+, Pest Repellent timer (bait type info is only a price line)
- [x] Composter display: organic matter / fuel levels, time left, cheapest refill
- [x] Optimal speed and yaw/pitch display per crop, lower mouse sensitivity keybind, lane switch notify
- [ ] Plot borders, Greenhouse and mutation helpers (greenhouse/mutation only mirrors tab lines)
- [x] Anita medal profit, SkyMart copper prices
- [ ] Elite farming weight and leaderboards (elitebot.dev) (own rank only; default off: the new eliteskyblock.com API terms need permission for public use)

## Slayer & Combat
- [x] Slayer quest progress HUD + boss spawn alert
- [x] Slayer profit tracker (drops, cost per boss)
- [x] Mob highlighting (starred mobs, minibosses)
- [x] Damage splash compacting
- [x] Boss health display: HP, phase and timer of slayer bosses, dungeon bosses and world bosses
- [x] RNG meter display, boss spawn soon alert, kill time message, remaining kills to spawn
- [x] Line to your own boss, highlight own boss, hide other players' bosses and irrelevant mobs
- [x] Voidgloom: beacon / Nukekubi / glyph alerts, hits phase
- [x] Inferno Demonlord: attunement colors, fire pillar timer, dagger helper
- [x] Riftstalker Bloodfiend: twinclaws, ichor, killer spring and steak stake alerts
- [x] Tarantula: egg sac highlight, cocoon warning
- [x] Deployables display (flares, orbs) with remaining time
- [x] DPS meter from damage splashes (opt-in)
- [x] Bestiary progress display and ghost tracker
- [ ] The End: dragon fight profit, ender node tracker (dragon profit only counts rare drops)
- [ ] Spider's Den: Arachne and Broodmother spawn timers, area miniboss timers (Broodmother state only)

## Fishing
- [x] Bobber timer and "fish on!" alert
- [x] Sea creature catch tracker + rare catch notification
- [x] Trophy fish tracker
- [x] Fishing profit tracker (catches → coins per hour)
- [x] Hotspot radar / highlight and "hotspot gone" warning
- [x] Bait display and bait warnings
- [x] Sea creature HP, kill timer, lootshare range sphere
- [x] Barn fishing timer (sea creatures alive, time since first)
- [x] Trophy fish numbers in the catch message, Odger total caught
- [x] Golden fish timer, Totem of Corruption display, thunder sparks highlight
- [x] Hide other players' bobbers, lava → water replacement (Crimson Isle, visual only)

## Foraging & Hunting
- [x] Tree progress display and foraging profit tracker
- [x] HOTF tree helper: level as stack size, costs, whispers per hour, reminders
- [ ] Galatea: mute phantoms, Moonglade beacon color, shulker recolor, Starlyn sisters profit (Moonglade beacon color missing)
- [x] Hunting: shard tracker, lasso display, attribute shard overlay and levels, hunting box value
- [x] Hunting mob highlighters (Hideonleaf, Invisibug, Birries, ...), Safari shard checklist

## Diana (Mythological Ritual)
- [x] Burrow guess from the spade particle trail, arrow guess after digging
- [x] Nearby burrow detection from particles (start, mob, treasure) with waypoints and chain step
- [x] Nearest warp suggestion + warp keybind (one press, one `/warp`)
- [x] Diana trackers: loot with profit, mobs, "mobs since Inquisitor", Magic Find, past events
- [x] Rare mob features: Inquisitor / King / Manticore / Sphinx highlight, share and receive coordinates, HP alerts, lootshare indicator
- [x] Sphinx question solver (highlight the answer only)
- [x] Griffin pet warning, mute bugged spade sounds

## The Rift
- [x] Rift timer and time warnings
- [x] Motes: NPC sell value in tooltips, motes per session, motes orbs highlight
- [x] Enigma soul waypoints, blood effigies timers
- [ ] Area helpers: Mirrorverse (dance room, upside down parkour, lava maze), Living Cave, Wilted Berberis, Timite, Larva / Odonata highlights (Wilted Berberis and Larva/Odonata done; Mirrorverse, Living Cave and Timite need data)
- [x] Vermin tracker, Crux talisman progress, Living Metal suit progress

## Events & calendar
- [x] Event notifications: toast before calendar events start (Jacob, Dark Auction, Spooky, Jerry, mayor, Fishing Festival while Marina's perk is active; the Mythological ritual runs all term, so there is nothing to count down)
- [x] Hoppity's Hunt: egg locator, egg spawn timers, collection stats, duplicate / new rabbit summary
- [x] Chocolate Factory: best upgrade per chocolate, time tower and rabbit barn helpers, stray rabbit highlight, upgrade reminders
- [ ] Jerry's Workshop: frozen treasure tracker, Reindrake warp helper, gift profit and unique gift counter, present waypoints (present waypoints missing)
- [ ] Spooky Festival: chest alert, candy tracker; Carnival helpers (fruit digging solver, zombie shootout, goals) (chest alert, candy and Carnival goals done; fruit digging and zombie shootout solvers missing)
- [ ] Dark Auction item display, Stonks auction timer, Year 400 / special year helpers (Dark Auction countdown, Stonks timer and Year 400 countdown done; DA item display missing)
- [x] New Year and Century cake trackers (missing years, cheapest missing) (cheapest missing from Auction House listings seen in game)
- [ ] City project and fame reminders, Bingo card display and next step helper (city project reminder and Bingo done; fame reminders missing)

## Minions, pets & misc islands
- [ ] Minion helpers: upgrade cost, XP from collecting, last collected time, Inferno minion profit (Inferno and every other minion: profit measured from what the minion produced between your looks, minus fuel; XP from collecting still open)
- [ ] Experimentation table: Superpairs / Chronomatron / Ultrasequencer solvers (highlight only), dry streak, profit (solvers and dry streak done; profit missing)
- [x] Harp helper (highlight next note)
- [x] Pets: pet XP tooltip, candy used, highlight current pet in menu, autopet title, George pet prices (George: his offer vs. lowest BIN in his menu; menu text unverified)
- [x] Fairy souls tracker with waypoints (repo data)
- [x] Trevor the Trapper: mob tracker and direction

## Waypoints
- [x] Generic waypoint system (render beacon/box + label + distance)
- [x] Import/export waypoints as text
- [x] Per-island waypoint sets
- [x] Ordered waypoint routes: record, follow with "next" line, auto-advance when reached
- [x] Import formats from other tools (Skytils, ColeWeight, Soopy) and route sharing as text
- [x] Line to waypoint / tracer option, distance cutoff, scale and opacity options
- [x] Etherwarp target preview (show where the teleport lands)
- [x] Waypoint groups that can be toggled as a whole

## Profile viewer
- [x] `/kumoe pv <player>`: skills, slayers, cata, networth using the Hypixel API
- [x] Inventory/armor/pet preview using the existing `ItemSlot` widget
- [ ] More pages: collections, HOTM / HOTF, bestiary, dungeons details (floors, PBs, class levels), Kuudra, Rift, garden, museum (all done; HOTF shows whispers only, no level)
- [x] Storage pages: backpacks, ender chest, wardrobe, accessory bag and magical power
- [x] Profile switcher, player model render, `/kumoe pv party`
- [x] Click a name in chat or party finder to open their profile

## Progression helper
- [x] Pick what you main (Mage, Berserk, Archer, Tank, Healer, Slayer, Kuudra, Mining, Farming, Fishing, Foraging) and get a staged path: levels, gear, pets, areas and tips (`/kumoe progress`)
- [x] Goals checked against the Hypixel API and the in-game caches, cost to finish a stage, tick goals off by hand
- [ ] Kumoe data repo for the paths and pattern fixes (the client already asks it for `progression/paths.json` and `patterns.json`; the repo does not exist yet)
- [x] SkyBlock level next steps: XP to the next level, cheapest skill and Catacombs levels per SkyBlock XP, cheapest museum donations (`/kumoe sblevel`)

## Reliability & tooling
- [x] Hypixel Mod API: island and party from Hypixel's location and party packets (built in, or through the `hypixel-mod-api` mod when installed); scoreboard, tab list and chat stay as the fallback
- [x] Named patterns: every Hypixel text regex has an id; fixes from `patterns.json` (data repo or `config/kumoe/patterns.json`) apply without a release, if the capture groups match
- [x] Game text recorder (debug mode): distinct chat, action bar, sidebar and tab lines with the patterns that match them; `/kumoe debug lines [save|clear]`, unmatched lines in bug reports
- [x] Pattern fixture tests: `src/test/resources/fixtures/lines.txt` runs game lines against their patterns
- [x] Release workflow: tag `v*` builds every version, creates the GitHub release and publishes to Modrinth
- [x] Per-source timings in debug mode: `/kumoe debug perf [reset]`

## Profile history
- [x] Daily local snapshots of networth, purse, bank and levels per profile, with graphs and 7 / 30 day changes (`/kumoe history`)

## Rendering & performance
- [ ] Hide far entities, particles, armor, lesser orbs, XP orbs, other players (per island) (all done except lesser orbs, which is unclear)
- [x] Block overlay and glowing dropped items (rarity color)
- [x] Custom names / nametag tweaks for players (client-side only)
- [x] Item customization: client-side name, dye color, glint, armor trim for your own items

## Polish
- [x] Theme presets and accent color picker
- [x] Config migration between mod versions
- [x] Update checker
- [x] Performance pass: avoid per-frame allocations in HUD rendering
- [x] Localization: translation keys for core screens + `de_de`
- [x] "What's new" list after an update, option to start new features off
- [x] Toggle everything off temporarily without losing settings
- [x] Config backup, import and export (clipboard / file)
- [x] Discord Rich Presence (island, activity), no extra dependencies
- [x] First-run setup screen (pick common presets)

## Rules
Keep everything within Hypixel's allowed-modifications policy: no automation, no macros, no auto-clicking or features
that play the game for the player. Display information, highlight, warn.

- Blocking the player's **own** clicks or drops (item protection, misclick guard) is fine.
- Sending a chat message or command is fine when the player triggers it (key press, button click, command): one
  press, one action, never a sequence. Examples: share coords, inventory buttons, warp keybinds, party commands typed by
  the player.
- Messages Kumoe sends without a direct trigger (party chat command replies, drop announcements in party chat) are
  opt-in and off by default.
- Solvers only highlight. Never click, aim or move for the player. Features close to the line (F7 devices, terminals)
  stay opt-in, default off, with a note in their description.
