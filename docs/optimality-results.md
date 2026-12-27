# How close to optimal is the evacuation plan?

Generated 2026-12-27 by `OptimalityReportTest`. 30 randomised runs per scenario (seed 42), the same runs as [evaluation-results.md](evaluation-results.md). Mean ± 95% confidence interval.

| Scenario | Housed % — greedy | Housed % — min-cost flow | Avg min — lower bound | Avg min — greedy | Avg min — min-cost flow | Above bound — greedy | Above bound — min-cost flow | Avg trip saved | Worst min — greedy | Worst min — min-cost flow | Flow at least as fast |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Sion Monsoon Heavy Flood | 100.0 ± 0.0 | 100.0 ± 0.0 | 41.1 ± 1.3 | 44.5 ± 1.5 | 41.6 ± 1.3 | 8.2 ± 1.0% | 1.2 ± 0.2% | 6.4 ± 0.9% | 82.0 ± 3.9 | 87.9 ± 4.7 | 100% |
| Bandra-Kurla Complex Major Fire | 100.0 ± 0.0 | 100.0 ± 0.0 | 49.5 ± 1.7 | 52.4 ± 1.9 | 50.4 ± 1.8 | 5.8 ± 0.6% | 1.8 ± 0.2% | 3.8 ± 0.5% | 84.4 ± 2.5 | 87.0 ± 3.3 | 100% |
| Dadar Bridge Collapse | 100.0 ± 0.0 | 100.0 ± 0.0 | 27.8 ± 1.0 | 28.7 ± 1.1 | 28.4 ± 1.1 | 3.4 ± 0.5% | 2.3 ± 0.2% | 1.0 ± 0.5% | 52.2 ± 2.2 | 52.3 ± 2.3 | 100% |
| Chembur Chemical Leak | 100.0 ± 0.0 | 100.0 ± 0.0 | 52.1 ± 1.8 | 56.7 ± 1.9 | 53.2 ± 1.8 | 8.8 ± 1.0% | 2.1 ± 0.2% | 6.1 ± 0.9% | 101.2 ± 3.9 | 99.4 ± 4.8 | 100% |
| Western Suburbs Multi-Point Flood (stress test) | 83.6 ± 1.1 | 83.6 ± 1.1 | 127.0 ± 2.5 | 195.4 ± 2.4 | 139.8 ± 2.6 | 54.1 ± 1.8% | 10.1 ± 0.5% | 28.5 ± 0.7% | 478.2 ± 15.4 | 273.1 ± 5.2 | 100% |
| Monsoon: all chronic flooding spots | 92.5 ± 2.0 | 92.7 ± 2.0 | 53.6 ± 1.4 | 74.0 ± 2.3 | 54.9 ± 1.4 | 38.2 ± 2.8% | 2.5 ± 0.5% | 25.6 ± 1.5% | 253.4 ± 15.0 | 149.5 ± 4.1 | 100% |

## Hazard-zone residents without a place (total over all runs)

| Scenario | Greedy | Min-cost flow |
|---|---|---|
| Sion Monsoon Heavy Flood | 0 | 0 |
| Bandra-Kurla Complex Major Fire | 0 | 0 |
| Dadar Bridge Collapse | 0 | 0 |
| Chembur Chemical Leak | 0 | 0 |
| Western Suburbs Multi-Point Flood (stress test) | 0 | 0 |
| Monsoon: all chronic flooding spots | 24,973 | 24,973 |

## How to read this

- **Greedy** is the capacity-aware strategy: one group at a time, each to the nearest shelter with space.
- **Min-cost flow** assigns every group at once, minimising total travel time on empty roads and trains, then loads the traffic and re-routes like greedy does.
- **Lower bound:** traffic only ever slows a trip down, so no plan housing as many people as greedy can average less than this. The true gap to the best possible plan is therefore at most the "above bound" figure.
- Min-cost flow is exact for empty roads. Under traffic it is not proven optimal, only shown to be within the stated distance of the bound.
- When shelters run short, both strategies place people inside hazard zones first. The lower bound ignores that rule, which makes it harder to reach.

## Caveats

- Shelter capacities are estimates (see `shelters.json`), and travel times come from a static model, not observed traffic.
