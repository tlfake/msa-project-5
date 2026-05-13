# Обоснование трейсинга

## Выбранное решение

Для POC выбран Spring Boot Actuator + Micrometer Tracing с Brave bridge.

Причины:

- это стандартный путь для Spring Boot 3-приложений;
- HTTP request автоматически получает trace/span context;
- входящий W3C `traceparent` от клиента продолжается на стороне сервера;
- trace-контекст попадает в SLF4J MDC и затем в JSON-логи через Logback Logstash Encoder;
- решение переносится в Kubernetes и может быть расширено до Tempo, Zipkin или Jaeger без переписывания бизнес-кода.

## Как проходит запрос

1. Клиент `trigger_batch_job.py` создаёт `trace_id`, `span_id` и заголовок `traceparent`.
2. Клиент вызывает `POST /api/batch/import-products`.
3. Micrometer Tracing продолжает trace и создаёт server span.
4. `RequestTracingMdcFilter` добавляет в MDC `method=POST` и `uri=/api/batch/import-products`.
5. `BatchJobController` синхронно запускает `importProductJob`.
6. Логи controller, Spring Batch step, processor и listener пишутся с одним `traceId`.
7. Filebeat отправляет JSON-логи в Logstash.
8. Logstash добавляет `observability_stack=task6` и пишет события в Elasticsearch.
9. В Kibana Discover можно отфильтровать все события одного запуска по `traceId`.

## Почему job запускается синхронно

Для демонстрации трейсинга важно, чтобы логи запуска job остались в контексте HTTP-запроса. Поэтому POC запускает Spring Batch job синхронно из endpoint. В production можно запускать job асинхронно, но тогда trace context нужно явно передавать в очередь, scheduler или executor.

## Какие поля искать в ELK

- `traceId` - общий идентификатор всей цепочки вызова.
- `spanId` - идентификатор конкретного участка обработки.
- `uri` - HTTP endpoint, который запустил ETL job.
- `method` - HTTP method.
- `message` - бизнесовое событие: `batch_job_launch_requested`, `batch_product_transformed`, `batch_job_finished`.
