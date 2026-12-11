# Clothes: учёт склада, продаж и ABC-анализ товаров

Серверное приложение для розничного магазина электроники (вариант 1). Ведёт каталог товаров, регистрирует поступления и выдачи со склада, фиксирует продажи, формирует регулярные складские отчёты и считает ABC-анализ.

## Возможности

- Каталог товаров с категориями, поставщиками, фото, фильтрами и пагинацией
- Поступления и выдачи товара одной транзакцией, история движений с фильтрами
- Продажи по магазинам, учёт кассира и цены на момент продажи
- ABC-анализ товаров
- Автоматические отчёты `STOCK_LEVELS`, `STOCK_MOVEMENT`, `NO_ISSUES`, сохранение результатов и выгрузка в Excel (xlsx)
- Уведомления о готовности отчёта через SSE
- Прогноз даты окончания товара на складе
- Импорт каталога из CSV (пример файла: `product.csv`)
- Аутентификация по JWT (cookies `access_token` и `refresh_token`), роли и права доступа
- Документация API в Swagger UI

## Стек

| Компонент        | Версия / описание                                    |
| ---------------- | ---------------------------------------------------- |
| Java             | 17                                                   |
| Spring Boot      | 4.1.1 (Web MVC, Data JPA, Security, Actuator, Cache) |
| База данных      | PostgreSQL 16 (через Docker)                         |
| Кэш              | Caffeine                                             |
| Токены           | JJWT 0.11.5                                          |
| Документация API | springdoc-openapi 3.1.0                              |
| Сборка           | Maven (wrapper `mvnw` в репозитории)                 |

## Быстрый старт

### 1. Требования

- JDK 17
- Docker и Docker Compose
- Maven ставить не нужно, используется `mvnw`

### 2. Запуск базы данных

```bash
docker compose up -d
```

Поднимется PostgreSQL 16 на порту `5432` с базой `clothes`, пользователем `clothes` и паролем `clothes`.

### 3. Загрузка дампа

В репозитории лежит дамп `clothes.sql`: структура таблиц, роли, права, тестовые пользователи, товары, категории, поставщики и движения склада.

```bash
docker compose exec -T postgres psql -U clothes -d clothes < clothes.sql
```

Для Windows PowerShell:

```powershell
psql -h localhost -p 5432 -U postgres -d clothes -v ON_ERROR_STOP=1 -f .\seed_products.sql
```

> Если дамп не загружать, приложение само создаст пустые таблицы (`ddl-auto: update`). В этом случае демо-товары можно добавить скриптом `seed_products.sql`, но пользователей и роли придётся создавать вручную.

### 4. Запуск приложения

В `application.yaml` по умолчанию указаны пользователь `postgres` и пароль `1`, а в Docker создан пользователь `clothes`. Поэтому передайте учётные данные через переменные окружения.

Linux / macOS:

```bash
SPRING_DATASOURCE_USERNAME=clothes SPRING_DATASOURCE_PASSWORD=clothes ./mvnw spring-boot:run
```

Windows PowerShell:

```powershell
$env:SPRING_DATASOURCE_USERNAME="clothes"; $env:SPRING_DATASOURCE_PASSWORD="clothes"; .\mvnw.cmd spring-boot:run
```

Приложение запустится на **http://localhost:8081**.

### 5. Проверка

- Swagger UI: http://localhost:8081/swagger-ui/index.html
- Выполните `POST /api/auth/login` с логином и паролем из таблицы ниже. Браузер сохранит cookies, и остальные запросы в Swagger заработают.

## Тестовые пользователи

| Логин     | Роль    | Пароль    |
| --------- | ------- | --------- |
| `admin`   | ADMIN   | `admin`   |
| `manager` | MANAGER | `manager` |
| `user`    | USER    | `user`    |

## Роли и права

| Роль    | Права                                             |
| ------- | ------------------------------------------------- |
| USER    | `CLOTHES:READ`                                    |
| MANAGER | `CLOTHES:READ`, `CLOTHES:WRITE`                   |
| ADMIN   | `CLOTHES:READ`, `CLOTHES:WRITE`, `CLOTHES:DELETE` |

## Конфигурация

Основные параметры лежат в `src/main/resources/application.yaml`.

| Параметр                                  | По умолчанию                               | Описание                                                                           |
| ----------------------------------------- | ------------------------------------------ | ---------------------------------------------------------------------------------- |
| `server.port`                             | `8081`                                     | Порт приложения                                                                    |
| `spring.datasource.url`                   | `jdbc:postgresql://localhost:5432/clothes` | Адрес БД                                                                           |
| `spring.datasource.username` / `password` | `postgres` / `1`                           | Переопределяются через `SPRING_DATASOURCE_USERNAME` и `SPRING_DATASOURCE_PASSWORD` |
| `JWT_TOKEN`                               | тестовый ключ                              | Секрет подписи JWT. Для реального использования задайте свой                       |
| `STORAGE_ROOT`                            | `./storage`                                | Папка для фото товаров                                                             |
| Время жизни токенов                       | 5 минут (access), 7 дней (refresh)         |                                                                                    |
| Размер загружаемого файла                 | 10 МБ                                      |                                                                                    |

