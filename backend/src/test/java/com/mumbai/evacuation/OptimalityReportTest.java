package com.mumbai.evacuation;

import com.mumbai.evacuation.dto.EvacuationBenchmarkResult.OptimalityGap;
import com.mumbai.evacuation.dto.EvaluationDtos.Stat;
import com.mumbai.evacuation.service.EvacuationEngine;
import com.mumbai.evacuation.service.EvaluationService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Generates docs/optimality-results.md (not part of the normal test run).
 *
 *   ./mvnw test -Dsurefire.excludedGroups= -Dgroups=report -Dtest=OptimalityReportTest
 */
@Tag("report")
@SpringBootTest(properties = {"tomtom.api.key=", "llm.api-key=", "ratelimit.enabled=false", "demo.enabled=false"})
class OptimalityReportTest {

    private static final int RUNS = 30;
    private static final long SEED = 42;

    @Autowired EvaluationService evaluation;
    @Autowired EvacuationEngine engine;

    @Test
    void writeReport() throws Exception {
        StringBuilder md = new StringBuilder("# How close to optimal is the evacuation plan?\n\n");
        md.append("Generated ").append(LocalDate.now()).append(" by `OptimalityReportTest`. ")
          .append(RUNS).append(" randomised runs per scenario (seed ").append(SEED)
          .append("), the same runs as [evaluation-results.md](evaluation-results.md). Mean ± 95% confidence interval.\n\n");
        md.append("| Scenario | Housed % — greedy | Housed % — min-cost flow | Avg min — lower bound | Avg min — greedy | Avg min — min-cost flow "
                + "| Above bound — greedy | Above bound — min-cost flow | Avg trip saved | Worst min — greedy | Worst min — min-cost flow | Flow at least as fast |\n");
        md.append("|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        StringBuilder zones = new StringBuilder("\n## Hazard-zone residents without a place (total over all runs)\n\n"
                + "| Scenario | Greedy | Min-cost flow |\n|---|---|---|\n");
        for (Map<String, Object> preset : engine.getPresetScenarios()) {
            List<OptimalityGap> gaps = evaluation.optimality((String) preset.get("id"), engine.getDefaults(), RUNS, SEED);
            double wins = 100.0 * gaps.stream().filter(g -> g.flowMinutes() <= g.greedyMinutes()).count() / RUNS;
            md.append(String.format(Locale.US, "| %s | %s | %s | %s | %s | %s | %s%% | %s%% | %s%% | %s | %s | %.0f%% |\n", preset.get("name"),
                    fmt(gaps, OptimalityGap::greedyHousedPercent), fmt(gaps, OptimalityGap::flowHousedPercent),
                    fmt(gaps, OptimalityGap::lowerBoundMinutes), fmt(gaps, OptimalityGap::greedyMinutes), fmt(gaps, OptimalityGap::flowMinutes),
                    fmt(gaps, OptimalityGap::gapPercent), fmt(gaps, OptimalityGap::flowGapPercent),
                    fmt(gaps, g -> 100 * (g.greedyMinutes() - g.flowMinutes()) / g.greedyMinutes()),
                    fmt(gaps, OptimalityGap::greedyWorstMinutes), fmt(gaps, OptimalityGap::flowWorstMinutes), wins));
            zones.append(String.format(Locale.US, "| %s | %,d | %,d |\n", preset.get("name"),
                    gaps.stream().mapToInt(g -> g.inHazardZone() - g.greedyHazardHoused()).sum(),
                    gaps.stream().mapToInt(g -> g.inHazardZone() - g.flowHazardHoused()).sum()));
        }
        md.append(zones);
        md.append("""

                ## How to read this

                - **Greedy** is the capacity-aware strategy: one group at a time, each to the nearest shelter with space.
                - **Min-cost flow** assigns every group at once, minimising total travel time on empty roads and trains, then loads the traffic and re-routes like greedy does.
                - **Lower bound:** traffic only ever slows a trip down, so no plan housing as many people as greedy can average less than this. The true gap to the best possible plan is therefore at most the "above bound" figure.
                - Min-cost flow is exact for empty roads. Under traffic it is not proven optimal, only shown to be within the stated distance of the bound.
                - When shelters run short, both strategies place people inside hazard zones first. The lower bound ignores that rule, which makes it harder to reach.

                ## Caveats

                - Shelter capacities are estimates (see `shelters.json`), and travel times come from a static model, not observed traffic.
                """);
        Path out = Path.of("..", "docs", "optimality-results.md");
        Files.writeString(out, md.toString());
        System.out.println("Wrote " + out.toAbsolutePath());
    }

    private static String fmt(List<OptimalityGap> gaps, ToDoubleFunction<OptimalityGap> metric) {
        Stat s = EvaluationService.stat(gaps.stream().mapToDouble(metric).toArray());
        return String.format(Locale.US, "%.1f ± %.1f", s.mean(), s.ci95());
    }
}
