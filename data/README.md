# Kumoe data

Data files the mod reads at runtime. Each one ships inside the jar (copied at build time) and the mod also fetches
the version on `main` from GitHub (at most once a day, cached in `config/kumoe/remote/kumoe/`), so a fix here
reaches players without a release. A download is only used when its `revision` is higher than the bundled one:
**bump `revision` on every change.**

| File | Used by | Source |
| --- | --- | --- |
| `progression/paths.json` | `/kumoe progress` | written for Kumoe |
| `patterns.json` | `ChatHooks`: replacement regexes when Hypixel rewords a message | `/kumoe debug capture` |
| `mining/fetchur.json` | Fetchur's request (Dwarven Mines HUD) | community wiki, Fetchur |
| `mining/block_strength.json` | Block strength guide (mining HUD) | community wiki, Block Strength and block pages |
| `pets/george.json` | George's price in pet tooltips | community wiki, George |
| `events/dark_auction.json` | Minimum bid and market value in Dark Auction tooltips | community wiki, Dark Auction |

`DataFilesTest` checks every file here parses, has a `revision`, and that every key in `patterns.json` is a regex the
mod really uses and the replacement keeps its capturing groups.

## Fixing a chat pattern

1. Record the new wording in game: `/kumoe debug capture start`, trigger the message, `/kumoe debug capture stop`.
2. Find the pattern in the code (`git grep` part of the old wording) and copy its regex exactly as the code has it,
   Java string escapes undone (`\\d` in Java source is `\d` in the regex). In JSON, escape backslashes again.
3. Add `"<old regex>": "<new regex>"` under `overrides`, bump `revision`, and add the new line to
   `src/test/resources/game-lines/` under the pattern so the next release fixes the code too.
