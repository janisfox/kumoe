# Roadmap implementation plan

How the rest of `ROADMAP.md` gets built. Every workstream agent reads this file first.
The **Rules** section of `ROADMAP.md` overrides everything here: no automation, no macros, never click, aim or move for
the player; solvers only highlight. Blocking the player's *own* accidental clicks/drops (item protection) is fine.
Sending a chat message or command is fine only when the player triggers it (one key press / click = one action), always
through `util/CommandSender` (§5.1). Messages without a direct trigger are opt-in and off by default.

§1–§4 cover the original roadmap (done except Polish and two Dungeons/Farming leftovers). §5 onwards covers the items
added after comparing with `REFERENCES/`.

## 0. Ground rules for every agent

- Minecraft **26.2** (Mojang mappings), Fabric API `0.161.1+26.2`, Java 25. APIs differ from older versions
  (e.g. `GuiGraphicsExtractor`, `mc.gui.setScreen`, `extractRenderState`, `Identifier`). **Never guess an API**: grep
  the extracted sources first:
  - Minecraft: `/tmp/kumoe-ref/mc/net/minecraft/...`
  - Fabric API: `/tmp/kumoe-ref/fabric/net/fabricmc/fabric/...`
- Build check: `./gradlew compileJava -q` from the repo root (run with a long timeout; first run can take minutes).
  Other agents work in the same tree at the same time. If a compile error is in a file **you don't own**, it is
  someone else's work in progress: don't touch it, re-run a bit later, and judge only your own files. Your work is done
  when the build is green (or the only errors are in files you don't own and you've said so in your report).
- **Only edit files you own** (listed per workstream). Shared files you may *call* but not edit. If you truly need a
  change to a shared file, put it in your final report instead of making it.
- Don't edit `ROADMAP.md`, `README.md` or this file. Don't commit. Don't run the game.
- Code style: tabs, same Javadoc tone as existing code, small focused classes, `Kumoe.LOGGER` for logs,
  no new Gradle dependencies.
- Hypixel text formats (chat, action bar, scoreboard, tab list, lore) come from memory, so put every pattern in a
  `private static final Pattern` with a comment showing an example line, so they're easy to fix later.
- UI follows the nyxyl look (`Theme.current`, single violet accent, muted neutrals, no new hues). Never hardcode
  colors outside `Theme`, except Minecraft rarity/`§` colors in item-related text.
- HUD rendering runs every frame: no allocations per frame where avoidable (cache strings, rebuild them on tick or
  when the value changes).

## 1. Existing building blocks (read before writing code)

| Need | Use |
|------|-----|
| Toggle | `Features.register(new Feature(id, Category.X, name).description(..).defaultEnabled(..))` |
| Options (slider, text, enum, list, color, button) | `Settings` registry, added in Phase 0 (§2.A) |
| Where am I | `SkyBlock.inSkyBlock()`, `island()`, `isOn(Island...)`, `area()`, `scoreboardLines()`, `tabLines()`, `onIslandChange` |
| Chat / action bar | `ChatHooks.onChat`, `onActionBar`, `hide` (whole-line regex on stripped text) |
| Item data | `SkyBlockItem.of(stack)` (id, rarity, reforge, enchants, stars, recomb, hpb), `PriceKeys.of(stack)` |
| Prices | `Prices.bazaar/lowestBin/npcSell`, `Recipes.craftCost/buyPrice` |
| HTTP | `Http.getJson(url, maxAge)` (cached, rate limited), `Http.CLIENT_THREAD` executor |
| HUD | `HudManager.register(new HudWidget(id, name, content, x, y).showWhen(..))` |
| UI | `Panel`, `Box.row/column/free`, `Label`, `Button`, `Toggle`, `Slider`, `TextField`, `ProgressBar`, `ItemSlot`, `Spacer`, `UIScreen` |
| Text | `TextUtil.strip/clean/formatCoins/formatCoinsShort/formatAge/parseNumber` |

## 2. Phase 0 – Platform (one agent, before everything else)

Goal: remove every shared-file hotspot so later workstreams only touch their own packages.

### A. Settings model (`dev.janisfox.config`)
- `Setting<T>` base: `id`, `Category`, `name`, `description`, optional parent `Feature` (shown indented under it and
  dimmed/disabled while the parent is off), default value, `get()`, `set(T)`, `onChange`, `matches(lowerQuery)`,
  `createWidget()` returning a `UIComponent<?>`.
- Types: `BoolSetting`, `IntSetting` / `DoubleSetting` (slider, min/max/step, value formatter), `EnumSetting<E>`
  (cycle button; enum supplies a display name via a small `Named` interface or `toString`), `StringSetting`
  (text field, placeholder, max length), `StringListSetting` (editable list: rows with remove buttons + add field;
  used for chat filters, highlight terms), `ColorSetting` (ARGB, simple picker: hue slider + preset swatches + hex
  field), `ActionSetting` (a button that runs a `Runnable`, e.g. "Open waypoint manager", "Reset tracker").
