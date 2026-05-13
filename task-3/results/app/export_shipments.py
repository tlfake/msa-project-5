from __future__ import annotations

import csv
import json
import os
import sys
from datetime import date
from pathlib import Path

import psycopg


def getenv(name: str, default: str | None = None) -> str:
    value = os.getenv(name, default)
    if value is None or value == "":
        raise ValueError(f"Environment variable {name} is required.")
    return value


def log(event: str, **fields: object) -> None:
    payload = {"event": event, **fields}
    print(json.dumps(payload, ensure_ascii=False), flush=True)


def export_shipments() -> Path:
    export_date = os.getenv("EXPORT_DATE", date.today().isoformat())
    output_dir = Path(getenv("OUTPUT_DIR", "/exports"))
    output_dir.mkdir(parents=True, exist_ok=True)

    output_file = output_dir / f"shipments_{export_date}.csv"
    tmp_file = output_file.with_suffix(".csv.tmp")

    conninfo = {
        "host": getenv("DB_HOST"),
        "port": int(getenv("DB_PORT", "5432")),
        "dbname": getenv("DB_NAME"),
        "user": getenv("DB_USER"),
        "password": getenv("DB_PASSWORD"),
        "connect_timeout": 10,
    }

    query = """
        SELECT
            id,
            shipment_date,
            origin_city,
            destination_city,
            driver_id,
            vehicle_id,
            client_id,
            status,
            weight_kg,
            revenue
        FROM shipments
        WHERE shipment_date = %(export_date)s
        ORDER BY id
    """

    log("export_started", export_date=export_date, output_file=str(output_file))

    row_count = 0
    with psycopg.connect(**conninfo) as conn:
        with conn.cursor(name="shipments_export_cursor") as cur:
            cur.execute(query, {"export_date": export_date})
            with tmp_file.open("w", newline="", encoding="utf-8") as file:
                writer = csv.writer(file)
                writer.writerow([column.name for column in cur.description])
                for row in cur:
                    writer.writerow(row)
                    row_count += 1

    tmp_file.replace(output_file)
    log("export_finished", export_date=export_date, row_count=row_count, output_file=str(output_file))
    return output_file


if __name__ == "__main__":
    try:
        export_shipments()
    except Exception as exc:
        log("export_failed", error=str(exc))
        sys.exit(1)
