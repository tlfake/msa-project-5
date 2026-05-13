FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

WORKDIR /app

COPY app/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY app/export_shipments.py .

RUN useradd --create-home --uid 10001 exporter
USER exporter

ENTRYPOINT ["python", "/app/export_shipments.py"]
