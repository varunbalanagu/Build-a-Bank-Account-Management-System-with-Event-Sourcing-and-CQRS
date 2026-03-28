package com.partnr.bank.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.partnr.bank.domain.NewEvent;
import com.partnr.bank.domain.StoredEvent;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EventStoreRepository {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public EventStoreRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public List<StoredEvent> loadByAggregate(String aggregateId, int afterEventNumber) {
        String sql = """
                SELECT event_id, aggregate_id, aggregate_type, event_type, event_data,
                       event_number, timestamp, version, global_position
                FROM events
                WHERE aggregate_id = ? AND event_number > ?
                ORDER BY event_number ASC
                """;
        return jdbcTemplate.query(sql, this::mapEvent, aggregateId, afterEventNumber);
    }

    public List<StoredEvent> loadByAggregateUntilTime(String aggregateId, String timestampIso8601) {
        String sql = """
                SELECT event_id, aggregate_id, aggregate_type, event_type, event_data,
                       event_number, timestamp, version, global_position
                FROM events
                WHERE aggregate_id = ? AND timestamp <= ?::timestamptz
                ORDER BY event_number ASC
                """;
        return jdbcTemplate.query(sql, this::mapEvent, aggregateId, timestampIso8601);
    }

    public List<StoredEvent> loadAllEventsGlobalOrder() {
        String sql = """
                SELECT event_id, aggregate_id, aggregate_type, event_type, event_data,
                       event_number, timestamp, version, global_position
                FROM events
                ORDER BY global_position ASC
                """;
        return jdbcTemplate.query(sql, this::mapEvent);
    }

    public int countByAggregate(String aggregateId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM events WHERE aggregate_id = ?",
                Integer.class,
                aggregateId
        );
        return count == null ? 0 : count;
    }

    public long countAll() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM events", Long.class);
        return count == null ? 0L : count;
    }

    public int currentAggregateVersion(String aggregateId) {
        Integer version = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(event_number), 0) FROM events WHERE aggregate_id = ?",
                Integer.class,
                aggregateId
        );
        return version == null ? 0 : version;
    }

    public List<StoredEvent> append(String aggregateId, String aggregateType, int expectedVersion, List<NewEvent> events) {
        int actualVersion = currentAggregateVersion(aggregateId);
        if (actualVersion != expectedVersion) {
            throw new ApiException(409, "Concurrency conflict while appending events.");
        }

        for (int i = 0; i < events.size(); i++) {
            NewEvent event = events.get(i);
            int eventNumber = expectedVersion + i + 1;
            jdbcTemplate.update(
                    """
                    INSERT INTO events(event_id, aggregate_id, aggregate_type, event_type, event_data, event_number, version)
                    VALUES (?, ?, ?, ?, ?::jsonb, ?, ?)
                    """,
                    UUID.randomUUID(),
                    aggregateId,
                    aggregateType,
                    event.eventType(),
                    toJson(event),
                    eventNumber,
                    event.version()
            );
        }

        return loadByAggregate(aggregateId, expectedVersion);
    }

    public Optional<StoredEvent> findByAggregateAndEventNumber(String aggregateId, int eventNumber) {
        String sql = """
                SELECT event_id, aggregate_id, aggregate_type, event_type, event_data,
                       event_number, timestamp, version, global_position
                FROM events
                WHERE aggregate_id = ? AND event_number = ?
                """;
        List<StoredEvent> result = jdbcTemplate.query(sql, this::mapEvent, aggregateId, eventNumber);
        return result.stream().findFirst();
    }

    private String toJson(NewEvent event) {
        try {
            return objectMapper.writeValueAsString(event.eventData());
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to serialize event data", ex);
        }
    }

    private StoredEvent mapEvent(ResultSet rs, int rowNum) throws SQLException {
        try {
            return new StoredEvent(
                    UUID.fromString(rs.getString("event_id")),
                    rs.getString("aggregate_id"),
                    rs.getString("aggregate_type"),
                    rs.getString("event_type"),
                    objectMapper.readTree(rs.getString("event_data")),
                    rs.getInt("event_number"),
                    rs.getObject("timestamp", java.time.OffsetDateTime.class),
                    rs.getInt("version"),
                    rs.getLong("global_position")
            );
        } catch (Exception ex) {
            throw new SQLException("Failed to map event row", ex);
        }
    }
}
