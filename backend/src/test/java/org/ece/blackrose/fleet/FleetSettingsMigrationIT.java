package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.ece.blackrose.AbstractIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Tenant V51 (DA-1 1.7): dolu şemada {@code block_on_expired} politikaya taşınır, varsayılan
 * zorunlu belge kümesi eski sabit kümedir, politika kısıtı korunur.
 */
class FleetSettingsMigrationIT extends AbstractIntegrationTest {

  @Autowired DataSource dataSource;
  @Autowired JdbcTemplate jdbc;

  @Test
  void blockOnExpiredFalseBecomesWarnAndDefaultSetsAreKept() {
    String schema = "fsmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(schema, "50").migrate();
    jdbc.update("update \"%s\".fleet_settings set block_on_expired = false".formatted(schema));

    flyway(schema, "51").migrate();

    Map<String, Object> row =
        jdbc.queryForMap(
            ("select document_policy, required_vehicle_documents, required_driver_documents,"
                    + " personnel_documents_required from \"%s\".fleet_settings")
                .formatted(schema));
    assertThat(row)
        .containsEntry("document_policy", "WARN")
        .containsEntry("required_vehicle_documents", "INSPECTION,TRAFFIC_INSURANCE")
        .containsEntry("required_driver_documents", "LICENSE,SRC,PSYCHOTECHNIC")
        .containsEntry("personnel_documents_required", false);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from information_schema.columns where table_schema = ?"
                    + " and table_name = 'fleet_settings' and column_name = 'block_on_expired'",
                Integer.class,
                schema))
        .isZero();
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "update \"%s\".fleet_settings set document_policy = 'MAYBE'".formatted(schema)))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("fleet_settings_document_policy_ck");
  }

  @Test
  void emptySchemaDefaultsToBlock() {
    String schema = "fsmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(schema, "51").migrate();
    assertThat(
            jdbc.queryForObject(
                "select document_policy from \"%s\".fleet_settings".formatted(schema),
                String.class))
        .isEqualTo("BLOCK");
  }

  private Flyway flyway(String schema, String target) {
    return Flyway.configure()
        .dataSource(dataSource)
        .schemas(schema)
        .defaultSchema(schema)
        .locations("classpath:db/migration/tenant")
        .target(target)
        .load();
  }
}
