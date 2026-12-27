<h1 align="center"><img src="docs/images/wayfinder.svg" alt="Wayfinder for MineBounds" width="100%"></h1>

<p align="center">
  <strong>Find a recipe, follow a route and track your next upgrade inside Minecraft.</strong><br>
  Unofficial client-side Fabric mod for MineBounds · Minecraft Java 26.4.1
</p>

<p align="center">
  <a href="https://github.com/CommanderAstern/minebounds-wayfinder/releases/latest"><strong>Download the latest release</strong></a> ·
  <a href="#install-in-prism">Install</a> ·
  <a href="#mining-stats-and-hud">Stats &amp; HUD</a> ·
  <a href="#inventory-codex">Codex</a> ·
  <a href="#map-and-routes">Map</a> ·
  <a href="#enchants-and-mutations">Enchants</a> ·
  <a href="#market">Market</a> ·
  <a href="#timers-and-echo-mine">Timers</a> ·
  <a href="README.txt">Player guide</a>
</p>

![The 2.5D map with Gemstone Grotto selected, mine filters on the left and Navigate at the bottom](docs/images/atlas.jpg)

*Screenshots show Wayfinder 1.9.5 in an isolated single-player test world. Auction listings, enchant levels, quest progress and mining rates use sample data.*

## Install in Prism

