# Ask Why

Look at something that isn't working, press **Y**, and Ask Why tells you the reason in plain words.

- Can't sleep? "A monster is nearby: Creeper", and the creeper glows.
- Crops not growing? "Too dark: light here is 6, crops need 9."
- Villager won't breed? "Hungry: 4 of 12 food points." "No free bed within reach."
- Piston stuck? "It can't move Obsidian."

## At a glance

- **Minecraft:** 1.21.1. This is the `1.21.1` branch, and the [`main` branch](https://github.com/WBMJunior-Minecraft/ask-why) is for 26.1 to 26.4.1
- **Loaders:** Fabric (with Fabric API) and NeoForge 21.1.60 or newer
- **Install on:** the server, and your own game for the panel. For singleplayer, your own game is all you need
- **Optional:** Jade, and Mod Menu on Fabric

## What it does

- **Bed:** "Can't sleep: a monster is nearby: Creeper", and the monster glows. Also daytime, too far, blocked, occupied, and how many players need to sleep.
- **Crops and plants:** too dark (with the light level and where it comes from), not on farmland, dry farmland, fully grown, and how long the next stage usually takes.
- **Farmland:** wet or dry, and where the nearest water would need to be.
- **Monster spawn spots:** look at the floor of a dark room and see whether monsters can spawn there: the floor block, the room above it, block light, sky light (with the chance right now), peaceful, the biome, and the 24-block rule around players and world spawn.
- **Animals:** baby and when it grows up, bred recently and when it can again, in love, partner nearby, what it eats.
- **Villagers:** no job, no workstation, out of stock and when it restocks, hungry (food points out of 12), free beds within reach.
- **Redstone:** where the power comes from (marked with particles), why a piston won't move, a locked repeater or hopper, and why a lamp or door is off.

## How to use it

Look at the block or mob and press **Y**.

The answer shows in a small panel at the top of the screen: a picture of the block or mob, its name, whether it is working, slowed or not working, and just the problems. Press **Y** again to see every detail. Things it points at glow or get a particle marker. Hold **Y** to keep the panel open on that answer while you look around; once you let go it closes after a few seconds, or as soon as you look away or walk off. Glowing mobs stay lit for 5 seconds after you let go.

Ask Why does its checks on the server, so the answers are always right for that world. Players without the mod can type `/askwhy` and get the same answer in chat.

### With Jade

Jade is optional. When it's installed, Jade's tooltip gets one short Ask Why line when something you look at isn't working, for example "✖ Only at night  Y for why". Press **Y** for the full panel. The line needs Ask Why and Jade on the server too (always true in singleplayer), skips monster spawn spots, and can be turned off in Jade's plugin settings. While the Ask Why panel is open at the top middle, Jade's tooltip steps aside. Ask Why calls Jade's public plugin API and contains no Jade code.

## Settings

**On your game:** the panel settings open from Mod Menu (Fabric) or the Mods list (NeoForge): where the panel sits (top, top left, top right), its size, how dark its background is, whether it shows the picture, how long it stays up, how long mobs glow, whether it closes when you look away, whether it shows every detail straight away, and the key. Mod Menu is optional; the same settings are in `config/askwhy-client.properties`.

**On the server:** the settings are in `config/askwhy-server.properties`: range, which subjects are on, whether `/askwhy` is allowed, whether answers name other players, and whether slime chunks are mentioned.

## Good to know

- Xaero's Minimap also uses **Y**, for its settings. If you have both, Ask Why tells you once in chat; please pick another key for one of them in Options, Controls, Key Binds.
- Ask Why never changes how the game works, and it never tells you things you couldn't find out yourself. There's no X-ray, and no peeking at future random rolls.
- It knows the vanilla rules. Modded crops and machines aren't covered, and an answer can be wrong where another mod changes a vanilla rule.

### On Minecraft 1.21.1

Every answer follows the 1.21.1 game, which has a few rules of its own:

- **Monster spawning:** the 24 blocks around the world spawn point stay free of monsters in every dimension, not only in the Overworld, and a server can also switch monsters off in `server.properties`.
- **Beds:** the dimension decides whether beds work. There are no straw beds yet.
- **Melons, pumpkins and sugar cane:** the ground they accept is fixed in the game's code instead of a data pack tag.

## Building

Java 21 is needed. `./gradlew build` makes both jars, in `fabric/build/libs` and `neoforge/build/libs`.

`ASKWHY_SELFTEST=1 ./gradlew :fabric:runServer` (or `:neoforge:runServer`) builds test scenes on a real server and checks the answers, then builds about 2,900 random scenes and compares each answer with what the game itself does there. GitHub runs it on every push, on both loaders, with and without Jade, and also joins a server with a real client (`scripts/client-join-test.sh fabric` or `neoforge`).

What changed in each version is in [CHANGELOG.md](CHANGELOG.md), and releasing is described in [RELEASING.md](RELEASING.md). The design notes are in [docs/DESIGN.md](docs/DESIGN.md).

## Credits

Made by WBMJunior, with Claude as co-author.

## License

Copyright (C) 2026 Wesley Myers

Ask Why is licensed under the GNU Lesser General Public License, version 3 only (LGPL-3.0-only). You're welcome to use it in any modpack or server, and to fork it, as long as changes to the mod itself stay open source under the same license. The terms are in [LICENSE.md](LICENSE.md), and the GPL-3.0 text they build on is in [COPYING](COPYING).

---

Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!