## API

Полный список и описание параметров есть в Swagger UI. Основные эндпоинты:

**Аутентификация** (`/api/auth`)

| Метод | Путь                        | Описание                                |
| ----- | --------------------------- | --------------------------------------- |
| POST  | `/api/auth/login`           | Войти, устанавливает cookies            |
| POST  | `/api/auth/refresh`         | Обновить access-токен по refresh-токену |
| POST  | `/api/auth/logout`          | Выйти                                   |
| GET   | `/api/auth/info`            | Данные текущего пользователя            |
| PUT   | `/api/auth/change_password` | Сменить свой пароль                     |

**Складские движения** (`/api/stock-movements`)

| Метод | Путь                                              | Описание                                                                        |
| ----- | ------------------------------------------------- | ------------------------------------------------------------------------------- |
| POST  | `/api/stock-movements`                            | Зарегистрировать поступление или выдачу, остатки обновляются в одной транзакции |
| GET   | `/api/stock-movements?productId=&type=&from=&to=` | История движений с фильтрами и пагинацией                                       |

**Отчёты** (`/api/reports`)

| Метод | Путь                                   | Описание                                                                    |
| ----- | -------------------------------------- | --------------------------------------------------------------------------- |
| POST  | `/api/reports?type=`                   | Запустить отчёт вручную (ответ `202`, готовность проверяется по `reportId`) |
| GET   | `/api/reports?type=&from=&to=`         | Список сохранённых отчётов                                                  |
| GET   | `/api/reports/{id}`                    | Открыть отчёт или проверить готовность                                      |
| GET   | `/api/reports/{id}/export?format=xlsx` | Скачать отчёт в Excel                                                       |
| GET   | `/api/reports/stream`                  | SSE-поток уведомлений `report-ready` и `report-failed`                      |

**Товары** (`/api/products`)

| Метод  | Путь                                                                    | Описание                                                                               |
| ------ | ----------------------------------------------------------------------- | -------------------------------------------------------------------------------------- |
| GET    | `/api/products?categoryId=&supplierId=&lowStock=&title=&stockQuantity=` | Каталог с фильтрами и пагинацией (по умолчанию 10 на страницу, сортировка по названию) |
| GET    | `/api/products/available`                                               | Товары в наличии                                                                       |
| GET    | `/api/products/{id}`                                                    | Один товар                                                                             |
| GET    | `/api/products/{id}/stock-forecast?days=30`                             | Прогноз даты, когда товар закончится, по скорости выдачи за последние `days` дней      |
| POST   | `/api/products`                                                         | Добавить товар                                                                         |
| PUT    | `/api/products/{id}`                                                    | Изменить товар                                                                         |
| DELETE | `/api/products/{id}`                                                    | Удалить товар                                                                          |
| POST   | `/api/products/{id}/photo`                                              | Загрузить фото (multipart, поле `file`)                                                |
| POST   | `/api/products/import`                                                  | Импорт каталога из CSV (multipart, поле `file`), в ответе отчёт по строкам             |

