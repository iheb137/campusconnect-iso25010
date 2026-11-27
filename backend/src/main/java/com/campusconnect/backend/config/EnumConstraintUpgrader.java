package com.campusconnect.backend.config;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.campusconnect.backend.entity.AuditAction;

/**
 * Met à jour la contrainte CHECK de la colonne {@code audit_logs.action}.
 * <p>
 * Hibernate ({@code ddl-auto=update}) crée cette contrainte avec les valeurs de l'énumération au moment
 * de la création de la table, mais ne la modifie plus ensuite : une base créée avant l'ajout d'une action
 * (par exemple {@code USER_DELETED}) refuserait la nouvelle valeur. La contrainte est donc recréée au
 * démarrage avec la liste à jour, ce qui garde la validation côté base.
 */
@Component
@Order(0)
public class EnumConstraintUpgrader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EnumConstraintUpgrader.class);

    private final JdbcTemplate jdbcTemplate;

    public EnumConstraintUpgrader(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        String values = Arrays.stream(AuditAction.values())
                .map(action -> "'" + action.name() + "'")
                .collect(Collectors.joining(", "));
        jdbcTemplate.execute("ALTER TABLE audit_logs DROP CONSTRAINT IF EXISTS audit_logs_action_check");
        jdbcTemplate.execute("ALTER TABLE audit_logs ADD CONSTRAINT audit_logs_action_check CHECK (action IN (" + values + "))");
        log.debug("Contrainte audit_logs_action_check à jour ({} actions)", AuditAction.values().length);
    }
}
