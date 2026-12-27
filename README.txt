WAYFINDER FOR MINEBOUNDS   /   1.9.6

An unofficial client-side Fabric add-on for Minecraft Java 26.4.1.
No companion app, account link or server plugin is required.

INSTALL IN PRISM

1. Select a Minecraft 26.4.1 instance and choose Edit > Version.
   Use Fabric Loader 0.20.1 and Java 25.
2. In Mods, install Fabric API 0.170.0+26.4.1 for that game version.
3. Add Wayfinder-1.9.6.jar to Mods. Replace any older Wayfinder JAR.
4. Launch and join minebounds.com or a subdomain such as play.minebounds.com.
   Press M or type /wf. Remap Wayfinder in Controls if M is already in use.

TOOLS IN 1.9.6

LOW POWER
Open M > Settings > Map & HUD > Low power for smaller terrain textures,
simpler pins and Codex frames, and no decorative map motion. Zoomed terrain
looks softer. Local 1x1 recording, route checks and HUD features stay enabled.
Switch it off to restore full detail and your saved motion setting.
Both modes release detail textures after three seconds of map inactivity.
When you return, detailed tiles reload over the overview.

STYLE
Open M > Settings. Hover over a category icon for its name and purpose.
Interface includes Map & HUD and Codex. Tracking includes Stats, Mutations,
Echo and AH scan. Extras includes Fun and Dev.
Open Map & HUD. Choose Obsidian (default), Classic or Amethyst.
In Obsidian, click a map filter or the search box to open the destination
list. The icon rail switches screens. Compact windows use horizontal tabs.
The menu, Codex and HUD change immediately. The choice saves locally
and keeps your existing HUD opacity. This guide describes Classic colors.
In Amethyst, lavender replaces mint and rough routes are pink.

STATS AND MOVABLE PANELS
Stats start off. Open /wf stats or M > Settings > Stats > Enable stats.
Disable stats clears the session and hides the tracker. Read XP sends /xpinfo once.
Read gems uses /bal. Your first personal reply starts the gem counter.
Take a reading before and after mining, at least 15 seconds apart.
Session mode uses the first and latest XP totals, including idle
time between them. Auto starts off each session. When enabled it takes a
starting reading on menu close if needed, then checks after mining at
most once a minute per command. Replies stay in chat.
Click Prediction window to switch all hourly rates and XP ETA between
Session (default), 5, 10, 15, 30 and 60 minutes. Gains stay session totals.
XP uses readings within that window up to the latest /xpinfo. Rates
need two readings at least 15 seconds apart. Waiting for HUD means the
wallet is unavailable. Changing the window makes no extra server requests.
XP ETA is time to fill the final rank at that rate. You also need gems.
At the XP cap the card shows Ready to prestige, gems/h and shards/h.
Auto pauses XP reads until the next prestige. If you log in at the cap,
run /xpinfo once to confirm it. Wallet tracking continues across prestige
in the same world and waits for fresh balances when the HUD is missing.
Costs and XP targets come from https://minebounds.com/wiki/ranks.
Shard gains use the Exiles HUD. Gem gains use HUD estimates until the
first /bal, then count increases only between your own /bal replies.
These estimates include rewards and can miss gains spent between readings.
Choose Reset for a fresh baseline. Changing worlds resets the tracker.

Choose Arrange HUD under Map & HUD or Stats. Drag the stats card, mutation
stack, crafting tracker or notification bar. Right-click a panel to reset
its position. The HUD opacity slider changes backgrounds from 0 to 100%.
Right-click the slider to restore 50%. Text stays opaque. Press Esc to
finish. The Codex inventory and its popups keep their standard positions.

CODEX
Open a recipe, choose a batch count and select Pin recipe. Under Items >
Pinned, change the count or unpin. Your HUD combines shared materials and
shows recipe and ingredient icons with the stack counts in your inventory. Fees appear separately. Pinning does
not craft or spend anything. Pins persist until you remove them.
Full tooltips preview item descriptions. Select an item and click Info >
to see its effects, stats, requirements and available prices. Scroll or
use the arrows to read more. Esc returns to the recipe or source list.
Search includes descriptions and stats. Try shard gain or Melee Pierce.
Guide combines public wiki data with observed item details. In bag shows
the matching tooltip from your inventory. Click again to cycle through
different copies. No extra commands or inventory logs are needed.
Open your inventory with E for a narrow, full-height column on the right. Bookmarks
appear on the left after you save an entry. Use the minus button to collapse them and Codex + to restore.
Open M > Settings > Codex to turn Codex on or off. Turning it off keeps saved bookmarks and preferences. When enabled, use /wf codex for the dedicated screen.
Use Display or Controls in the gear menu to change appearance, sorting, search retention, scrolling, shortcuts and right-click behavior.
Click the gear next to the star to adjust the width with - and + or the arrow keys. Auto restores responsive sizing. Your choice is saved locally.
Use / for search. Type a product under NPCs or a drop under Mobs.
Click a result for details. Look up an inventory stack with R, see uses
with U and bookmark with A or right-click on a Codex entry. Normal slot
clicks still belong to Minecraft. Left arrow goes back. Escape leaves
a search or closes the panel. Scroll to page or browse longer lists.

