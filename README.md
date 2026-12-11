[Español](README.es.md)

# Ritmia by DSK

Turn your own songs into rhythm levels. Ritmia analyzes the beats of any song you import (on-device, no AI models, no network), trims leading/trailing silence, and generates a level from the detected beats. Every song becomes a new game.

## Download

Grab the signed APK from the [latest release](https://github.com/dskmusic/ritmia/releases/latest/download/Ritmia.apk): allow installs from unknown sources for your browser or file manager, open the APK and install. Android 8.0 or higher. No store account needed and no automatic updates — just reinstall over the old version when a new release appears.

## Gameplay

**Zen trip** is the only mode: glide through three lanes, jump low barriers, duck under high ones, dodge lane walls and collect orbs on the beat. Missing only breaks your combo streak.

- **Scenery:** six animated scenes — Retro (retrowave sun with palms), Space (accelerating starfield), Neon (glowing grid tunnel), Hyper (warp streaks plus a starfield rushing at you), Nebula (drifting gas clouds) and Skyline (a distant night skyline, Blade Runner style). Each scene has its own gameplay palette that keeps shifting as the song advances — your interface accent color never touches the game.
- **Power-ups:** golden shield (absorbs one hit), magnet (pulls orbs in), star ×2 (double points), ghost (pass through obstacles) and slow-mo (the track eases down and back up smoothly). Active effects are listed top-right with countdowns.
- **Finale:** in the last 6 seconds a portal opens with the cover art spinning like a vinyl record. You are locked in — no moving, no pickups, nothing affects you — while obstacles fade away to clear the exit and the ship centers itself, advances and gets lost inside the disc. Results spin the cover in the grade circle, keep the match music playing (short trims continue into the rest of the song) and offer a share/save result card.
- **Crash feedback:** hitting a wall shakes the whole screen like an impact, on top of the optional phone vibration. The crash sound has a noise attack plus a deep body in every kit.
- **Sound kits:** 7 synthesized kits plus mute, each with a tap demo and a hold-to-preview of all its sounds. Drop your MP3s in the kits folder (Settings shows where) for the MP3 kit, which fills any gaps with the Classic kit.
- **Options:** start at the drop (skip the intro to the first highlight) and a ghost lane (your best run replayed as a thin white shadow racing you). Both are saved prepare-screen options and also apply when repeating from results.
- **Achievements:** 24 local achievements from Home — grades, combos, perfects, flawless runs, all six scenes and more.
- **HUD:** score pill and pause button at matching height, remaining-time countdown under pause, 3-2-1 launch countdown.
- **Difficulty:** Gentle / Normal / Intense. In the prepare screen you can also fix half/double-tempo mistakes (÷2 / ×2), shift the whole grid and tune level sensitivity.

## Your library

- Import your own songs; titles come from ID3 tags (or the cleaned file name). Cover art is read from the ID3 tag when present.
- Organize songs into **folders**: create, rename and delete folders, move songs in bulk, filter by folder. Favorites and included songs have their own filters. Cards show duration, BPM, best score and folder.
- **Match duration:** full song or trims from 0:30 to 4:00 with a short fade-out, chosen per match in the prepare screen. Your default duration (full song by default) lives in Settings, and the short trims continue into the rest of the song on the results screen instead of cutting.

## Screenshots

<p align="center">
<img src="github-screenshots/shot-home.png" width="220" alt="Home">
<img src="github-screenshots/shot-prepare.png" width="220" alt="Prepare">
<img src="github-screenshots/shot-gameplay.png" width="220" alt="Gameplay">
<img src="github-screenshots/shot-results.png" width="220" alt="Results">
</p>

## Customization

- **Interface color:** custom accent color for UI only.
- **Ship:** three Tron-style variants, wings, trail type (flame / beam / twin jets), canopy toggle, and color (auto follows the scene palette, or pick your own).
- **Home background:** fixed retrowave (default), random, or a chosen scene, always blurred behind the minimalist home UI.
- A guided, playable tutorial runs on first launch (skippable anytime) and covers lanes, jumps, ducks, walls and power-ups.

Everything works offline. The game pauses with music when the app loses focus, and imported songs are analyzed on-device at import time (with octave correction, so house tracks detect at ~120 BPM instead of ~60).

## Privacy

Everything is processed on your phone. No network, no accounts, no analytics or telemetry. Backups (`.ritmia`) are plain ZIP files you control.

## Build

Open the project in Android Studio and run the `debug` variant, or build from the command line with `./gradlew assembleDebug`. Release builds are produced by the `build-release` GitHub Action: it signs with the repository secrets and publishes `Ritmia.apk` to the matching release, which is what the download link above always points to.

## License

Apache License 2.0 with attribution to DSK. See `LICENSE` and `NOTICE`.
