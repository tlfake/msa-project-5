# Обоснование логирования и оповещений

## Логирование

Выбран подход: JSON-логи приложения + Filebeat + Logstash + Elasticsearch.

Причины:

- JSON-формат проще парсить и фильтровать в Kibana.
- Filebeat лёгкий и стандартный агент для доставки файловых логов в Elastic stack.
- Logstash позволяет централизованно добавить поля, нормализовать события и менять routing без изменения приложения.
- Elasticsearch/Kibana дают быстрый поиск по `service`, `level`, `logger`, `message`, `observability_stack`.

В локальном POC приложение пишет логи в `/var/log/batch-processing/application.log`, который примонтирован в Filebeat. В Kubernetes production-версии предпочтительнее писать только в stdout, а Filebeat/Fluent Bit собирать логи с node/container runtime.

В Logback JSON-encoder не сериализует произвольные неструктурированные аргументы сторонних логгеров. Это защищает поток логов от циклических объектов вроде JDBC connection metadata; полезная информация остаётся в `message`, `logger`, `level`, `thread`, `service` и MDC/structured fields.

Ключевые события:

- `batch_product_transformed` - transformation одной записи.
- `batch_job_finished` - итог job: `jobName`, `status`, `durationMillis`, `productsLoaded`.
- стандартные Spring Batch события запуска job и step.

## Оповещения

Для POC выбраны Prometheus alert rules, потому что:

- правила версионируются рядом с compose-конфигурацией;
- Prometheus уже является источником метрик;
- алерты легко перенести в Kubernetes через PrometheusRule.

Настроены правила:

| Alert | Условие | Severity | Действие |
| :- | :- | :- | :- |
| `BatchProcessingApplicationDown` | `up{job="batch-processing"} == 0` больше 30 секунд | critical | Проверить контейнер приложения и actuator endpoint. |
| `SpringBatchJobFailed` | `batch_job_last_success{job="importProductJob"} == 0` больше 30 секунд | critical | Смотреть логи `batch_job_finished` и stack trace в Kibana. |
| `SpringBatchJobSlow` | `batch_job_last_duration_milliseconds{job="importProductJob"} > 300000` больше 30 секунд | warning | Проверить БД, размер файла, индексы и нагрузку JVM. |

В production эти правила нужно связать с Alertmanager или Grafana Alerting contact points. Для TradeWare подойдут Slack/Teams для warning и PagerDuty/email для critical.