- Registry `Settings.register(setting)` / `Settings.in(Category)` / `Settings.all()`; duplicate ids throw.
- Storage: new `KumoeConfig.settings` (`Map<String, JsonElement>`, Gson) keyed by setting id. Later workstreams never
  add fields to `KumoeConfig`. Move the existing theme, refresh interval and lowest BIN URL onto the new model
  (keep reading the old fields once so existing configs migrate, see also Polish → config migration).
- `Feature` gets `.settings(Setting<?>...)` or settings take `.parent(feature)`; either way the settings page shows a
  feature toggle followed by its child options.

### B. Settings screen with real category subpages (`dev.janisfox.screen.settings`)
- **Index page** (`SettingsScreen`): search bar on top; below it a 2-column grid of category cards (icon item,
  name, one-line description, "N of M on"). Clicking a card opens that category's page.
- **Category page** (`CategorySettingsScreen`): app-shell layout per nyxyl: a **left rail** listing every category
  (current one highlighted with the accent, click to switch without going back), content pane on the right with a
  header ("Settings › Mining"), the category description, then its features as groups: feature toggle row, its child
  settings indented below. Scrollable. Back button + Esc returns to the index; Esc on the index closes to the parent.
- **Search** (index page): when the query is non-empty, the grid is replaced by a flat result list of matching
  features and settings across all categories, each tagged with its category name; clicking the tag opens that
  category page. Live widgets work directly in results.
- Config saves when the settings screens close (same as today). Remember the last opened category for the session.
- `Category` enum gets `description` and an icon `Item`, and gains all categories needed later:
  `GENERAL, PRICES, HUD, QOL, CHAT, BAZAAR_AH, DUNGEONS, MINING, FARMING, SLAYER, FISHING, WAYPOINTS, PROFILE`.
  Empty categories are hidden from the index and rail.

### C. Modules (`dev.janisfox.module`)
- `Module` interface: `void init()`. `Modules.init()` called from `KumoeClient` after config, SkyBlock, ChatHooks and
  HudManager init. `Modules` lists every workstream's entry class (below), **created now as empty stubs** so later
  agents only fill them in. Feature/setting registration happens inside these classes (static fields or `init()`).

### D. Commands
- `KumoeCommands.sub(Supplier<LiteralArgumentBuilder<FabricClientCommandSource>>)` (or similar) lets a module add a
  `/kumoe <name> ...` subcommand during `init()`; the tree builder appends them for both aliases.

### E. Mixins
- One mixin config per workstream so nobody shares a JSON file: `kumoe.<ws>.mixins.json` with package
  `dev.janisfox.mixin.<ws>` and an empty `client` list, all listed in `fabric.mod.json`. Workstream ids:
  `core, economy, hud, qol, waypoints, market, mining, fishing, farming, slayer, dungeons, profile, polish`.
  An empty mixin package needs no classes; make sure the build and a mixin config with an empty list are fine.

### F. Shared services (used by several workstreams)
- `ui/Notify`: `toast(title, body)` (top-right, themed, stacked, auto-fade, drawn via HUD layer), `title(text,
  subtitle)` (big centered alert), `chat(Component)` with a `§d[Kumoe]` prefix, optional `Sounds` ping.
  Every call can be suppressed by a global setting "Alert sounds".
- `ui/hud/TextHud`: helper to build a `HudWidget` showing a themed panel with lines from a supplier that is
  re-evaluated at most every N ticks (cached `List<Component>`); title line optional. Most HUD items use this.
- `util/RateTracker`: rolling rate per hour for a cumulative counter (`add(amount)`, `perHour()`, `total()`,
  `elapsed()`, auto-pause after configurable idle time, `reset()`).
- `util/DataStore`: load/save a Gson type to `config/kumoe/data/<name>.json` (debounced save, save on client stop).
- `screen/ContainerHooks` + core mixins: for `AbstractContainerScreen`
  - `onRender((screen, g, mouseX, mouseY) -> ..)` drawn above the container,
  - `slotOverlay((screen, slot, g) -> ..)` drawn over a slot's item (for highlights, lock icons, value text),
  - `onSlotClick((screen, slot, button, clickType) -> boolean cancel)` to block the player's own click,
  - helpers: stripped container title, list of container (non-player) slots.
  Also a `KeyHooks`/drop hook: `onDropItem(stack -> boolean cancel)` for the Q key in-game and in containers.
- `render/WorldRender` is **not** Phase 0; the Waypoints workstream owns it (others use it after wave 1).

### G. Misc
- Add the `ProfileViewer` API key setting later (Profile workstream), not now.
- Keep `/kumoe` menu buttons; add a "Settings" deep link per category is not needed.

## 3. Workstreams

Each owns the listed packages, its module entry class, its `kumoe.<ws>.mixins.json` and `dev.janisfox.mixin.<ws>`.

### Wave 1 (parallel)

