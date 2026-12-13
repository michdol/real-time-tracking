#!/usr/bin/env bash
set -euo pipefail

PROM_URL="${PROM_URL:-http://localhost:9090}"
WINDOW="${1:-5m}"
REPORT_FILE="benchmark-report-$(date +%Y%m%d-%H%M%S).md"

query_prom() {
  local expr="$1"
  local val
  val=$(curl -sG "${PROM_URL}/api/v1/query" --data-urlencode "query=${expr}" \
    | jq -r '.data.result[0].value[1] // "0"')
  printf "%.2f" "${val}" 2>/dev/null || echo "0.00"
}

calc_delta() {
  local before="$1"
  local after="$2"
  awk -v b="$before" -v a="$after" 'BEGIN {
    if (b == 0) { print "N/A"; exit }
    diff = ((a - b) / b) * 100
    printf "%+.1f%%", diff
  }'
}

collect_metrics() {
  local prefix="$1"
  eval "${prefix}_prod_msg=$(query_prom "sum(rate(redpanda_kafka_records_produced_total[${WINDOW}]))")"
  eval "${prefix}_cons_msg=$(query_prom "sum(rate(redpanda_kafka_records_fetched_total[${WINDOW}]))")"
  eval "${prefix}_prod_mb=$(query_prom "sum(rate(redpanda_kafka_request_bytes_total{redpanda_request=\"produce\"}[${WINDOW}])) / 1024 / 1024")"
  eval "${prefix}_cons_mb=$(query_prom "sum(rate(redpanda_kafka_request_bytes_total{redpanda_request=\"fetch\"}[${WINDOW}])) / 1024 / 1024")"
  eval "${prefix}_p99_prod=$(query_prom "histogram_quantile(0.99, sum(rate(redpanda_kafka_request_latency_seconds_bucket{redpanda_request=\"produce\"}[${WINDOW}])) by (le)) * 1000")"
  eval "${prefix}_p99_fetch=$(query_prom "histogram_quantile(0.99, sum(rate(redpanda_kafka_request_latency_seconds_bucket{redpanda_request=\"fetch\"}[${WINDOW}])) by (le)) * 1000")"
  eval "${prefix}_lag=$(query_prom "sum(redpanda_kafka_consumer_group_lag_sum)")"
  eval "${prefix}_cpu=$(query_prom "avg(rate(redpanda_scheduler_runtime_seconds_total[${WINDOW}])) * 100")"
}

echo "=== Step 1: Baseline Measurement (window: ${WINDOW}) ==="
echo "Ensure your baseline workload has been running for at least ${WINDOW}."
read -rp "Press [Enter] to capture BASELINE metrics..."
collect_metrics "BASE"
echo "Baseline captured."

echo ""
echo "=== Step 2: Apply Optimization & Run After Workload ==="
echo "Deploy your changes now and let the workload run for at least ${WINDOW}."
read -rp "Press [Enter] to capture AFTER metrics..."
collect_metrics "AFTER"
echo "After metrics captured."

cat <<EOF > "${REPORT_FILE}"
# Redpanda Throughput & Efficiency Benchmark Report

- **Date:** $(date -u +"%Y-%m-%d %H:%M:%S UTC")
- **Prometheus Window:** \`${WINDOW}\`
- **Prometheus Endpoint:** \`${PROM_URL}\`

## Results Comparison

| Metric | Baseline (Before) | Optimized (After) | Change |
| :--- | :---: | :---: | :---: |
| **Producer Throughput (records/s)** | ${BASE_prod_msg} | ${AFTER_prod_msg} | $(calc_delta "$BASE_prod_msg" "$AFTER_prod_msg") |
| **Consumer Throughput (records/s)** | ${BASE_cons_msg} | ${AFTER_cons_msg} | $(calc_delta "$BASE_cons_msg" "$AFTER_cons_msg") |
| **Producer Ingress (MB/s)** | ${BASE_prod_mb} | ${AFTER_prod_mb} | $(calc_delta "$BASE_prod_mb" "$AFTER_prod_mb") |
| **Consumer Egress (MB/s)** | ${BASE_cons_mb} | ${AFTER_cons_mb} | $(calc_delta "$BASE_cons_mb" "$AFTER_cons_mb") |
| **Produce p99 Latency (ms)** | ${BASE_p99_prod} | ${AFTER_p99_prod} | $(calc_delta "$BASE_p99_prod" "$AFTER_p99_prod") |
| **Fetch p99 Latency (ms)** | ${BASE_p99_fetch} | ${AFTER_p99_fetch} | $(calc_delta "$BASE_p99_fetch" "$AFTER_p99_fetch") |
| **Consumer Group Lag (records)** | ${BASE_lag} | ${AFTER_lag} | $(calc_delta "$BASE_lag" "$AFTER_lag") |
| **Broker Reactor CPU (%)** | ${BASE_cpu}% | ${AFTER_cpu}% | $(calc_delta "$BASE_cpu" "$AFTER_cpu") |
EOF

echo ""
echo "Report saved to: ${REPORT_FILE}"
cat "${REPORT_FILE}"
