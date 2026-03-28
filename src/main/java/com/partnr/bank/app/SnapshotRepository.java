package com.partnr.bank.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.partnr.bank.domain.SnapshotRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SnapshotRepository {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public SnapshotRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public Optional<SnapshotRecord> latestForAggregate(String aggregateId) {
        String sql = """
                SELECT snapshot_id, aggregate_id, snapshot_data, last_event_number
                FROM snapshots
                WHERE aggregate_id = ?
                """;
        return jdbcTemplate.query(sql, this::mapSnapshot, aggregateId).stream().findFirst();
    }

    public void upsert(String aggregateId, JsonNode snapshotData, int lastEventNumber) {
        jdbcTemplate.update(
                """
                INSERT INTO snapshots(snapshot_id, aggregate_id, snapshot_data, last_event_number)
                VALUES (?, ?, ?::jsonb, ?)
                ON CONFLICT (aggregate_id)
                DO UPDATE SET
                    snapshot_data = EXCLUDED.snapshot_data,
                    last_event_number = EXCLUDED.last_event_number,
                    created_at = NOW()
                """,
                UUID.randomUUID(),
                aggregateId,
                toJson(snapshotData),
                lastEventNumber
        );
    }

    private String toJson(JsonNode jsonNode) {
        try {
            return objectMapper.writeValueAsString(jsonNode);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to serialize snapshot data", ex);
        }
    }

    private SnapshotRecord mapSnapshot(ResultSet rs, int rowNum) throws SQLException {
        try {
            return new SnapshotRecord(
                    UUID.fromString(rs.getString("snapshot_id")),
                    rs.getString("aggregate_id"),
                    objectMapper.readTree(rs.getString("snapshot_data")),
                    rs.getInt("last_event_number")
            );
        } catch (Exception ex) {
            throw new SQLException("Failed to map snapshot row", ex);
        }
    }
}
