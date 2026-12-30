<div align="center">

# Tumbers

**Нативный музыкальный плеер для Android на Kotlin, Jetpack Compose и Media3**

![Version](https://img.shields.io/badge/version-3.5-1ed760?style=for-the-badge)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3ddc84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7f52ff?style=for-the-badge&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?style=for-the-badge)
![Tests](https://img.shields.io/badge/Unit%20%26%20UI%20Tests-54%20passed-success?style=for-the-badge)

[**Скачать Tumbers 3.5 APK**](https://github.com/katsukitum/Tumbers/releases/latest)

</div>

---

## Скриншоты

<div align="center">
<table>
  <tr>
    <td align="center"><b>Обзор и «Умная волна»</b></td>
    <td align="center"><b>«Микс дня» и 3D-волна</b></td>
    <td align="center"><b>Плеер</b></td>
    <td align="center"><b>Текст песни</b></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/home.jpg" width="205" alt="Обзор"/></td>
    <td><img src="docs/screenshots/mix.jpg" width="205" alt="Микс дня"/></td>
    <td><img src="docs/screenshots/player.jpg" width="205" alt="Плеер"/></td>
    <td><img src="docs/screenshots/lyrics.jpg" width="205" alt="Текст песни"/></td>
  </tr>
  <tr>
    <td align="center"><b>Поиск и настроения</b></td>
    <td align="center"><b>Медиатека</b></td>
    <td align="center"><b>Настройки и кастомизация</b></td>
    <td align="center"><b>О проекте</b></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/search.jpg" width="205" alt="Поиск"/></td>
    <td><img src="docs/screenshots/library.jpg" width="205" alt="Медиатека"/></td>
    <td><img src="docs/screenshots/settings.jpg" width="205" alt="Настройки"/></td>
    <td><img src="docs/screenshots/about.jpg" width="205" alt="О проекте"/></td>
  </tr>
</table>
</div>

---

## Ключевые возможности

### Дизайн и анимации
- **Жирная типографика Onest (800 ExtraBold / 900 Black):** плотный трекинг (`-0.5 sp`), полная поддержка кириллицы и латиницы, единый контрастный стиль во всём интерфейсе и текстах песен.
- **3D-волна из светящихся точек в «Миксе дня»:** овальная матрица `36 × 18` на `Canvas` с непрерывной 60/120 FPS анимацией пересекающихся синусоидальных волн и вращающейся спирали, окрашивается в акцентный цвет текущей обложки (`Palette`) и ускоряется при нажатии.
- **Синхронизированный текст песен (Lyrics):** плавное подпрыгивание букв в такт активной строке, превью над кнопкой Play, поддержка локальных `.lrc` файлов и автозагрузки.
- **Гибкая кастомизация:** темы (AMOLED / Графит / Тёплый), динамический акцент из обложки, пиксельный режим, настройка разделов Главной, обложки и перемотки.

### Умные рекомендации и фильтрация
- **Конвейер подборок в стиле [MetaBrainz Troi](https://github.com/metabrainz/troi-recommendation-playground):** модульный пайплайн (`ArtistElement`, `TagElement`, `FilterElement`, `WeighAndBlendElement`) с режимами `EASY` / `MEDIUM` / `HARD` и 5 быстрыми пресетами прямо под «Умной волной» (**Твой вайб**, **Бодрое**, **Спокойное**, **Ночное**, **Незнакомое**).
- **Обновлённая «Умная волна»:** светящаяся анимированная сфера с парящими частицами, крупная кнопка запуска, кнопка **«Настроить»** и мгновенное переключение настроений.
- **Персональный движок вкусов (Taste Profile Engine):** локально обучается на действиях пользователя — лайк (`+5`), дослушивание `>80%` (`+3`), быстрый пропуск `<15 сек` или дизлайк (`-10` с постоянным исключением трека).
- **Онбординг «Мой вайб» и «Настроить волну»:** тёмная шторка выбора любимых жанров и 3–5 артистов — мгновенно перестраивает Главную и «Умную волну».
- **Региональная и языковая фильтрация (RU Lock + Blacklist):** локаль запросов `hl=ru`, `gl=RU` и автоматический чёрный список нерелевантных алфавитов/лейблов на уровне парсера и выдачи.

### Аудио и воспроизведение
- **Media3 (ExoPlayer + MediaSessionService):** фоновое воспроизведение, системное управление, HLS / DASH / Progressive, эквалайзер, скорость воспроизведения, пропуск тишины и рекламных вставок, таймер сна, локальные файлы и офлайн-кэш.

---

## Сборка из исходников

Требуется **JDK 17** и **Android SDK 35** (`minSdk 26`, `targetSdk 35`).

```bash
# Запуск всех юнит- и Compose UI-тестов (Robolectric)
./gradlew testDebugUnitTest

# Сборка релизного APK
./gradlew assembleRelease
```

Готовый APK также доступен на странице [Releases](https://github.com/katsukitum/Tumbers/releases/latest).

---

## Структура проекта

- `app/` — Android-приложение (Jetpack Compose, Hilt, DataStore, Media3):
  - `domain/` — модели, `TroiEngine` (конвейер подборок в стиле MetaBrainz Troi), `ContentFilter`, `TasteProfile`, `Radio`, `Matching`, `Channels`
  - `data/` — `AudioExtractorRepository`, кэш ссылок
  - `playback/` — `PlaybackService`, `LazyAudioSource`, `Continuity`, `Effects`, `RadioQueue`
  - `ui/` — `PlayerScreen`, `PlayerSheet`, `Mix` (3D-волна), `Lyrics`, `VibeSheet`, `Browse` («Умная волна»), `Settings`, `Appearance`
- `pipe/` — изолированный модуль извлечения аудиопотоков и метаданных с локалью `ru/RU`
- `app/src/test/` — 54 автоматических теста (логика, `TroiEngine`, фильтрация, профиль вкусов и полный UI smoke-тест через Robolectric)

---

## Благодарности / Acknowledgements

- [**MetaBrainz Troi Recommendation Playground**](https://github.com/metabrainz/troi-recommendation-playground) (`GNU GPLv2`) — за открытую модульную архитектуру пайплайна музыкальных рекомендаций (`LBRadioPatch`, `WeighAndBlend`, режимы `easy`/`medium`/`hard`), на основе которой построен движок подборок Tumbers (`TroiEngine`).
- [**Onest**](https://fonts.google.com/specimen/Onest) (`SIL OFL`) — за выразительную кириллическую типографику.
- [**NewPipe Extractor**](https://github.com/TeamNewPipe/NewPipeExtractor) (`GNU GPLv3`) и [**AndroidX Media3**](https://github.com/androidx/media).

---

## Лицензия

Исходный код распространяется под лицензией [GPL-3.0](LICENSE). Шрифт Onest — [SIL Open Font License](app/src/main/assets/Onest-OFL.txt).
