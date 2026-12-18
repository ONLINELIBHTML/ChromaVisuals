# ChromaVisuals

**A client-side visual & HUD mod for Minecraft 26.1.2 (Fabric).** Modern menu, clean HUD, light "shaders"
without OptiFine or Iris, song lyrics floating in the world, video recording that runs even on weak laptops,
and an optimization mode for low-end PCs.

> ⚠️ **Beta.** Things may break — please report bugs on [GitHub Issues](https://github.com/ONLINELIBHTML/ChromaVisuals/issues).

## Highlights
- **Menu (J)** — compact, searchable, favourites, dropdowns, settings profiles with hotkeys,
  descriptions in English or Russian.
- **HUD** — health, hunger, armor, air, XP and saturation bars with icons; coordinates, biome,
  direction, FPS, ping, CPS, keystrokes, potion rings, item counters, target HUD, notifications,
  durability warnings and more. Drag everything with the mouse in open chat.
- **Effects** — Shaders Lite (soft shadows, sun rays, color filters), Bloom, cinematic Motion Blur,
  Clouds & Haze, Custom Sky (sunsets, northern lights, stars), Winter (snowfall, snow cover, footprints),
  Trails, Particle Theme, Hit Color, Damage Numbers, Custom Hand, Block Outline, Custom Crosshair.
- **Map & navigation** — Minimap (terrain colors, slopes, waypoints; no player radar), horizontal
  Compass with waypoints, Waypoints with beams.
- **Combat (your own stats only)** — Hit Marker, Combo Counter, Reach Display, Totem Counter,
  Kill Effects (soul burst, hearts, confetti, lightning…), Mob Health Bars for mobs you can see, Combat Timer,
  Enemy Armor (armor and held items with durability above players), Fake Player (a client-only training dummy with armor, totems and knockback), Custom Swords (PvP-style katanas, reaver, classic, excalibur and more in 32x/64x/128x, gold, ender, black, white and other colors, separate look for diamond and netherite).
- **Looks** — Custom Hotbar (black, white, glass, rainbow, neon presets), Inventory Theme (color or your own picture as the inventory background), Ground Aura (glowing circles at your feet), China Hat (rainbow, hacker, galaxy and more), Hand Shader (shining or solid color held item), menu themes (Pure Black, Pure White, Midnight, Rainbow, Custom) and HUD presets, emoji panel in chat, scroll-to-zoom.
- **Compact menu** — similar features are merged into one card with many settings (about 65 cards), the hand can be moved right in chat with the mouse.
- **Mod Browser** — find and install Fabric mods for your Minecraft version from Modrinth right in the game (at your own risk, restart needed).
- **Quality of life** — Chat Tweaks (timestamps, merged repeats), Better Tooltips (durability, food,
  repair cost), Item Labels over dropped items, Weather Changer (client-side), Overlay Tweaks
  (lower fire, clear water, no pumpkin blur, smaller totem animation), Third Person Camera distance, Session Stats,
  Server TPS, FPS Graph, Break Reminder, Danger Warnings (deadly fall, drowning, burning,
  totem not in hand), Break Progress, Item Cooldowns, Elytra Info, Horse Stats, Portal Coords,
  Day/Night Timer, Stopwatch, Biome Title, Bed Waypoint, Copy Coordinates, Bow Charge, Inventory HUD,
  Hotbar Durability, Notes, Scoreboard Tweaks, Death Recap, World Alerts (night, morning, rain, storm),
  Low-health Heartbeat, Redstone Info, Crop Growth, Mining Stats, AFK Timer, Inventory Search (also inside
  shulkers), Rarity Slots, Chat Mentions, Item Pickup Feed, Potion Alerts, Ender Chest Memory, TNT Timer,
  Chunk Borders, despawn timer on dropped items, Chat Filter, Best Tool, XP Info, Rangefinder,
  Night Vision Fix, custom Window Title, Last Server button in the main menu, Reconnect button (with auto reconnect),
  Chat History+ (up to 2000 messages), Sound Filters, Skip Front View, Mute When Unfocused, Share Coordinates,
  Notepad (notes, to-do, places, death history), Watermark, Borderless Window, AFK FPS limit, Analog Clock, Day Progress bar, Hotbar Numbers, F5 Crosshair,
  tooltips for fuel, compost chance, inventory total and stack size, and info lines for climate, armor,
  attack damage, ore levels, mining time, frame time, slime chunks, full moon, sleep, server lag and world border, weather forecast, CPU usage, packets,
  date, odometer, phantom timer, food needed, placement facing, Paper Doll, Custom Text, Ping Graph, Chat Emojis,
  Chat Calculator (=2*64+15), Clear Chat, Death Screenshot, ping numbers in Tab, Ping Alert, New Day toast.
- **Ambience** — Fireflies at night, Falling Leaves, Projectile Trails, cosmetic Aura (ring, halo, spiral, orbit, wings), Break Effects, Rainbow after rain, Shooting Stars, Cave Dust,
  Rain Ripples, Cold Breath, Wet Drips, Pollen, Breath Bubbles, Place Effects, Torch Sparks, Elytra Trail, Big Splash,
  Crit Stars, Level Up Effect, Lens Flare, Speed Lines, Rain on Screen, Cinematic Bars,
  Lava Embers, Heal Hearts, Enchanted Sparkles, Desert Wind, Hurt Flash, Lightning Flash, Film Grain, Scanlines.
- **Music Player (M, beta)** — built-in player: search and stream full tracks online (Audius), your own mp3, ogg and wav
  library, favorites, queue, shuffle, repeat and big album covers (works with the widget, lyrics and Discord).
- **Streamer Mode** — replaces your nick everywhere (chat, Tab, name tags), hides coordinates in any text,
  command arguments, the server address and the F3 screen while you stream.
- **Chat Translator** — translates every chat message into your language, understands slang (gg, idk, wsg, спс),
  and `!en text` sends your own message translated.
- **Music** — the track playing on your PC: widget with album art, in-world spectrum visualizer, Spectrum HUD,
  track change toasts, Play/Pause / Next / Previous / volume keys, Share Track and
  **synced lyrics floating 1–5 blocks around you** (Windows).
- **Video Recorder** — record or "save the last 30 seconds", tuned for weak PCs and integrated GPUs
  (uses FFmpeg).
- **Discord Rich Presence** — server or world, dimension or music, time played. Works out of the box.
- **Builders** — Block Palette (find blocks of the same color, gradients), Placement Preview, Ruler,
  Shape Guide (circles, spheres…), Spawn Overlay, Shulker Preview.
- **Optimization** — presets from Balanced to Potato, adaptive render distance, entity / block-entity /
  particle culling, background FPS limit; tunes **Sodium** and **Sodium Extra** automatically.
  Never switches off a feature you turned on.

## Requirements
- Minecraft **26.1.2**, Fabric Loader **0.19.5+**, **Fabric API**, Java **25**
- Optional: Sodium, Sodium Extra

## Controls
- **J** — open/close the menu · **M** — music player · **C** — zoom · drag HUD elements with the mouse while the chat is open

## Network use (transparency)
The mod only connects to the internet for features you turn on:
- **Chat Translator** — sends chat messages you translate to Google Translate;
- **Lyrics** — looks up lyrics of the current track on lrclib.net;
- **Mod Browser** — searches mods on api.modrinth.com and downloads the chosen files only from cdn.modrinth.com into your mods folder;
- **Discord RPC** — your skin head picture is loaded by Discord from mc-heads.net;
- **Music Player** — the Online tab searches and streams tracks from the open Audius catalog (api.audius.co);
- **Video Recorder** — on Windows it can download FFmpeg (~90 MB) from the official BtbN builds on GitHub, falling back to the imageio-ffmpeg build on PyPI and its mirrors (Tsinghua, Aliyun, Tencent) or gyan.dev; every file is checked by SHA-256,
  **only if you allow it** in its settings.
No analytics, no telemetry, no accounts.

## Multiplayer note
Some features (e.g. Free Look, Fullbright) are not allowed on certain servers. Check the server's rules.

## License
© 2026 STRAXVDUSHE, x3demco. **All Rights Reserved.** You may download it from the official pages and use it;
re-uploading, modifying or reusing the code/assets is not allowed. Modpacks: only by linking to Modrinth/CurseForge.