**W1 Economy** — owns `dev.janisfox.price` (existing) and `dev.janisfox.economy`. Entry: `economy.EconomyModule`.
- Item value estimate: base (lowest BIN / bazaar / craft cost fallback) + enchants (enchanted book bazaar price
  `ENCHANTMENT_<NAME>_<LVL>`, with sensible fallback to lower tiers), reforge stone, recombobulator, hot potato /
  fuming books, stars (essence + master stars), gemstones if cheap to add. Public API
  `ItemValue.estimate(ItemStack) -> Estimate(total, List<Part>)`. Tooltip: "Est. value" line + breakdown while
  holding Shift. Toggles per component.
- Inventory / chest total value overlay: panel next to an open container (via `ContainerHooks.onRender`) showing
  total value of the container slots (and optionally the player inventory), top 5 most valuable items.
- Purse & bank tracker HUD: purse from scoreboard (`Purse: 1,234,567` / `Piggy:`), bank from tab list when shown;
  coins/hour via `RateTracker`, session gain, reset action.

**W2 HUD widgets** — owns `dev.janisfox.hudwidgets` and new `skyblock/SkyBlockCalendar.java`. Entry: `hudwidgets.HudWidgetsModule`.
- Coordinates + area; FPS / ping (tab list latency or `PlayerInfo.getLatency`) / TPS (estimate from world time
  packets or tick timing; mark as estimate); skill XP tracker from action bar `+12.5 Farming (1,234/5,000)`
  (XP/h, time to next level); ability cooldowns (action bar `-50 Mana (Instant Transmission)` + item lore
  `Cooldown: 10s`); potion effects / God Potion / Booster Cookie (tab list "Active Effects" / "Cookie Buff"
  lines, vanilla effects as fallback); pet display (tab list pet widget lines, chat "You summoned your X");
  SkyBlock calendar (computed from the SkyBlock epoch) with upcoming Dark Auction, Jerry's Workshop, election
  (mayor via `https://api.hypixel.net/v2/resources/skyblock/election`, no key needed).
- One `Feature` per widget under `Category.HUD`; widget visibility follows both the feature and the HUD editor.

**W3 Quality of life + chat** — owns `dev.janisfox.qol` and `dev.janisfox.chatqol`. Entry: `qol.QolModule`.
- Item protection: lock keybind (default `L`) toggles lock on hovered slot / item UUID; blocks drop (Q),
  sell-to-NPC click, and salvage/trade clicks for locked items via `ContainerHooks`; lock icon overlay. Data in
  `DataStore`.
- Chat filters: built-in presets (each its own toggle: e.g. lobby join spam, profile messages, bank interest,
  ability messages, kill combo, "Sending to server"...), custom regex `StringListSetting`, mode hide vs. compact
  (stack repeated identical lines into "message (x3)").
- Copy chat message on click (ctrl/shift-click, via mixin on the chat component) with a toast "Copied".
- Wiki lookup keybind (default `F1` or unbound): open `https://wiki.hypixel.net/<Item_Name>` (or the official wiki
  search URL) for the hovered item via `Util.getPlatform().openUri` after a confirm-link screen.
- Item highlight search: a small search field shown on container screens; slots whose name/lore match get an
  accent outline, others dimmed. Also usable in the AH.
- Reminders: `/kumoe remind <duration> <text>`, cake reminder (New Year cake), forge completion API
  `Reminders.schedule(id, Instant, text)` that other modules can use, persisted in `DataStore`, delivered via `Notify`.
- Bigger / scrollable tooltips: scale setting and mouse-wheel scrolling of tall tooltips (mixin on tooltip render).

**W4 Waypoints** — owns `dev.janisfox.waypoint` and `dev.janisfox.render`. Entry: `waypoint.WaypointModule`.
- `render/WorldRender`: public helpers for filled/outlined box, beacon beam, floating label with distance, line to
  target, through walls, using the 26.2 Fabric level render events (study `/tmp/kumoe-ref/fabric/.../rendering/v1/level`).
  Used later by Farming and Dungeons, so keep the API small and documented.
- Generic waypoints (name, xyz, color, island), manager screen, `/kumoe wp add|remove|list|clear`, per-island sets
  (auto-switch on `SkyBlock.onIslandChange`), import/export as text (clipboard; own compact format + accept
  `x y z` / `x,y,z` lines and common JSON lists from other mods), share via chat coords: parse incoming
  `x: 1, y: 2, z: 3` messages into a temporary waypoint.
- Crystal Hollows waypoints: manual + chat-shared coords, preset names (Jungle Temple, Mines of Divan, ...).

### Wave 2 (parallel, after wave 1 is green)

**W5 Bazaar & AH** — owns `dev.janisfox.market` and `ui/widget/LineChart.java`. Entry: `market.MarketModule`.
- Bazaar order tracker: read orders from the "Your Bazaar Orders" / "Co-op Bazaar Orders" container lore, compare to
  live bazaar data → "outbid" / "filled" notifications (chat messages `[Bazaar] Your Buy Order for ... was filled!`).
- Flip helper: margin (sell offer − buy order, after 1.25% tax setting), volume, profit/h estimate; shown in bazaar
  item tooltips and as a `/kumoe flips` screen with the top N.
