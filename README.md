# UA Play: проєкт Android Studio

Один APK для **Android TV (пульт)**, **телефонів і планшетів (дотик)**.
Kotlin + Jetpack Compose. Каталог (постери, описи, рейтинги, актори, серії) повністю з **TMDB**.
Відео береться з **джерел**, які ви підключаєте самі (див. «Як додати джерело»).

> Увага: проєкт написаний без доступу до Android SDK і **жодного разу не компілювався**.
> Перша збірка може показати дрібні помилки (імпорти, версії бібліотек). Вони виправляються за хвилини,
> тому напишіть, що саме показала збірка, і я допоможу.

## Збірка APK

1. Потрібні **Android Studio** (Ladybug або новіша) і **JDK 17** (входить у Studio).
2. Отримайте ключ TMDB v3: https://www.themoviedb.org/settings/api
3. У корені проєкту створіть `local.properties` (Studio створює його сама з `sdk.dir`) і додайте рядок:
   ```
   TMDB_API_KEY=ваш_ключ
   ```
   Без ключа застосунок запуститься, але покаже підказку замість каталогу.
4. **File → Open** і оберіть папку `UAPlayTV`. Дочекайтесь Gradle Sync.
5. **Build → Build APK(s)**. Готовий файл: `app/build/outputs/apk/debug/app-debug.apk`.
   З командного рядка: `gradle assembleDebug` (потрібен Gradle 8.10+).
   Для `assembleRelease` APK підписується debug-ключем, для публікації додайте власний `signingConfig`.
6. Встановлення на ТВ: `adb connect <IP_телевізора>` і `adb install app-debug.apk`.

## Керування

| Пристрій | Як працює |
|---|---|
| ТВ, пульт | Стрілки рухають фокус (бірюзова рамка), OK відкриває. У плеєрі: OK пауза, ←/→ перемотка, кнопки Play/Pause, FF/REW, Next. Назад закриває меню або виходить. |
| Телефон, планшет | Тап, прокрутка, у плеєрі тап показує/ховає панель, подвійний тап по краю перемотує, повзунок тягнеться. Екран плеєра переходить у ландшафт і на весь екран. |

Розмітка залежить від пристрою (`ui/theme/Theme.kt`, `ui/nav/AppNav.kt`):
ТВ дає ліве меню з підписами, планшет вузьку рейку, телефон нижню панель.
Пошук використовує **системну клавіатуру**. Є голосовий пошук, якщо в системі встановлений розпізнавач мови.

## Екрани

Головна (жанри, Популярне, Нові надходження, Серіали, Мультфільми, Драми, кнопка «Більше»),
сторінка «Більше» (сітка з дозавантаженням, сортування, жанри), пошук, бібліотека
(закладки, продовжити, історія), налаштування, сторінка фільму (озвучення, серії, актори, схожі), плеєр.

## Як додати джерело відео

1. Створіть клас, що реалізує `StreamSource` (`data/source/StreamSource.kt`):
   ```kotlin
   class MySource : StreamSource {
       override val name = "Моє джерело"
       override suspend fun resolve(request: ResolveRequest): List<StreamOption> =
           listOf(StreamOption(
               sourceName = name, label = "1080p", voice = "Дубльований", height = 1080,
               url = "https://.../master.m3u8",
               subtitles = listOf(SubtitleTrack("https://.../uk.srt", "uk", "Українські")),
           ))
   }
   ```
   `request` містить TMDB id, назву, оригінальну назву, рік, IMDb id, сезон і серію.
2. Зареєструйте його в `data/source/Sources.kt`: `SourceRegistry.register(MySource())`.

Далі все працює саме: екран фільму показує кількість потоків і озвучення, плеєр обирає потік
(українське озвучення, якість із налаштувань), меню «Джерела» і «Озвучення» перемикають варіанти,
якщо потік не відповів, плеєр сам пробує наступний. У debug-збірці є тестове `DemoSource`, щоб перевірити плеєр до підключення справжніх джерел (видаліть його з `registerSources()`).
Кнопка «Пропустити заставку» з'являється, якщо джерело заповнило `introStartMs` і `introEndMs`.

## Структура

```
app/src/main/java/ua/play/tv/
  UaPlayApp.kt, AppContainer.kt, MainActivity.kt
  data/tmdb      Retrofit + kotlinx.serialization, TmdbRepository (каталог, пошук, деталі, серії)
  data/local     Room: закладки, історія перегляду, історія пошуку
  data/settings  DataStore: налаштування
  data/source    StreamSource, SourceRegistry, Sources.kt (ТУТ підключаються джерела)
  domain         моделі, жанри, URL зображень
  ui/theme       палітра, TV/планшет/телефон
  ui/components  картки, чипи, кнопки, фокус для пульта
  ui/nav         навігація, бічне меню, нижня панель
  ui/home, list, search, library, settings, detail, player
```

## Бібліотеки

Compose (BOM) + Material3 + іконки, Navigation Compose, Lifecycle/ViewModel, **Media3 ExoPlayer** (HLS, DASH, OkHttp),
Retrofit + OkHttp + kotlinx.serialization, **Coil** (зображення), **Room** (KSP), **DataStore**. Версії в `gradle/libs.versions.toml`.

## Примітки

- Ключ TMDB читається з `local.properties` або змінної середовища `TMDB_API_KEY` і потрапляє в `BuildConfig`.
  Не комітьте `local.properties`.
- `usesCleartextTraffic="true"` увімкнено, бо частина джерел може віддавати відео по http. Вимкніть, якщо не потрібно.
- Шрифт стандартний системний. Щоб підключити Onest, як у макеті, покладіть шрифт у `res/font` і задайте його в `Theme.kt`.
- Якість у плеєрі визначає потік, як і в оригінальному застосунку. Меню «Джерела» перемикає варіанти.
- Це продукт використовує TMDB API, але не схвалений і не сертифікований TMDB (текст є в «Про застосунок»).
