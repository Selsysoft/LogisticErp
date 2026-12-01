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

  /** Tenant V91 (Paket 15 K3): dolu şemada dorse kümesi ve kritik gün varsayılanı, CMR poliçesi. */
  @Test
  void v91AddsTrailerSetCriticalDaysAndCmrPolicyType() {
    String schema = "fsmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(schema, "90").migrate();
    jdbc.update(
        "update \"%s\".fleet_settings set required_vehicle_documents = 'INSPECTION,EXHAUST'"
            .formatted(schema));

    flyway(schema, "91").migrate();

    Map<String, Object> row =
        jdbc.queryForMap(
            ("select required_vehicle_documents, required_trailer_documents, critical_days"
                    + " from \"%s\".fleet_settings")
                .formatted(schema));
    assertThat(row)
        .containsEntry("required_vehicle_documents", "INSPECTION,EXHAUST")
        .containsEntry("required_trailer_documents", "INSPECTION,KASKO,CMR_INSURANCE")
        .containsEntry("critical_days", 7);
    assertThat(
            jdbc.queryForObject(
                "select pg_get_constraintdef(oid) from pg_constraint where conname ="
                    + " 'vehicle_policy_type_ck' and connamespace = ?::regnamespace",
                String.class,
                schema))
        .contains("CMR_INSURANCE");
    assertThatThrownBy(
            () ->
                jdbc.update("update \"%s\".fleet_settings set critical_days = 0".formatted(schema)))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("fleet_settings_critical_days_ck");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from information_schema.columns where table_schema = ?"
                    + " and table_name = 'vehicle' and column_name in ('registered_company_id',"
                    + " 'authority_company_id', 'seyir_info', 'cooling_unit_brand',"
                    + " 'cooling_unit_model', 'cooling_unit_year', 'cooling_unit_serial')",
                Integer.class,
                schema))
        .isEqualTo(7);
  }

  /**
   * Tenant V91 göç güvenliği: dorsesi olan kiracıda dorse kümesi araç kümesiyle başlar (mevcut
   * dorse atamaları birden engellenmez); yalnız silinmiş dorsesi olan şema yeni varsayılanı alır.
   */
  @Test
  void v91KeepsVehicleSetForTenantsThatAlreadyHaveTrailers() {
    String withTrailer = "fsmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(withTrailer, "90").migrate();
    jdbc.update(
        "update \"%s\".fleet_settings set required_vehicle_documents = 'INSPECTION,EXHAUST'"
            .formatted(withTrailer));
    insertVehicle(withTrailer, "34MG01", "TRACTOR", false);
    insertVehicle(withTrailer, "34MG02", "TRAILER", false);

    String deletedOnly = "fsmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(deletedOnly, "90").migrate();
    insertVehicle(deletedOnly, "34MG03", "TRAILER", true);

    flyway(withTrailer, "91").migrate();
    flyway(deletedOnly, "91").migrate();

    assertThat(trailerSet(withTrailer)).isEqualTo("INSPECTION,EXHAUST");
    assertThat(trailerSet(deletedOnly)).isEqualTo("INSPECTION,KASKO,CMR_INSURANCE");
  }

  private void insertVehicle(String schema, String plate, String kind, boolean deleted) {
    jdbc.update(
        ("insert into \"%s\".vehicle (id, plate, kind, ownership, status, created_by, created_at,"
                + " updated_by, updated_at, deleted) values (?, ?, ?, 'OWNED', 'ACTIVE', 't',"
                + " now(), 't', now(), ?)")
            .formatted(schema),
        UUID.randomUUID(),
        plate,
        kind,
        deleted);
  }

  private String trailerSet(String schema) {
    return jdbc.queryForObject(
        "select required_trailer_documents from \"%s\".fleet_settings".formatted(schema),
        String.class);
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
