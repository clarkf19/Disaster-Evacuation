package com.mumbai.evacuation.service;

import com.mumbai.evacuation.model.GeoUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Residents per ~250 m cell (scripts/build_population.py: satellite-mapped buildings,
 * scaled to Census 2011 ward totals), used to size evacuee groups.
 */
@Service
public class PopulationService {

    private record Cell(double lat, double lon, int residents) {}

    private final List<Cell> cells;

    public PopulationService(ResourceLoader resourceLoader,
                             @Value("${graph.population-resource:classpath:data/population_grid.csv}") String resource) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                resourceLoader.getResource(resource).getInputStream(), StandardCharsets.UTF_8))) {
            cells = in.lines().skip(1).filter(l -> !l.isBlank()).map(l -> l.split(","))
                    .map(c -> new Cell(Double.parseDouble(c[0]), Double.parseDouble(c[1]), Integer.parseInt(c[2].trim())))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load population grid from " + resource, e);
        }
    }

    /** People living in the cells whose centre lies within the given distance. */
    public int residentsWithin(double lat, double lon, double radiusMeters) {
        return cells.stream()
                .filter(c -> GeoUtils.haversineMeters(lat, lon, c.lat(), c.lon()) <= radiusMeters)
                .mapToInt(Cell::residents).sum();
    }
}
