<!--
Modrinth page for Ask Why. Paste everything below this comment into the project's Description.
This copy already lists Minecraft 1.21.1. Use it once the 1.21.1 version is released, and copy it to the main branch then.

Name: Ask Why
Slug: ask-why
Summary: Look at a bed, crop, villager, animal or redstone that isn't working and press Y: the game tells you why in plain words.
Categories: Utility, Technology
Environment: Server required, client optional
License: LGPL-3.0-only
Source: https://github.com/WBMJunior-Minecraft/ask-why
Issues: https://github.com/WBMJunior-Minecraft/ask-why/issues
-->

Look at something that isn't working, press **Y**, and Ask Why tells you the reason in plain words.

- Can't sleep? "A monster is nearby: Creeper", and the creeper glows.
- Crops not growing? "Too dark: light here is 6, crops need 9."
- Villager won't breed? "Hungry: 4 of 12 food points." "No free bed within reach."
- Piston stuck? "It can't move Obsidian."

## At a glance

- **Minecraft:** 1.21.1, and 26.1 to 26.4.1
- **Loaders:** Fabric (with Fabric API) and NeoForge
- **Install on:** the server, and your own game for the panel. For singleplayer, your own game is all you need
- **Optional:** Jade, and Mod Menu on Fabric

## What it does

- **Beds:** monsters nearby, wrong time of day, too far away, already taken.
- **Plants:** crops, farmland, saplings, sugar cane, cactus, stems, nether wart and berries, with the light, water, room and soil they need.
- **Monster spawning:** look at the floor of your farm to see the block, the room, the light level and the chance right now.
- **Animals and villagers:** food, breeding, baby timers, beds, job sites and restocks.
- **Redstone:** pistons, lamps, dust, repeaters, comparators and hoppers. It traces the power back and marks where it comes from.
- **Fair play:** Ask Why never changes the game's rules, and never shows you anything you couldn't find out yourself. There's no X-ray and no peeking at random rolls.

## How to use it

1. Look at the block or mob and press **Y**. A small panel at the top of the screen shows its picture, its name, whether it's working, slowed or not working, and what's wrong.
2. Press **Y** again to see every detail.
3. Hold **Y** to keep the answer up while you look around. After you let go, it closes in a few seconds, or as soon as you look away. Mobs it points at glow for 5 more seconds so you can go and find them.

Players without the mod can type `/askwhy` on a server that has it, and get the answer in chat.

**With Jade,** one short line is added to Jade's tooltip when something isn't working, like "✖ Only at night  Y for why". The line needs both mods on the server too, and you can turn it off in Jade's plugin settings.

## Settings

- **For you:** open the settings from Mod Menu on Fabric or the Mods list on NeoForge. You can move the panel, resize it, change its background, hide the picture, choose how long the panel and the glow stay, and change the key. The same settings are in `config/askwhy-client.properties`.
- **For server owners:** `config/askwhy-server.properties` lets you turn subjects off, change the range, and turn off the command.

## Good to know

- Xaero's Minimap also uses **Y**, for its settings. If you have both, Ask Why tells you once in chat; please pick another key for one of them in Options, Controls, Key Binds.
- On NeoForge, 1.21.1 needs 21.1.60 or newer.
- Ask Why knows the vanilla rules. Modded crops and machines aren't covered, and an answer can be wrong where another mod changes a vanilla rule.

## Thank you

Thank you for giving Ask Why a try. If an answer looks wrong or you'd like it to explain something new, please feel free to tell me on [GitHub](https://github.com/WBMJunior-Minecraft/ask-why/issues).

Made by WBMJunior, with Claude as co-author. Licensed under LGPL-3.0: you're welcome to use it in any modpack or server, and to fork it, as long as changes to the mod itself stay open source under the same license.

---

Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!
