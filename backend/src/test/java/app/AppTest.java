package app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class AppTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void rejectsUnknownEventType() throws Exception {
        JdbcTemplate db = mock(JdbcTemplate.class);
        App app = new App(db);
        List<JsonNode> logs = mapper.readValue(
                "[{\"type\":\"dns\",\"timestamp\":\"2026-12-17T10:00:00Z\",\"raw\":\"query\"}]",
                mapper.getTypeFactory().constructCollectionType(List.class, JsonNode.class));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> app.ingest(logs));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void rejectsMissingTimestamp() throws Exception {
        JdbcTemplate db = mock(JdbcTemplate.class);
        App app = new App(db);
        List<JsonNode> logs = mapper.readValue(
                "[{\"type\":\"auth\",\"source_ip\":\"203.0.113.45\",\"raw\":\"failed login\"}]",
                mapper.getTypeFactory().constructCollectionType(List.class, JsonNode.class));

        assertThrows(ResponseStatusException.class, () -> app.ingest(logs));
    }

    @Test
    void rejectsInvalidIpAddress() throws Exception {
        JdbcTemplate db = mock(JdbcTemplate.class);
        App app = new App(db);
        List<JsonNode> logs = mapper.readValue(
                "[{\"type\":\"auth\",\"timestamp\":\"2026-12-17T10:00:00Z\",\"source_ip\":\"999.1.1.1\",\"raw\":\"failed login\"}]",
                mapper.getTypeFactory().constructCollectionType(List.class, JsonNode.class));

        assertThrows(ResponseStatusException.class, () -> app.ingest(logs));
    }

    @Test
    void healthReturnsDatabaseCount() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        when(db.queryForObject(eq("SELECT count(*) FROM event"), eq(Long.class))).thenReturn(16L);
        App app = new App(db);

        assertEquals(16L, app.health().get("events"));
    }
}
