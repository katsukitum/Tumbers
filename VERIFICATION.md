# TumberLegenda 2.0

Сборка 20, app.tumbers.player, Android 8+. assembleDebug успешна. zipalign и apksigner v2 пройдены, отладочный сертификат совпадает с версией 1.1.

SHA-256 APK `4DC5E9745DE41B721F9061B192F44EE3BFD0A14CA030A2DE57A417FE208D92A7`

32 теста, ошибок и пропусков нет. LinkCacheTest 3, ResolverTest 1, AudioRulesTest 3, MatchingTest 8, SegmentsTest 3, AppearanceTest 3, LyricsTest 3, EffectsTest 2, LiveTest 6.

## Сетевые тесты на JVM

Результаты :pipe:test --rerun -Plive=true. В финальной сборке Gradle повторно использовал этот результат для неизменённого модуля pipe.

| YouTube ID | GET bytes=0-1024 | GET bytes=0-65535 | Контейнер |
|---|---|---|---|
| jNQXAC9IVRw | 206, 1025 Б | 206, 65536 Б | WebM |
| LeAltgu_pbM | 206, 1025 Б | 206, 65536 Б | WebM |
| naFUKwxI3JI | 206, 1025 Б | 206, 65536 Б | WebM |

Проверены MIME, начало Content-Range, сигнатура и число прочитанных байт. HTTP 200 для HLS-плейлиста и начала сегмента SoundCloud, отдельного DASH-манифеста и HEAD дополнительной ссылки YouTube. Это выборочная проверка без гарантии дальнейшей доступности.

## Ограничения

На телефоне не проверялись FPS, UI, Bluetooth, получение текста, воспроизведение и возобновление после реального 403. Проверены расчёты появления частей главной, разбор LRC, коэффициент затухания и реакция измерителя на 60 и 4000 Гц. Ресурсов res/anim в присланном Flutter APK не обнаружено. Анимации реализованы по параметрам задания.
