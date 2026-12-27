package com.mumbai.evacuation.algorithm;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MinCostFlowTest {

    @Test
    void beatsGreedyWhenTheNearestChoiceIsTheWrongOne() {
        // A takes X (1) greedily, forcing B to Y (100) = 101. Optimal is A→Y (2), B→X (3) = 5.
        MinCostFlow flow = new MinCostFlow(6);
        flow.addArc(0, 1, 1, 0);
        flow.addArc(0, 2, 1, 0);
        flow.addArc(1, 3, 1, 1);
        int aToY = flow.addArc(1, 4, 1, 2);
        int bToX = flow.addArc(2, 3, 1, 3);
        flow.addArc(2, 4, 1, 100);
        flow.addArc(3, 5, 1, 0);
        flow.addArc(4, 5, 1, 0);
        assertEquals(new MinCostFlow.Result(2, 5), flow.solve(0, 5, 10));
        assertEquals(1, flow.flowOn(aToY));
        assertEquals(1, flow.flowOn(bToX));
    }

    @Test
    void matchesBruteForceOnRandomSmallProblems() {
        Random random = new Random(42);
        for (int trial = 0; trial < 300; trial++) {
            int groups = 1 + random.nextInt(3), shelters = 1 + random.nextInt(3);
            int[] people = random.ints(groups, 1, 4).toArray();
            int[] capacity = random.ints(shelters, 0, 4).toArray();
            long[][] cost = new long[groups][shelters]; // -1 = unreachable
            for (long[] row : cost) for (int j = 0; j < shelters; j++) row[j] = random.nextInt(5) == 0 ? -1 : random.nextInt(20);

            int source = groups + shelters, sink = source + 1;
            MinCostFlow flow = new MinCostFlow(sink + 1);
            for (int i = 0; i < groups; i++) {
                flow.addArc(source, i, people[i], 0);
                for (int j = 0; j < shelters; j++) if (cost[i][j] >= 0) flow.addArc(i, groups + j, people[i], cost[i][j]);
            }
            for (int j = 0; j < shelters; j++) flow.addArc(groups + j, sink, capacity[j], 0);

            MinCostFlow.Result result = flow.solve(source, sink, Long.MAX_VALUE);
            long[] best = bruteForce(people, capacity, cost, 0, people[0]);
            assertEquals(best[0], result.flow(), "people housed, trial " + trial);
            assertEquals(best[1], result.cost(), "total cost, trial " + trial);
        }
    }

    /** Tries every placement one person at a time; returns {housed, cost} with most housed, then cheapest. */
    private static long[] bruteForce(int[] people, int[] capacity, long[][] cost, int group, int left) {
        if (left == 0) {
            return group + 1 == people.length ? new long[]{0, 0}
                    : bruteForce(people, capacity, cost, group + 1, people[group + 1]);
        }
        long[] best = bruteForce(people, capacity, cost, group, left - 1).clone(); // this person stays unhoused
        for (int j = 0; j < capacity.length; j++) {
            if (capacity[j] == 0 || cost[group][j] < 0) continue;
            capacity[j]--;
            long[] rest = bruteForce(people, capacity, cost, group, left - 1);
            capacity[j]++;
            long housed = rest[0] + 1, total = rest[1] + cost[group][j];
            if (housed > best[0] || (housed == best[0] && total < best[1])) best = new long[]{housed, total};
        }
        return best;
    }
}