- AH: on auction browser / BIN listings show lowest BIN and `ItemValue.estimate` next to the listing price in the
  tooltip, and a slot overlay coloring good/bad deals.
- `/kumoe price <item>` screen with history graph (`LineChart` widget) from Coflnet history endpoints
  (`https://sky.coflnet.com/api/item/price/<TAG>/history/week|month`, bazaar `.../bazaar/<TAG>/history/...`),
  with item id tab completion from `Prices`.

**W6 Mining + Fishing** — owns `dev.janisfox.mining`, `dev.janisfox.fishing`. Entries: `mining.MiningModule`, `fishing.FishingModule`.
- Mining: commission tracker HUD (tab list "Commissions:" section), powder per hour (tab list / chat
  `You received +N Mithril Powder` and powder-pouch values), forge timers (read slots of the Forge container, persist,
  remind via `Reminders.schedule`).
- Fishing: bobber timer (time since cast, HUD near crosshair) and "fish on!" alert (the `!!!` armor stand above the
  bobber), sea creature tracker (chat catch messages → counts, since-last-rare, rare catch `Notify.title`), trophy fish
  tracker (chat `TROPHY FISH! You caught a ...` → per fish per tier counts).

**W7 Farming** — owns `dev.janisfox.farming`. Entry: `farming.FarmingModule`.
- Garden visitor helper (visitor GUI lore "Items Required" → cost via `Prices`, reward value, profit), crop per hour /
  BPS (crop counter / cultivating from held tool NBT + block break counting), pest tracker (tab list pests, chat
  spawn messages, alive count) and plot highlighting via `WorldRender` (Garden plot grid is 96×96 blocks centered on
  0,0 with 5×5 plots), Jacob's contest timer (every 20 min at :15, crops from calendar/API
  `https://api.elitebot.dev/contests/at/now` or Hypixel calendar if reachable) and medal thresholds (tooltip/chat
  of current contest position).

**W8 Slayer & Combat** — owns `dev.janisfox.slayer`. Entry: `slayer.SlayerModule`.
- Slayer quest HUD from scoreboard (`Slayer Quest`, boss name, `(123/1500) Combat XP`), boss spawn alert
  (`Slay the boss!`), slayer profit tracker (RNG/drops chat lines, cost per boss tier, per-hour), mob highlighting
  (glowing outline for starred mobs / minibosses by name, via mixin or Fabric entity glow API; client-side only),
  damage splash compacting (rename damage armor stands `✧12,345,678✧` → `12.3M`, option to hide).

### Wave 3 (parallel)

**W9 Dungeons** — owns `dev.janisfox.dungeons`. Entry: `dungeons.DungeonsModule`.
- Party finder overlay (applicant lore: cata level, class levels, secrets if available), score calculator HUD
  (standard skill/explore/speed/bonus formulas from tab list + scoreboard + puzzle states), secret counter (action bar
  `3/7 Secrets`) and room tracker (completed rooms from tab list), dungeon chest profit (Croesus / reward chests:
  contents value via `ItemValue` minus chest cost from lore), terminal/device solvers for F7: **opt-in, default
  off**, highlight-only (never click), description says it's at the player's own risk.

**W10 Profile viewer** — owns `dev.janisfox.profile`. Entry: `profile.ProfileModule`.
- `/kumoe pv <player>`: Mojang UUID lookup, Hypixel API v2 `skyblock/profiles` (needs the user's own API key:
  `StringSetting` "Hypixel API key", masked display; clear error when missing), selected profile, skills, slayers,
  catacombs + class levels, networth via `ItemValue` on decoded inventories. Inventory / armor / pet tabs using
  `ItemSlot`: decode base64 gzip NBT (1.8 format) → build display `ItemStack`s with name, lore and custom data
  (legacy id → modern item table for common items, fallback to a neutral item).

### Wave 4

**W11 Polish** — owns `ui/Theme.java`, `config/` migration bits, `dev.janisfox.polish`, lang files. Entry: `polish.PolishModule`.
- Theme presets (add a few within the single-accent rule) + accent color picker (`ColorSetting` → derived accent).
- Localization: translation keys for core screens (menu, settings framework, category names/descriptions) +
  `de_de`; features fall back to literal names.
- Config migration: `configVersion` field, ordered migrators, backup of the old file before migrating.
- Update checker: Modrinth API (`/v2/project/kumoe/version`), configurable, silent on failure, one chat message
  per session when newer.
- Performance pass over every HUD widget and overlay: no per-frame allocations, cached text.

## 4. Order and verification
1. Phase 0 → review → build green.
2. Wave 1 (W1–W4 in parallel) → review → build green.
3. Wave 2 (W5–W8) → review → green.  4. Wave 3 (W9–W10) → green.  5. Wave 4 (W11) → green.
6. Final review pass, `ROADMAP.md` checkboxes updated, notes on what needs in-game verification.

## 5. Expansion: features from `REFERENCES/`

