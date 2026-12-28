package com.mumbai.evacuation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mumbai.evacuation.model.GeoUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"security.admin-token=test-token", "tomtom.api.key=", "llm.api-key=",
        "ratelimit.enabled=false", "demo.enabled=false"})
@AutoConfigureMockMvc
class ApiTest {

    private static final String SION_FLOOD = """
            {"type":"flood","latitude":19.0390,"longitude":72.8619,"radiusMeters":1200,"blockRoads":true}""";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;

    @AfterEach
    void clearDisasters() throws Exception {
        mvc.perform(delete("/api/disasters").header("X-Admin-Token", "test-token"));
    }

    @Test
    void disasterMutationsRequireTheOperatorToken() throws Exception {
        mvc.perform(post("/api/disasters").contentType(MediaType.APPLICATION_JSON).content(SION_FLOOD))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/disasters").header("X-Admin-Token", "wrong").contentType(MediaType.APPLICATION_JSON).content(SION_FLOOD))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/disasters").header("X-Admin-Token", "test-token").contentType(MediaType.APPLICATION_JSON).content(SION_FLOOD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("FLOOD"));
        mvc.perform(get("/api/disasters")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void invalidDisastersAreRejectedWith400() throws Exception {
        String[] bad = {
                "{\"type\":\"VOLCANO\",\"latitude\":19.0,\"longitude\":72.8,\"radiusMeters\":500}",
                "{\"type\":\"FIRE\",\"latitude\":19.0,\"longitude\":72.8,\"radiusMeters\":50000}",
                "{\"type\":\"FIRE\",\"latitude\":40.7,\"longitude\":-74.0,\"radiusMeters\":500}",
                "{\"latitude\":19.0,\"longitude\":72.8,\"radiusMeters\":500}"
        };
        for (String body : bad) {
            mvc.perform(post("/api/disasters").header("X-Admin-Token", "test-token")
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void deletingAnUnknownDisasterIs404() throws Exception {
        mvc.perform(delete("/api/disasters/nope").header("X-Admin-Token", "test-token"))
                .andExpect(status().isNotFound());
    }

    @Test
    void liveRouteAvoidsActiveHazardZones() throws Exception {
        mvc.perform(post("/api/disasters").header("X-Admin-Token", "test-token")
                .contentType(MediaType.APPLICATION_JSON).content(SION_FLOOD)).andExpect(status().isCreated());

        // Dadar -> Kurla would normally pass through Sion.
        String body = "{\"fromLat\":19.0178,\"fromLon\":72.8478,\"toLat\":19.0650,\"toLon\":72.8790}";
        String json = mvc.perform(post("/api/live-route").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode route = objectMapper.readTree(json);
        assertTrue(route.path("pathFound").asBoolean());
        assertEquals("ROAD_GRAPH", route.path("routeSource").asText());
        for (JsonNode p : route.path("routeCoordinates")) {
            double d = GeoUtils.haversineMeters(19.0390, 72.8619, p.get(0).asDouble(), p.get(1).asDouble());
            assertTrue(d > 1200, "route point inside the flood zone: " + p);
        }
    }

    @Test
    void routeFromInsideAZoneLeadsOut() throws Exception {
        mvc.perform(post("/api/disasters").header("X-Admin-Token", "test-token")
                .contentType(MediaType.APPLICATION_JSON).content(SION_FLOOD)).andExpect(status().isCreated());
        String body = "{\"fromLat\":19.0390,\"fromLon\":72.8619,\"toLat\":19.0269,\"toLon\":72.8381}";
        mvc.perform(post("/api/live-route").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pathFound").value(true))
                .andExpect(jsonPath("$.liveStatus").value("HAZARD_EGRESS"));
    }

    @Test
    void liveRouteValidatesCoordinates() throws Exception {
        mvc.perform(post("/api/live-route").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromLat\":0,\"fromLon\":0,\"toLat\":19.0,\"toLon\":72.8}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void chatRejectsEmptyMessagesAndAnswersOfflineWithoutAKey() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"  \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"where is the nearest shelter\",\"userLat\":19.06,\"userLon\":72.87}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("km away")));
    }

    @Test
    void shelterCapacityUpdatesAreValidated() throws Exception {
        mvc.perform(post("/api/shelters/1/capacity").header("X-Admin-Token", "test-token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"totalCapacity\":-5}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/shelters/999/capacity").header("X-Admin-Token", "test-token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"totalCapacity\":100}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void compareEndpointRunsAPreset() throws Exception {
        mvc.perform(post("/api/evacuation/compare").contentType(MediaType.APPLICATION_JSON).content("{\"scenarioId\":\"sion_flood\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scenario.id").value("sion_flood"))
                .andExpect(jsonPath("$.naive.strategy").value("NAIVE_NEAREST"))
                .andExpect(jsonPath("$.capacityAware.strategy").value("CAPACITY_AWARE"));
        mvc.perform(post("/api/evacuation/compare").contentType(MediaType.APPLICATION_JSON).content("{\"scenarioId\":\"nope\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void walkingAndTrainRoutesReturnAnItinerary() throws Exception {
        // Andheri -> Dadar: far enough that the train beats walking.
        String walk = "{\"fromLat\":19.1197,\"fromLon\":72.8464,\"toLat\":19.0178,\"toLon\":72.8478,\"mode\":\"WALK\"}";
        mvc.perform(post("/api/live-route").contentType(MediaType.APPLICATION_JSON).content(walk))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pathFound").value(true))
                .andExpect(jsonPath("$.travelMode").value("WALK"))
                .andExpect(jsonPath("$.legs[0].type").value("WALK"));

        String train = walk.replace("WALK", "TRANSIT");
        String json = mvc.perform(post("/api/live-route").contentType(MediaType.APPLICATION_JSON).content(train))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.travelMode").value("TRANSIT"))
                .andReturn().getResponse().getContentAsString();
        JsonNode legs = objectMapper.readTree(json).path("legs");
        boolean usesTrain = false;
        for (JsonNode leg : legs) usesTrain |= "TRAIN".equals(leg.path("type").asText());
        assertTrue(usesTrain, "Andheri to Dadar should use the suburban train: " + legs);
    }

    @Test
    void monsoonHotspotsCanBeActivatedAndListed() throws Exception {
        mvc.perform(get("/api/flood-hotspots")).andExpect(status().isOk())
                .andExpect(jsonPath("$.hotspots.length()").value(org.hamcrest.Matchers.greaterThan(5)))
                .andExpect(jsonPath("$.hotspots[0].residents").value(org.hamcrest.Matchers.greaterThan(1000)));
        mvc.perform(get("/api/flood-risk")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThan(100)))
                .andExpect(jsonPath("$[0][2]").value(org.hamcrest.Matchers.greaterThanOrEqualTo(80.0)));
        mvc.perform(post("/api/disasters/monsoon")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/disasters/monsoon").header("X-Admin-Token", "test-token"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/graph/stats")).andExpect(status().isOk())
                .andExpect(jsonPath("$.lowLyingEdgesSlowed").value(org.hamcrest.Matchers.greaterThan(0)));
        mvc.perform(get("/api/rail/stations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThan(20)));
    }

    @Test
    void evaluationEndpointsValidateInput() throws Exception {
        mvc.perform(post("/api/evaluation/monte-carlo").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scenarioId\":\"sion_flood\",\"runs\":1000}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/evaluation/monte-carlo").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scenarioId\":\"sion_flood\",\"runs\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.CAPACITY_AWARE.housedPercent.n").value(3));
    }

    @Test
    void liveEndpointBundlesEverythingTheUiPolls() throws Exception {
        mvc.perform(get("/api/live")).andExpect(status().isOk())
                .andExpect(jsonPath("$.config.coverageBounds").isArray())
                .andExpect(jsonPath("$.shelters.length()").value(org.hamcrest.Matchers.greaterThan(50)))
                .andExpect(jsonPath("$.disasters").isArray())
                .andExpect(jsonPath("$.stations.length()").value(org.hamcrest.Matchers.greaterThan(20)));
    }

    @Test
    void configAndHealthAreExposed() throws Exception {
        mvc.perform(get("/api/config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.operatorTokenRequired").value(true))
                .andExpect(jsonPath("$.liveTrafficEnabled").value(false));
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void operatorTokenCanBeVerified() throws Exception {
        mvc.perform(post("/api/operator/verify")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/operator/verify").header("X-Admin-Token", "wrong")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/operator/verify").header("X-Admin-Token", "test-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(true));
    }

    @Test
    void drillNeedsTheOperatorToken() throws Exception {
        mvc.perform(post("/api/shelters/demo/drill")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/shelters/demo/drill").header("X-Admin-Token", "test-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.drill.active").value(true));
        mvc.perform(delete("/api/shelters/demo/drill").header("X-Admin-Token", "test-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.drill.active").value(false));
        mvc.perform(post("/api/shelters/demo").header("X-Admin-Token", "test-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}")).andExpect(status().isOk());
    }

    @Test
    void sharedTrackStaysOnOneLine() throws Exception {
        // Andheri -> Dadar: Harbour and Western lines share the track to Mahim, but one Western Line train does it all.
        String body = "{\"fromLat\":19.1197,\"fromLon\":72.8464,\"toLat\":19.0178,\"toLon\":72.8478,\"mode\":\"TRANSIT\"}";
        String json = mvc.perform(post("/api/live-route").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode trains = objectMapper.createArrayNode();
        for (JsonNode leg : objectMapper.readTree(json).path("legs")) {
            if ("TRAIN".equals(leg.path("type").asText())) ((com.fasterxml.jackson.databind.node.ArrayNode) trains).add(leg);
        }
        assertEquals(1, trains.size(), "expected one train ride: " + json);
        assertEquals("Western Line", trains.get(0).path("line").asText());
        assertEquals("Dadar", trains.get(0).path("toName").asText());
        assertEquals(trains.get(0).path("stops").asInt() + 1, trains.get(0).path("stations").size());
    }

    @Test
    void requestsForwardedFromTheVercelSiteAreAccepted() throws Exception {
        // Vercel's rewrite passes the browser's Origin header on; POSTs from the site must not get 403.
        String body = "{\"fromLat\":19.0178,\"fromLon\":72.8478,\"toLat\":19.0650,\"toLon\":72.8790}";
        mvc.perform(post("/api/live-route").header("Origin", "https://disaster-evacuation.vercel.app")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post("/api/live-route").header("Origin", "https://evil.example.com")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }
}
