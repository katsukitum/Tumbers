<div align="center">

# Tumbers

**Нативный музыкальный плеер для Android на Kotlin, Jetpack Compose и Media3**

![Version](https://img.shields.io/badge/version-6.0-1ed760?style=for-the-badge)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3ddc84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7f52ff?style=for-the-badge&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?style=for-the-badge)
![Tests](https://img.shields.io/badge/Unit%20%26%20UI%20Tests-82%20passed-success?style=for-the-badge)

[**Скачать Tumbers 6.0 APK**](https://github.com/katsukitum/Tumbers/releases/latest)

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

### Дизайн-система v6.0 (True Obsidian Dark & HSL-Filtered Mesh)
- **True Obsidian Dark (`#0A0A0C`) + поверхности `#131317` / `#1B1B21` с микро-обводками `1 dp`:** визуальная дисциплина без визуального шума, Shimmer-скелетоны вместо стандартных спиннеров, приветствие по времени суток.
- **Adaptive Mesh Gradient с HSL-фильтром:** 3-слойный орбитальный градиент в плеере с ограничением насыщенности (`0.35–0.75`) и яркости (`0.14–0.32`) для идеального контраста белого шрифта Onest на любых обложках.
- **Жирная типографика Onest (800 ExtraBold / 900 Black, эталон v4.0):** плотный трекинг (`-0.5 sp`), адаптивные чипы без обрезания, полная поддержка кириллицы и латиницы.
- **Плавающий мини-плеер и жесты в списках:** свайп по мини-плееру переключает треки, свайп вправо по треку добавляет «Играть следующим», свайп влево — в «Любимое».
- **Экран текста песни (эталон v4.0) и генератор цитат (1080×1920):** оптическое центрирование, единый `Onest Black 900`, плавная градиентная подсветка без разрыва слов, кнопка возврата к текущей строке и генератор вертикальных карточек-цитат.

### Умный подбор и персонализация (Troi v2 + Taste Graph)
- **Daily Mixes 1–4 (`DailyMixGenerator`):** 4 персональных микса по 35 треков («Энергичный микс», «Меланхолия и чилл», «Главные хиты и новинки», «Андерграунд и открытия») с процедурными обложками и правилом диджея.
- **«Волна по этому треку» и Infinite Autoplay:** мгновенная волна из 30 похожих треков по любой песне + переключатель «Автоподбор похожих» в очереди.
- **Умный поиск:** карточка «Лучший результат» с кнопкой Play, поиск по строчке из текста (LRCLIB), Shimmer-загрузка и сетка жанров.
- **Капсула звука (`SoundCapsule`):** 100% локальная статистика за неделю и месяц (время прослушивания, Топ-5 артистов/треков, Индекс открытий) + экспорт вертикальной карточки **1080×1920**.

### Аудио-стек и умный офлайн (Media3 + Pipe)
- **Gapless Pre-buffering (18 сек до конца):** упреждающий резолв следующего трека и авто-восстановление при HTTP 403/410 с той же миллисекунды (`StreamRouter`).
- **Студийный DSP:** 6 пресетов эквалайзера (`Ровный`, `Мощный бас`, `Чистый вокал`, `Электроника`, `Рок`, `Ночной режим`), `Original / Slowed + Reverb (0.85×) / Speed Up (1.22×)`, DJ-кроссфейд `0–8 сек` и `LoudnessEnhancer`.
- **SmartOfflineManager:** выбор лимита кэша (`1 ГБ`, `3 ГБ`, `5 ГБ`, `Без лимита`), LRU-очистка, вкладка «Скачанное» и виджет `4×1`.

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
