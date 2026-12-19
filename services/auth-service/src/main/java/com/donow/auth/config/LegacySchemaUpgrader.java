package com.donow.auth.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Hibernate {@code ddl-auto: update} adds new columns but never relaxes existing ones. Google-only
 * accounts need {@code auth_users.password_hash} to be nullable, so this idempotent, non-destructive
 * check drops the legacy {@code NOT NULL} once on MySQL databases created before Google Sign-In.
 */
@Component
public class LegacySchemaUpgrader {

    private static final Logger log = LoggerFactory.getLogger(LegacySchemaUpgrader.class);

    static final String CHECK_SQL = """
            SELECT IS_NULLABLE FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'auth_users' AND COLUMN_NAME = 'password_hash'""";
    static final String ALTER_SQL = "ALTER TABLE auth_users MODIFY COLUMN password_hash VARCHAR(100) NULL";

    private final JdbcTemplate jdbcTemplate;

    public LegacySchemaUpgrader(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void relaxPasswordHashNotNull() {
        try {
            List<String> result = jdbcTemplate.queryForList(CHECK_SQL, String.class);
            if (!result.isEmpty() && "NO".equalsIgnoreCase(result.get(0))) {
                jdbcTemplate.execute(ALTER_SQL);
                log.info("Schema upgrade: auth_users.password_hash is now nullable (Google-only accounts)");
            }
        } catch (RuntimeException ex) {
            log.warn("Could not verify auth_users.password_hash nullability ({}). Run manually: {}",
                    ex.getMessage(), ALTER_SQL);
        }
    }
}
