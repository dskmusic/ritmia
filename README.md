[Español](README.es.md)

# Ritmia by DSK

Turn your own songs into rhythm levels. Ritmia analyzes the beats of any song you import (on-device, no AI models, no network), trims leading/trailing silence, and generates a level from the detected beats. Every song becomes a new game.

## Gameplay

**Zen trip** is the only mode: glide through three lanes, jump low barriers, duck under high ones, dodge lane walls and collect orbs on the beat. Missing only breaks your combo streak.

- **Scenery:** six animated scenes — Retro (retrowave sun with palms), Space (accelerating starfield), Neon (glowing grid tunnel), Hyper (warp streaks plus a starfield rushing at you), Nebula (drifting gas clouds) and Skyline (a distant night skyline, Blade Runner style). Each scene has its own gameplay palette that keeps shifting as the song advances — your interface accent color never touches the game.
- **Power-ups:** golden shield (absorbs one hit), magnet (pulls orbs in), star ×2 (double points), ghost (pass through obstacles) and slow-mo (the track eases down and back up smoothly). Active effects are listed top-right with countdowns.
- **Finale:** the ship flies straight into the portal. If the song has cover art, it spins inside the portal like a vinyl record while the ship vanishes into its center, then everything fades to black into the results.
- **HUD:** score pill and pause button at matching height, remaining-time countdown under pause, 3-2-1 launch countdown.
- **Difficulty:** Gentle / Normal / Intense. In the prepare screen you can also fix half/double-tempo mistakes (÷2 / ×2), shift the whole grid and tune level sensitivity.

## Your library

- Import your own songs; titles come from ID3 tags (or the cleaned file name). Cover art is read from the ID3 tag when present.
- Organize songs into **folders**: create, rename and delete folders, move songs in bulk, filter by folder. Favorites and included songs have their own filters. Cards show duration, BPM, best score and folder.
- **Cut long songs** (Settings): optionally trim any song to 0:30, 0:45, 1:00, 1:30, 2:00, 2:20, 3:00 or 4:00 with a short fade-out. It applies when a song is (re)prepared; off by default.
- Bundled songs ship in `app/src/main/assets/default_songs/` (see the `README.txt` there for naming, the default `cover.jpg`, menu music and precomputed beat grids via `precomputar.py`, which installs its own numpy/ffmpeg dependencies).

## Customization

- **Interface color:** custom accent color for UI only.
- **Ship:** three Tron-style variants, wings, trail type (flame / beam / twin jets), canopy toggle, and color (auto follows the scene palette, or pick your own).
- **Home background:** fixed retrowave (default), random, or a chosen scene, always blurred behind the minimalist home UI.
- A guided, playable tutorial runs on first launch (skippable anytime) and covers lanes, jumps, ducks, walls and power-ups.

Everything works offline. The game pauses with music when the app loses focus, and bundled songs open instantly thanks to their precomputed grids (with octave correction, so house tracks detect at ~120 BPM instead of ~60).

## Privacy

Everything is processed on your phone. No network, no accounts, no analytics or telemetry. Backups (`.ritmia`) are plain ZIP files you control.

## Build

Open the project in Android Studio and run the `debug` variant, or use `compilar_debug.bat` at the project root. Release builds take the version from the latest GitHub release when built from the `build-release` workflow.

## License

Apache License 2.0 with attribution to DSK. See `LICENSE` and `NOTICE`.