Prices and stock are reference values, not a live query. Currency totals
are costs. Inventory comparisons match visible item names, so custom names
may be missed. Some sources, drops and locations are unknown. Routes use
reference points and possible stops, not live NPC or mob tracking.
Item and portrait sheets, stock and categories are from the MineBounds
wiki (minebounds.com/wiki). Recipe and camp data also use the Cookout Wiki
(cookoutwiki.netlify.app). Furnisher icons use the local game registry.


Map has one searchable list for collectibles, mines, places and mobs.
All groups destinations by category. Click a heading to collapse or
expand it. The minus or plus beside search folds or opens every category.
Mine letters sort A to Z. Other sections show nearby results first. Right-click
a pin, a row or the terrain for a route preview. Click Navigate to follow it.
Enchants groups Levels, Mutations, Build and Progress. Market has Prices,
Watchlist, My listings and Below vendor. Timers controls mine alerts.
Settings controls the HUD and map. Press M to show an active destination.

M > Settings > Echo controls the Echo Mine HUD. Choose In cave (default),
Everywhere or Off. Top center (default) sits below mine timers and warnings.
Position also offers three placements near Turbo. Preview shows a
12-second demo. The arrow follows your facing, distance is horizontal to
the island centre, and the grid keeps north up. Cyan marks the target and
mint marks your island. Check the gaps before you jump.

Echo Shifted starts a four-minute maximum. The mine can change early at
60% mined. Until a shift arrives, Est. means an estimate from loaded blocks
and --:-- means time unknown. No commands or chunk requests are sent.
See https://minebounds.com/wiki/echo-mine for the island layout.

M > Map > Mines > Blocks lists the materials for that destination. Click a
material to filter the mines. Three locations have no published list.
Map motion and the mutation overlay can be disabled in Settings.

M > Enchants > Levels or /wf calc opens the enchant calculator. Search by effect,
adjust the starting and target levels and add upgrades to a build.
Set a weight budget in Build. Mutations lets you plan slot use.
Starting levels are reference values unless the selected block quest
has a synced level or you have set an override. Costs are estimates unless confirmed.
The build total excludes unlock costs. The Enchants list uses the
site inventory artwork. Open an enchant's mutation inventory to sync
its five options, costs, effects, slots and equipped markers. Session
item icons are used when loaded, with themed item icons as a fallback.
Gold marks equipped options. Click a card header to plan locally.
Each saved reading describes the last preset seen for that enchant. Planning never edits your gear.

Use /enchants and select your enchant, Modify, then Upgrades. If the
dialog shows a Required Mutation Quest with Blocks Mined, Wayfinder
saves the server count, goal, level, cost and available stats for that
enchant. Repeat for each enchant you want to track. M > Enchants > Progress
or /wf track shows all tracked quests. Stop tracking removes just one.
Opening its upgrade screen again adds it back. The default offset leaves
one panel width above the cards for boosters. Click Position to change it.
When the cards cannot all fit, additional groups rotate every six seconds.

Background quest checks are optional. Use /enchants and go directly to
an enchant > Modify > Upgrades once per enchant after joining. Check
M > Enchants > Progress for Learned. Wayfinder matches the item tooltip
name and the Modify and Upgrades labels in the server menu. Sync refreshes a specific quest.
Check now refreshes the oldest learned quest. Background checks silence
the enchant page sounds. Manual menu navigation keeps its sounds.
Auto starts off and checks once when a learned quest reaches its estimated block goal.
If the server reports fewer blocks, mine the remaining amount for a new
check. Separate automatic checks are spaced at least 30 seconds apart.
A confirmed goal stops checks for that upgrade. No periodic polling.
Once the server confirms the final 99 to 100 block goal, its bar disappears.
The quest stays under Progress until the menu shows the enchant at max level.
The tracker waits for AH, uses fresh controls and stops on a changed
menu. Repeat the direct path for a new level. Upgrade manually.