**Справочники**: категории (`/api/categories`), поставщики (`/api/suppliers`), магазины (`/api/stores`). У каждого стандартный CRUD: `GET`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}`.

**Продажи** (`/api/sales`)

| Метод | Путь                            | Описание                                                   |
| ----- | ------------------------------- | ---------------------------------------------------------- |
| GET   | `/api/sales?storeId=&from=&to=` | История продаж с фильтрами и пагинацией                    |
| GET   | `/api/sales/{id}`               | Одна продажа                                               |
| POST  | `/api/sales`                    | Оформить продажу (кассир берётся из текущего пользователя) |

**Аналитика**

| Метод | Путь                 | Описание           |
| ----- | -------------------- | ------------------ |
| GET   | `/api/analytics/abc` | ABC-анализ товаров |

### Отчёты

| Отчёт            | Когда формируется                    | Что показывает                                                      |
| ---------------- | ------------------------------------ | ------------------------------------------------------------------- |
| `STOCK_LEVELS`   | Каждый рабочий день при закрытии     | Остаток по каждому товару, позиции ниже порога и с нулевым остатком |
| `STOCK_MOVEMENT` | Каждый понедельник за прошлую неделю | Начальный остаток, поступления, выдачи и конечный остаток           |
| `NO_ISSUES`      | В первый день месяца                 | Товары с остатком, по которым не было выдач за 30 дней              |

Для проверки SSE есть скрипт `скрипт_js_для_проверки_sse.txt`.

## Диаграмма классов

![Диаграмма классов](docs/class-diagram.png)

Та же диаграмма в формате Mermaid (GitHub рисует её прямо на странице):

<details>
<summary>Показать диаграмму Mermaid</summary>

```mermaid
classDiagram
    direction LR

    class User {
        -Long id
        -String username
        -String fullName
        -String password
        -boolean enabled
        -Instant createdAt
    }
    class Role {
        -Long id
        -String title
    }
    class Permission {
        -Long id
        -String permission
        -String operation
    }
    class Token {
        -Long id
        -TokenType type
        -String value
        -LocalDateTime expiryDate
        -boolean disabled
    }
    class TokenType {
        <<enumeration>>
        ACCESS
        REFRESH
    }

    class Category {
        -Long id
        -String name
    }
    class Supplier {
        -Long id
        -String name
        -String contactInfo
    }
    class Product {
        -Long id
        -String title
        -BigDecimal purchasePrice
        -int stockQuantity
        -int minStockQuantity
        -LocalDate lastRestockedAt
        -LocalDateTime createdAt
        -String photoUrl
    }

    class Store {
        -Long id
        -String address
    }
    class Client {
        -Long id
        -String fullName
        -String contactInfo
        -Instant createdAt
    }
    class Sale {
        -Long id
        -LocalDateTime soldAt
        -String cashier
        +addItem(SaleItem item) void
    }
    class SaleItem {
        -Long id
        -int quantity
        -BigDecimal priceAtSaleTime
    }

    class StockMovement {
        -Long id
        -StockMovementType type
        -LocalDateTime occurredAt
        +addItem(Product product, int quantity) void
    }
    class StockMovementItem {
        -Long id
        -int quantity
    }
    class StockMovementType {
        <<enumeration>>
        RECEIPT
        ISSUE
    }

    class StockReport {
        -Long id
        -StockReportType type
        -LocalDate periodFrom
        -LocalDate periodTo
        -LocalDateTime cutoff
        -String scheduleKey
        -Status status
        -LocalDateTime generatedAt
        -String rows
        +complete(LocalDateTime generatedAt, String rows) void
        +fail() void
    }
    class StockReportType {
        <<enumeration>>
        STOCK_LEVELS
        STOCK_MOVEMENT
        NO_ISSUES
    }
    class Status {
        <<enumeration>>
        PENDING
        COMPLETED
        FAILED
    }

    User "*" -- "*" Role : roles
    Role "*" -- "*" Permission : permissions
    Token "*" --> "1" User : user
    Token --> TokenType

    Product "*" --> "1" Category : category
    Product "*" --> "1" Supplier : supplier

    Sale "*" --> "1" Store : store
    Sale "1" *-- "*" SaleItem : items
    SaleItem "*" --> "1" Product : product

    StockMovement "1" *-- "*" StockMovementItem : items
    StockMovementItem "*" --> "1" Product : product
    StockMovement "*" --> "0..1" User : employee
    StockMovement --> StockMovementType

    StockReport --> StockReportType
    StockReport --> Status
```

</details>

## Структура проекта

```
.
├── docker-compose.yml          # PostgreSQL 16
├── clothes.sql                 # дамп базы данных
├── seed_products.sql           # скрипт демо-данных (дополнительно)
├── product.csv                 # пример файла для импорта каталога
├── pom.xml
├── mvnw, mvnw.cmd
├── docs/class-diagram.png      # диаграмма классов
├── storage/product-photos/     # фото товаров
└── src/main/java/ru/university/clothes/
    ├── model/                  # JPA-сущности
    ├── controller/             # REST-контроллеры
    ├── api/                    # интерфейсы контроллеров с описанием Swagger
    ├── dto/                    # запросы и ответы API
    ├── service/                # бизнес-логика
    └── report/                 # формирование и хранение отчётов, импорт CSV
```

## Выводы по работе

Реализовано

- Вход по пользователям:
  - admin
  - manager
  - user
- Тесты по всем сервисам и контроллерам
- REST по всем сущностям
- Ввод данных через csv таблицу
- Добавление фото к товарам
- Отчёты:
  - Найти все отчёты
  - Начать создание отчёта: STOCK_LEVELS, STOCK_MOVEMENT, NO_ISSUES
  - Скачивание отчёта в Excel
  - Автоматическое создание отчётов
- Логирование: - Успешная аутентификация пользователя - Отчётов
  Что можно добавить
- Интерфейс - сейчас весь сайт это автоматически сгенерированная страница SwaggerUI для работы со всеми сущностями
