# Frame7

Frame7 is a client-side performance mod for Minecraft 26.3. It runs next to Sodium and takes over work that Sodium and the game still repeat on every frame. The game should look the same with it, and it sends nothing to the server.

**This is an alpha.** Expect bugs, and keep F9 in mind: it turns all of Frame7 off while you play. Downloads are on the [releases page](https://github.com/7quinten/frame7-mod/releases).

## What it does

- **Terrain:** leaves out terrain that is completely hidden behind other terrain, keeps the list of terrain in view while you look around a little, and draws terrain from 192 blocks away with fewer, bigger faces.
- **Players and objects:** draws players, chests, signs, item frames, armor stands and similar objects without building them again on every frame.
- **HUD:** saves the HUD and the player list as pictures and reuses them. Hearts, hotbar and items still change in the same frame.
- **Smaller parts:** particles, rain and snow, beacon beams, your own hands, chunks you walk away from, and how the processor and graphics card share the work.

It helps most in towns full of chests and signs and with many players in view. How much depends on your PC and on what is on the screen. The F9 test below shows it for your own game.

## Requirements

- Minecraft 26.3 (Java Edition)
- Fabric Loader 0.19.5 or newer
- Fabric API
- Sodium 0.9.4 or 0.9.2. The jar holds a build for each, and Fabric loads the one that fits. Other versions, also 0.9.3, don't work.

## Install

1. Install Fabric Loader for Minecraft 26.3.
2. Put Fabric API, Sodium and the Frame7 jar in your `mods` folder.
3. Start the game. Frame7 is on right away.

## Options

Every part has its own switch, with an explanation, in **Video Settings > Frame7**.

**Fewer picture switches** is off by default. It draws every frame but shows at most two per screen refresh, so the fps counter also counts frames you never see. It only does something without VSync and with far more fps than your screen has Hz.

**F9** turns all of Frame7 on or off while you play and shows the fps from just before the switch. This is not saved: Frame7 is always on when the game starts. You can change the key in the Controls menu.

## Known limits

- **Shader packs (Iris):** most of the terrain, player and object parts switch off while a shader pack is on.
- **Vulkan:** hidden terrain, the kept terrain list, merged far faces, and keyframes for far players only work on OpenGL. They stay off when the game runs on Vulkan. Next to Iris or Polydium, two frames ahead and fewer picture switches stay off there too.
- **Improved Transparency:** keyframes for far players and the saved signs, item frames, armor stands and similar objects switch off, and see-through player models are drawn the normal way.
- **Own core** only works on Windows, with 8 or more processor threads.
- **Tested on:** Windows with an AMD graphics card. It has hardly been tested with NVIDIA cards, and not with Intel graphics, Linux or macOS.
- **Lunar Client:** Frame7 0.24.1 crashed there at the start. That should be fixed now, but nobody has tried it on Lunar yet.
- **Ice:** one player of an older version saw no ice at all. The cause is unknown, so please report it if you see it.

## Reporting a problem

Open an issue on the [issues page](https://github.com/7quinten/frame7-mod/issues).

1. Press F9. If the problem goes away with Frame7 off, turn it back on and switch off the parts in Video Settings > Frame7 one by one to find which one causes it.
2. For low fps or stutter, compare the fps with Frame7 on and off in the same place, and name your processor, graphics card and render distance.
3. Send what you did and what you saw, a screenshot if it is visible, `logs/latest.log` from your game folder, and the crash report if the game crashed. The log can contain your player name, chat and server addresses, so check it first.

## Building

With Java 25: `./gradlew jar`. The jar ends up in `build/libs`. What differs between the two Sodium versions is in `src/sodium092` and `src/sodium094`; everything else is shared.

## Credits

Frame7 builds on [Sodium](https://github.com/CaffeineMC/sodium) by CaffeineMC and changes how it draws terrain while the game runs. Sodium is not included, and its authors have nothing to do with Frame7, so please don't report problems with Frame7 to them.

## License

All Rights Reserved, Copyright (c) 2026 Quinten7. You may use the mod, read and build the source for yourself, make videos with it, and put the unchanged jar in a modpack with credit. See [LICENSE](LICENSE) for the exact terms.