The estimate includes one block per local pickaxe break since the last
exact reading. An explicit action-bar count can refresh a matching quest.
Opening Upgrades resets the estimate to the server count.

M > Market or /wf ah shows local asking prices. Auto starts off
each time you join a world. With Auto off, manually browsing /ah still
records visible listings.
Refresh sends /ah once in the background and reads the returned public
page. It preserves filters and never presses Next. It cannot see prices
on other pages. Auto repeats this after the configured interval.
Use Settings > AH scan > Mode to choose One page or All pages. Changing
modes stops the current scan. Both run while playing or using Wayfinder.
All pages reads Browse replies in the background. It clears a saved search
if shown, returns to page one when needed and follows the Next Page control
once per page. The default wait is 0.6 seconds after each reply, plus server
latency. Slower settings are available. By default the next starts 10 minutes
after completion. Use Stop or turn Auto off to cancel. Unread counts
pages with no recognized asks. Wayfinder continues only when the next
page control is identified. An unexpected page, missing control or timeout
ends the pass. The HUD can show progress during play. Scan failures
stay in the background and personal or unrelated dialogs still open.
Auto retries from page one after 10 to 40 minutes.
Scan all retries immediately. Opening /ah or /enchants yourself takes priority
and ends the pass. Other menus pause it. If a page button gets stale, the scanner
reopens /ah and follows verified Next Page buttons to the first unread page.
It stops after three unsuccessful reopens at the same checkpoint. It never
selects, buys, sells or removes listings.
Server rules and availability can change. Use Auto only where allowed.
Prices are observations at different times. Listings can shift between
pages. The Prices and Watchlist charts show mean public asking prices per item.
Choose 6h, 24h or 7d. Hover a point for its local time and sample count.
Each public listing contributes its unit price once per 15-minute window.
Blank periods have no samples. Older data uses the last recorded sighting.
The most recent window can be incomplete. Price charts keep up to
65,536 item samples across all windows. These are not sale prices.

Settings > AH scan controls automatic scans, page delay, repeat interval,
completion notices and vendor alerts. You can also use Market > Scan settings.
Settings > Dev previews a watchlist or vendor alert on the left HUD for
nine seconds. Test alerts never send a command or add a price.
Settings > Fun > ranka only mode hides new MEMBER chat messages locally.
This optional filter is off by default and uses the current rank badge.
Vendor alerts compare public asks per unit with gem sell values shown
in Collector, Black Market or Rogue Banker tooltips. Visit the vendor, view items
in your inventory or browse /ah to learn values. Vendor alerts work only
as listings are read. They do not start automatic scans. Below vendor
lists matches seen in the last 30 minutes. Quotes expire after a day.
Vendor alerts and Below vendor skip damaged items. For gear with a known
durability limit, Wayfinder must be able to verify full durability.
Earlier scans stay in history. Refresh the listings to check their
condition. Watchlist limits still apply regardless of durability.
Settings > AH scan > Min profit margin sets a 0–99% minimum for vendor
alerts and Below vendor. Use +/- 1 or 5 points, or click the percentage
to reset. At 0%, any positive profit qualifies. At 10%, a stack worth
6,000 gems qualifies at 5,400 or less. Margin is gross profit divided by
the vendor payout for the full stack. Watchlist limits are separate.
Min profit per listing adds a flat gem minimum. Enter a whole amount and
click Set. Zero is the default. Off resets only the gem minimum. Both
limits apply to the entire listing. For example, a 2,000-gem minimum
on three cards worth 2,000 each allows an asking price up to 4,000
when the margin is 0%. Break-even listings are always excluded.
Conflicting quotes are skipped. Check the exact item, currency, quantity
and sale conditions before buying. Gross difference excludes fees.
Item and mob artwork uses the active server pack when available. Some
variants share a head model. Missing models use basic markers or text.
Market uses the supplied item model when available. Saved card and pack
names without rarity use standard artwork. The icon alone cannot confirm
a listing's rarity. Prices and watches still use the original name.

Select an item and enter a maximum price per unit,
then Watch. Matching public asks trigger a HUD alert.
Off removes the watch. Average and low are asking prices per unit,
grouped by displayed name, excluding the My Listings view. Different
rolls can share a name. Prices are not verified sales. Listings with
the same name, seller, quantity and price may merge when revisited.
The history uses up to 3,000 sightings within seven days. Personal
listings retain the last status actually shown in My Listings.
A public offer absent from one complete Browse pass shows Missed once.
After two it shows Missing. The time is the last actual sighting.
A matching offer resets the count. One-page refreshes and incomplete
passes cannot mark offers absent. Missing offers leave Below vendor
but stay in price history. A sale, expiry and withdrawal can all look
the same in Browse. Page changes during a scan can also hide offers.

