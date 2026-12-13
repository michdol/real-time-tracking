# Redpanda Monitoring Setup (Prometheus + Grafana)

## 1. Create Directory Structure

```bash
mkdir -p monitoring/grafana/provisioning/datasources monitoring/grafana/provisioning/dashboards
```

## 2. Configure Prometheus (`monitoring/prometheus.yml`)

```yaml
global:
  scrape_interval: 15s

scrape_configs:
  - job_name: redpanda
    metrics_path: /public_metrics
    static_configs:
      - targets:
          - redpanda-0:9644
```

## 3. Configure Grafana Provisioning

**`monitoring/grafana/provisioning/datasources/datasource.yml`**

```yaml
apiVersion: 1
datasources:
  - name: prometheus
    type: prometheus
    access: proxy
    url: http://prometheus:9090
    isDefault: true
```

**`monitoring/grafana/provisioning/dashboards/dashboard.yml`**

```yaml
apiVersion: 1
providers:
  - name: Redpanda
    type: file
    options:
      path: /etc/grafana/provisioning/dashboards
```

## 4. Generate & Place the Redpanda Dashboard

```bash
docker exec redpanda-0 rpk generate grafana-dashboard --datasource prometheus > monitoring/grafana/provisioning/dashboards/redpanda.json

docker exec redpanda-0 cat /var/lib/redpanda/data/redpanda.json > monitoring/grafana/provisioning/dashboards/redpanda.json
```

## 5. Add Services to `docker-compose.yml`

```yaml
  prometheus:
    image: prom/prometheus:latest
    container_name: prometheus
    networks:
      - redpanda_network
    volumes:
      - ./monitoring/prometheus.yml:/etc/prometheus/prometheus.yml
    ports:
      - 9090:9090

  grafana:
    image: grafana/grafana:latest
    container_name: grafana
    networks:
      - redpanda_network
    environment:
      GF_AUTH_ANONYMOUS_ENABLED: "true"
      GF_AUTH_ANONYMOUS_ORG_ROLE: Admin
    volumes:
      - ./monitoring/grafana/provisioning:/etc/grafana/provisioning
    ports:
      - 3000:3000
    depends_on:
      - prometheus
```

## 6. Start & Open

```bash
docker compose up -d prometheus grafana
```

- **Grafana:** `http://localhost:3000` (Dashboards -> Redpanda)
- **Prometheus:** `http://localhost:9090`
