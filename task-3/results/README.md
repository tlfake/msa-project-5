## Задание 3. Distributed Scheduling с Kubernetes CronJob

В этом POC реализована ежедневная выгрузка одной таблицы `shipments` из PostgreSQL в CSV-файл с помощью Kubernetes CronJob. По условию платформа грузоперевозок уже выбрала K8s CronJob, поэтому решение фокусируется на конфигурации Docker-образа, Kubernetes Job/CronJob и демонстрации запуска в MiniKube.

### Структура

- `app/export_shipments.py` - Python-экспортёр, который читает таблицу `shipments` и пишет CSV.
- `app/requirements.txt` - зависимости приложения.
- `Dockerfile` - конфигурация Docker-образа экспортёра.
- `k8s/00-namespace.yaml` - namespace для POC.
- `k8s/01-postgres-secret.yaml` - секреты подключения к PostgreSQL.
- `k8s/02-postgres-init-configmap.yaml` - init SQL для тестовой таблицы `shipments`.
- `k8s/03-postgres.yaml` - PostgreSQL Deployment и Service.
- `k8s/04-export-pvc.yaml` - PVC для CSV-файлов.
- `k8s/05-exporter-configmap.yaml` - параметры экспортёра.
- `k8s/06-shipments-export-cronjob.yaml` - CronJob с расписанием на 20:00.
- `screenshots/` - скриншоты демонстрации запуска в MiniKube.

### Как работает решение

1. В 20:00 Kubernetes CronJob `shipments-export-cronjob` создаёт Job.
2. Job запускает контейнер `shipments-exporter:task3`.
3. Экспортёр подключается к PostgreSQL через Service `analytics-postgres`.
4. Из таблицы `shipments` выбираются данные за заданную дату.
5. Результат сохраняется в CSV на PVC `analytics-exports-pvc`.
6. При ошибке контейнер завершается с ненулевым кодом, Kubernetes повторяет запуск согласно `backoffLimit`.

Для production вместо PVC обычно используется специализированное хранилище аналитиков: S3, GCS, Azure Blob, HDFS или DWH landing zone. PVC в POC нужен, чтобы результат было легко проверить в MiniKube без внешней облачной зависимости.

### Сборка и запуск в MiniKube

Из директории `task-3/results`:

```bash
minikube start
minikube image build -t shipments-exporter:task3 .
kubectl apply -f k8s/
kubectl -n task3 wait --for=condition=available deployment/analytics-postgres --timeout=120s
kubectl -n task3 create job --from=cronjob/shipments-export-cronjob shipments-export-manual
kubectl -n task3 wait --for=condition=complete job/shipments-export-manual --timeout=120s
```

Проверить результат:

```bash
kubectl -n task3 logs job/shipments-export-manual
kubectl -n task3 get jobs,pods,cronjobs,pvc
kubectl -n task3 exec deploy/analytics-postgres -- bash -lc 'ls -lh /exports && head -n 5 /exports/*.csv'
```

Очистка:

```bash
kubectl delete -f k8s/
```

### Cron-расписание

В манифесте используется:

```yaml
schedule: "0 20 * * *"
timeZone: "Europe/Moscow"
```

Это соответствует ежедневному запуску в 20:00 по московскому времени. Для кластеров без поддержки `timeZone` расписание нужно пересчитать в UTC.

### Демонстрация

Локальная проверка выполнена в MiniKube:

- Docker image `shipments-exporter:task3` собран через `minikube image build`.
- Kubernetes-манифесты прошли `kubectl apply --dry-run=server`.
- CronJob `shipments-export-cronjob` создан с расписанием `0 20 * * *` и timezone `Europe/Moscow`.
- Ручной Job `shipments-export-manual`, созданный из CronJob, завершился со статусом `Complete`.
- В логах Job есть события `export_started` и `export_finished`, выгружено `20` строк.
- На PVC создан файл `/exports/shipments_2026-05-13.csv`.

Скриншоты:

- `screenshots/minikube-cronjob-status.png` - состояние Pod, Job, CronJob и PVC.
- `screenshots/minikube-job-logs.png` - логи ручного Job.
- `screenshots/minikube-exported-csv.png` - созданный CSV-файл и первые строки выгрузки.
