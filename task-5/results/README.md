## Задание 5. Мониторинг, оповещение и логирование Spring Batch

В этой директории лежит доработанный Spring Batch POC с локальным observability-стендом:

- Spring Batch приложение публикует метрики через Spring Boot Actuator и Micrometer Prometheus registry.
- Prometheus скрейпит `/actuator/prometheus` и содержит alert rules.
- Grafana автоматически поднимает Prometheus datasource и dashboard.
- Приложение пишет JSON-логи в файл и stdout.
- Filebeat читает JSON-файл приложения и отправляет события в Logstash.
- Logstash пишет события в Elasticsearch.
- Kibana используется для просмотра централизованных логов.

### Артефакты

- [observability-design.md](observability-design.md) - проект мониторинга, логирования и оповещения.
- [metrics.md](metrics.md) - обоснование выбранных метрик.
- [logging-and-alerting.md](logging-and-alerting.md) - обоснование способа отправки логов и алертов.
- [c4-observability-to-be.md](c4-observability-to-be.md) - C4 To Be с observability-компонентами.
- [c4-observability-to-be.png](c4-observability-to-be.png) - PNG-версия диаграммы.
- [docker-compose.yml](docker-compose.yml) - Spring Batch, PostgreSQL, Prometheus, Grafana, Elasticsearch, Logstash, Kibana, Filebeat.
- [prometheus/prometheus.yml](prometheus/prometheus.yml) и [prometheus/alert.rules.yml](prometheus/alert.rules.yml) - scrape и alert rules.
- [grafana/provisioning](grafana/provisioning) - datasource и dashboard.
- [filebeat/filebeat.yml](filebeat/filebeat.yml) и [logstash/pipeline/logstash.conf](logstash/pipeline/logstash.conf) - сбор и отправка логов.
- [screenshots](screenshots) - демонстрация работы.

### Запуск

Из директории `task-5/results`:

```bash
docker compose down -v
docker compose up -d --build
```

Интерфейсы:

- Spring Batch Actuator: http://localhost:18080/actuator/prometheus
- Prometheus: http://localhost:19090
- Grafana: http://localhost:13000, логин/пароль `admin/admin`
- Elasticsearch: http://localhost:19200
- Kibana: http://localhost:15601
- Logstash beats input: `localhost:15044`

Чтобы Kibana Discover сразу показывал индекс логов, после старта стека можно создать data view:

```bash
curl -X POST http://localhost:15601/api/saved_objects/index-pattern/batch-processing \
  -H 'kbn-xsrf: true' \
  -H 'Content-Type: application/json' \
  -d '{"attributes":{"title":"batch-processing-*","timeFieldName":"@timestamp"}}'
```

Проверки:

```bash
curl -s http://localhost:18080/actuator/prometheus | grep batch_
curl -g -s 'http://localhost:19090/api/v1/query?query=batch_job_last_success{job="importProductJob"}'
curl -s "http://localhost:19200/batch-processing-*/_search?size=3"
```

### Скриншоты проверки

- [docker-compose-services.png](screenshots/docker-compose-services.png) - все сервисы observability-стека запущены.
- [prometheus-batch-metrics.png](screenshots/prometheus-batch-metrics.png) - кастомные Spring Batch метрики в Actuator.
- [prometheus-alert-rules.png](screenshots/prometheus-alert-rules.png) - Prometheus query и alert rules.
- [grafana-dashboard.png](screenshots/grafana-dashboard.png) - dashboard `Spring Batch Observability`.
- [elasticsearch-indexed-logs.png](screenshots/elasticsearch-indexed-logs.png) - индекс и документы логов в Elasticsearch.
- [kibana-discover-logs.png](screenshots/kibana-discover-logs.png) - просмотр логов в Kibana Discover.

Остановить:

```bash
docker compose down
```

Полный сброс:

```bash
docker compose down -v
```
