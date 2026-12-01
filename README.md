<div align="center">
  
# РГР (Варіант 13): Система освітлення з IoT

[![Stand With Ukraine](https://raw.githubusercontent.com/vshymanskyy/StandWithUkraine/main/badges/StandWithUkraine.svg)](https://vshymanskyy.github.io/StandWithUkraine/)

</div>

Навчальний Android-застосунок `ua.kpi.iot_lighting.rgr` для обліку, моніторингу й керування міським освітленням. Він працює з 25 реальними адресами Кривого Рогу: показує вузли на карті, рахує енергоспоживання, читає сенсори телефона й надсилає порогові сповіщення.

Застосунок створено як програмну частину розрахунково-графічної роботи з дисципліни «Розробка програмного забезпечення мобільних пристроїв». Пояснювальна записка й презентація лежать поруч у робочій теці та не входять до репозиторію.

## П’ять завдань варіанта

1. **Облік і керування.** Перелік світильників, картка навантаження, зміна живлення, рольовий доступ, класифікація зон.
2. **Навігація й локальне сховище.** Navigation Compose, форми з валідацією, MVVM, Room, розрахунок енергії.
3. **Дані та мережа.** Репозиторії й джерела даних, Retrofit, Bearer-токен, обробка помилок, погодний сервіс Open-Meteo.
4. **Реактивність і геопозиція.** Flow і StateFlow, список і карта, пошук, фільтри, сортування, GPS і радіус 1,5 км.
5. **Сенсори й сповіщення.** П’ять датчиків телефона, пороги, три канали сповіщень, WorkManager, MPAndroidChart, Canvas-компоненти.

## Скріншоти

| | |
|---|---|
| ![Головний екран](docs/screenshots/02_devices.png) | ![Моніторинг](docs/screenshots/03_monitoring.png) |
| ![Аналітика](docs/screenshots/08_analytics_combo.png) | ![Сповіщення](docs/screenshots/12_alerts_channels.png) |

Повний набір екранів лежить у `docs/screenshots`.

## Технології

| Шар | Рішення |
|---|---|
| Мова | Kotlin 2.2.10 |
| UI | Jetpack Compose (BOM 2026.02.01), Material 3 |
| Навігація | Navigation Compose 2.9.6 |
| Архітектура | MVVM, Repository, Data Source, ручний AppContainer |
| Асинхронність | Coroutines 1.10.2, Flow, StateFlow |
| Сховище | Room 2.8.5, KSP, схеми в `app/schemas` |
| Мережа | Retrofit 3.0.0, Gson |
| Сенсори | SensorManager, callbackFlow |
| Сповіщення | NotificationManager, WorkManager 2.11.0 |
| Графіки | MPAndroidChart v3.1.0 |
| Карти | Google Maps Compose, FusedLocation |
| Збірка | AGP 9.4.1, Gradle 9.6.0, minSdk 24, targetSdk 34 |
| Тести | JUnit4, coroutines-test, Compose UI Test, AndroidJUnit4 |

## Структура

```text
app/src/main/java/ua/kpi/iot_lighting/rgr/
├── domain/       моделі, бізнес-логіка, інтерфейси репозиторіїв
├── data/         Room, Retrofit, сенсори, локація, сповіщення, auth
├── ui/           екрани Compose, компоненти, навігація, ViewModel
├── di/           AppContainer
└── MainActivity.kt
```

## Запуск

1. Підняти локальний сервер:

   ```powershell
   python tools/mock_server.py --port 8082
   ```

2. Пробросити порт на підключений пристрій:

   ```powershell
   adb reverse tcp:8082 tcp:8082
   ```

3. Зібрати й установити застосунок:

   ```powershell
   ./gradlew installDebug
   ```

Демо-акаунти: `admin@light.io` / `admin123` та `user@light.io` / `user123`.

## Тести

```powershell
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest
```

- 228 юніт-тестів: логіка, репозиторії, ViewModel, валідація, маршрути.
- 20 інструментальних тестів: Room, сенсори, сповіщення, Compose UI.

## Обмеження

- Дані надходять із навчального mock-сервера, а не з реальних контролерів освітлення.
- Енергоспоживання рахується детермінованою моделлю, а не з лічильників.
- Без мережі показується кеш, тому свіжість даних може відрізнятися.
- Для роботи карти потрібен ключ Google Maps у `local.properties` (`MAPS_API_KEY`).

## Автор

Недяк Олександр Сергійович, група ТВ-32, КПІ ім. Ігоря Сікорського, 2026.
Керівник: Недашківський Олексій Леонідович.

Репозиторій: https://github.com/Bileneret/RPZMP_rgr
