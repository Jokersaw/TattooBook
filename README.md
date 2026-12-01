# TattooBook — ЛР №6. Реализация системы

Исходный код Java 21 / Spring Boot 3.4.5 / PostgreSQL 16+ / HTML, CSS, JS.

## Приоритеты

| P1 — основной функционал | P2 — дополнительный функционал |
|---|---|
| Вход сотрудников и проверка прав | Фильтрация каталога по стилям |
| Каталог и управление мастерами, тарифами | История и фильтры записей |
| Настройка расписания и свободное время | Фото мастера и портфолио |
| Подача заявки без регистрации | Email-напоминания |
| Подтверждение/отказ, отмена, перенос, завершение | |
| Транзакционная защита от конфликтов | |

P2 предусмотрен исходным ТЗ; код содержит реализацию обоих приоритетов. Это первая версия исходников

## Запуск локально

Требуется JDK 21, Maven 3.9+, PostgreSQL 16+ (пустая база). Для первоначальной сборки нужен доступ к Maven Central. Для SMTP можно использовать тестовый сервер (например, Mailpit); без SMTP запись работает, отправка письма завершится FAILED. Docker и Jenkins как отдельная часть ЛР №8 здесь не настраиваются.

1. Создать пользователя `tattoobook` и пустую БД `tattoobook` в PostgreSQL. Владелец базы — этот пользователь. Для `btree_gist` может потребоваться помощь администратора БД. Не запускать DDL вручную: Flyway применяет его при старте.
2. Задать переменные окружения (пароли ниже — только примеры для локального запуска, замените их своими).

PowerShell:

```powershell
$env:DB_URL='jdbc:postgresql://localhost:5432/tattoobook'
$env:DB_USER='tattoobook'
$env:DB_PASSWORD='replace_with_db_password'
$env:ADMIN_EMAIL='admin@example.test'
$env:ADMIN_PASSWORD='replace_with_admin_password'
$env:SALON_ZONE='Europe/Moscow'
mvn clean verify
mvn spring-boot:run
```

Linux/macOS (bash):

```bash
export DB_URL=jdbc:postgresql://localhost:5432/tattoobook
export DB_USER=tattoobook
export DB_PASSWORD='replace_with_db_password'
export ADMIN_EMAIL=admin@example.test
export ADMIN_PASSWORD='replace_with_admin_password'
export SALON_ZONE=Europe/Moscow
mvn clean verify
mvn spring-boot:run
```

3. Открыть http://localhost:8080 и http://localhost:8080/actuator/health .
4. Войти как администратор с заданными выше данными. Учётная запись создаётся только при отсутствии email в базе. Через «Мастера» добавить стиль, мастера с отдельным email и паролем, затем через «Расписание» задать интервал будущего дня. Через публичный каталог подать заявку. В отдельном окне/после выхода войти мастером и подтвердить заявку. Сценарии далее в `docs/TEST_PLAN.md`.

Первоначально каталог пуст: демонстрационные данные добавляются через UI. Изображения пользователь загружает сам. По умолчанию порт приложения 8080, часовой пояс Europe/Moscow. Не публикуйте тестовые пароли и контакты в GitHub.

### Почта и конфигурация

| Переменная | Значение по умолчанию |
|---|---|
| SMTP_HOST | localhost |
| SMTP_PORT | 1025 |
| SMTP_USER / SMTP_PASSWORD | пусто |
| SMTP_AUTH / SMTP_TLS | false / false |
| SMTP_FROM | tattoobook@example.invalid |
| MEDIA_DIR | ./media |
| COOKIE_SECURE | false (для HTTP локально; true при HTTPS) |

При эксплуатации нужен HTTPS (внешний TLS-терминатор), секреты через окружение. БД и каталог медиа должны сохраняться между запусками. Приложение не хранит данные паспорта и не резервирует время при PENDING.

## Структура

- `Auth.java` — сессии, BCrypt, проверка ролей/активности, CSRF.
- `Catalog.java` — каталог, стили, профили, интервалы.
- `Booking.java` — заявки, доступность, переходы, блокировки/транзакции.
- `Reminder.java` — планировщик и SMTP.
- `Media.java` — сохранение файлов, очистка при rollback/commit.
- `Store.java` — SQL и преобразование результатов в модели JSON.
- `Rules.java`, `RulesTest.java` — бизнес-правила и JUnit.
- `db/migration/V1__schema.sql` — DDL v4 (Flyway управляет BEGIN/COMMIT).
- `static/` — 15 маршрутов UI, общая палитра и адаптивные формы; упрощённые макеты, не pixel-perfect.
- `docs/TEST_PLAN.md` — сценарии ручной и интеграционной проверки.