Quest, auction summaries and limits stay in config/wayfinder/journal-
<player UUID>.json. Menu readings and mutation summaries are processed locally.
New public offers include the displayed seller name. Search @name in
Prices to filter by seller. Historical fingerprints cannot recover names.
The seller is the person who listed an item. Browse cannot verify a sale.
Keep the config folder and game logs private. Share the release ZIP or JAR
only. Journal files can identify your account, sellers and upgrade activity.
Wayfinder saves no raw dialogs or chat. Server UI changes can
affect parsing. Requires no additional service or network connection.

FIRST ROUTE

Open Map > Collectibles, choose Nearest or search W25, then select Navigate. You can
also type /wf skull W25. Scroll to zoom, drag to pan and press Fit to
frame yourself and the selection. Click another dot to select it.
The mint arrow shows you and your heading. The gold pin is your target.
The minimap pins distant targets to the edge.
3D markers show horizontal distance and the height difference.

2.5D ATLAS

Open the map with M. Use Map > Collectibles for Wardenfall. Click Expand (Full on
small screens) for a larger map. World shows the entire public surface.
Fit frames you and the selected pin or planned route. Scroll to zoom at
the cursor, drag to pan, and click a pin to choose it. Back returns to
the list. Hover over another marker to see its name.

2.5D is the default. The gold tip of the compass points north, toward
the upper right in this view. Click 2.5D to switch to north-up Flat mode,
then Flat to return. The choice persists for both map and minimap.
Zooming blends the surface layers and keeps the cursor over a fixed map point.
The renderer uses public surface heights, precomputed lighting and
different levels of detail. Wardenfall has a close-up render. Higher
display resolution does not add new block measurements. Pins and routes
are drawn over the terrain, including when a target is below a roof or
in a cave. Check the target Y coordinate in game.

Skulls lists all 30 Wardenfall Fossil Dragon Plushie locations. Use a
loaded plushie normally to hide the local marker. If Auto next skull is
on, using a tracked plushie selects the nearest remaining skull.
This does not verify a server claim. Check /collectables in game.
Use the checkbox to toggle collected status. The eye changes only visibility.
The top eye controls the collectible layer on the atlas, minimap and in-world HUD. Found pins are
still searchable. The only collectible markers are the 30 spawn plushies.

ROUTES IN MINECRAFT

Press M and right-click any row or pin. Right-click open terrain to
preview a temporary surface waypoint. A purple bearing is an estimate
when no walkable surface route is available. For a different origin,
select a mine and click Set origin. Then search for the next mine,
mob, skull or place and right-click it. Click the current origin to
reset it to your player. Clear dismisses a preview. Stop route ends
active navigation. The /wf routes shortcut opens the same map.

The atlas has 89 mob types across 231 mapped camps. Camp listings
use the horizontal distance from the selected start, not the walking
distance. For repeated mobs, pick any listed camp or click its dot.
Safe and hostile labels are map categories. A mapped camp is a possible
spawn area and does not confirm that a live mob is present.

Choose Navigate to follow the selected destination. The pointer names
the destination and shows distance and elevation. Guidance clears within
two blocks in 3D. Reaching a collectible does not mark it collected. If you are away from the starting mine,
the first leg guides you there. Step within 12 horizontal blocks and
8 vertical blocks of the mine marker to advance automatically. Use
Skip start if you are already inside the mine or want to go directly.

MINES AND PLACES

Mines has 26 lettered mines, 12 special destinations and 7 Deadlands
PvP pits. Search for PvP or Cobalt to see all seven. Use /wf mine Pit 3
to go to a numbered pit. /wf mine Deadlands still points to the gate.

All seven pits allow PvP and require Prestige 5. At each hour and half
hour, the server assigns three Low Risk pits, three High Risk pits and
one High Risk pit with Cobalt. Blocks shows each possible list and base
gem prices. Check the pit screen for the current assignment. Wayfinder
uses the system clock for the reroll countdown. It cannot predict which
pit gets Cobalt. In the Codex, click a PvP source to open the pit map.

Use a letter, name or block to search. Places includes flight points, bosses,
NPCs, portals, safe zones, hostile zones and reported trader stops.
A trader stop is a possible location, not a live sighting.

