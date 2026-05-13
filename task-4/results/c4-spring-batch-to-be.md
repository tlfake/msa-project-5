# C4 To Be: Spring Batch ETL

PNG-версия диаграммы: [c4-spring-batch-to-be.png](c4-spring-batch-to-be.png).

```mermaid
flowchart LR
  warehouse["<b>Сотрудник склада</b><br/>&lt;&lt;Person&gt;&gt;<br/>Загружает CSV-отчёт через ERP"]
  analyst["<b>Аналитик / операционная команда</b><br/>&lt;&lt;Person&gt;&gt;<br/>Контролирует обработку и использует результат"]

  subgraph cloud["Cloud / Kubernetes"]
    erp["<b>ERP / Monolith API</b><br/>&lt;&lt;System&gt;&gt;<br/>Принимает файл и сохраняет metadata"]
    storage[("<b>Файловое хранилище</b><br/>&lt;&lt;GCS/S3&gt;&gt;<br/>CSV-файлы отчётов")]
    batch["<b>Spring Batch ETL</b><br/>&lt;&lt;Container: Java/Spring Batch&gt;&gt;<br/>Reader -> Processor -> Writer"]
    db[("<b>PostgreSQL</b><br/>&lt;&lt;Database&gt;&gt;<br/>loyality_data, products, batch metadata")]
    monitoring["<b>Monitoring & Logs</b><br/>&lt;&lt;System&gt;&gt;<br/>Логи job, метрики, алерты"]
  end

  warehouse -->|"загружает CSV"| erp
  erp -->|"кладёт файл"| storage
  erp -.->|"запускает job / событие"| batch
  batch -->|"читает product-data.csv"| storage
  batch -->|"lookup loyality_data"| db
  batch -->|"upsert products"| db
  batch -->|"logs / metrics"| monitoring
  analyst -->|"смотрит статус"| monitoring
  analyst -->|"читает products"| db

  classDef person fill:#084c8d,color:#fff,stroke:#04345f,stroke-width:1px
  classDef system fill:#1673c6,color:#fff,stroke:#0f4f88,stroke-width:1px
  classDef database fill:#0f71b8,color:#fff,stroke:#0b4f80,stroke-width:1px
  classDef storage fill:#666,color:#fff,stroke:#444,stroke-width:1px

  class warehouse,analyst person
  class erp,batch,monitoring system
  class db database
  class storage storage
```

## Описание

В To Be-архитектуре Spring Batch выделяется в отдельный ETL-контейнер. ERP/монолит остаётся точкой загрузки CSV и может запускать batch job по событию загрузки файла или через scheduler. Batch-компонент читает файл из хранилища, обогащает данные справочниками из PostgreSQL и пишет результат в целевую таблицу.

Для production-версии рекомендуется:

- запускать Spring Batch как Kubernetes Job/CronJob или Cloud Run Job;
- хранить входные файлы в GCS/S3, а не в локальной файловой системе;
- выносить DB credentials в Secret Manager;
- включить Micrometer/Actuator и отправлять метрики в Prometheus;
- настроить алерты по `FAILED` job и превышению SLA;
- добавить skip/retry policy для невалидных строк CSV и временных ошибок БД.
