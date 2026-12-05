# Roadmap implementation plan

How the rest of `ROADMAP.md` gets built. Every workstream agent reads this file first.
The **Rules** section of `ROADMAP.md` overrides everything here: information display only, no automation, no macros,
never send packets or click for the player. Blocking the player's *own* accidental clicks/drops (item protection) is fine.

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
