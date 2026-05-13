# C4 Context To Be

PNG-версия диаграммы: [c4-context-to-be.png](c4-context-to-be.png).

```mermaid
flowchart LR
  b2b["<b>B2B-клиент</b><br/>&lt;&lt;Person&gt;&gt;<br/>Получает актуальный CSV/XLS прайс-лист"]
  ops["<b>Операционная команда</b><br/>&lt;&lt;Person&gt;&gt;<br/>Контролирует успешность ежедневной выгрузки"]

  subgraph cloud["Cloud Kubernetes Cluster"]
    direction TB
    portal["<b>B2B Portal / Price API</b><br/>&lt;&lt;System&gt;&gt;<br/>Отдаёт клиентам ссылки на актуальные прайс-листы"]
    db[("<b>БД прайс-листов</b><br/>&lt;&lt;SystemDb: PostgreSQL&gt;&gt;<br/>products, categories, clients, client_prices")]
    exporter["<b>price-list-exporter</b><br/>&lt;&lt;System: Kubernetes CronJob&gt;&gt;<br/>В 06:00 создаёт Job, читает данные и формирует файлы"]
    monitoring["<b>Logging & Monitoring</b><br/>&lt;&lt;System&gt;&gt;<br/>Логи, метрики, алерты по результатам Job"]
  end

  storage[("<b>Object Storage</b><br/>&lt;&lt;External System&gt;&gt;<br/>S3 / GCS / Azure Blob<br/>Хранит готовые CSV/XLS файлы")]
  secrets["<b>Secret Manager</b><br/>&lt;&lt;External System&gt;&gt;<br/>Хранит параметры подключения и ключи"]

  b2b -->|"скачивает<br/>HTTPS"| portal
  portal -->|"manifest / ссылки"| storage
  exporter -->|"read-only SQL"| db
  exporter -->|"upload CSV/XLS"| storage
  secrets -->|"secrets"| exporter
  exporter -->|"logs / metrics"| monitoring
  ops -.-> monitoring

  classDef person fill:#084c8d,color:#fff,stroke:#04345f,stroke-width:1px
  classDef system fill:#1673c6,color:#fff,stroke:#0f4f88,stroke-width:1px
  classDef database fill:#0f71b8,color:#fff,stroke:#0b4f80,stroke-width:1px
  classDef external fill:#777,color:#fff,stroke:#555,stroke-width:1px

  class b2b,ops person
  class portal,exporter,monitoring system
  class db database
  class storage,secrets external
```

## Как работает решение

1. В 06:00 Kubernetes CronJob создаёт одноразовый Job `price-list-exporter`.
2. Pod получает настройки через ConfigMap и секреты через Kubernetes Secret или облачный Secret Manager.
3. Exporter подключается к PostgreSQL read-only пользователем. Желательно читать с read replica, чтобы ежедневная выгрузка не мешала основному OLTP-трафику.
4. Exporter выполняет SQL-запрос с join по `products`, `categories`, `clients`, `client_prices`.
5. Для каждого активного B2B-клиента формируется кастомный CSV или XLS-файл. Имя файла включает дату, например `client-42-price-list-2026-05-13.csv`.
6. Готовые файлы загружаются в объектное хранилище. Если нужно отдавать их через существующий B2B Portal / Price API, exporter дополнительно обновляет metadata-запись или manifest с актуальными ссылками.
7. Сервис портала показывает клиенту последнюю успешную выгрузку или отдаёт pre-signed ссылку на файл из object storage.
8. Все логи пишутся в stdout в JSON-формате, Kubernetes фиксирует статус Job, мониторинг строит алерт при неуспешном завершении или превышении времени выполнения.

## Ключевые архитектурные решения

- Использовать `CronJob`, а не постоянно работающий сервис: процесс нужен только один раз в сутки.
- Настроить `concurrencyPolicy: Forbid`, чтобы новый запуск не стартовал, если предыдущий ещё не завершился.
- Настроить `backoffLimit`, `activeDeadlineSeconds`, `successfulJobsHistoryLimit` и `failedJobsHistoryLimit`.
- Держать SQL-запрос максимально простым и предсказуемым, добавить индексы по join/filter полям.
- Писать файлы сначала во временный путь, а затем атомарно публиковать итоговый manifest, чтобы клиенты не увидели частично созданный набор файлов.
- Для 5 000-10 000 строк достаточно одного Pod. При росте можно добавить шардинг по диапазонам клиентов или параллельную генерацию внутри контейнера.
