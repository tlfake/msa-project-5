## Задание 1. Выбор решения для пакетной обработки данных

Для POC выбрано решение на базе Apache Airflow. Airflow подходит для задачи маркетингового отдела, потому что он описывает обработку данных как DAG, поддерживает ветвление, retry-политики, callback-уведомления, ручные и событийные запуски, а также имеет готовые provider-пакеты для популярных хранилищ и вычислительных движков.

В этой директории находится локально разворачиваемый пример:

- `docker-compose.yml` - Airflow, PostgreSQL для metadata DB и Mailpit для проверки email-уведомлений.
- `dags/marketing_delivery_report.py` - DAG пакетной обработки.
- `data/delivery_statuses.csv` - корректный CSV-источник для успешного запуска.
- `data/delivery_statuses_invalid.csv` - некорректный CSV-источник для проверки retry и failure email.
- `output/` - директория, куда DAG пишет результаты обработки.

### Почему Airflow

| Требование | Как закрывается в Airflow |
| :- | :- |
| Гибкий пайплайн | DAG описывает зависимости между шагами, порядок выполнения, расписание, ручные запуски и параметры запуска. |
| Ветвление и условия | `@task.branch`, `BranchPythonOperator`, trigger rules и условные задачи позволяют выбирать разные ветки обработки. |
| Retry и fallback | Retry задаётся на уровне DAG или задачи через `retries` и `retry_delay`. Fallback реализуется отдельной веткой DAG, trigger rules и callback-логикой. |
| Email-уведомления | Есть встроенная отправка email через SMTP, `EmailOperator`, `email_on_failure`, `email_on_retry`, `on_success_callback`, `on_failure_callback`. |
| Мониторинг | Airflow UI показывает состояние DAG, граф задач, логи, историю запусков и длительность шагов. Метрики можно отправлять в StatsD, Prometheus или облачный мониторинг. |
| Объём около 1 млн строк | Airflow выступает оркестратором: тяжёлую обработку можно вынести в Spark, BigQuery, Redshift или Kubernetes Job, не перегружая scheduler. |
| Облачная применимость | Можно использовать managed Airflow, например Cloud Composer в GCP, MWAA в AWS, Astronomer или развёртывание в Kubernetes. |

### Интеграции

Для Airflow есть готовые provider-пакеты, которые ускоряют разработку:

- BigQuery: `apache-airflow-providers-google`, операторы `BigQueryInsertJobOperator`, `GCSToBigQueryOperator`, хуки BigQuery и GCS.
- Redshift: `apache-airflow-providers-amazon`, `RedshiftSQLHook`, `RedshiftDataOperator`, `S3ToRedshiftOperator`.
- Kafka: `apache-airflow-providers-apache-kafka`, операторы и сенсоры для получения и публикации сообщений.
- Spark: `apache-airflow-providers-apache-spark`, `SparkSubmitOperator`, интеграция со Spark Standalone, YARN, Kubernetes и Dataproc через Google provider.
- Внешние API: `HttpOperator`, `SimpleHttpOperator`, хуки HTTP, Python-задачи с сервисными клиентами.

Airflow может запускаться по расписанию, вручную, через REST API, от sensor-задач и через dataset/event scheduling. Для облачного развёртывания в текущем контексте TradeWare логично начать с GCP Cloud Composer: DAG-файлы хранить в GCS, metadata DB держать в managed PostgreSQL, секреты вынести в Secret Manager, логи отправлять в Cloud Logging, а тяжёлые вычисления запускать в BigQuery, Dataproc/Spark или GKE.

### Что делает POC

DAG `marketing_delivery_report_poc` выполняет простой сценарий пакетной обработки:

1. Читает CSV-файл со статусами доставок из `/opt/airflow/data`.
2. Валидирует обязательные поля и числовые значения.
3. Считает количество доставок, долю проблемных статусов и сумму заказов.
4. Делает ветвление:
   - если доля проблемных доставок больше или равна 10%, строит расширенный incident-report;
   - иначе строит стандартный маркетинговый отчёт.
5. Пишет результат в `/opt/airflow/output`.
6. Отправляет email об успешном завершении через Mailpit.
7. При ошибке задачи применяет retry-политику и отправляет failure email через callback.

### Локальный запуск

Из директории `task-1/results`:

```bash
echo "AIRFLOW_UID=$(id -u)" > .env
docker compose up airflow-init
docker compose up -d
```

После запуска доступны интерфейсы:

- Airflow UI: http://localhost:8080
- логин: `airflow`
- пароль: `airflow`
- Mailpit: http://localhost:8025

Остановить локальное окружение:

```bash
docker compose down
```

В Airflow нужно открыть DAG `marketing_delivery_report_poc`, включить его и нажать Trigger DAG. После успешного запуска отчёт появится в `output/`, а письмо будет видно в Mailpit.

Для проверки неуспешного завершения запустите DAG с конфигурацией:

```json
{
  "input_file": "/opt/airflow/data/delivery_statuses_invalid.csv"
}
```

Задача чтения CSV выполнит retry и завершится ошибкой, после чего Airflow отправит failure email в Mailpit.

### Демонстрация

Скриншоты локального запуска приложены в `screenshots/`:

- `screenshots/airflow-dag-graph.png` - граф пайплайна с ветвлением.
- `screenshots/airflow-success-run.png` - история запусков DAG в Airflow Grid.
- `screenshots/mailpit-success-email.png` - письмо об успешном завершении.
- `screenshots/mailpit-failure-email.png` - письмо об ошибке после запуска с `delivery_statuses_invalid.csv`.

Проверенный локальный запуск:

- success run: `manual_success_1778672214`, состояние `success`;
- failure run: `manual_failure_1778672403`, состояние `failed` после трёх попыток;
- Mailpit получил success, retry и failure email;
- сгенерированные файлы результата: `output/delivery_summary.json`, `output/incident_report.md`.
