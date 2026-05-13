# План конфигурации и имплементации

## 1. Подготовить контракт выгрузки

1. Зафиксировать формат CSV/XLS: обязательные колонки, порядок колонок, кодировка, разделитель, формат чисел и дат.
2. Определить правила кастомизации для B2B-клиентов: персональная цена из `client_prices`, активность клиента, валюта, категория товара, доступность товара.
3. Зафиксировать naming convention файлов: `client-{client_id}-price-list-{yyyy-mm-dd}.csv`.
4. Решить, нужен ли один общий файл, отдельный файл на клиента или оба варианта.

## 2. Подготовить SQL и БД

1. Написать read-only SQL-запрос с join:
   - `products.category_id = categories.id`;
   - `client_prices.product_id = products.id`;
   - `client_prices.client_id = clients.id`.
2. Добавить фильтры: активные товары, активные клиенты, актуальные цены.
3. Проверить план запроса через `EXPLAIN ANALYZE`.
4. Добавить или проверить индексы на `client_prices(client_id, product_id)`, `products(category_id)`, `clients(id)`.
5. Создать read-only пользователя для batch-job или настроить доступ к read replica.

Пример базового запроса:

```sql
SELECT
    c.id AS client_id,
    c.name AS client_name,
    p.sku,
    p.name AS product_name,
    cat.name AS category_name,
    cp.price,
    cp.currency
FROM clients c
JOIN client_prices cp ON cp.client_id = c.id
JOIN products p ON p.id = cp.product_id
JOIN categories cat ON cat.id = p.category_id
WHERE c.is_active = true
  AND p.is_active = true
  AND cp.valid_from <= CURRENT_DATE
  AND (cp.valid_to IS NULL OR cp.valid_to >= CURRENT_DATE)
ORDER BY c.id, cat.name, p.name;
```

## 3. Реализовать контейнер `price-list-exporter`

1. Создать небольшое приложение или скрипт, например на Java/Kotlin, Python или Go.
2. Конфигурацию читать из переменных окружения:
   - `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`;
   - `OUTPUT_BUCKET`, `OUTPUT_PREFIX`;
   - `EXPORT_FORMAT`, `EXPORT_DATE`, `LOG_LEVEL`.
3. Реализовать потоковую запись результата, чтобы не держать весь набор данных в памяти.
4. Для XLS использовать библиотеку с streaming writer, если формат действительно нужен.
5. Писать структурированные JSON-логи: `run_id`, `client_id`, `rows_exported`, `file_name`, `duration_ms`, `status`.
6. Завершать процесс ненулевым exit code при ошибке, чтобы Kubernetes Job корректно перешёл в failed.

## 4. Настроить хранение результатов

1. Создать bucket/container в object storage.
2. Настроить lifecycle policy для устаревших файлов, например хранить ежедневные выгрузки 30-90 дней.
3. Использовать временный префикс для незавершённых файлов: `_tmp/{run_id}/`.
4. После успешной генерации публиковать файлы в стабильный префикс: `price-lists/{yyyy-mm-dd}/`.
5. При необходимости публиковать manifest: `price-lists/latest/manifest.json`.

## 5. Подготовить Kubernetes-конфигурацию

1. Создать `ConfigMap` с несекретными параметрами.
2. Создать `Secret` или подключить cloud Secret Manager через CSI Driver.
3. Создать `ServiceAccount` с минимальными правами на object storage.
4. Создать `CronJob`:
   - `schedule: "0 6 * * *"`;
   - `timeZone: "Europe/Moscow"`, если версия кластера это поддерживает;
   - для кластеров без поддержки `timeZone` использовать `schedule: "0 3 * * *"` для 06:00 MSK;
   - `concurrencyPolicy: Forbid`;
   - `restartPolicy: Never`;
   - `backoffLimit: 2`;
   - `activeDeadlineSeconds: 1800`;
   - `successfulJobsHistoryLimit: 3`;
   - `failedJobsHistoryLimit: 3`;
   - `resources.requests/limits` по CPU и памяти.

## 6. Настроить CI/CD

1. Собирать Docker image при изменении exporter-кода.
2. Прогонять unit-тесты генерации CSV/XLS и интеграционный тест SQL на тестовой БД.
3. Публиковать image в registry.
4. Доставлять manifests через Helm/Kustomize/GitOps.
5. Для production включить immutable image tag, например git SHA.

## 7. Настроить мониторинг и алерты

1. Собирать логи Pod через текущий log collector.
2. Через kube-state-metrics отслеживать статусы CronJob/Job.
3. Настроить алерт, если последний Job завершился `failed`.
4. Настроить алерт, если Job не стартовал после 06:00 или выполняется дольше SLA.
5. Сделать Grafana dashboard: время последнего успешного запуска, длительность, число экспортированных строк, число файлов, размер выгрузки.

## 8. Провести проверку

1. Запустить Job вручную из CronJob в тестовом namespace.
2. Проверить, что файлы созданы и доступны в object storage.
3. Проверить содержимое CSV/XLS на 2-3 клиентах с разными ценовыми правилами.
4. Проверить поведение при ошибке БД или object storage: retry, failed status, алерт.
5. После успешного теста включить расписание в production.
