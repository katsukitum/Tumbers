<div align="center">

# Tumbers

**Нативный музыкальный плеер для Android на Kotlin, Jetpack Compose и Media3**

![Version](https://img.shields.io/badge/version-5.0-1ed760?style=for-the-badge)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3ddc84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7f52ff?style=for-the-badge&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?style=for-the-badge)
![Tests](https://img.shields.io/badge/Unit%20%26%20UI%20Tests-78%20passed-success?style=for-the-badge)

[**Скачать Tumbers 5.0 APK**](https://github.com/katsukitum/Tumbers/releases/latest)

</div>

---

## Скриншоты

<div align="center">
<table>
  <tr>
    <td align="center"><b>Обзор и «Моя волна»</b></td>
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
- **Жирная типографика Onest (800 ExtraBold / 900 Black):** плотный трекинг (`-0.5 sp`), адаптивные чипы без обрезания текста, полная поддержка кириллицы и латиницы.
- **«Моя волна» с живой сферой и 5 режимами:** светящаяся сфера с парящими частицами, шторка **«Настроить волну»** (По характеру / По настроению / По языку) и чипы **Моя волна**, **Бодрое**, **Спокойное**, **Ночной драйв**, **Незнакомое**.
- **3D-волна из светящихся точек в «Миксе дня»:** овальная матрица `36 × 18` на `Canvas` с 60/120 FPS анимацией и ускорением при нажатии.
- **Идеальный экран текста песни и генератор цитат (1080×1920):** оптическое центрирование, единый жирный шрифт `Onest Black 900` с плавной градиентной подсветкой без разрыва слов, умный скролл с таймкодами и долгое нажатие для создания карточки-цитаты.
- **Уникальные процедурные обложки жанров и маскот `Claw'd` (`#D97757`):** каноничный пиксельный маскот Claude Code `16 × 10` в «О проекте» и пиксельном режиме.

### Умные рекомендации и фильтрация
- **Конвейер «Моей волны» (`65 / 25 / 10`) по архитектуре [MetaBrainz Troi](https://github.com/metabrainz/troi-recommendation-playground):** 65% ядро вкуса, 25% сцена (фиты + акустическая близость), 10% умные открытия + правило диджея и 48ч защита от повторов.
- **Граф вкусов в реальном времени (TasteGraphEngine):** поиск (`+6`), >35с (`+3`), >80% (`+5`), лайк (`+7`), перемотка на припев (`+8`), скип <12с (`-15/-5`), авто-бан артиста после 2 скипов подряд, пункт «Скрыть артиста навсегда» и временное затухание (`×0.85`/день после 7 дней).
- **Zero-Trash Filter (RU Lock + Blacklist):** локаль `hl=ru`, `gl=RU`, блокировка нерелевантных алфавитов, лейблов и немузыкального контента.

### Аудио, поиск и новые функции v4.0
- **Карточка артиста:** популярные треки, фиты, похожие исполнители и кнопка «Слушать волну артиста».
- **Поиск по строчке из текста песни (LRCLIB)** + история поиска с очисткой.
- **Звук и эффекты:** пресеты **Original / Slowed + Reverb (0.85×) / Speed Up (1.22×)**, 5-полосный эквалайзер, **DJ-кроссфейд (0–8 сек)**, **LoudnessEnhancer**, вкладка **«Скачанное»**, авто-кэш лайков и **виджет 4×1** на рабочий стол Android.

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
- `app/src/test/` — 78 автоматических тестов (логика, `StreamRouter` / Media3 recovery, `TroiEngine`, `WavePlanner`, `65/25/10`, фильтрация, граф вкусов, поиск по тексту, кроссфейд, `Claw'd` и полные UI smoke-тесты через Robolectric)

---

## Благодарности / Acknowledgements

- [**MetaBrainz Troi Recommendation Playground**](https://github.com/metabrainz/troi-recommendation-playground) (`GNU GPLv2`) — за открытую модульную архитектуру пайплайна музыкальных рекомендаций (`LBRadioPatch`, `WeighAndBlend`, режимы `easy`/`medium`/`hard`), на основе которой построен движок подборок Tumbers (`TroiEngine`).
- [**Onest**](https://fonts.google.com/specimen/Onest) (`SIL OFL`) — за выразительную кириллическую типографику.
- [**NewPipe Extractor**](https://github.com/TeamNewPipe/NewPipeExtractor) (`GNU GPLv3`) и [**AndroidX Media3**](https://github.com/androidx/media).

---

## Лицензия

Исходный код распространяется под лицензией [GPL-3.0](LICENSE). Шрифт Onest — [SIL Open Font License](app/src/main/assets/Onest-OFL.txt).
