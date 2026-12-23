# Ask Why: design and list of checks

Working draft, Dec 14, 2026. Minecraft 26.1 to 26.4, Fabric and NeoForge (this branch: 1.21.1; README.md lists the rules that differ). Authors: WBMJunior and Claude. LGPL-3.0.
Mod id `askwhy` (Modrinth slugs `ask-why` and `askwhy` were both free on Dec 14).

## What Ask Why is

Look at something and press one key (default **Y**, rebindable). A small panel says, in plain
words, what that thing is waiting for and why it isn't working:

- "Can't sleep: 3 monsters nearby" (and those 3 glow for you)
- "Not growing: light here is 7, wheat needs 9"
- "Monsters can't spawn here: block light 4 (they need 0)"

It adds no blocks, items or mechanics. It only explains vanilla's own rules.

## Rules every check follows

1. **Never lie.** Each check reads vanilla's own methods and values wherever they are reachable
   (`isPreventingPlayerRest`, `isValidSpawn`, the bed rule of the dimension, `getRawBrightness`),
   and copies vanilla's arithmetic only where vanilla keeps it private. Each such copy names the
   vanilla method it mirrors, so a version bump is easy to re-check.
2. **The server decides.** The answer is worked out on the server, which knows the real state
   (monsters behind walls, a villager's food, a crop's growth chance). The client only asks and shows.
3. **Say the blocker first.** The panel lists what stops the thing, then what slows it, then a
   few facts that help ("Grows faster on wet farmland"). Ticks become seconds, light levels are
   compared to what's needed.
4. **Show, don't just tell.** Where a reason is a place or a mob, Ask Why points at it, for you
   only: monsters and villagers glow for 10 seconds, blocks get a short burst of particles.
5. **Works on a server without the client mod.** If only the server has Ask Why, players type
   `/askwhy` and the answer arrives as chat lines (English). With the client mod you get the key,
   the panel and the glow. With only the client mod on a server that lacks it, the key says
   "This server doesn't have Ask Why."
6. **Original code**, written against Minecraft's own code. Other mods are named only for overlap.
7. **Tested in the cloud.** Each check has a scenario in a server self-test that builds the
   situation in a real world, asks, and compares the answer, on both loaders.

## How it works

1. Client: key pressed -> sends `ask` to the server (no target; the server looks itself).
2. Server: ray-casts from the player's eyes up to 24 blocks (config), entities first, then
   blocks, and picks the first subject that has a check. Players can only ask about what they
   can see, so it reveals nothing they couldn't already find by walking over.
3. Server: runs that subject's check and sends back an `answer`: a title, lines (each marked
   blocker, slows, fine or info) and things to point at (entity ids, block positions).
4. Client: shows the panel for 10 seconds (top centre, under the boss bars, tooltip-style
   background, vanilla font). Pressing the key again on the same thing closes it. Entities in
   the answer glow on that player's screen only; blocks get particles sent only to that player.
5. Text uses `Component.translatableWithFallback`, so the mod's language file can translate it
   and players without the mod still read English.

Rate limit: one question per player every 10 ticks, to keep a held key from flooding the server.

Jade hookup (optional, `compat/jade`, loaded only by Jade): Jade asks the server for data on what
the player looks at; Ask Why runs its checks except the spawn check (`AskWhy.explainQuietly`) and
sends a `Summary` (worst kind, first reason, its code, how many more). The client shows
`askwhy.short.<code>` from the language file, or the reason cut at its first clause, plus a
"Y for why" hint. Results are reused for 10 ticks per player. Jade's tooltip is skipped while the
Ask Why panel is open at the top middle.

## Settings

`config/askwhy-server.properties` (server):
- `range` (4 to 64, default 24), `enabled.<subject>` (all true; subjects are bed, plants,
  farmland, spawning, animals, villagers, redstone), `allowCommand` (true),
  `showOtherPlayersNames` (false: villager and animal answers never name other players),
  `showSlimeChunks` (true: spawn answers say when a spot is in a slime chunk).

Client: the keybind (Controls screen, default Y) and `config/askwhy-client.properties`:
- Holding the key keeps the panel and the glow up with no time limit (0.1.2, after WBMJunior's Dec 15
  test, where the glow was too short). The timers below start when the key is let go. While the key
  is held, the keyboard's repeat presses are ignored, so it keeps the first answer (0.1.3).
- `panelSeconds` (default 6, 1 to 60): how long the panel stays up after you let go.
- `glowSeconds` (default 5, 1 to 120): how long marked mobs keep glowing after you let go. It runs on
  its own timer, so looking away closes the panel but not the glow (WBMJunior's Dec 15 round 2: 15 was
  too much, about 5 after release).
- `closeWhenLookingAway` (true): the panel closes once you look more than 25 degrees away from
  where you were looking when you let go, or walk more than 3 blocks. The glow stays.
