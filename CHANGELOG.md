# Changelog

The release workflow uses the section whose heading matches the tag's version as the release notes. Without one it
lists the commits since the previous tag.

## Unreleased

### Added
- Hypixel Mod API: island and party come from Hypixel's location and party packets, built in or through the
  `hypixel-mod-api` mod when it is installed. Scoreboard, tab list and chat stay as the fallback.
- Named patterns: every Hypixel text regex has an id, and a fix in `patterns.json` (from the data repo or
  `config/kumoe/patterns.json`) applies without a new release.
- Game text recorder in debug mode (`/kumoe debug lines`, `/kumoe debug patterns`). Bug reports list the recorded
  lines that no pattern matched.
- Per-source timings in debug mode (`/kumoe debug perf`).
- Profile history: daily snapshots of networth, purse, bank and levels, with graphs (`/kumoe history`).
- Museum helper: missing donations sorted by coins per SkyBlock XP (`/kumoe museum`).
- Shard fusion helper: the value of the shards in the fusion menu.
- SkyBlock level next steps (`/kumoe sblevel`).
- Cheapest missing New Year cakes, from the Auction House listings you have looked at (`/kumoe cakes`).
- George's pet offer compared with the pet's lowest BIN.
- Measured minion profit in the minion menu: coins per hour from what the minion actually produced, minus fuel.
  Works for Inferno minions without drop rates.
- Release workflow: a `v*` tag builds every version and publishes to GitHub Releases and Modrinth.

### Fixed
- Diana mob tracker missed "Uh oh! You dug out a …" lines.
