# Changelog

## 1.0.0

First release. Look at something that isn't working and press **Y**: Ask Why tells you why, in plain words.

- Beds: night or storm, monsters nearby (they glow), too far, someone already in it, wrong dimension.
- Plants: crops, saplings, mangrove propagules, stems, sugar cane, cactus and the flower that can stop it, nether wart, berries and farmland: light, water, room, soil and how long growth takes. On NeoForge, farmland from other mods counts the way the game counts it.
- Monster spawn spots: the floor block, the room, block and sky light, distance from you, and the chance right now.
- Animals and villagers: food, breeding cooldowns, partners it can and can't see (llamas and trader llamas count for each other), bamboo for pandas, turtles with an egg, baby timers, beds, job sites and restocks.
- Redstone: pistons that can't move a block, repeaters and comparators, lamps, hoppers and dust, tracing power back to where it comes from.
- A small panel at the top of the screen with a picture, the name and a coloured working, slowed or not working line. Press Y again for every detail. Hold Y to keep it up.
- Settings from Mod Menu on Fabric or the Mods list on NeoForge.
- Optional Jade line: with Jade installed, Jade's tooltip shows one short Ask Why line, like "✖ Only at night  Y for why".
- With Xaero's Minimap installed, a one-time chat message says when both mods use the same key (Y by default) and where to change it.
- Runs on the server, so the answers match the world. Players without the mod can use `/askwhy`.
- Minecraft 26.1 to 26.4 (26.4.1 included), on Fabric and NeoForge. Each Minecraft version has its own jar.

## 0.3.0 (test build, not published)

- Optional Jade hookup. With Jade installed, Jade's tooltip gets one short Ask Why line when something you look at isn't working, like "✖ Only at night  Y for why". Press Y for the full panel as before. Without Jade nothing changes, and Jade is never required.
- The line needs Jade and Ask Why on the server too (always true in singleplayer). It skips monster spawn spots, so it doesn't show on every floor block.
- While the Ask Why panel is open at the top middle, Jade's tooltip steps aside so the two don't overlap.
- Jade's own plugin settings can turn the line off ("Ask Why: what's wrong").
- Ask Why now builds for every 26.x release: 26.1 (and 26.1.1, 26.1.2), 26.2, 26.3 and 26.4, on Fabric and NeoForge. Each Minecraft version has its own jar. The Jade line works on all of them, with any Jade build made for that version.

## 0.2.0 (test build, not published)

- New panel look: a picture of the block or mob beside its name, a coloured line saying whether it's working, slowed or not working, and the reasons in their own column under a thin line.
- New settings screen, opened from Mod Menu on Fabric or the Mods list on NeoForge: panel position (top, top left, top right), size, background darkness, picture on or off, how long the panel and the glow stay, close when looking away, show all details, and a button to change the key.
- The settings file now saves every setting with a note on what it does.

## 0.1.3 (test build, not published)

- Holding Y no longer asks again about whatever you look at next. The keyboard's repeat presses are ignored, so the first answer stays up until you let go. Let go and press again to ask about something else.
- Glowing mobs now stay lit for 5 seconds after you let go of Y (was 15). The glow no longer follows the panel's timer.
- A glowSeconds=15 left over from 0.1.2 is moved to 5.

## 0.1.2 (test build, not published)

- Hold Y to keep the panel open as long as you like. When you let go, the 6 second timer and the look-away close start from there.
- Glowing mobs now stay lit for 15 seconds (never less than the panel), even after the panel closes or you look away, so you can go find them.
- New client setting glowSeconds (1 to 120, default 15).
- Fixed: the built-in Ask Why resource pack showed as "(incompatible)" in the Resource Packs screen.

## 0.1.1 (test build, not published)

- Smaller panel: it shows only what's wrong (or one line saying it's fine). Press Y again for every detail.
- The panel closes after 6 seconds, or as soon as you look away or walk more than 3 blocks. The glow goes with it.
- New client settings in config/askwhy-client.properties: panelSeconds, closeWhenLookingAway, showDetails.

## 0.1.0 (test build, not published)

- First build. Press Y (or use /askwhy) while looking at a bed, plant, farmland, the floor of a spawn spot, an animal, a villager or redstone to see why it isn't working.
- Fabric and NeoForge for Minecraft 26.4.
