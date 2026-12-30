package org.yearup.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// What a deployment gets when it does not set API_DOCS_ENABLED.
// Set explicitly so that a developer's own API_DOCS_ENABLED cannot interfere;
// defaultValue_shouldBeOff checks the default itself.
@TestPropertySource(properties = "API_DOCS_ENABLED=false")
class ProductionDefaultsTest extends RealConfigurationTestBase
{
    // ==========================================
    // API DOCUMENTATION
    // ==========================================

    @Test
    void defaultValue_shouldBeOff() throws Exception
    {
        String properties = Files.readString(
                Path.of("src/main/resources/application.properties"));

        assertTrue(properties.contains(
                "springdoc.api-docs.enabled=${API_DOCS_ENABLED:false}"));
        assertTrue(properties.contains(
                "springdoc.swagger-ui.enabled=${API_DOCS_ENABLED:false}"));
    }

    @ParameterizedTest
    @FieldSource("API_DOCS_URLS")
    void apiDocs_shouldBeBlocked(String url) throws Exception
    {
        assertEquals(401, statusOf(url));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void apiDocs_shouldBeBlockedEvenForAdministrators() throws Exception
    {
        for (String url : API_DOCS_URLS)
        {
            assertEquals(403, statusOf(url), url);
        }
    }

    @Test
    void apiDocs_shouldNotBeReachableThroughAnEncodedPath() throws Exception
    {
        assertEquals(401, mockMvc.perform(
                        get(URI.create("/%6Fpenapi.yaml")))
                .andReturn().getResponse().getStatus());
    }

    @Test
    void publicAndProtectedEndpoints_shouldKeepTheirRules() throws Exception
    {
        for (String url : new String[]{"/products", "/categories",
                "/countries", "/recipes"})
        {
            assertEquals(200, statusOf(url), url);
        }

        assertEquals(401, statusOf("/cart"));
        assertEquals(401, statusOf("/profile"));
    }

    // ==========================================
    // HEALTH
    // ==========================================

    @Test
    void health_shouldReturnOnlyTheStatus() throws Exception
    {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"status\":\"UP\"}"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void health_shouldHideDetailsFromAdministratorsToo() throws Exception
    {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(content().string("{\"status\":\"UP\"}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/env", "/configprops", "/beans", "/heapdump",
            "/mappings", "/metrics", "/loggers", "/info", "/health/db",
            "/health/liveness", "/shutdown"})
    void otherActuatorPaths_shouldBeBlocked(String path) throws Exception
    {
        assertEquals(401, statusOf("/actuator" + path));
    }

    @Test
    void health_shouldBeReadOnly() throws Exception
    {
        mockMvc.perform(post("/actuator/health"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidToken_shouldNotBreakTheHealthCheck() throws Exception
    {
        mockMvc.perform(get("/actuator/health")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isOk());
    }
}