Everything unchecked in `ROADMAP.md` below the original sections. Same ground rules as §0 (own files only, no new
Gradle deps, patterns in `private static final Pattern` with an example line, nyxyl look, no per-frame allocations).

**Using the references.** `REFERENCES/` holds other SkyBlock mods (SkyHanni, Skyblocker, SkyOcean, Odin, SBO, stella,
CustomScoreboard, Enhanced-SkyRecipes, ScamScreener, ScamScreener-MarketGuard). They are GPL / LGPL / Apache / BSD or
custom licensed, Kumoe is MIT: read them for **behaviour, message formats, data sources and edge cases only**. Never
copy code, assets, repo data files or long regex lists verbatim; write Kumoe's own version. Each workstream below names
the reference classes worth reading (paths are shortened: `SH` = `SkyHanni/src/main/java/at/hannibal2/skyhanni/features`,
`SB` = `Skyblocker/src/main/java/de/hysky/skyblocker/skyblock`, `ODIN` = `Odin/**/features/impl`,
`STELLA` = `stella/**/features`; use `find REFERENCES -name <Class>.*`).
Reference mods also differ in what they allow: skip anything that clicks, aims or moves for the player (Odin auto
features, SBO "Fast AOTV" and Sphinx answer key, auto invite / kick / requeue).

### 5.1 Phase 1 – Platform 2 (one agent, before wave 5)

Goal: the shared services that several new workstreams need, so they don't each build their own.

- **Repo data** (`dev.janisfox.repo`): download the NEU repo archive (`https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO`,
  zip of the default branch) via `Http`, unpack to `config/kumoe/repo/`, refresh when the latest commit changes (check
  at most every 6 h). `RepoItems` (id → display name, lore, legacy item, wiki link), `RepoRecipes` (crafting, forge,
  NPC shop, drops, essence, Kat), `RepoConstants` (fairy souls, enigma souls, essence costs, pet levels, reforges,
  garden constants). Move `price/Recipes` onto it (keep its public API). Ref: SkyRecipes data loader, `SB/itemlist`.
- **Profile state** (`skyblock/ProfileState`): profile name (`Profile: Apple` in tab, chat `You are playing on profile:`),
  type icons (♲ ironman, ☀ stranded, Ⓑ bingo), co-op members, purse / bits / motes from the scoreboard,
  `onProfileChange`. `DataStore` gets a per-profile variant (`data/<uuid>/<profile>/<name>.json`).
- **Storage cache** (`dev.janisfox.storage`): when a backpack, ender chest page, sack, wardrobe, accessory bag, pets
  menu, vault or museum menu is open, snapshot its items (via `ContainerHooks`) into a per-profile store with a
  timestamp. API: `StorageCache.all()`, `find(Predicate<ItemStack>)`, `sack(id)`. Ref: `SB/storageoverlay`, SkyOcean item search.
- **Profit tracker** (`dev.janisfox.tracker`): `ProfitTracker(id, name)` with `addItem(id, amount)`, `addCoins`,
  `addCount(label)`, session + total stored in `DataStore`, price per line from `Prices` (bazaar instant sell / sell
  offer / NPC option), AFK pause via `RateTracker`, hidden lines, sort modes, reset action; `TrackerHud` renders it as
  a `TextHud`. Ref: SkyHanni `utils/tracker/SkyHanniTracker`, SBO Diana trackers.
- **Mob detection** (`dev.janisfox.entity`): link nametag armor stands to the mob below them, parse
  `[Lv25] ✯ Zombie 1,234/2,000❤`, expose `SkyBlockMob(name, level, hp, maxHp, starred, corrupted, entity)`,
  `onMobSpawn / onMobDespawn`. Generalize slayer's glow into `render/Glow.register(predicate, colorSupplier)` (core
  mixin), move `slayer/MobHighlight` onto it. Ref: `SH/combat/mobs`, `SB/entity`.
- **Party** (`skyblock/Party`): members, leader, join / leave / disband / transfer chat lines, `/p list` output.
- **Keybinds** (`dev.janisfox.input`): `KeybindSetting` (shown in settings, rebindable, unbound allowed), a
  "Keybinds" category page listing every Kumoe key; `Keys` from QoL moves onto it.
- **CommandSender** (`util/CommandSender`): the only way features send chat or commands. `send(String)` only works
  inside a player trigger (key press, click, command execution: set by the input / container hooks for that frame),
  max one send per trigger; `sendOptIn(String, BoolSetting)` for untriggered messages, which must be a setting that
  defaults to off. Everything else is logged and dropped.
- **Alert sounds**: `SoundSetting` (vanilla sound id or file in `config/kumoe/sounds/`, volume, test button);
  `Notify` takes an optional `SoundSetting`.
- **Categories**: add `SCOREBOARD, INVENTORY, RECIPES, SCAM, CRIMSON, FORAGING, DIANA, RIFT, EVENTS, MISC, RENDER`
  (with description + icon). Module stubs and `kumoe.<ws>.mixins.json` for every new workstream below, listed in
  `Modules` and `fabric.mod.json`.

