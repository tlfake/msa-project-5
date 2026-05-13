# C4 To Be: мониторинг, логирование и оповещение

PNG-версия диаграммы: [c4-observability-to-be.png](c4-observability-to-be.png).

```mermaid
flowchart LR
  ops["<b>Инженер / SRE</b><br/>&lt;&lt;Person&gt;&gt;<br/>Смотрит dashboard, алерты и логи"]

  subgraph app["Batch Processing Runtime"]
    batch["<b>Spring Batch App</b><br/>&lt;&lt;Java / Spring Boot&gt;&gt;<br/>API-triggered ETL job + tracing + JSON logs"]
    postgres[("<b>PostgreSQL</b><br/>&lt;&lt;Database&gt;&gt;<br/>products, loyality_data, BATCH_*")]
  end

  subgraph metrics["Metrics & Alerts"]
    prometheus["<b>Prometheus</b><br/>&lt;&lt;Metrics Store&gt;&gt;<br/>Scrape /actuator/prometheus"]
    grafana["<b>Grafana</b><br/>&lt;&lt;Dashboard&gt;&gt;<br/>Spring Batch Observability"]
    alertRules["<b>Prometheus Alert Rules</b><br/>&lt;&lt;Alerting&gt;&gt;<br/>down, failed, slow"]
  end

  subgraph logs["Centralized Logging"]
    filebeat["<b>Filebeat</b><br/>&lt;&lt;Log Shipper&gt;&gt;<br/>Reads JSON log file"]
    logstash["<b>Logstash</b><br/>&lt;&lt;Pipeline&gt;&gt;<br/>Adds fields, routes events"]
    elastic[("<b>Elasticsearch</b><br/>&lt;&lt;Log Store&gt;&gt;<br/>batch-processing-tracing-*")]
    kibana["<b>Kibana</b><br/>&lt;&lt;Log UI&gt;&gt;<br/>Search logs by traceId"]
  end

  batch -->|"JDBC"| postgres
  prometheus -->|"scrape metrics"| batch
  prometheus -->|"evaluates"| alertRules
  grafana -->|"queries"| prometheus
  batch -->|"writes JSON logs"| filebeat
  filebeat -->|"beats"| logstash
  logstash -->|"index events"| elastic
  kibana -->|"queries"| elastic
  ops -->|"views metrics"| grafana
  ops -->|"views alerts"| prometheus
  ops -->|"searches logs"| kibana

  classDef person fill:#084c8d,color:#fff,stroke:#04345f,stroke-width:1px
  classDef appNode fill:#1673c6,color:#fff,stroke:#0f4f88,stroke-width:1px
  classDef store fill:#0f71b8,color:#fff,stroke:#0b4f80,stroke-width:1px

  class ops person
  class batch,filebeat,logstash,kibana,grafana,prometheus,alertRules appNode
  class postgres,elastic store
```
