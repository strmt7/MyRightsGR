# Physical Device Profiling Protocol (4 / 6 / 8 / 12 GB RAM)

Per *ΔΙΚΑΙΩΜΑ ΜΟΥ | v4.0* (Sections A3, B/09, B/16), no local SLM may be approved for production without measured profiling on physical Android hardware.

## Test Matrix

- Device tiers: 4 GB RAM (rules-only baseline), 6 GB RAM, 8 GB RAM, 12+ GB RAM
- Repetitions: 3 runs per device (cold + warm start)
- Consecutive cases: 20–30 back-to-back routing/extraction runs
- Fixed parameters: exact prompt set, context window (2048–4096), quantization (Q4/Q5), runtime commit hash
- Record raw outputs in `benchmark_results_YYYYMMDD.csv` (never commit personal data)

## Target Metrics (Goals, NOT Measured Results)

| Metric | Mid-Range Target | Flagship Target |
| --- | --- | --- |
| Throughput | ≥15 tokens/s | ≥30 tokens/s |
| TTFT (short prompt) | ≤3 s | ≤3 s |
| Routing p95 latency | ≤10 s | ≤10 s |
| OOM over 30 cases | 0 | 0 |
| Fallback on thermal throttle | Mandatory | Mandatory |

## Deterministic Baseline

The v1.0 release ships with `deterministic_fallback` active (`production_ai_enabled: false`), which requires zero model download, <50 MB heap overhead, and 0 network calls.
