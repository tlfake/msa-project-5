# Обоснование выбранных метрик

## Batch-метрики

Для POC используются явные кастомные метрики `batch_*`. Стандартные auto-metrics `spring.batch.*` отключены, чтобы не зависеть от различий в версиях Micrometer/Spring Batch и не получать конфликтующие label sets в Prometheus.

| Метрика | Тип | Зачем нужна |
| :- | :- | :- |
| `batch_job_runs_total{job,status}` | Counter | Показывает количество запусков job по статусам. Нужна для error rate и истории успешности. |
| `batch_job_last_success{job}` | Gauge | Быстрый сигнал: последняя job успешна (`1`) или нет (`0`). Используется для алерта. |
| `batch_job_last_duration_milliseconds{job}` | Gauge | Длительность последнего запуска. Нужна для SLA и алерта на деградацию. |
| `batch_products_processed_total` | Counter | Сколько строк CSV обработал processor. Помогает увидеть неполные выгрузки. |
| `batch_products_enriched_total` | Counter | Сколько товаров обогащено данными программы лояльности. |
| `batch_products_without_loyality_total` | Counter | Сколько товаров не нашли matching-запись в `loyality_data`. Это ранний сигнал проблем со справочниками. |

## Платформенные метрики

| Метрика | Зачем нужна |
| :- | :- |
| `up{job="batch-processing"}` | Проверка, что приложение доступно для Prometheus. |
| `process_cpu_usage` | Контроль CPU во время batch-обработки. |
| `jvm_memory_used_bytes` | Контроль потребления памяти JVM. |
| `hikaricp_connections_*` | Контроль пула подключений к PostgreSQL. |
| `http_server_requests_seconds_*` | Контроль доступности actuator endpoint и web runtime. |

## Почему этих метрик достаточно для POC

Задача POC - показать, что команда видит состояние ETL-компонента и может быстро диагностировать сбой. Для этого нужны:

- бизнесовый результат job: success/failure, длительность, число строк;
- техническое состояние процесса: availability, CPU, память, DB pool;
- связка с логами по времени и событиям `batch_job_finished`, `batch_product_transformed`.

Для production можно добавить:

- размер входного CSV;
- количество skipped/retried records;
- время чтения, обработки и записи по отдельным step;
- lag между загрузкой файла и стартом обработки;
- количество ошибок по типам.
