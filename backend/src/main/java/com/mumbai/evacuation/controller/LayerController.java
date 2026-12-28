package com.mumbai.evacuation.controller;

import com.mumbai.evacuation.disaster.HazardOverlay;
import com.mumbai.evacuation.model.Edge;
import com.mumbai.evacuation.model.Graph;
import com.mumbai.evacuation.model.Node;
import com.mumbai.evacuation.service.FloodHotspotService;
import com.mumbai.evacuation.service.GraphService;
import com.mumbai.evacuation.service.PopulationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

/** Map overlay data: monsoon flood hotspots, predicted flood risk and suburban railway stations. */
@RestController
@RequestMapping("/api")
public class LayerController {

    private final FloodHotspotService hotspotService;
    private final GraphService graphService;
    private final PopulationService population;

    public LayerController(FloodHotspotService hotspotService, GraphService graphService, PopulationService population) {
        this.hotspotService = hotspotService;
        this.graphService = graphService;
        this.population = population;
    }

    /** GET /api/flood-hotspots — chronic monsoon water-logging spots. */
    @GetMapping("/flood-hotspots")
    public Map<String, Object> floodHotspots() {
        List<Map<String, Object>> spots = new ArrayList<>();
        for (FloodHotspotService.Hotspot h : hotspotService.getHotspots()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", h.id());
            m.put("name", h.name());
            m.put("lat", h.lat());
            m.put("lon", h.lon());
            m.put("radiusMeters", h.radiusMeters());
            m.put("elevationM", h.elevationM());
            m.put("residents", population.residentsWithin(h.lat(), h.lon(), h.radiusMeters()));
            spots.add(m);
        }
        return Map.of("verified", hotspotService.isVerified(), "hotspots", spots);
    }

    /**
     * GET /api/flood-risk — ~250 m cells whose roads the model ranks as flood-prone:
     * [lat, lon, risk 0-100] with risk at or above {@link HazardOverlay#RISKY}.
     */
    @GetMapping("/flood-risk")
    public List<double[]> floodRisk() {
        Map<Long, double[]> cells = new HashMap<>(); // sums of lat, lon, risk and the junction count
        for (Node n : graphService.getGraph().getAllNodes()) {
            if (!n.hasFloodRisk()) continue;
            long key = Math.round(n.getLatitude() * 444) * 100_000L + Math.round(n.getLongitude() * 420);
            double[] c = cells.computeIfAbsent(key, k -> new double[4]);
            c[0] += n.getLatitude();
            c[1] += n.getLongitude();
            c[2] += n.getFloodRisk();
            c[3]++;
        }
        return cells.values().stream()
                .filter(c -> c[2] / c[3] >= HazardOverlay.RISKY)
                .map(c -> new double[] {round(c[0] / c[3], 5), round(c[1] / c[3], 5), round(c[2] / c[3], 0)})
                .toList();
    }

    private static double round(double v, int digits) {
        double f = Math.pow(10, digits);
        return Math.round(v * f) / f;
    }

    /** GET /api/rail/stations — suburban stations, their lines, and whether hazards have closed them. */
    @GetMapping("/rail/stations")
    public List<Map<String, Object>> stations() {
        Graph graph = graphService.getGraph();
        HazardOverlay overlay = graphService.getHazardOverlay();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Node station : graph.getStations()) {
            Set<String> lines = graph.getStationLines(station.getId());
            boolean open = false;
            for (Edge e : graph.getOutgoingEdges(station.getId())) {
                // A station is usable if people can still get in or out of it from the street.
                boolean toStreet = e.getKind() == Edge.Kind.TRANSFER && !graph.getNode(e.getTargetNodeId()).isStation();
                if (toStreet && !overlay.isBlocked(e)) open = true;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", station.getId());
            m.put("name", station.getName());
            m.put("lat", station.getLatitude());
            m.put("lon", station.getLongitude());
            m.put("lines", lines);
            m.put("open", open);
            out.add(m);
        }
        return out;
    }
}
