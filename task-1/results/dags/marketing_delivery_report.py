from __future__ import annotations

import csv
import json
from collections import Counter
from datetime import datetime, timedelta
from pathlib import Path

from airflow.decorators import dag, task
from airflow.operators.email import EmailOperator
from airflow.operators.empty import EmptyOperator
from airflow.operators.python import get_current_context
from airflow.utils.email import send_email
from airflow.utils.trigger_rule import TriggerRule

DATA_DIR = Path("/opt/airflow/data")
OUTPUT_DIR = Path("/opt/airflow/output")
DEFAULT_INPUT_FILE = DATA_DIR / "delivery_statuses.csv"
ALERT_RECIPIENTS = ["marketing-team@example.com"]
PROBLEM_STATUSES = {"failed", "cancelled", "returned"}
REQUIRED_COLUMNS = {"order_id", "customer_id", "status", "amount"}


def _send_dag_email(context: dict, state: str) -> None:
    dag_run = context.get("dag_run")
    run_id = dag_run.run_id if dag_run else "unknown"
    subject = f"[Airflow] marketing_delivery_report_poc {state}: {run_id}"
    html_content = f"""
    <h3>DAG marketing_delivery_report_poc finished with state: {state}</h3>
    <p>Run id: {run_id}</p>
    <p>Check Airflow logs for task-level details.</p>
    """
    send_email(to=ALERT_RECIPIENTS, subject=subject, html_content=html_content)


def notify_success(context: dict) -> None:
    _send_dag_email(context, "success")


def notify_failure(context: dict) -> None:
    _send_dag_email(context, "failure")


default_args = {
    "owner": "marketing-data-platform",
    "retries": 2,
    "retry_delay": timedelta(seconds=30),
    "email": ALERT_RECIPIENTS,
    "email_on_failure": True,
    "email_on_retry": True,
}


@dag(
    dag_id="marketing_delivery_report_poc",
    description="POC batch pipeline with CSV input, branching, retry policy and email notifications.",
    default_args=default_args,
    start_date=datetime(2025, 1, 1),
    schedule=None,
    catchup=False,
    tags=["task-1", "batch", "marketing"],
    on_success_callback=notify_success,
    on_failure_callback=notify_failure,
)
def marketing_delivery_report_poc():
    @task(task_id="read_and_analyze_delivery_statuses")
    def read_and_analyze_delivery_statuses() -> dict:
        context = get_current_context()
        dag_run = context.get("dag_run")
        input_file = DEFAULT_INPUT_FILE
        if dag_run and dag_run.conf and dag_run.conf.get("input_file"):
            input_file = Path(dag_run.conf["input_file"])

        if not input_file.exists():
            raise FileNotFoundError(f"Input file does not exist: {input_file}")

        with input_file.open(newline="", encoding="utf-8") as file:
            reader = csv.DictReader(file)
            if not reader.fieldnames:
                raise ValueError("Input CSV does not contain a header row.")

            missed_columns = REQUIRED_COLUMNS.difference(reader.fieldnames)
            if missed_columns:
                raise ValueError(f"Input CSV missed required columns: {sorted(missed_columns)}")

            rows = list(reader)

        if not rows:
            raise ValueError("Input CSV does not contain data rows.")

        status_counter: Counter[str] = Counter()
        total_amount = 0.0

        for line_number, row in enumerate(rows, start=2):
            status = row["status"].strip().lower()
            amount = row["amount"].strip()

            if not status:
                raise ValueError(f"Line {line_number}: status is empty.")

            try:
                amount_value = float(amount)
            except ValueError as exc:
                raise ValueError(f"Line {line_number}: amount must be numeric, got {amount!r}.") from exc

            if amount_value < 0:
                raise ValueError(f"Line {line_number}: amount must not be negative.")

            status_counter[status] += 1
            total_amount += amount_value

        problem_count = sum(status_counter[status] for status in PROBLEM_STATUSES)
        failed_ratio = round(problem_count / len(rows), 4)
        summary = {
            "input_file": str(input_file),
            "total_rows": len(rows),
            "status_counts": dict(sorted(status_counter.items())),
            "problem_count": problem_count,
            "failed_ratio": failed_ratio,
            "total_amount": round(total_amount, 2),
            "needs_incident_report": failed_ratio >= 0.1,
        }

        OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
        summary_path = OUTPUT_DIR / "delivery_summary.json"
        summary_path.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
        return summary

    @task.branch(task_id="choose_report_path")
    def choose_report_path(summary: dict) -> str:
        if summary["needs_incident_report"]:
            return "build_incident_report"
        return "build_standard_marketing_report"

    @task(task_id="build_incident_report")
    def build_incident_report(summary: dict) -> str:
        report_path = OUTPUT_DIR / "incident_report.md"
        report = f"""# Incident report

Input file: `{summary["input_file"]}`

Total rows: {summary["total_rows"]}
Problem deliveries: {summary["problem_count"]}
Problem ratio: {summary["failed_ratio"]:.2%}
Status counts: {summary["status_counts"]}

Fallback action: send delivery anomalies to the marketing analytics queue and ask support to check failed orders.
"""
        report_path.write_text(report, encoding="utf-8")
        return str(report_path)

    @task(task_id="build_standard_marketing_report")
    def build_standard_marketing_report(summary: dict) -> str:
        report_path = OUTPUT_DIR / "marketing_report.md"
        report = f"""# Marketing delivery report

Input file: `{summary["input_file"]}`

Total rows: {summary["total_rows"]}
Total amount: {summary["total_amount"]}
Problem ratio: {summary["failed_ratio"]:.2%}
Status counts: {summary["status_counts"]}

Decision: delivery quality is within the expected threshold, use the standard campaign report.
"""
        report_path.write_text(report, encoding="utf-8")
        return str(report_path)

    join_report_paths = EmptyOperator(
        task_id="join_report_paths",
        trigger_rule=TriggerRule.NONE_FAILED_MIN_ONE_SUCCESS,
    )

    send_success_email = EmailOperator(
        task_id="send_success_email",
        to=ALERT_RECIPIENTS,
        subject="[Airflow] marketing delivery report completed",
        html_content="""
        <h3>Marketing delivery report completed successfully</h3>
        <p>The generated report is available in <code>/opt/airflow/output</code>.</p>
        """,
        trigger_rule=TriggerRule.NONE_FAILED_MIN_ONE_SUCCESS,
    )

    summary = read_and_analyze_delivery_statuses()
    report_path = choose_report_path(summary)
    incident_report = build_incident_report(summary)
    standard_report = build_standard_marketing_report(summary)

    report_path >> [incident_report, standard_report] >> join_report_paths >> send_success_email


marketing_delivery_report_poc()
