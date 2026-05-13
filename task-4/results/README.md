## Задание 4. ETL с использованием Spring Batch

В этой директории лежит самодостаточный POC Spring Batch-приложения для ETL-операции:

- чтение товаров из `src/main/resources/product-data.csv`;
- enrichment данных через таблицу PostgreSQL `loyality_data`;
- запись результата в таблицу PostgreSQL `products`;
- запуск приложения и БД через Docker Compose.

### Артефакты

- [ADR.md](ADR.md) - ADR с анализом проблемы, решением и альтернативами.
- [c4-spring-batch-to-be.md](c4-spring-batch-to-be.md) - C4 To Be и описание архитектуры.
- [c4-spring-batch-to-be.mmd](c4-spring-batch-to-be.mmd) - Mermaid-источник диаграммы.
- [c4-spring-batch-to-be.png](c4-spring-batch-to-be.png) - PNG-версия диаграммы.
- [Dockerfile](Dockerfile) - multi-stage сборка Spring Boot jar внутри Docker.
- [docker-compose.yml](docker-compose.yml) - PostgreSQL и Spring Batch-приложение.
- [src/main/resources/schema-all.sql](src/main/resources/schema-all.sql) - схема `products`, `loyality_data` и загрузка loyalty CSV.
- [screenshots](screenshots) - демонстрация логов приложения, сервисов Compose и результата в PostgreSQL.

### Запуск

Из директории `task-4/results`:

```bash
docker compose down -v
docker compose up --build
```

Compose сам:

1. поднимает PostgreSQL;
2. создаёт таблицы из `schema-all.sql`;
3. загружает `loyality_data.csv` в таблицу `loyality_data`;
4. собирает и запускает Spring Batch-приложение;
5. выполняет job `importProductJob`.

После завершения приложения можно проверить данные:

```bash
docker compose exec -T postgresdb psql -U postgres -d productsdb \
  -c "SELECT productId, productSku, productName, productAmount, productData FROM products ORDER BY productId;"
```

Остановить окружение:

```bash
docker compose down
```

Полный сброс БД:

```bash
docker compose down -v
```

### Проверенный результат

Локальная проверка выполнена через `docker compose up --build`.

- Docker image `batch-processing` собрался успешно.
- PostgreSQL инициализировал `products` и `loyality_data`.
- Spring Batch job `importProductJob` завершился со статусом `COMPLETED`.
- В таблице `products` создано 5 строк.
- Для SKU `20001`, `30001`, `50001`, `60001` поле `productData` обновлено по `loyality_data`.
- Скриншоты:
  - `screenshots/spring-batch-job-logs.png`;
  - `screenshots/postgres-products-table.png`;
  - `screenshots/docker-compose-services.png`.
