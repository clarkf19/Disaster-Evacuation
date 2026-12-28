# Evaluation results

Generated 2026-12-28 by `EvaluationReportTest` (`./mvnw test -Dsurefire.excludedGroups= -Dgroups=report`). Every number is reproducible from the seed.

**Method.** Each scenario was run 30 times (seed 42). In every run each group's size is scaled by a random factor in [0.7, 1.3] and its location moved up to 500 m. Both strategies run on the same randomised copy (a paired comparison). Values are the mean ± 95% confidence interval (1.96·s/√n). Default assumptions: 50% walk, 30% train, the rest drive (4 people per vehicle) over 3 h.

## Monte Carlo comparison

| Scenario | Evacuees | Housed % — naive | Housed % — capacity-aware | Avg min — naive | Avg min — capacity-aware | Shelters over capacity — naive | Aware ≥ naive |
|---|---|---|---|---|---|---|---|
| Sion Monsoon Heavy Flood | 15,000 | 21.4 ± 1.9 | 100.0 ± 0.0 | 20.6 ± 1.4 | 46.4 ± 1.6 | 3.5 ± 0.3 | 100% |
| Bandra-Kurla Complex Major Fire | 17,000 | 11.9 ± 2.8 | 100.0 ± 0.0 | 25.6 ± 5.8 | 52.4 ± 1.9 | 3.2 ± 0.4 | 100% |
| Dadar Bridge Collapse | 18,000 | 13.5 ± 3.5 | 100.0 ± 0.0 | 9.7 ± 1.9 | 28.7 ± 1.1 | 3.7 ± 0.3 | 100% |
| Chembur Chemical Leak | 18,000 | 19.2 ± 2.6 | 100.0 ± 0.0 | 19.4 ± 3.0 | 56.7 ± 1.9 | 2.7 ± 0.2 | 100% |
| Western Suburbs Multi-Point Flood (stress test) | 82,000 | 4.4 ± 0.6 | 83.6 ± 1.1 | 29.9 ± 5.4 | 197.6 ± 2.4 | 3.9 ± 0.2 | 100% |
| Monsoon: all chronic flooding spots | 51,000 | 19.8 ± 0.8 | 92.5 ± 2.0 | 15.8 ± 0.9 | 74.0 ± 2.3 | 14.5 ± 0.5 | 100% |
| Monsoon: flooding spots, real population | 52,608 | 19.4 ± 0.7 | 91.9 ± 2.3 | 16.4 ± 0.9 | 76.1 ± 2.9 | 14.5 ± 0.5 | 100% |

## Sensitivity — western suburbs stress test

Each value: 10 randomised runs, same seeds for every value (so differences come from the parameter).

### CAPACITY_SCALE

| Value | Housed % — naive | Housed % — capacity-aware | Avg min — naive | Avg min — capacity-aware | Congested road km — aware | Crowded rail km — aware |
|---|---|---|---|---|---|---|
| 0.5 | 2.6 ± 0.6 | 41.9 ± 0.9 | 39.0 ± 8.2 | 172.9 ± 7.6 | 23.1 ± 1.5 | 0.0 ± 0.0 |
| 1 | 5.3 ± 1.1 | 83.7 ± 1.8 | 39.0 ± 8.2 | 199.1 ± 5.0 | 33.5 ± 2.9 | 0.0 ± 0.0 |
| 1.5 | 7.9 ± 1.6 | 100.0 ± 0.0 | 39.0 ± 8.2 | 159.6 ± 7.0 | 67.7 ± 7.0 | 0.0 ± 0.0 |
| 2 | 10.5 ± 2.2 | 100.0 ± 0.0 | 39.0 ± 8.2 | 144.3 ± 7.1 | 71.0 ± 5.9 | 0.0 ± 0.0 |

### PERSONS_PER_VEHICLE

