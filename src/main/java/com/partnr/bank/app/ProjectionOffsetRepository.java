package com.partnr.bank.app;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectionOffsetRepository {
    private final JdbcTemplate jdbcTemplate;

    public ProjectionOffsetRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long getOffset(String projectionName) {
        Long value = jdbcTemplate.query(
                "SELECT last_processed_global_position FROM projection_offsets WHERE projection_name = ?",
                rs -> rs.next() ? rs.getLong(1) : null,
                projectionName
        );
        return value == null ? 0L : value;
    }

    public void updateOffset(String projectionName, long globalPosition) {
        jdbcTemplate.update(
                """
                INSERT INTO projection_offsets(projection_name, last_processed_global_position)
                VALUES (?, ?)
                ON CONFLICT (projection_name)
                DO UPDATE SET
                    last_processed_global_position = GREATEST(projection_offsets.last_processed_global_position, EXCLUDED.last_processed_global_position),
                    updated_at = NOW()
                """,
                projectionName,
                globalPosition
        );
    }

    public void resetAll() {
        jdbcTemplate.update("DELETE FROM projection_offsets");
    }

    public Optional<Long> getOffsetOptional(String projectionName) {
        Long value = jdbcTemplate.query(
                "SELECT last_processed_global_position FROM projection_offsets WHERE projection_name = ?",
                rs -> rs.next() ? rs.getLong(1) : null,
                projectionName
        );
        return Optional.ofNullable(value);
    }
}
