package app;

import tools.jackson.databind.JsonNode;
import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.net.URISyntaxException;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
@RestController
public class App {
    private final JdbcTemplate db;
    App(JdbcTemplate db) { this.db = db; }

    public static void main(String[] args) { SpringApplication.run(App.class, args); }

    @PostConstruct
    void ensureSchema() {
        db.execute("ALTER TABLE event ADD COLUMN IF NOT EXISTS url_path text");
        db.execute("ALTER TABLE event ADD COLUMN IF NOT EXISTS http_status integer");
        db.execute("ALTER TABLE event ADD COLUMN IF NOT EXISTS process_name text");
        db.execute("ALTER TABLE event ADD COLUMN IF NOT EXISTS parent_process text");
        db.execute("ALTER TABLE event ADD COLUMN IF NOT EXISTS destination_ip inet");
    }

    @GetMapping("/api/health")
    Map<String, Object> health() {
        return Map.of("status", "ok", "events", db.queryForObject("SELECT count(*) FROM event", Long.class));
    }

    @PostMapping("/api/events")
    ResponseEntity<Map<String, Object>> ingest(@RequestBody List<JsonNode> logs) {
        if (logs == null || logs.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A non-empty JSON array is required");
        }
        if (logs.size() > 10000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A maximum of 10000 events is allowed");
        }

        List<NormalisedEvent> events = new ArrayList<>(logs.size());
        for (JsonNode log : logs) {
            try {
                events.add(normalise(log));
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
            }
        }

        String sql = """
            INSERT INTO event (id, ts, dataset, action, outcome, source_ip, user_name, host_name, raw,
                               url_path, http_status, process_name, parent_process, destination_ip)
            VALUES (?, ?, ?, ?, ?, ?::inet, ?, ?, ?, ?, ?, ?, ?, ?::inet)
            """;
        db.batchUpdate(sql, events, events.size(), (PreparedStatement ps, NormalisedEvent event) -> {
            ps.setString(1, event.id());
            ps.setTimestamp(2, Timestamp.from(event.timestamp()));
            ps.setString(3, event.dataset());
            setNullableString(ps, 4, event.action());
            setNullableString(ps, 5, event.outcome());
            setNullableString(ps, 6, event.sourceIp());
            setNullableString(ps, 7, event.userName());
            setNullableString(ps, 8, event.hostName());
            ps.setString(9, event.raw());
            setNullableString(ps, 10, event.urlPath());
            if (event.httpStatus() == null) ps.setNull(11, Types.INTEGER);
            else ps.setInt(11, event.httpStatus());
            setNullableString(ps, 12, event.processName());
            setNullableString(ps, 13, event.parentProcess());
            setNullableString(ps, 14, event.destinationIp());
        });
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("status", "created", "events", events.size()));
    }

    private NormalisedEvent normalise(JsonNode log) {
        if (log == null || log.isNull() || !log.isObject()) {
            throw new IllegalArgumentException("Each event must be a JSON object");
        }
        String dataset = text(log, "type", "dataset", "log_type");
        if (dataset == null) throw new IllegalArgumentException("Each event requires type");
        dataset = dataset.toLowerCase(Locale.ROOT);
        if (!List.of("auth", "web", "firewall", "endpoint").contains(dataset)) {
            throw new IllegalArgumentException("Invalid event type: " + dataset);
        }

        Instant timestamp = parseTimestamp(log);
        String sourceIp = firstText(log, "source_ip", "sourceIp", "source.ip");
        String destinationIp = firstText(log, "destination_ip", "destinationIp", "destination.ip", "dest_ip");
        validateIp(sourceIp, "source_ip");
        validateIp(destinationIp, "destination_ip");

        Integer httpStatus = null;
        JsonNode statusNode = firstNode(log, "http_status", "httpStatus", "status_code", "response.status");
        if (statusNode != null && !statusNode.isNull()) {
            if (!statusNode.isIntegralNumber() && statusNode.isTextual()) {
                try { httpStatus = Integer.parseInt(statusNode.textValue().trim()); }
                catch (NumberFormatException ex) { throw new IllegalArgumentException("Invalid http_status"); }
            } else if (statusNode.isIntegralNumber()) {
                httpStatus = statusNode.intValue();
            } else {
                throw new IllegalArgumentException("Invalid http_status");
            }
            if (httpStatus < 100 || httpStatus > 599) throw new IllegalArgumentException("Invalid http_status");
        }

        String raw;
        JsonNode rawNode = firstNode(log, "raw", "message");
        if (rawNode != null) {
            raw = rawNode.isTextual() ? rawNode.textValue() : rawNode.toString();
            if (raw.isBlank()) throw new IllegalArgumentException("raw log must not be blank");
        } else {
            raw = log.toString();
        }

        String action = firstText(log, "action", "event.action");
        String outcome = firstText(log, "outcome", "event.outcome");
        String userName = firstText(log, "user_name", "userName", "user", "user.name", "username");
        String hostName = firstText(log, "host_name", "hostName", "host", "host.name");
        String urlPath = firstText(log, "url_path", "urlPath", "url.path", "request_url", "path");
        if (urlPath != null && urlPath.startsWith("http")) {
            try { urlPath = new URI(urlPath).getPath(); } catch (URISyntaxException ignored) {}
        }
        String processName = firstText(log, "process_name", "processName", "process.name");
        String parentProcess = firstText(log, "parent_process", "parentProcess", "process.parent.name",
                "parent_process_name");

        if (action == null) action = switch (dataset) {
            case "auth" -> "login";
            case "web" -> "http_request";
            case "firewall" -> "network_connection";
            default -> "process_start";
        };
        if (outcome == null) {
            if ("auth".equals(dataset)) {
                String status = firstText(log, "success", "status");
                if ("false".equalsIgnoreCase(status) || "failure".equalsIgnoreCase(status)
                        || "failed".equalsIgnoreCase(status)) outcome = "failure";
                else outcome = "success";
            } else if ("web".equals(dataset) && httpStatus != null) {
                outcome = httpStatus < 400 ? "success" : "failure";
            } else if ("firewall".equals(dataset)) {
                String status = firstText(log, "status", "result", "decision");
                outcome = status != null && status.toLowerCase(Locale.ROOT).matches("allow|allowed|permit|permitted")
                        ? "success" : "failure";
            } else {
                outcome = firstText(log, "status", "result");
                if (outcome != null) {
                    outcome = outcome.toLowerCase(Locale.ROOT).matches("ok|success|succeeded|running")
                            ? "success" : "failure";
                }
            }
        }
        outcome = outcome == null ? null : outcome.toLowerCase(Locale.ROOT);

        return new NormalisedEvent(UUID.randomUUID().toString(), timestamp, dataset, action, outcome,
                sourceIp, userName, hostName, raw, urlPath, httpStatus, processName, parentProcess, destinationIp);
    }

    private static Instant parseTimestamp(JsonNode log) {
        JsonNode node = firstNode(log, "timestamp", "@timestamp", "ts", "time");
        if (node == null || node.isNull()) throw new IllegalArgumentException("Each event requires timestamp");
        try {
            if (node.isIntegralNumber()) {
                long value = node.longValue();
                return value > 100000000000L ? Instant.ofEpochMilli(value) : Instant.ofEpochSecond(value);
            }
            String value = node.textValue();
            if (value == null) throw new IllegalArgumentException("Invalid timestamp");
            try { return Instant.parse(value); }
            catch (Exception ex) { return OffsetDateTime.parse(value).toInstant(); }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid timestamp");
        }
    }

    private static String text(JsonNode node, String... names) {
        String value = firstText(node, names);
        return value;
    }

    private static JsonNode firstNode(JsonNode node, String... names) {
        for (String name : names) {
            JsonNode found = dotted(node, name);
            if (found != null && !found.isNull()) return found;
        }
        return null;
    }

    private static String firstText(JsonNode node, String... names) {
        JsonNode found = firstNode(node, names);
        if (found == null) return null;
        if (found.isTextual()) return found.textValue();
        if (found.isBoolean() || found.isIntegralNumber()) return found.asText();
        return null;
    }

    private static JsonNode dotted(JsonNode node, String path) {
        JsonNode current = node;
        for (String part : path.split("\\.")) {
            if (current == null || !current.isObject() || !current.has(part)) return null;
            current = current.get(part);
        }
        return current;
    }

    private static void validateIp(String ip, String field) {
        if (ip == null) return;
        if (ip.indexOf(':') >= 0) {
            if (!ip.matches("[0-9A-Fa-f:.]+")) throw new IllegalArgumentException("Invalid " + field);
            return;
        }
        String[] octets = ip.split("\\.", -1);
        if (octets.length != 4) throw new IllegalArgumentException("Invalid " + field);
        for (String octet : octets) {
            if (!octet.matches("\\d{1,3}") || Integer.parseInt(octet) > 255) {
                throw new IllegalArgumentException("Invalid " + field);
            }
        }
    }

    private static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null) ps.setNull(index, Types.VARCHAR);
        else ps.setString(index, value);
    }

    private record NormalisedEvent(String id, Instant timestamp, String dataset, String action, String outcome,
                                   String sourceIp, String userName, String hostName, String raw, String urlPath,
                                   Integer httpStatus, String processName, String parentProcess, String destinationIp) {}
}
