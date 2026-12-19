# Urban Gym

Приложение для дневника питания, учёта КБЖУ, тренировок, замеров тела и суточного расхода энергии. Сканер штрихкодов и QR-кодов с поиском товара в Open Food Facts. Тёмная чёрно-жёлтая тема, русский интерфейс.

## Структура репозитория

- [`android/`](android/) — Android-приложение (Kotlin, Jetpack Compose, SQLite), minSdk 26, targetSdk 37. Подробности: [`android/README.md`](android/README.md).
- [`ios/`](ios/) — iOS-версия (SwiftUI, iOS 17+), проект Xcode 16+. Подробности: [`ios/README.md`](ios/README.md).
- [`docs/`](docs/) — описание формул энергии, шагов и сканера QR/штрихкодов.

## Скачать APK

- **GitHub Releases:** [UrbanGym-demo.apk (v1.0-demo)](https://github.com/PrismaCat-ui/UrbanGymApp/releases/latest)
- **Файл в репозитории:** [`android/dist/GymLog-debug.apk`](android/dist/GymLog-debug.apk)

Установка: перекинуть APK на Android-телефон (Android 8.0+), открыть и разрешить установку из неизвестных источников. Это debug-сборка (подписана debug-ключом), не из Google Play.

## Возможности

- **Дневник питания**: даты, приёмы пищи, локальная база продуктов и рецептов (Android), сканер, ручной ввод продукта, итог дня.
- **Диапазоны, а не точные числа**: расход = BMR (Миффлин — Сан Жеор) + шаги (`шаги × вес × 0,00045`) + тренировки (`(MET − 1) × 3,5 × вес / 200 × минуты`); цель `cut/maintain/bulk`; диапазоны BMR ±10%, шаги ±15%, тренировки ±20%; белки, жиры, углеводы и клетчатка тоже диапазонами. БЖУ считаются на опорный вес (целевой/здоровый при избытке массы), чтобы белки и жиры не «съедали» углеводы.
- **Шаги**: Android — `TYPE_STEP_COUNTER` с постоянным слушателем и поправкой 75% (50–100%), ручной ввод; iOS — Apple Health (HealthKit) + ручной ввод.
- **Сканер QR/штрихкодов**: камера, ручной ввод, QR из файла/фото; GTIN, GS1 Digital Link, ссылки на страницы товаров; локальный поиск → Open Food Facts → кэш; страна регистрации GS1, происхождение, состав; форма этикетки, если товар не найден.
- **Тренировки и прогресс**: недельная статистика, замеры тела, ИМТ, % жира, FFMI, здоровый диапазон веса, WHtR.

## Демо

- Видео: [`android/dist/UrbanGym_QR_demo.mp4`](android/dist/UrbanGym_QR_demo.mp4)
- QR для проверки: [`android/dist/demo_qr_coca_url.png`](android/dist/demo_qr_coca_url.png)

## Сборка и тесты

- Android: `cd android && ./gradlew testDebugUnitTest assembleDebug` (72 автотеста: 37 JVM + 35 Robolectric/Compose; нужен JDK 17+ и Android SDK).
- iOS: открыть `ios/UrbanGym.xcodeproj` в Xcode 16+, выбрать свою команду подписи и запустить на iPhone (инструкция — в [`ios/README.md`](ios/README.md); сборка iOS возможна только на macOS).
