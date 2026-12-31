# Tumbers v6.0 — Release Report

- **Version:** `6.0` (`versionCode = 51`, `applicationId = app.tumbers.player`)
- **Build status:** `BUILD SUCCESSFUL` (`./gradlew testDebugUnitTest assembleRelease`)
- **Tests:** `82` total, `0` failures, `0` errors (`1` live network test skipped without `-Plive=true`)
- **Unsigned release APK:** `app/build/outputs/apk/release/app-release-unsigned.apk`
- **Signed & aligned APK:** `C:\liner apk\Tumbers-6.0.apk` (15,333,153 bytes, `zipalign` + `apksigner verify` v2/v3 passed, `CN=Muse Debug`)
- **SHA-256:** `4DB81C4A6EC8CFCCDCA214F4CFE73A2EA7FBDF45B1CB6B8EA837B7F3B8374817`

## Architectural Changes

### 1. Restored v4.0 Heritage
- Restored **Onest 800 ExtraBold / 900 Black** weight mapping (`letterSpacing = -0.5 sp`) across the entire app in `PlayerScreen.kt`.
- Preserved v4.0 **Lyrics** architecture (`Lyrics.kt` + `QuoteCard.kt`): optical centering above geometric center, unified `Onest Black 900`, smooth horizontal gradient sweep without mid-word breaks, 1080×1920 quote card generator, plus a floating **"К текущей строке"** button on manual scroll.

### 2. Anti-Slop Design System (True Obsidian Dark + HSL Mesh)
- **`DesignSystem.kt`:** `ObsidianTokens` (`#0A0A0C` background, `#131317` / `#1B1B21` surfaces, `1.dp` `6%` micro-borders, `#9E9EA9` / `#5A5A66` text hierarchy), `filterHslColor` (`S: 0.35..0.75`, `L: 0.14..0.32`), 3-layer orbital `AdaptiveMeshBackground` (14s cycle, 850ms color morph), `Modifier.shimmerPlaceholder()`, and `timeOfDayGreeting()`.
- **`PlayerSheet.kt`:** `DockedFloatingPlayer` (`60.dp`, `14.dp` corners, `8.dp` margins, HSL-tinted surface, `2.dp` embedded progress bar, horizontal swipe next/prev with spring physics & haptic feedback, no `CircularProgressIndicator`).
- **`PlayerScreen.kt`:** `RowTrack` (`64.dp`, `48.dp` cover with active equalizer overlay, swipe right -> «Играть следующим», swipe left -> «В любимое» with haptic).
- **`StageChrome.kt` & `Browse.kt`:** Time-of-day greeting top bar, Spotify-style «Лучший результат» search hero card with Shimmer skeletons, and updated 6-genre mood grid.

### 3. Smart Recommendations & Personalization
- **`DailyMixGenerator.kt`:** 4 persistent Daily Mix clusters (up to 35 tracks each, DJ spacing rule, Zero-Trash filter) + 30-track **Song Seed Radio** («Волна по этому треку»).
- **`SoundCapsule.kt` & `SoundCapsuleSheet.kt`:** 100% local listening analytics (7d / 30d minutes, Top-5 artists/tracks, Discovery Index %) + 1080×1920 vertical share card export.
- **`PlayerTools.kt`:** «Автоподбор похожих» toggle in Queue sheet.

### 4. Flagship Audio Stack & Smart Offline
- **`PlaybackService.kt`:** 18-second pre-buffering & proactive URL resolution for gapless transitions (`PreloadConfiguration(5_000_000L)`), paired with `StreamRouter` auto-recovery on HTTP 403/410.
- **`Extras.kt` & `Options.kt`:** 6 studio EQ presets (`Ровный`, `Мощный бас`, `Чистый вокал`, `Электроника`, `Рок`, `Ночной режим`) + `Slowed + Reverb (0.85×)` / `Speed Up (1.22×)` + `LoudnessEnhancer`.
- **`OfflineManager.kt` & `Settings.kt`:** `SmartOfflineManager` cache quota selector (`1 ГБ`, `3 ГБ`, `5 ГБ`, `Без лимита`), LRU eviction, and full cache clear.

## New Files
- `app/src/main/java/app/muse/mobile/ui/DesignSystem.kt`
- `app/src/main/java/app/muse/mobile/domain/DailyMixGenerator.kt`
- `app/src/main/java/app/muse/mobile/domain/SoundCapsule.kt`
- `app/src/main/java/app/muse/mobile/ui/SoundCapsuleSheet.kt`
- `app/src/main/java/app/muse/mobile/playback/OfflineManager.kt`
- `app/src/test/java/V60ReleaseTest.kt`
- `V6_RELEASE_REPORT.md`
