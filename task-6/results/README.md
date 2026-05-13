## Задание 6. Трейсинг запуска Spring Batch через API

В этой директории лежит доработанный Spring Batch POC из предыдущего задания:

- ETL job больше не запускается при старте приложения.
- Job запускается HTTP endpoint: `POST /api/batch/import-products`.
- Клиент [client/trigger_batch_job.py](client/trigger_batch_job.py) вызывает endpoint и передаёт W3C `traceparent`.
- Spring Boot + Micrometer Tracing продолжают входящий trace.
- JSON-логи приложения содержат `traceId`, `spanId`, `method`, `uri`.
- Filebeat, Logstash, Elasticsearch и Kibana показывают централизованные логи по traceId.

### Что изменилось в приложении

- [BatchJobController.java](src/main/java/com/example/batchprocessing/BatchJobController.java) - API запуска `importProductJob`.
- [RequestTracingMdcFilter.java](src/main/java/com/example/batchprocessing/RequestTracingMdcFilter.java) - кладёт `method` и `uri` в MDC на время HTTP-запроса.
- [BatchJobLaunchResponse.java](src/main/java/com/example/batchprocessing/BatchJobLaunchResponse.java) - ответ API с `traceId` и `spanId`.
- [application.properties](src/main/resources/application.properties) - отключён автозапуск Spring Batch и включён tracing.
- [logback-spring.xml](src/main/resources/logback-spring.xml) - JSON-логи включают MDC-поля.
- [logstash.conf](logstash/pipeline/logstash.conf) - события пишутся в индекс `batch-processing-tracing-YYYY.MM.dd`.

### Запуск

Из директории `task-6/results`:

```bash
docker compose down -v
docker compose up -d --build
```

Дождаться health приложения:

```bash
curl -fsS http://localhost:18080/actuator/health
```

Запустить batch job через клиента:

```bash
python3 client/trigger_batch_job.py
```

Клиент печатает `trace_id`, отправленный `traceparent`, и ответ API. В ответе сервера тот же `traceId`, но новый server `spanId`.

### Проверки

Проверить JSON-логи приложения:

```bash
docker compose logs --no-color app | grep batch_job_launch_requested
docker compose logs --no-color app | grep batch_job_finished
```

Проверить индекс в Elasticsearch:

```bash
curl -s http://localhost:19200/_cat/indices/batch-processing-tracing-*?v
TRACE_ID=... # trace_id из вывода клиента
curl -g -s "http://localhost:19200/batch-processing-tracing-*/_search?q=traceId:${TRACE_ID}&size=5"
```

Создать Kibana data view для Discover:

```bash
curl -X POST http://localhost:15601/api/saved_objects/index-pattern/batch-processing-tracing \
  -H 'kbn-xsrf: true' \
  -H 'Content-Type: application/json' \
  -d '{"attributes":{"title":"batch-processing-tracing-*","timeFieldName":"@timestamp"}}'
```

Открыть Kibana: http://localhost:15601/app/discover

### Скриншоты проверки

- [docker-compose-services.png](screenshots/docker-compose-services.png) - все сервисы стека запущены.
- [client-trigger-response.png](screenshots/client-trigger-response.png) - клиент вызвал API с `traceparent`.
- [spring-trace-json-logs.png](screenshots/spring-trace-json-logs.png) - JSON-логи приложения с `traceId`, `spanId`, `uri`.
- [elasticsearch-trace-query.png](screenshots/elasticsearch-trace-query.png) - поиск событий в Elasticsearch по `traceId`.
- [kibana-trace-logs.png](screenshots/kibana-trace-logs.png) - отображение trace-логов в Kibana Discover.

### Остановка

```bash
docker compose down -v
```