1. **Set up the instance.** In Prism Launcher, select Minecraft **26.4.1**. Under **Edit → Version**, install **Fabric Loader 0.20.1**. Set the instance to use **Java 25**.
2. **Add Fabric API.** Under **Mods → Download mods**, install **Fabric API 0.170.0+26.4.1**.
3. **Add Wayfinder.** Close the game. Download the Wayfinder JAR from the [latest release](https://github.com/CommanderAstern/minebounds-wayfinder/releases/latest) and add it under **Mods**. Remove any older Wayfinder JAR from that instance. You only need one copy.
4. **Join `play.minebounds.com`.** Press <kbd>M</kbd> for the map and tools, or <kbd>E</kbd> for the inventory Codex. No companion app or extra account is required.

> **Upgrading?** Keep your `config/wayfinder/` folder. The Community ZIP includes the same JAR, the player guide, skull coordinates and a checksum. The Source ZIP is for developers.

## Playing on a slower PC

Open **M → Settings → Map & HUD → Low power**. This optional setting halves the width and height of generated map tiles, uses simpler pins and Codex frames, and pauses decorative map motion. The map may look softer at high zoom. Local 1×1 samples, routes, timers and tracking stay available. Turn it off to restore the original detail and your previous motion preference.

Both modes release zoom textures after the map has been idle for three seconds. Reopening a zoomed map can briefly show the overview while the detail returns.

## Obsidian

Obsidian is the default when you have no saved style. Change it under **M → Settings → Map & HUD**. The five icons on the left open Map, Enchants, Auction House, Timers and Settings. On compact screens the tabs stay at the top.

![Map and HUD settings with three themes, low power mode and marker controls](docs/images/settings.png)

Settings groups **Map & HUD** and **Codex** under **Interface**. Under **Tracking**, choose **Stats**, **Mutations**, **Echo** or **AH scan**. **Extras** contains **Fun** and **Dev**. On small screens, hover over the row of icons to see each section’s name and purpose.

- **Explore.** Click the map search box or a category to open the location list. Close it with the minus button. Right-click a result or the terrain to preview a route. The bottom panel shows the destination, distance and **Navigate**. Select **Blocks** for mine contents. Routes start at your position. Select **Set origin** in the mine list for a different starting point, then click the **From** label to clear it.
- **Plan.** Review slot costs under **Enchants → Mutations**. The checkboxes change your local plan. Review asking prices and their history under **Auction House → Prices**.
- **Craft.** Press **E** to open the Codex. Recipe pins, bookmarks and HUD opacity carry over. You can switch back to Classic or Amethyst at any time.

### Classic and Amethyst

- **Choose a style.** Press **M → Settings → Map & HUD** and select **Classic** or **Amethyst**. Classic keeps the original navy and mint. Amethyst uses charcoal panels, violet controls and lavender labels. Switch instantly across the menu, Codex and HUD. Your choice stays on this device. Map terrain, item textures and HUD opacity stay the same.

## Crafting pins

- **Recognize pins.** A pushpin marks tracked recipes. The HUD shows the recipe and ingredient icons from the Codex. When you pin several recipes, the title and its icon rotate together.
- **Track crafting materials.** Press **E**, open a recipe, set the number of batches and select **Pin recipe**. Use **Items → Pinned** to change quantities or unpin. Shared ingredients add up across recipes. The HUD counts items in your inventory and shows gem fees separately. Bookmarks stay independent.
- **Adjust HUD opacity.** Open **Settings → Map & HUD → Arrange HUD**. Drag the slider to change panel backgrounds from 0% to 100%. Text and icons keep their contrast. Right-click the slider to restore 50%. Drag the crafting preview to choose where it appears.

## Mining stats and HUD

- **Arrange trackers.** Under **Settings → Map & HUD** or **Settings → Stats**, select **Arrange HUD**. Drag your stats card, mutation progress or alert bar. Right-click a panel to reset it. Press <kbd>Esc</kbd> to finish. Codex stays in its usual position.
- **Measure a mining session.** Stats start off. Open `/wf stats` and select **Enable stats**. Choose **Read XP** before mining and again after at least 15 seconds. Wayfinder uses the difference between the first and most recent `/xpinfo` totals to estimate XP per hour and the time to fill the last rank. The [prestige requirements](https://minebounds.com/wiki/ranks) include the final XP bar. Gem costs are separate.
- **Prediction window.** Click to cycle through Session (default), 5, 10, 15, 30 and 60 minutes. This changes hourly rates and prestige ETA while keeping session gains. XP uses readings through the latest sample. Changing windows sends no commands.
- **Count gems.** Select **Read gems** or type `/bal`. Your first reply sets the starting balance. Read again after at least 15 seconds to see gems per hour. The card shows your last balance, positive gains and the age of the reading. Other players’ balances are ignored.
- **Track earnings.** Shards use the Exiles HUD. Gems use HUD estimates until your first `/bal`, then use only your own balance replies. Rounded amounts and spending between samples can hide gains. Rewards count too. Use **Reset** for a new baseline.
- **Ready to prestige.** At the XP cap, the stats card shows hourly gem and shard gains. XP polling pauses until the next prestige. If you log in at the cap, use `/xpinfo` once. Wallet gains carry over within the same world.
- **Optional refresh.** Auto starts off. Close the menu after enabling it to read `/xpinfo` and `/bal`. Each command runs at most once a minute after mining. The two requests are staggered, and replies stay visible in chat. Changing worlds clears session stats.

| Session rates and prestige estimate | Arrange panels and adjust opacity |
| --- | --- |
| ![Example session showing XP, shard and gem gains](docs/images/stats.png) | ![HUD editor with a pinned recipe and the opacity slider at 50%](docs/images/hud.png) |

## Inventory Codex

Press <kbd>E</kbd> to browse **1,241 items**, **29 NPC profiles** and **117 mobs** beside your inventory. Press <kbd>/</kbd> to search the current tab. Use `/wf codex` to open the full browser.

![The full-height Codex grid on the right of the Minecraft inventory, with search below the icons](docs/images/inventory.png)

**Compare item details.** Hover over an item with **Full** tooltips for a preview. Click the item, then **Info >** to see its effects, requirements, stats and vendor payouts where available. Scroll for longer entries. Press Esc to return to the recipe or source list. Search also matches descriptions and stats, so try `shard gain` or `Melee Pierce`.

If you carry the item, switch between **Guide** and **In bag** to check current durability, effects and upgrades. Click **In bag** again to cycle through different copies. Only matching names with readable tooltips appear. The comparison runs locally, without a command or a saved inventory log.

<details>
<summary><strong>See item stats and requirements</strong></summary>

![Copper Sword information with combat stats and Collector value](docs/images/item-info.png)

</details>

The offline summaries combine observed item details with the [MineBounds item directory](https://minebounds.com/wiki/items), [mines](https://minebounds.com/wiki/mines) and [Furnisher](https://minebounds.com/wiki/shops). Check the in-game tooltip for rolled values or changes after a server update.

### Try a recipe from start to finish

| 1 · Check the ingredients | 2 · Find a drop | 3 · Pick a camp |
| --- | --- | --- |
| ![Lynx Claws ingredients and quantities](docs/images/recipe.png) | ![The Lynx profile lists drops and their rarities](docs/images/drops.png) | ![Map preview of the Lynx Den](docs/images/mob-map.png) |
| Search **Lynx Claws** under **Items**. Set a quantity and select **Pin recipe** to track materials. | Search **Lynx Pelt** under **Mobs**. Select **Lynx** to see its known drops. | Select **Show on map** to preview the den, then **Navigate** for directions. |

| While hovering over an item | Action |
| --- | --- |
| <kbd>R</kbd> | Open item details, recipes and sources. |
| <kbd>U</kbd> | See recipes that use it. Try this on **Lynx Pelt**. |
| <kbd>A</kbd> | Add or remove a bookmark. Saved icons appear on the left. |
| <kbd>←</kbd> / <kbd>Esc</kbd> | Go back / leave search or close the panel. |

<details>
<summary><strong>Buying a chest? Find the vendor, price and refill time</strong></summary>

Search **Chest** under **NPCs** and open **Sawyer**. His Furnisher catalog lists the shop level and stock limits. Select the chest for its unit cost and refill time. Check the shop in game before spending gems.

| Sawyer’s stock | Chest details |
| --- | --- |
| ![Sawyer's searchable Furnisher stock](docs/images/shop.png) | ![Chest listing with price, shop level, maximum stock and refill time](docs/images/chest.png) |

</details>

<details>
<summary><strong>Resize the panel, adjust controls or disable Codex</strong></summary>

Click the gear next to the star. Use **− / +** to change the column count or **Auto** to fit the available space. Adjust sorting, search retention and right-click behavior here. **M → Settings → Codex** switches off the panel, shortcuts and browser while keeping your bookmarks.

![Codex width, background, icon frames, bookmarks and tooltip settings](docs/images/codex-settings.png)

</details>

Codex looks up bundled reference data locally. Inventory counts match visible names, so renamed items can be missed. Prices and stock can change. Camp markers show possible spawns, and some mobs have no mapped camp.

## Map and routes

Press <kbd>M</kbd> or type `/wf`. Drag to pan, scroll to zoom and select **Fit** to frame your destination. Toggle **2.5D** for a north-up flat view. Right-click a pin, list entry or patch of terrain to preview a route. Select **Navigate** when ready.

![A walking route from Mine A to Crystal Cave at Mine C](docs/images/route.jpg)

| Try this | Command |
| --- | --- |
| Track the nearest unmarked Wardenfall skull | `/wf next` |
| Navigate to a specific skull | `/wf skull W15` |
| Navigate to the nearest mine listing Andesite | `/wf block Andesite` |
| Travel from one mine to another | `/wf route A to B` |
| Find the closest mapped Crystal Elk camp from Mine A | `/wf route A to mob Crystal Elk` |
| Skip the starting mine or end guidance | `/wf skip` or `/wf stop` |

**Read the trail.** Checked steps are lavender in Obsidian and Amethyst, and mint in Classic. Gold estimates the route ahead. Rough routes (purple in Classic, pink in Amethyst) can cross obstacles. A straight line in that color gives only a bearing. Check the height difference and look for ladders. Guidance clears within two blocks of the target.

Wayfinder checks the next 12 steps against loaded blocks. If a block changes, the line stops before the obstruction while a new local path is calculated. Short sidesteps can reconnect to the trail. A blocked pin can lead to a walkable spot beside it. If only a bearing remains, check the elevation and wait for the next chunks to load.

**Collectibles.** Under **Map → Collectibles**, the checkbox records a find and the eye hides a marker. Using a loaded plushie can mark it locally. Verify claims with `/collectables`. The list covers 30 Wardenfall spawn plushies.

| Wardenfall checklist | Mob camps |
| --- | --- |
| ![Skull markers with separate found and visibility controls](docs/images/collectibles.jpg) | ![Crystal Elk camp markers with a right-click route prompt](docs/images/camp.jpg) |

<details>
<summary><strong>Which mine has the block I need?</strong></summary>

Open **Map → Mines → Blocks** and click a material to search 45 mine destinations. Three mines have no published block list. The map shows surface terrain, with learned 1×1 samples where available and public 2×2 data elsewhere. It cannot locate individual underground ores.

![Selectable blocks in Mine G at Gemstone Grotto](docs/images/blocks.png)

**[Deadlands PvP mines](https://minebounds.com/wiki/deadlands)** require Prestige 5. Search **PvP** or **Cobalt** to see all seven numbered pits, or click a PvP source in the Codex. Select a pit and open **Blocks** to compare the three possible block lists and gem prices. Use `/wf mine Pit 3` to navigate directly. The server reshuffles the pits on the hour and half hour. Check the pit screen for the current assignment. One pit contains Cobalt, and PvP is active in all seven.

| Possible Cobalt locations | Block tables and reroll time |
| --- | --- |
| ![Seven Deadlands PvP pit locations](docs/images/pvp.jpg) | ![PvP pit block tables, gem values and reroll countdown](docs/images/pvp-blocks.png) |

</details>

## Enchants and mutations

Open **Enchants → Levels** or `/wf calc` to compare levels and shard costs. Add upgrades to **Build** and set your weight budget. Use **Mutations** to compare effects and slot costs. Gold marks equipped options seen in your last synced preset. Planning leaves your gear unchanged.

| Calculate shard costs | Plan a build |
| --- | --- |
| ![Sample Archaeologist level costs and upgrade increments](docs/images/enchant.png) | ![Example enchant build with weight budget and shard costs](docs/images/build.png) |

![Mutation choices with effects, slots and the current plan](docs/images/mutations.png)

**Track multiple block quests**

1. Open `/enchants`, choose an enchant and go directly to **Modify → Upgrades**. Repeat for each enchant with a **Blocks Mined** quest.
2. Open `/wf track` to see the saved counts. Counts include estimated local breaks between server readings. Reopen **Upgrades** to read the server count again.
3. For an optional background check, look for **Learned** under **Progress**. **Auto** checks at the estimated goal and stops when the server confirms completion. If blocks are still required, it waits for the remaining progress. You perform the upgrade yourself.

![Three example block quests tracked together with check controls](docs/images/progress.png)

## Market

Open `/ah` to record visible listings. Use **Market** or `/wf ah` to view unit prices over **6 hours, 24 hours or 7 days**. Search `@name` for a seller, or select an item, enter a maximum unit price and choose **Watch**.

![Market price history with average and lowest asking prices per unit](docs/images/market.png)

- **Asking prices** reflect observed offers. A listing missing from two complete scans may have sold, expired or been removed.
- **Below vendor** compares a listing with gem quotes learned from Collector, Black Market and Rogue Banker tooltips. Under **Settings → AH scan**, set a minimum percentage and a minimum gem profit for the entire listing. Both must pass. Check variants and fees before buying.
- **Example.** Three cards worth 2,000 gems each give a 6,000-gem payout. With a 2,000-gem minimum and a 0% margin setting, the highest qualifying total price is 4,000 gems.

| Compare a listing with vendor payout | Set the minimum profit |
| --- | --- |
| ![Example listing below the vendor price](docs/images/profit.png) | ![Scan interval, percentage margin and flat profit settings](docs/images/scan.png) |

> [!IMPORTANT]
> **Auction and quest Auto modes start off each session.** Market **Refresh** sends `/ah` and reads one page. **Scan all** can clear your search and follows the server’s page controls. Quest checks send `/enchants` and use the learned menu controls. Use these features only where permitted. Wayfinder never trades, moves, mines, fights or upgrades for you.

## Timers and Echo Mine

Open **Timers** or `/wf alerts` and select **Show all enabled timers** to see every selected mine in a centered strip. New profiles start with all enabled timers visible. Existing limits are preserved. Choose a number from **1–6** to limit the HUD while keeping alerts for all selected mines. Open mines come first, followed by the next openings. Narrow screens use shorter names and wrap when needed. If a clock drifts, choose **Sync → Opened now** when you see the mine open.

![Mine countdowns and individual notification controls](docs/images/timers.png)

**Settings → Echo** shows an island compass and grid beneath the mine timers. Cyan marks the target and mint or lavender marks your island. The shift message starts a four-minute maximum countdown. A shift can happen early. **Est.** marks an estimate and `--:--` means the shift time is unknown.

![Echo compass preview beneath six timers, with sample mutation progress, session rates and a pinned recipe](docs/images/echo.png)

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| <kbd>M</kbd> does nothing | Join MineBounds, try `/wf` and check Minecraft’s Controls for a key conflict. |
| Codex is missing or too wide | Enable **Settings → Codex**. Try `/wf codex` and reset width to **Auto**. |
| A route stops at the edge of loaded terrain | Follow checked steps as more terrain loads. Check elevation before following an estimated segment. |
| A quest is missing | After joining, open its **Modify → Upgrades** screen again and check for a block requirement. |
| A price chart has gaps | Browse more auction pages. Empty periods have no recorded samples. |

### License

Wayfinder’s original code is available under the [MIT License](LICENSE). Keep the copyright and license notice when redistributing the code or substantial portions of it. Third-party artwork, map data and other source material remain subject to their own terms. See the credits below.

### Local data and credits

Keep `config/wayfinder/` and game logs private. They can identify your account, visited terrain, sellers and upgrade activity. Share the release files only. See the [player guide](README.txt) for reset instructions, scanner timing and other settings, including HUD placement, alert previews and the optional **ranka only mode** chat filter.

The [MineBounds world map](https://minebounds.com/worldmap) supplies public terrain and locations. The [MineBounds wiki](https://minebounds.com/wiki/items) supplies catalog artwork and listings. [Cookout Wiki](https://cookoutwiki.netlify.app/) supplies recipe, camp, collectible and timer references. See also the [Echo Mine guide](https://minebounds.com/wiki/echo-mine).

<details>
<summary><strong>Build and test on Windows</strong></summary>

Launch the Prism instance once to download dependencies. From the repository root in PowerShell, point the build at your Fabric API JAR.

```powershell
.\Build.ps1 -FabricApi "C:\path\to\fabric-api-0.170.0+26.4.1.jar"
```

Use `-Prism` and `-Jdk` to override the Prism data folder and Java 25 installation. The build compiles the mod, runs offline tests and writes the verified JAR to the repository root. Map and Codex assets are bundled. Optional generation tools live in `tools/`. The Codex importer needs an exported design catalog and its two source sheets.

Add `-Benchmark` to the build command to measure offline route searches, counter formatting and terrain rendering using bundled data. The benchmark runs separately with a 128 MB heap and two visible processors. Compare the last three passes on the same machine. The reported bytes are cumulative Java allocations on the test thread. In-game FPS and graphics memory need separate measurements.

From a clean checkout with the verified JAR, run `python release.py` with Python 3.10 or newer. The script checks the archive against an explicit file list and texture hashes, then writes the JAR, Community ZIP, Source ZIP and `SHA256SUMS.txt` to `dist/`. Use `--out` to choose another folder.

</details>
