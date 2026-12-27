package com.mumbai.evacuation.algorithm;

import java.util.*;

/**
 * Minimum-cost flow by successive shortest paths, with Dijkstra on reduced costs
 * (Johnson potentials). Costs must be non-negative.
 *
 * Every augmentation uses the cheapest remaining path, so the flow is a
 * minimum-cost flow for its amount at every step, not only at the end. Costs and
 * capacities are integers, so there is no floating-point tolerance to tune.
 */
public class MinCostFlow {

    /** @param flow amount sent, {@code <=} the requested amount when capacity runs out */
    public record Result(long flow, long cost) {}

    private record QueueEntry(int node, long distance) {}

    private final List<List<Integer>> outgoing = new ArrayList<>();
    // Arc i and its residual arc i ^ 1 are stored next to each other.
    private final List<Integer> head = new ArrayList<>();
    private final List<Long> residual = new ArrayList<>();
    private final List<Long> cost = new ArrayList<>();

    public MinCostFlow(int nodes) {
        for (int i = 0; i < nodes; i++) outgoing.add(new ArrayList<>());
    }

    /** Adds a directed arc and returns its id for {@link #flowOn}. */
    public int addArc(int from, int to, long capacity, long unitCost) {
        if (capacity < 0 || unitCost < 0) throw new IllegalArgumentException("Capacity and cost must be >= 0");
        int id = head.size();
        outgoing.get(from).add(id);
        head.add(to); residual.add(capacity); cost.add(unitCost);
        outgoing.get(to).add(id + 1);
        head.add(from); residual.add(0L); cost.add(-unitCost);
        return id;
    }

    /** Flow currently on an arc: whatever its residual arc could send back. */
    public long flowOn(int arc) { return residual.get(arc ^ 1); }

    /** Sends up to {@code amount} units from source to sink at minimum cost. Call once per instance. */
    public Result solve(int source, int sink, long amount) {
        int n = outgoing.size();
        long[] potential = new long[n];
        long[] distance = new long[n];
        int[] parentArc = new int[n];
        long flow = 0, total = 0;

        while (flow < amount) {
            Arrays.fill(distance, Long.MAX_VALUE);
            distance[source] = 0;
            PriorityQueue<QueueEntry> queue = new PriorityQueue<>(Comparator.comparingLong(QueueEntry::distance));
            queue.add(new QueueEntry(source, 0));
            while (!queue.isEmpty()) {
                QueueEntry current = queue.poll();
                int u = current.node();
                if (current.distance() > distance[u]) continue;
                for (int arc : outgoing.get(u)) {
                    if (residual.get(arc) == 0) continue;
                    int v = head.get(arc);
                    long candidate = distance[u] + cost.get(arc) + potential[u] - potential[v];
                    if (candidate < distance[v]) {
                        distance[v] = candidate;
                        parentArc[v] = arc;
                        queue.add(new QueueEntry(v, candidate));
                    }
                }
            }
            if (distance[sink] == Long.MAX_VALUE) break;
            // Capping at the sink's distance keeps reduced costs valid for nodes this search did not reach.
            for (int v = 0; v < n; v++) potential[v] += Math.min(distance[v], distance[sink]);

            long push = amount - flow;
            for (int v = sink; v != source; v = head.get(parentArc[v] ^ 1)) push = Math.min(push, residual.get(parentArc[v]));
            for (int v = sink; v != source; v = head.get(parentArc[v] ^ 1)) {
                int arc = parentArc[v];
                residual.set(arc, residual.get(arc) - push);
                residual.set(arc ^ 1, residual.get(arc ^ 1) + push);
                total += push * cost.get(arc);
            }
            flow += push;
        }
        return new Result(flow, total);
    }
}
