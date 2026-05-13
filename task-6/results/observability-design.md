# Проект мониторинга, логирования и оповещения

## Цели

Для Spring Batch-компонента важно быстро отвечать на три вопроса:

1. Выполнилась ли последняя ETL job успешно?
2. Сколько длилась обработка и не вышла ли она за SLA?
3. Где искать причину ошибки, если job упала или обработала меньше данных, чем ожидалось?

## Решение

Выбран стек:

- Spring Boot Actuator + Micrometer Prometheus registry для публикации метрик приложения.
- Prometheus для сбора метрик и первичных alert rules.
- Grafana для dashboard и визуального анализа.
- JSON logs через Logback Logstash Encoder.
- Filebeat для доставки логов из файла приложения.
- Logstash для нормализации потока логов и записи в Elasticsearch.
- Elasticsearch + Kibana для централизованного поиска по логам.

## Поток метрик

Spring Batch приложение после старта выполняет `importProductJob` и остаётся запущенным как web-приложение. Это нужно для локального POC, чтобы Prometheus успел скрейпить `/actuator/prometheus`.

Prometheus каждые 5 секунд читает:

- стандартные JVM/HTTP/process метрики;
- кастомные batch-метрики `batch_*`.

В scrape config включён `honor_labels: true`, чтобы label `job="importProductJob"` из batch-метрик не переименовывался Prometheus в `exported_job`. Это делает PromQL для dashboard и alert rules прямым и читаемым.

Grafana использует Prometheus datasource и автоматически загружает dashboard `Spring Batch Observability`.

## Поток логов

Приложение пишет JSON-логи:

- в stdout для обычного Docker Compose просмотра;
- в `/var/log/batch-processing/application.log` для Filebeat.

Filebeat читает `logs/app/*.log`, парсит JSON и отправляет события в Logstash. Logstash добавляет поля `observability_stack=task6` и `tracing_demo=task6`, затем пишет документы в индекс `batch-processing-tracing-YYYY.MM.DD`.

В Kibana для просмотра логов используется data view `batch-processing-tracing-*` с time field `@timestamp`.

## Оповещения

В Prometheus настроены alert rules:

- `BatchProcessingApplicationDown` - Prometheus не может скрейпить приложение.
- `SpringBatchJobFailed` - последний запуск `importProductJob` неуспешен.
- `SpringBatchJobSlow` - длительность последнего запуска больше 5 минут.

В production эти правила нужно подключить к Alertmanager или Grafana contact points: Slack, Email, PagerDuty или Teams.

## Облачное развёртывание

В Kubernetes схема переносится без смены подхода:

- Spring Batch запускается как Job/CronJob или worker Deployment.
- Prometheus работает через ServiceMonitor/PodMonitor.
- Grafana dashboard и alert rules поставляются через ConfigMap/GitOps.
- Логи пишутся в stdout, Filebeat/Fluent Bit/Vector собирает их с node-level runtime.
- Elasticsearch можно заменить на managed OpenSearch/Elastic Cloud/Cloud Logging, если это стандарт компании.
