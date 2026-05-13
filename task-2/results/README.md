## Задание 2. Дизайн модуля пакетной обработки данных

Для ежедневной генерации CSV/XLS-прайс-листов выбрано решение на базе Kubernetes CronJob. В задаче небольшой объём данных, запуск строго раз в день, сложной трансформации нет, а инфраструктура уже построена вокруг облачных микросервисов. Поэтому отдельный контейнерный batch-процесс в Kubernetes проще, дешевле и ближе к текущей архитектуре, чем Airflow, Spark или полноценное Spring Batch-приложение.

Артефакты:

- [technology-comparison.md](technology-comparison.md) - сравнительная таблица Spring Batch, Apache Airflow, K8s CronJob и Spark с выводом.
- [c4-context-to-be.md](c4-context-to-be.md) - C4 Context To Be и описание работы решения.
- [c4-context-to-be.mmd](c4-context-to-be.mmd) - Mermaid-источник диаграммы.
- [c4-context-to-be.png](c4-context-to-be.png) - отрендеренная PNG-версия диаграммы.
- [implementation-plan.md](implementation-plan.md) - верхнеуровневый план конфигурации и имплементации.

Кратко: в 06:00 по бизнес-таймзоне Kubernetes CronJob создаёт Job с контейнером `price-list-exporter`. Контейнер читает `products`, `categories`, `clients`, `client_prices` из PostgreSQL с read-only учётной записью, формирует кастомные файлы для B2B-клиентов, сохраняет их в объектное хранилище и пишет структурированные логи/метрики для мониторинга.
