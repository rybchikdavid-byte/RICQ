# RICQ

Мессенджер в стиле ICQ New: бело-зелёный интерфейс, ромашка, звуки «о-оу» и «тук».
Аккаунты и чаты — в Supabase. Telegram — через TDLib прямо в приложении или через
необязательный GramJS-шлюз.

## Что уже есть в 0.1

- Регистрация по нику, паролю и аватару. Без SMS, почты и подтверждений.
- Автоматический анонимный 9-значный UIN.
- Вход по нику и паролю на любом телефоне.
- Поиск людей по UIN или нику, личные чаты.
- Текст, фото, файлы до 25 МБ, голосовые сообщения.
- Аватары и медиа в Supabase Storage.
- Звуки ICQ: входящее, отправка, приветствие, звонок (заготовка).
- Telegram-вкладка: вход по номеру, коду и паролю 2FA, список чатов,
  текст, фото, файлы и голосовые через TDLib.
- Необязательный шлюз на Node.js + GramJS (`gateway/`).

Звонки через Telegram требуют нативную библиотеку `tgcalls`. Это следующий
этап: в 0.1 кнопка звонка честно показывает, что звонки появятся в обновлении.
Сообщения и медиа уже ходят через Telegram MTProto.

## 1. Supabase

1. Создайте проект на [supabase.com](https://supabase.com).
2. Откройте **SQL Editor → New query**.
3. Вставьте целиком `supabase/schema.sql` и нажмите **Run**.
4. Откройте **Project Settings → API** и скопируйте:
   - `Project URL` — это `SUPABASE_URL`;
   - `anon public` — это `SUPABASE_ANON_KEY`.

Схема создаёт таблицы `ricq_accounts`, `ricq_sessions`, `ricq_chats`,
`ricq_members`, `ricq_messages`, RPC-функции и бакеты `avatars` и `ricq-media`.
Пароли хранятся как bcrypt-хеши (`pgcrypto`), а не открытым текстом.

## 2. Telegram

1. Зайдите на [my.telegram.org](https://my.telegram.org) под своим номером.
2. **API development tools** → создайте приложение.
3. Скопируйте `App api_id` и `App api_hash`.

Это не токен бота. Приложение входит как обычный клиент Telegram, поэтому
код приходит в Telegram, а не по SMS.

## 3. Ключи

Ключи можно ввести двумя способами.

**В приложении.** При первом запуске RICQ откроет экран подключения.
Вставьте Supabase URL, anon key, API_ID и API_HASH. Ключи сохраняются только
на телефоне. Позже их можно изменить в «Профиль → Настройки облака и ключей».

**При сборке.** Создайте `local.properties` рядом с `settings.gradle.kts`:

```properties
SUPABASE_URL=https://xxxx.supabase.co
SUPABASE_ANON_KEY=eyJhbGciOi...
TELEGRAM_API_ID=12345678
TELEGRAM_API_HASH=0123456789abcdef0123456789abcdef
```

Или задайте переменные окружения с теми же именами. GitHub Actions читает их
из Secrets репозитория. Файл `local.properties` в git не попадает.

## 4. Сборка

Локально:

```bash
./gradlew :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

В облаке: запушьте в `main` — workflow `.github/workflows/build.yml` соберёт APK,
положит его в артефакты и опубликует в **Releases** с тегом `v0.1.N`.

## 5. Шлюз GramJS (необязательно)

Если не хочется вводить номер в каждом клиенте, можно поднять один
Telegram-аккаунт на сервере и подключать RICQ к нему по URL и токену.
Инструкция — в `gateway/README.md`.

Шлюз — это отдельный режим. В приложении он выбирается на вкладке Telegram:
«Мой Telegram» (TDLib) или «Шлюз» (URL + токен).

## Структура

```
app/src/main/java/com/ricq/app/
  AppController.kt        состояние приложения, вход, регистрация
  data/
    SupabaseApi.kt        RPC и Storage по HTTP
    RicqApi.kt            аккаунты, чаты, сообщения
    TelegramManager.kt    TDLib: вход и сообщения
    MediaTools.kt         сжатие фото, чтение файлов
    SoundPlayer.kt        звуки ICQ
    AudioRecorder.kt      голосовые
  ui/
    StartScreens.kt       подключение, вход, регистрация
    HomeScreen.kt         чаты, люди, профиль
    ChatScreen.kt         чат RICQ
    TelegramScreens.kt    Telegram
supabase/schema.sql       база, RPC, RLS, Storage
gateway/                  Node.js + GramJS шлюз
```

## Безопасность

- `anon key` Supabase публичный по назначению. Доступ к таблицам закрыт RLS,
  приложение ходит только через RPC-функции с токеном сессии.
- Бакеты `avatars` и `ricq-media` публичные на чтение и запись с anon key.
  Это удобно для MVP, но для продакшена стоит закрыть запись и выдавать
  подписанные URL.
- Пароль RICQ не хранится на телефоне. В SharedPreferences лежит только
  токен сессии и кэш профиля.
- Ключи Telegram дают полный доступ к аккаунту. Не публикуйте `local.properties`,
  `gateway/.env` и сессию GramJS.

## Лицензия и иконка

Иконка нарисована специально для RICQ: красная ромашка, один зелёный лепесток,
чёрный фон. Исходники — в `art/`.
