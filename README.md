# Wayfinder for MineBounds

Wayfinder is an unofficial client-side Fabric mod for Minecraft Java 26.4.1. Press **M** or type **/wf** on MineBounds to open the atlas, find collectibles, plan enchant upgrades, watch auction prices and check mine timers.

## Play

1. Set up Minecraft 26.4.1 in Prism Launcher with Java 25, Fabric Loader 0.20.1 and Fabric API 0.170.0+26.4.1.
2. Download the Wayfinder JAR from [Releases](https://github.com/CommanderAstern/minebounds-wayfinder/releases). Replace the previous Wayfinder JAR in the instance's Mods folder.
3. Join MineBounds and press **M**. The [player guide](README.txt) covers controls, settings and limitations.

The atlas estimates distant routes from public surface data. Nearby walking guidance also checks loaded blocks. Version 1.7.4 stores each block quest separately. Open **Modify → Upgrades** once per enchant. A tilde marks an estimate. Market icons use the active pack. Cards and packs without a known rarity use standard artwork. Use **Enchants → Progress** to refresh learned quests. Automatic scans start paused. Mutation Auto checks once at the estimated goal and stops when confirmed. Filter public listings with **@seller**. Missing from two complete passes means the sale outcome is unknown. A full scan clears the current auction search.

## Inventory Codex

On MineBounds, press **E** for the full-height item column. Page above the grid and search at the bottom. Use the gear beside the star to adjust the item columns or restore **Auto**. The width is saved locally and limited to the available space. Open **M → Settings → Codex** to switch it off or customize Display and Controls. Disabling keeps bookmarks and preferences, and turns off the inventory panel, shortcuts and **/wf codex** browser. When enabled, use **/wf codex** for the dedicated browser. Search items, NPC stock and mob drops. Press **R** for details, **U** for uses and **A** to bookmark. Click linked materials and select **Show on map** or **Navigate** for mapped sources. The local catalog includes 1,239 item entries, 29 NPC profiles and 117 mobs. Inventory matching uses visible names. Prices, stock and spawn locations are reference data.

The packaged Codex uses [MineBounds wiki](https://minebounds.com/wiki/items) icons, portraits and listings plus [Cookout Wiki](https://cookoutwiki.netlify.app/) recipes and camps. The regular build uses precompiled resources. The optional importer in `tools/codex.py` expects an exported design catalog and its two source sheets.

## Features

- **Settings → Echo** shows a compass and island grid in the [Echo Mine](https://minebounds.com/wiki/echo-mine). The default top center position sits below mine timers and warnings, clear of XP and Turbo. The server's shift message starts a four-minute countdown. A shift can happen sooner. A tilde marks an island inferred from loaded blocks.

- **Map → All** groups destinations under collapsible headings. **Market → Refresh** reads one background page without paging or clearing a search. Select **Settings → AH scan → All pages** for a background pass with HUD progress. Opening /ah manually takes priority.

- Select **Navigate** for walking guidance. The pointer names the target and clears within two blocks.
- The Market chart shows time-based mean asking prices. **Settings → AH scan** controls timing and alerts. **Dev** previews alerts locally and **Fun** includes the optional **ranka only mode** chat filter.

- Right-click the map, a pin or a list entry to preview a route. The collectible checkboxes track completion. The eyes control visibility.
- Medium and close views use recorded 1×1 samples with public 2×2 terrain for gaps. Mob heads and item icons use the loaded resource pack.
- **Market → Below vendor** compares auction unit prices to observed gem sell values. Check the item variant and conditions in game.

## Build and test on Windows

Launch the instance once so Prism downloads its dependencies. In PowerShell, run the following from the repository root with your own Fabric API path.

    .\Build.ps1 -FabricApi "C:\path\to\fabric-api-0.170.0+26.4.1.jar"

Use `-Prism` and `-Jdk` to override the Prism data folder and Java 25 installation. The build compiles the mod, runs the offline tests and writes the verified JAR to the repository root. The map assets are included. The optional terrain and icon generation tools live in `tools/`.

For release packaging, use Python 3.10 or newer with its standard library and run `python release.py`. The script validates the JAR and produces the community ZIP, source ZIP and standalone JAR in `dist/`. It also writes SHA256SUMS.txt for the three downloads. Pass `--out` to choose another destination. Package only from a clean checkout. The script has an explicit list of allowed sources and assets. Review new files and texture hashes before adding them to the list.

## Local data

Wayfinder keeps progress, preferences, market history and learned terrain under `config/wayfinder/` in the Minecraft instance. Public seller names, your account UUID in the journal filename, vendor quotes from item tooltips, and visited terrain can identify players or activity. Keep the whole folder and your game logs private. Share the release JAR or community ZIP. Both scanners start paused when you join a world. A refresh sends /ah or /enchants over the normal game connection. Full auction scans clear the current search. Use background checks only where the server permits them. The [player guide](README.txt) lists the data sources and explains how to reset local data.