- `showDetails` (false): the short panel shows only the problems (or one good line when nothing
  is wrong) and a gray "Press Y again for N more" line; pressing the key again on the same thing
  opens every line. true shows every line straight away.

Panel (0.1.1, after WBMJunior's Dec 14 test, where he found it too big and open too long): at most
220 wide, top centre, fades out in under half a second.

Monster glow when a bed refuses you: Ask Why owns this. WBMJunior asked for Polish to drop its sleep_blockers
module (Dec 14), so the overlap note further down is settled.

## List of checks

Status: **1** = 0.1 test build, **2** = next, **3** = later.

### Bed (status 1)

Mirrors `AbstractBedBlock.useWithoutItem` and `ServerPlayer.startSleepInBed`, in vanilla's order:

| Reason | Vanilla source |
|---|---|
| This dimension's bed rule: beds explode here, or you can't sleep here at all | `BedRule` (environment attribute), `destroyOnUse` / `canSleep` |
| Only at night or in a thunderstorm (says how long until night) | `BedRule.Rule.WHEN_DARK` -> `Level.isDarkOutside()` |
| Too far away (must be within 3 blocks across, 2 up or down) | `isReachableBedBlock` |
| Something is blocking the space above the bed (names the block) | `bedBlocked` / `freeAt` |
| Occupied by a villager (it glows) | `OCCUPIED` |
| N monsters nearby, within 8 blocks across and 5 up or down (they glow) | `Monster.isPreventingPlayerRest`, same box; angry zombified piglins count, calm ones don't |
| Creative mode ignores monsters | `isCreative()` check |
| Info: X of Y players must sleep to skip the night (players-sleeping-percentage rule) | `SleepStatus.sleepersNeeded` |
| Info: Your spawn point is / isn't set here | `canSetSpawn`, respawn data |
| Info: Time since you last slept, and that phantoms start after 3 in-game days | `TIME_SINCE_REST` stat |

Overlap with Clarity (now Polish): Polish had a sleep-blocker glow. On Dec 14 WBMJunior said to
remove it from Polish and keep it in Ask Why, so Ask Why alone explains why a bed refuses you.

### Crops and plants (status 1)

| Plant | Reasons checked | Vanilla source |
|---|---|---|
| Wheat, carrots, potatoes, beetroot, torchflower | Fully grown; light at the crop below 9 (shows the number, and whether it's sky or block light, and that torches count); not on farmland; growth chance per random tick and the average time to the next stage; why it's slower (dry farmland, crops in a row on two sides or diagonal, the 3x3 farmland bonus) | `CropBlock.randomTick`, `getGrowthSpeed`, `canSurvive` |
| Melon and pumpkin stems | Same as crops, then when fully grown: no free spot next to it, or the spot's floor isn't dirt, grass, farmland or the like (names each side) | `StemBlock.randomTick` |
| Saplings | Light above below 9; stage 1 of 2; info that it also needs room for the tree (Ask Why does not promise the tree fits) | `SaplingBlock.randomTick` |
| Sugar cane | Already 3 tall; block above not empty; no water next to the bottom block | `SugarCaneBlock` |
| Cactus | Already 3 tall; block next to it would break it | `CactusBlock` |
| Nether wart | Fully grown; info: light doesn't matter, only soul sand | `NetherWartBlock` |
| Sweet berry bush | Fully grown; light above below 9 | `SweetBerryBushBlock` |
| Cocoa | Fully grown; info: light doesn't matter | `CocoaBlock` |
| Farmland | Wet or dry; no water within 4 blocks across (same level or one up); will turn to dirt if left dry and empty; rain keeps it wet | `FarmlandBlock.randomTick`, `isNearWater` |

For every plant: random tick speed game rule 0 means nothing grows (status 1).

### Monster spawn spot (status 1)

Look at the top of a block. Uses a zombie as the stand-in for "most monsters":

| Reason | Vanilla source |
|---|---|
| Peaceful difficulty | difficulty |
| Mob spawning game rule is off | game rule |
| Monsters can't stand on this block (glass, leaves, slabs on the bottom half, etc.) | `BlockState.isValidSpawn` |
| Not enough room: 2 clear blocks are needed (names what's in the way: a full block, a button or rail, water, a carpet, etc.) | `NaturalSpawner.isValidEmptySpawnBlock` |
| Block light too high: N here, this dimension allows M (0 in the Overworld, 15 in the Nether) | `Monster.isDarkEnoughToSpawn`, `monsterSpawnBlockLightLimit` |
| Sky light: open to the sky, so monsters only spawn when it's dark; the chance right now that a spawn attempt passes the light test (worked out from vanilla's two random rolls) | `isDarkEnoughToSpawn` sky and `monsterSpawnLightTest` |
| This biome has no monster spawns (mushroom fields, deep dark) | biome mob settings |
| Info: monsters never spawn within 24 blocks of a player or of world spawn | `isRightDistanceToPlayerAndSpawnPoint` |
| Info: slime chunk (below Y 40) | slime chunk seed rule |

### Animals (status 1)

| Reason | Vanilla source |
|---|---|
| Baby: grows up in M:SS (faster when fed its food) | `AgeableMob.getAge` |
| Bred recently: can breed again in M:SS | age > 0 |
| In love now for N more seconds (needs a partner of the same kind in love nearby) | `inLove` |
| What it eats to breed (first few items that pass `isFood`) | `Animal.isFood` |
| Tamed animals: owner, sitting (names the owner only if that's you or setting allows) | tame state |

### Villagers (status 1)

| Reason | Vanilla source |
|---|---|
| Baby, or nitwit (never works) | profession |
| No job: no free job site block it can reach nearby | `JOB_SITE` / `POTENTIAL_JOB_SITE` memory |
| Job site: where it is and how far (points at it) | `JOB_SITE` |
| Bed: where it is, or "no bed claimed" (points at it) | `HOME` |
| Can't breed yet: not enough food (has N of 12 food points: bread 4, carrots, potatoes, beetroot 1 each) | `Villager.canBreed`, `countFoodPointsInInventory` |
| Trades out of stock: restocks at its job site during work hours, up to 2 times a day; restocks used today | `shouldRestock`, `allowedToRestock` |
| What it's doing now (working, resting, meeting, idle) by schedule | brain activity |

### Redstone (status 1: power source; status 2: the rest)

| Reason | Status |
|---|---|
| Power level here, and where it comes from: follows the signal back through dust, repeaters, comparators and powered blocks to the source (lever, torch, button, plate, observer, block of redstone...) and points at it | 1 |
| Not powered: what the nearest components are doing and that dust has to point into a block to power it | 1 |
| Piston won't move: more than 12 blocks, an immovable block in the way (names it), or it's powered only from above (quasi-connectivity) | 1 |
| Repeater is locked by a powered repeater or comparator at its side; repeater delay; comparator mode | 1 |
| Hopper locked by redstone power | 1 |
| Lamps, doors, dispensers and other powered blocks: powered or not, and the nearest near-miss | 1 |

### Later subjects (status 2 and 3)

- **Mob spawner** (2): player not within 16 blocks, too many of its mob nearby, light too high
  for its mob, no room, spawning off.
- **Furnace and smoker** (3): no fuel, output full, item can't be smelted here.
- **Iron golem farm / village** (3): why no golem spawned (villagers haven't slept or worked,
  a golem already nearby).
- **Hopper and dropper** (2): locked, full, nothing to pull.
- **Portal** (3): frame not obsidian, wrong size, why a portal links where it does.

## What stays out

- Anything that changes the game's rules, or that tells players things they can't see
  (no X-ray, no "a diamond is 3 blocks behind this wall").
- Exact random numbers from the future (it never says "this crop grows in 12 seconds").

## 0.1 test build

Framework (key, ask/answer packets, panel, glow, particles, `/askwhy`, config) and seven
subjects: bed, crops and plants, farmland, monster spawn spot, animals, villagers, redstone
(source tracing plus the pistons, repeater locks, hoppers and powered blocks rows above).

Tested in the cloud: a server self-test builds 16 scenes (bed with a creeper, wheat in the dark,
dry farmland, glass floor, torch-lit spot, dark room, repeater with no input, piston against
obsidian, dust from a redstone block, adult, baby and lonely animals, a villager) and checks the
answers, the glow and particle markers, the ray-cast, the packet and the chat text. It passes on
Fabric and NeoForge 26.4. The on-screen panel and the key could not be tested in the cloud (the
26.4 game window can't open without a graphics card), so they wait for WBMJunior's test.
WBMJunior gets Fabric and NeoForge jars for 26.4 to try before anything is published.

## Decided with WBMJunior

- Repo: WBMJunior-Minecraft/ask-why (created Dec 14 on his yes).
- Key: **Y** stays the default ("given the name Ask Why", Dec 17).
- No "Lens" item: the key works for everyone (Dec 17).
- Settings: in-game screen through Mod Menu (Fabric) and the Mods list (NeoForge), built from vanilla
  option buttons, so no extra config library is needed (Dec 17).
- Panel: brought toward a Jade-like look (picture, name, status, reasons); own code, Jade is a look
  reference only (Dec 17).
- Jade: an optional hookup through Jade's plugin API, no Jade code copied (Jade is CC BY-NC-SA).
  With Jade, its tooltip gets one short line for the worst problem; Y still opens the full panel;
  without Jade nothing changes (his "Add the Jade hookup", Dec 17).
- Versions: the release covers all of 26.x, and the Jade hookup has to work on each (his words, Dec 17:
  "the scheduled release is a 26.x release, so make sure the hook works in all 26.x versions").
