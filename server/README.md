# RusTor Server

## Запуск через Docker Compose

Из корня репозитория запусти Docker Compose. На Windows для этого нужен Docker Desktop в режиме Linux-контейнеров. Порт 8080 на компьютере должен быть свободен.

```powershell
docker compose up --build -d
```

Открой `http://127.0.0.1:8080/api/v1/catalog` на компьютере или `http://10.0.2.2:8080/api/v1/catalog` в стандартном Android Emulator. Debug-сборка Android использует адрес эмулятора по умолчанию.

Compose подключает папку `server/data` в режиме чтения. Для первого запуска подходит включённый в репозиторий `catalog.json`. Чтобы обновить данные, выполни задачу `importCatalog` по инструкции ниже. Следующий запрос получит обновлённый файл.

Для просмотра логов используй `docker compose logs catalog`, для остановки — `docker compose down`.

## Проверка индекса F-Droid

Источником полного индекса служит основной репозиторий `https://f-droid.org/repo/`.

Для проверки `entry.json` внутри `entry.jar` сервер использует встроенную в JDK проверку
подписей JAR. SHA-256 отпечаток сертификата подписанта основной записи должен совпадать
с закреплённым значением:

`43238D512C1E5EB2D6569F4A3AFBF5523418B82E0A3ED1552770ABB9A9C9CCAB`

Источник отпечатка — [официальная инструкция F-Droid по подключению зеркала](https://f-droid.org/en/docs/Running_a_Mirror/).
Размер и SHA-256 полного индекса берутся из поля `index` проверенного дескриптора.

Тестовая фикстура `src/test/resources/fdroid/entry.jar` получена из
[основного репозитория F-Droid](https://f-droid.org/repo/entry.jar).

## Локальный запуск на Windows

Требуется JDK 17. Открой PowerShell в корне репозитория RusTor и выполни:

```powershell
cd server
.\gradlew.bat build
.\gradlew.bat importCatalog
.\gradlew.bat run
```

`build` запускает Detekt и тесты. `importCatalog` скачивает индекс F-Droid,
проверяет подпись и SHA-256, применяет редакторские дополнения и записывает
готовый каталог в `server/data/catalog.json`. Для импорта нужен доступ в интернет.

`run` запускает сервер на `127.0.0.1:8080`. Пока он работает, открой второй
терминал и проверь ответ:

```powershell
$response = Invoke-WebRequest 'http://127.0.0.1:8080/api/v1/catalog' -UseBasicParsing
$response.StatusCode
$catalog = $response.Content | ConvertFrom-Json
$catalog.apps | Select-Object packageName, developer, categoryId, ageRating
$catalog.popularAppIds
```

После успешного импорта сервер возвращает `200 OK` и опубликованный JSON.
До первой публикации маршрут возвращает `503 Service Unavailable`.
Сервер читает готовый файл с диска, поэтому для выдачи каталога доступ
к F-Droid не требуется. Для остановки сервера нажми `Ctrl+C`.

## Настройка каталога

Файлы конфигурации находятся в `server/src/main/resources/`:

| Файл | Назначение |
|---|---|
| `fdroid-category-rules.json` | Соответствие категорий F-Droid категориям RusTor. При нескольких совпадениях побеждает первое правило. |
| `editorial-overrides.json` | Дополнения по `packageName`, включая подтверждённую возрастную маркировку и ссылку на источник. |
| `popular-apps.json` | Идентификаторы популярных приложений в порядке показа. Каждый идентификатор должен соответствовать готовой карточке. |

После изменения конфигурации повтори `.\gradlew.bat importCatalog`.
Работающий сервер отдаст обновлённый файл при следующем запросе.
Лимит публикации — 100 приложений на категорию. Все пять категорий
присутствуют в ответе, включая пустые.
