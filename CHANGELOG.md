# Changelog

Release notes per version. To release: rename `Unreleased` to the version (`## 1.1.0`), set `version=` in
`gradle.properties` to match, commit, then `git tag v1.1.0 && git push origin v1.1.0`. The release workflow builds
every Minecraft version, attaches the jars to a GitHub release with this section as its notes and uploads them to
Modrinth.

## Unreleased

### Added
- `/kumoe debug capture start|stop` records chat, action bar, sidebar and tab lines to `config/kumoe/debug/`
  (other players' chat is left out); `/kumoe debug patterns` lists chat hooks that haven't fired.
- Kumoe data (`data/` in the repo): fixes to chat patterns, Fetchur, block strengths and George's prices reach
  players without an update.
- Fetchur's request HUD in the Dwarven Mines.
- Block strength guide: strength, break time at your mining speed, softcap and instant-break speed of the block you
  look at (off by default).
- George's price in pet tooltips.
- F7/M7 boss timers: Wither King dragon timer and statue count, Goldor gate timer, Necron frenzy timer.
- Dark Auction: minimum bid and market value in item tooltips.

### Fixed
- Chat and action bar readings that could never match: Superpairs ultra-rare book alert, slayer RNG meter, dungeon
  boss lines, pest spawn messages, Diana mobs after "Uh oh!", mining event ends, Foraging XP, Forest Whispers and
  Metal Detector readings.
