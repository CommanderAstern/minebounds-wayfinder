WAYFINDER FOR MINEBOUNDS   /   1.0.0   /   COMMUNITY TEST BUILD

An unofficial client-side Fabric add-on for Minecraft Java 26.4.1.
No companion app, account link or server plugin is required.

INSTALL IN PRISM

1. Select a Minecraft 26.4.1 instance and choose Edit > Version.
   Use Fabric Loader 0.20.1 and Java 25.
2. In Mods, install Fabric API 0.170.0+26.4.1 for that game version.
3. Add Wayfinder-1.0.0.jar to Mods. Only the JAR belongs in that folder.
4. Launch and join minebounds.com or a subdomain such as play.minebounds.com.
   Press O or type /wf. Remap Wayfinder in Controls if O is already in use.

FIRST ROUTE

Open Skulls, choose Nearest or search W25, then select Navigate. You can
also type /wf skull W25. Scroll to zoom, drag to pan and press Fit to
frame yourself and the selection. Click another dot to select it.
The map faces north. The mint square is you. The white tick shows facing.
The gold pin is your target. The minimap pins distant targets to the edge.
3D markers show horizontal distance and the height difference.

Skulls lists all 30 Wardenfall Fossil Dragon Plushie locations. Use a
loaded plushie normally to hide the local marker. If Auto next skull is
on, using a tracked plushie selects the nearest remaining skull.
This does not verify a server claim. Check /collectables in game.
Use Mark found or Restore in the menu to correct a mark. Found pins are
still searchable. Leads lists two previously confirmed locations and ten
unverified terrain matches. A terrain pattern alone cannot confirm a find.

MINES AND PLACES

Mines has all 26 lettered and 12 special mines. Use a single letter, a
name or a block name in search. Places includes flight points, bosses,
NPCs, portals, safe zones, hostile zones and reported trader stops.
A trader stop is a possible location, not a live sighting.

Navigate starts walking guidance. Via flight plans a route through
connected flight points. Board manually and follow the next stop on the
HUD. Stops assume you have access. After the last landing, follow local
guidance. Pick Navigate again to abandon transfers. Stop route clears it.

Gold route dots are two-block surface estimates. Purple dots (Approx.)
may cross steep elevation breaks or rooftops. Mint steps come from
collision checks in loaded blocks. Local only means the public map
could not connect the two locations. Try /wf via or walk toward an
entrance. The marker is a bearing, not proof of a walkable passage.
Underground passages, doors, half slabs, jumps, hazards and changed
terrain can cause gaps. Wayfinder does not move or click for you.

ALERTS

Open Alerts to toggle the top clocks, advance banners and each of six
mine schedules. Go starts a route. Settings lets you choose 1 to 6
visible rows and 1, 5, 10, 15 or 30 minutes of advance notice. The HUD
prioritizes open mines, then upcoming openings. Small screens cap the
number of visible rows. The default is two clocks and five minutes.

~ means an estimated schedule. In counts down to opening. Open counts
down to closing. The five timed mines have estimated 30-minute windows.
Lakeside Grotto shows Started for one minute because no closing time is
given. These estimates use the Cookout Wiki schedule saved 22 Dec 2026
and its five-hour recurrence. The latest wiki data file did not include
the full starting times. No server event feed is connected.
If schedules move, edit config/wayfinder/timers.tsv while the game is
closed. Use UTC timestamps, tab separators and the existing mine names.
The last two columns are the cycle and open duration in seconds.

QUICK COMMANDS

/wf                  Open the menu
/wf next             Nearest unmarked skull by horizontal distance
/wf skull W25        Track a specific skull
/wf lead A1          Track a collectible lead
/wf mine A           Navigate to a mine
/wf find Wardenfall  Search for a place
/wf block Andesite   Find a matching location
/wf mob Crystal Elk  Look up an atlas location
/wf flight A         Find a flight stop
/wf via              Use flight connections for the current target
/wf alerts           Open mine clocks
/wf stop             Cancel guidance

LOCAL DATA AND PERFORMANCE

The public map supplies a 1,624 by 1,420 image and surface grid.
Learn terrain adds height samples from already loaded chunks to your
local route graph, one chunk every three ticks at most. The map coverage
toggle tints nearby sampled chunks when zoomed in. The base image stays
the same. Collision checks use loaded game blocks on the client thread.
Large route searches and cache writes run on one background worker.
A route can be incomplete even where coverage is shown.

Settings and finds are local to the Minecraft instance. People using the
same instance share these marks. No private recordings, tokens, inventory
data, remote control or telemetry are included. To clear learned heights,
close Minecraft and remove config/wayfinder/survey.gz. Disable Learn
terrain to stop new sampling. Removing settings.properties also resets
marks and preferences. Back up your files before resetting.

SOURCES AND TESTING

Public terrain and map locations    https://minebounds.com/worldmap
Skull and trader cross-check        https://cookoutwiki.netlify.app/#map
Mine clock references               https://cookoutwiki.netlify.app/#events

Skull coordinates use recorded block positions reconciled one-to-one
with the wiki. The CSV includes both sets. Unofficial fan project.
Compiled against 26.4.1 with Java 25. Offline tests covered route
planning, flight links, clock boundaries, pin detection geometry,
map cache and preference persistence. Menu layout was simulated.
Live server behavior and frame rate still need in-game testing.