Navigate starts walking guidance. Stop route clears it.

The lavender line (mint in Classic) shows walking steps in loaded terrain.
Wayfinder rechecks up to 12 steps ahead and can reconnect after a sidestep.
When a block changes, the line stops at the last clear step while the
planner searches again. A blocked pin can lead to a spot beside it. A thinner gold line
shows the estimated surface route ahead. Purple estimates may cross
steep drops or rooftops. If the atlas has no route, a straight purple
line on the map shows only the direction to your destination.
Follow the checked trail when it turns away from the pin.
Loaded terrain routes include ladders, one-block climbs, short jumps
across a single shallow gap, and one-deep water over a solid floor.
The HUD names upcoming ladders and jumps. The gold pin points toward
the destination even when the trail first leads away from it. Distance
is straight-line. A partial trail only shows the best approach found.
Doors, deeper water and unloaded terrain can still cause gaps. Move,
climb and jump manually.

ALERTS

Open Timers to choose mines, the HUD display and opening alerts.
Show all enabled timers displays the selected clocks in one centered
strip when space permits. Narrow windows shorten names before wrapping.
New profiles show all. An existing HUD limit is preserved. Choose 1 to 6
to limit the display without changing which mines trigger alerts. Open
mines come first, then upcoming openings. Choose 1, 5, 10, 15 or 30
minutes of advance notice. The default lead time is five minutes.
Go starts a route.

Schedules are estimates. In counts down to opening. Open counts
down to closing. All six Elder Mines have 30-minute opening windows,
including Lakeside Grotto. Warden's Sanctum and Depths of Despair
open every nine hours. The other four open every five hours each.
Reference times come from the Cookout Wiki schedule saved 22 Dec 2026.
No server event feed is connected.
If a schedule shifts, select Timers > Sync > Opened now when you see
the mine open. This saves the observed opening locally. Reset restores
the original estimate for that mine. Choose Done to return to timers.
No external app or manual configuration is needed.

QUICK COMMANDS

/wf                  Open the menu
/wf routes           Open the unified map
/wf route A to B     Start at Mine A and finish at Mine B
/wf route A to mob Crystal Elk     Go to the closest mapped camp from A
/wf skip             Skip the starting mine and continue
/wf next             Nearest unmarked skull by horizontal distance
/wf skull W25        Track a specific skull
/wf mine A           Navigate to a mine
/wf find Wardenfall  Search for a place
/wf block Andesite   Find a matching location
/wf mob Crystal Elk  Navigate to the nearest mapped Crystal Elk camp
/wf flight A         Find a flight stop
/wf alerts           Open mine clocks
/wf stop             Cancel guidance

LOCAL DATA AND PERFORMANCE

The public map supplies a 1,624 by 1,420 surface grid.
Learn terrain adds height samples from already loaded chunks to your
local route graph, one chunk every three ticks at most. The map coverage
toggle tints nearby sampled chunks when zoomed in. Inspect zooms into the selected area. At medium and close zoom Wayfinder
draws shaded tiles from learned 1x1 surface colors and heights with
the public 2x2 grid as fallback. Tile generation runs in the background.
No underground reconstruction is implied. The cache holds 40 tiles. Collision checks use loaded game blocks on the client thread.
Large route searches and cache writes run on one background worker.
A route can be incomplete even where coverage is shown.

Settings and finds are local to the Minecraft instance. People using the
same instance share these marks. No private recordings, tokens, inventory
data, remote control or telemetry are included. To clear learned heights,
close Minecraft and remove config/wayfinder/survey.gz and surface-v2.gz. Disable Learn
terrain to stop new sampling. Removing settings.properties also resets
marks and preferences. Back up your files before resetting.

LICENSE

The MIT License covers Wayfinder's original code. See LICENSE in the JAR
or ZIP. Third-party artwork and data remain subject to their own terms.

SOURCES AND TESTING

Public terrain and map locations    https://minebounds.com/worldmap
Skull and trader cross-check        https://cookoutwiki.netlify.app/#map
Mine clock references               https://cookoutwiki.netlify.app/#events

Skull coordinates use recorded block positions reconciled one-to-one
with the wiki. The CSV includes both sets. Unofficial fan project.
Compiled against 26.4.1 with Java 25. Offline tests covered route
planning, flight links, clock boundaries, pin detection geometry,
map cache and preference persistence. Earlier builds were tested in game for map dragging, tabs,
Mine A materials, mutation syncing and auction price watches. The block
goal was already complete. Local increments and terminal listing labels
were tested offline. Performance varies by hardware.

