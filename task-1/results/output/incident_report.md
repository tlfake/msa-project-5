# Incident report

Input file: `/opt/airflow/data/delivery_statuses.csv`

Total rows: 15
Problem deliveries: 2
Problem ratio: 13.33%
Status counts: {'delivered': 11, 'failed': 1, 'in_transit': 2, 'returned': 1}

Fallback action: send delivery anomalies to the marketing analytics queue and ask support to check failed orders.
