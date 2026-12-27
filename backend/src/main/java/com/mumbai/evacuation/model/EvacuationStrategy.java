package com.mumbai.evacuation.model;

/**
 * NAIVE_NEAREST   — every group goes to its closest reachable shelter, ignoring
 *                   capacity and the traffic other groups create (baseline).
 * CAPACITY_AWARE  — greedy assignment that respects remaining shelter capacity,
 *                   splits groups across shelters when needed, accounts for the
 *                   traffic earlier groups put on the roads, and re-routes groups
 *                   whose route got >= 20% slower once all traffic is loaded.
 * MIN_COST_FLOW   — exact minimum-cost flow over travel times on empty roads and
 *                   trains, solved for all groups at once, then the same re-routing.
 *                   The exact reference the greedy strategy is measured against.
 */
public enum EvacuationStrategy {
    NAIVE_NEAREST,
    CAPACITY_AWARE,
    MIN_COST_FLOW
}