| Value | Housed % — naive | Housed % — capacity-aware | Avg min — naive | Avg min — capacity-aware | Congested road km — aware | Crowded rail km — aware |
|---|---|---|---|---|---|---|
| 2 | 5.3 ± 1.1 | 83.7 ± 1.8 | 39.2 ± 8.1 | 201.7 ± 4.5 | 100.7 ± 14.1 | 0.0 ± 0.0 |
| 4 | 5.3 ± 1.1 | 83.7 ± 1.8 | 39.0 ± 8.2 | 199.1 ± 5.0 | 33.5 ± 2.9 | 0.0 ± 0.0 |
| 10 | 5.3 ± 1.1 | 83.7 ± 1.8 | 37.6 ± 8.3 | 196.2 ± 6.2 | 4.1 ± 0.7 | 0.0 ± 0.0 |
| 30 | 5.3 ± 1.1 | 83.7 ± 1.8 | 35.1 ± 9.0 | 194.9 ± 6.0 | 0.3 ± 0.2 | 0.0 ± 0.0 |

### WALK_SHARE

| Value | Housed % — naive | Housed % — capacity-aware | Avg min — naive | Avg min — capacity-aware | Congested road km — aware | Crowded rail km — aware |
|---|---|---|---|---|---|---|
| 0 | 5.3 ± 1.1 | 83.7 ± 1.8 | 39.2 ± 8.1 | 106.2 ± 3.3 | 244.6 ± 8.4 | 0.0 ± 0.0 |
| 0.25 | 5.3 ± 1.1 | 83.7 ± 1.8 | 39.2 ± 8.1 | 154.8 ± 4.0 | 122.1 ± 10.0 | 0.0 ± 0.0 |
| 0.5 | 5.3 ± 1.1 | 83.7 ± 1.8 | 39.0 ± 8.2 | 199.1 ± 5.0 | 33.5 ± 2.9 | 0.0 ± 0.0 |
| 0.75 | 4.8 ± 1.0 | 83.7 ± 1.8 | 56.6 ± 3.2 | 235.3 ± 6.2 | 0.0 ± 0.0 | 0.0 ± 0.0 |

### TRANSIT_SHARE

| Value | Housed % — naive | Housed % — capacity-aware | Avg min — naive | Avg min — capacity-aware | Congested road km — aware | Crowded rail km — aware |
|---|---|---|---|---|---|---|
| 0 | 5.3 ± 1.1 | 83.7 ± 1.8 | 39.2 ± 8.1 | 174.1 ± 5.1 | 144.3 ± 13.7 | 0.0 ± 0.0 |
| 0.2 | 5.3 ± 1.1 | 83.7 ± 1.8 | 39.1 ± 8.1 | 191.5 ± 4.1 | 63.1 ± 5.2 | 0.0 ± 0.0 |
| 0.4 | 5.3 ± 1.1 | 83.7 ± 1.8 | 38.4 ± 8.2 | 208.4 ± 6.2 | 11.1 ± 3.1 | 0.0 ± 0.0 |
| 0.6 | 4.8 ± 1.0 | 83.7 ± 1.8 | 56.6 ± 3.2 | 212.5 ± 6.6 | 0.0 ± 0.0 | 0.0 ± 0.0 |


## How to read this

- **Average travel time only counts people who got a shelter place.** The naive strategy sends every group to the single nearest shelter, which is usually a small school, so it houses few people quickly and turns the rest away. Capacity-aware assignment houses far more people but sends many of them farther. Compare times only together with housed %.
- **Crowded rail km is 0 here.** At the assumed emergency capacity (30,000 people/hour per line and direction), the train share in these scenarios never saturates a line. Lower `TravelMode.RAIL_CAPACITY_PER_HOUR` to study a degraded service.
- **People per vehicle doesn't change housed %**, because it only affects road congestion (and therefore travel time).

## Caveats

- Shelter capacities are estimates and the shelter list is incomplete (see `shelters.json`). Absolute housed % depends heavily on them.
- Travel times come from a static model (speed limits, congestion steps, average train speed), not observed traffic.
- The comparison between strategies is the robust part. Absolute numbers should not be read as forecasts.