### 5.2 Wave 5 (parallel, after Platform 2 is green)

**W11 Polish** (moved up: config migration matters before hundreds of new settings land) — scope from §3 plus:
"what's new" list (settings added since the last run's version, shown on top of the settings index, option to start
them off), toggle-everything-off (global kill switch, settings untouched), config backup / import / export, first-run
setup screen, Discord Rich Presence over local IPC written by hand (no dependency; Unix socket / Windows named pipe).
The HUD performance pass moves to W30. Ref: `SH/misc/discordrpc`, `SH/misc/update`, SBO "What's New".

**W12 Scoreboard & tab list** — owns `dev.janisfox.scoreboard`, `dev.janisfox.tablist`. Entry: `scoreboard.ScoreboardModule`.
- Custom scoreboard: hide the vanilla sidebar (mixin), render a themed panel with reorderable elements (settings list
  with drag order or up/down buttons), each element a small class with `visible()` and `lines()`. Event lines with a
  priority queue, unknown lines passed through. Hide while chat / F3 / tab list is open. Ref: CustomScoreboard
  (whole mod), `SH/gui/customscoreboard`.
- Compact tab list + pinned tab widgets: parse tab widgets (`SkyBlock.tabLines()` grouped by header), render as cards;
  any widget can be pinned as a HUD element. Ref: `SB/tabhud`, `SH/misc/compacttablist`.

**W13 Inventory** — owns `dev.janisfox.inventory`. Entry: `inventory.InventoryModule`.
- Slot text, rarity backgrounds (core mixin hook `ContainerHooks.slotOverlay` + hotbar mixin), storage overlay and
  storage preview tooltip (from `StorageCache`), global item search screen, inventory buttons with editor, slot binding,
  wardrobe / pet / loadout keybinds and command keybinds (all via `CommandSender` or a single slot click inside the
  open menu per key press), hotkey profiles with contexts, hide non-clickable items, extra tooltip lines, consumable
  protection, middle-click fix / no cursor reset, open-last-storage, anvil / reforge helper, shift-click helpers.
- Ref: `SB/item/slottext`, `SB/item/background`, `SB/storageoverlay`, `SB/quicknav`, `SH/inventory`,
  STELLA `msc/InventoryButtons`, `msc/SlotBinding`, ODIN `skyblock/SlotBinds`, SkyOcean hotkeys / lore modifiers.

**W14 Chat & commands** — owns `dev.janisfox.chatqol` (existing), `dev.janisfox.chatplus`. Entry: `chatplus.ChatPlusModule`.
- Chat rules with editor screen (regex, replacement, actions, island filter; stored as settings JSON), player chat
  formatting (profile icons from `ProfileState` of others via tab / chat prefix), rare drop / sack messages with price,
  chat peek + longer history, translation (opt-in), mark players, party chat commands (opt-in via
  `CommandSender.sendOptIn`), shortened coins.
- Commands: tab completion for `/warp`, `/gfs`, `/viewrecipe`, players, `/joininstance` (Brigadier suggestion mixin
  on the chat screen's command suggestions); `/kumoe calc`, `/kumoe sendcoords` + keybind.
- Ref: `SB/chat` (ChatRule*), `SH/chat`, `SH/commands`, `SH/commands/tabcomplete`, SkyOcean chat config.

**W15 Recipes** — owns `dev.janisfox.recipes`. Entry: `recipes.RecipesModule`.
- Item list overlay beside container screens (search field, paged grid of `RepoItems`, prices in tooltip), recipe /
  uses screen with one page type per recipe kind, R / U keybinds, `/kumoe recipe <item>` with completion, craft
  helper HUD (missing materials vs. inventory + sacks), recipe tree with total raw cost. Built with Kumoe's UI library,
  no recipe-viewer dependency. Ref: Enhanced-SkyRecipes (categories, search syntax), `SB/itemlist`, SkyOcean craft helper.

**W16 Market & scam** — owns `dev.janisfox.market` (existing), `dev.janisfox.scam`. Entries: `market.MarketModule`, `scam.ScamModule`.
- Market: misclick guard (cancel the confirm click via `ContainerHooks.onSlotClick` when the price is off by more than
  the threshold, Shift-click overrides, toast explains why), auction price card HUD, sign-editor autocomplete, Bazaar
  best sell method / limit tracker / cancelled order clipboard / order tooltip, AH outbid warning / copy underbid /
  price website, trade window value, NPC shop helpers. Ref: ScamScreener-MarketGuard (whole mod),
  `SH/inventory/bazaar`, `SH/inventory/auctionhouse`, `SH/inventory/TradeValue`, `SB/AuctionBazaarAutocomplete`.
- Scam: rule-based scorer over incoming chat (patterns, weights, per-player history window), warning line with
  "details / mark safe / blacklist" click actions, black / whitelist (`/kumoe scam ...` + screen), trade warnings,
  review queue persisted in `DataStore`. No auto `/p leave` (would be untriggered). Ref: ScamScreener (pipeline
  stages, rule categories; do not copy its rule data).

**W17 Economy & HUD extras** — owns `dev.janisfox.economy`, `dev.janisfox.price`, `dev.janisfox.hudwidgets`. Entries: existing.
- Economy: item value screen (keybind), more value sources, price basis setting, ironman / stranded NPC-only mode
  (from `ProfileState`), sack value overlay, average BIN + volume tooltip line, own-networth HUD (`StorageCache`).
  Ref: `SH/misc/items` (EstimatedItemValue*), `SB/item/ValueBreakdownPopup`, SkyOcean item value screen.
- HUD: status bars (hide the matching action bar parts via `ChatHooks.onActionBar` rewrite), movable vanilla HUD
  parts (mixins on `Gui`), mayor & minister overlay, quiver display + warning, item pickup log (inventory diff each
  tick + sack chat lines), magical power / soulflow / bits, movement speed, Legion / Bobbin' counter, custom text HUD
  with placeholders, to-do widget. Ref: `SB/fancybars`, `SH/gui` (Moveable*, MayorOverlay, QuiverDisplay,
  LegionBobbinOverlay), `SH/inventory/ItemPickupLog`, `SH/misc/customtodos`.

**W28 Waypoints 2** (in wave 5 because waves 6–7 use it) — owns `dev.janisfox.waypoint`, `dev.janisfox.render`.
- Ordered routes (record / follow / auto-advance), import formats (Skytils, ColeWeight, Soopy JSON), line / tracer,
  distance cutoff, scale and opacity, etherwarp target preview (raycast like the item's range, outline the target
  block, red when invalid), waypoint groups. Public API for other workstreams: `Routes`, `WorldRender.line`,
  `WaypointGroup` (temporary groups owned by a module, e.g. Diana burrows, enigma souls).
- Ref: `SH/mining/orderedwaypoints`, `SB/waypoint`, ODIN `render/Etherwarp`, `render/waypoints`.

### 5.3 Wave 6 (parallel, after wave 5 is green)

**W18 Dungeons 2** — owns `dev.janisfox.dungeons` + `dungeons.map`. Entry: existing. Two agents: **W18a** map, room
detection, secret waypoints and routes (owns `dungeons.map`, `dungeons.secrets`); **W18b** everything else (owns the
rest of `dungeons`). Room data comes from the NEU / community room data in repo form; if not in the NEU repo, scan
room cores at runtime and ship a Kumoe-made room table (never copy a reference mod's data file).
- Device solvers (finish the existing item: arrows, Simon Says, align, lights; highlight only, default off), puzzle
  solvers, spirit leap overlay (bigger menu, the player clicks), score alerts, crypt reminder, mimic / prince,
  death counter, teammate features, door / key highlight, blood camp, boss helpers, terminal times / status /
  tracker, Croesus helper, splits, sellable / salvage highlight, party join info.
- Ref: ODIN `dungeon/*`, `dungeon/puzzlesolvers/*`, `dungeon/map/*`, `boss/*`; STELLA `stellanav`, `dungeons`,
  `secrets`; `SB/dungeon`, `SB/dungeon/puzzle`, `SB/dungeon/secrets`; `SH/dungeon`.

**W19 Mining 2** — owns `dev.janisfox.mining`. Entry: existing.
- HOTM helper, commission highlights, mining events (community event API if reachable, else per-lobby from
  scoreboard / chat), mineshaft + corpses, fossil solver, metal detector + wishing compass solvers, Fetchur / Puzzler,
  Crystal Hollows extras, gemstone profit (`ProfitTracker`), powder chests, cold overlay, Scatha, highlights.
- Ref: `SH/mining/*`, `SB/dwarven/*`, SkyOcean mining config.

**W20 Farming 2** — owns `dev.janisfox.farming`. Entry: existing.
- Medal thresholds (finish the existing item: elitebot contest brackets API), contest summary / PB / FF needed,
  milestones, garden level, FF display, crop money, visitor extras, pest extras (`ProfitTracker`, waypoint via
  `WaypointGroup`), composter, optimal speed / angles, lower sensitivity key, plot borders, greenhouse, Anita /
  SkyMart, elite weight + leaderboards.
- Ref: `SH/garden/*`, `SB/garden`, SkyOcean garden config.

**W21 Slayer & Combat 2** — owns `dev.janisfox.slayer`, `dev.janisfox.combat`. Entry: existing `SlayerModule` + `combat.CombatModule`.
- Boss health display (via `SkyBlockMob`), RNG meter, spawn soon / kill time / remaining kills, own boss line and
  highlight, hide irrelevant mobs, per-slayer helpers (Voidgloom, Blaze, Vampire, Tarantula), deployables, bestiary +
  ghosts, End dragons + ender nodes, Spider's Den timers.
- Ref: `SH/slayer/*`, `SH/combat/*` (damageindicator, ghosttracker, end), `SB/slayers`, `SB/end`.

**W22 Fishing 2 + Foraging & Hunting** — owns `dev.janisfox.fishing`, `dev.janisfox.foraging`. Entries: existing + `foraging.ForagingModule`.
- Fishing: profit tracker, hotspots, bait, sea creature HP / timer / lootshare sphere, barn timer, trophy numbers in
  chat, Odger, golden fish, totem, thunder sparks, hide bobbers, lava → water (visual fluid render mixin).
- Foraging & Hunting: tree progress + tracker, HOTF helper (shares the tree overlay code shape with HOTM, but keep it
  in its own package), Galatea helpers, hunting shard / lasso / attribute / box value, highlighters, Safari checklist.
- Ref: `SH/fishing/*`, `SB/fishing`, `SH/foraging/*`, `SH/hunting/*`, `SB/foraging`, `SB/hunting`, SkyOcean fishing / foraging config.

### 5.4 Wave 7 (parallel)

**W23 Kuudra & Crimson Isle** — owns `dev.janisfox.crimson`. Entry: `crimson.CrimsonModule`.
- Kuudra phases, supply / pearl waypoints (display only), build progress, danger / poison warnings, chest profit +
  run tracker, reputation helper, miniboss timers, Ashfang, Vanquisher alert / share (share = player trigger), Dojo,
  Matriarch, volcano. Ref: ODIN `nether/*`, `SB/crimson`, `SH/nether/*`.

**W24 Diana** — owns `dev.janisfox.diana`. Entry: `diana.DianaModule`.
- Spade guess (fit the particle trail, project to the burrow), arrow guess, particle burrow detection, chain step,
  waypoints via `WaypointGroup`, nearest warp + warp keybind (`CommandSender`), trackers (`ProfitTracker`), rare mob
  highlight / share / receive / HP alert / lootshare indicator, Sphinx solver (highlight), Griffin warning, mute spade.
- Ref: SBO (whole mod; read the guess math for the approach, write our own), `SH/event/diana/*`.

**W25 The Rift** — owns `dev.janisfox.rift`. Entry: `rift.RiftModule`.
- Rift timer, motes, enigma souls (repo constants), effigies, Mirrorverse / Living Cave / area helpers, Vermin
  tracker, Crux and Living Metal progress. Ref: `SH/rift/*`, `SB/rift`.

**W26 Events** — owns `dev.janisfox.events`. Entry: `events.EventsModule`.
- Event toasts (from `SkyBlockCalendar`), Hoppity (egg locator from particles / known spots, timers, stats),
  Chocolate Factory (best upgrade per CPS cost, time tower, barn, stray highlight, reminders), Jerry's Workshop,
  Spooky, Carnival, Dark Auction / Stonks, cake trackers, city projects / fame, Bingo card.
- Ref: `SH/event/*`, `SH/inventory/chocolatefactory`, `SB/chocolatefactory`, `SB/events`, `SH/bingo`, `SH/fame`.

**W27 Minions, pets & misc** — owns `dev.janisfox.misc`. Entry: `misc.MiscModule`.
- Minion helpers, experimentation solvers (highlight) + dry streak / profit, harp helper (highlight), pet extras,
  fairy souls (repo constants + `WaypointGroup`), Trevor. Ref: `SH/minion`, `SB/experiment`, `SH/pets`,
  `SH/misc/trevor`, `SH/inventory/experimentationtable`.

**W29 Profile viewer 2** — owns `dev.janisfox.profile`. Entry: existing.
- New pages (collections, HOTM / HOTF, bestiary, dungeons, Kuudra, Rift, garden, museum via `skyblock/museum` API),
  storage pages, profile switcher, player model render (`InventoryScreen.renderEntityInInventory`-style helper with a
  fake player from the Mojang skin), `/kumoe pv party` (`Party`), click names in chat / party finder.
- Ref: `SB/profileviewer2`, STELLA `msc/profileUtils`, SBO profile viewer.

### 5.5 Wave 8

**W30 Rendering & performance** — owns `dev.janisfox.renderqol` + the HUD performance pass from W11. Entry: `renderqol.RenderModule`.
- Hide far entities / particles / armor / orbs / players (per island), block overlay, glowing dropped items, nametag
  tweaks, client-side item customization (own items only, stored by UUID).
- Performance pass over every HUD widget and overlay from all waves (may touch any package, but only for
  allocation / caching fixes, no behaviour changes). Ref: ODIN `render/*`, `SH/misc` (HideFarEntities,
  ParticleHider, HideArmor), SkyOcean item customisation.

## 6. Order and verification (expansion)
1. Platform 2 → review → build green.
2. Wave 5 (W11, W12–W17, W28) → review → green.
3. Wave 6 (W18a, W18b, W19–W22) → review → green.
4. Wave 7 (W23–W27, W29) → review → green.
5. Wave 8 (W30) → green.
6. Final review: `ROADMAP.md` checkboxes, list of everything that needs in-game verification (all regexes, every
   solver, every mixin), and a rules check: grep every call to `CommandSender` and every `onSlotClick` handler and
   confirm each is player-triggered or opt-in / off by default.
