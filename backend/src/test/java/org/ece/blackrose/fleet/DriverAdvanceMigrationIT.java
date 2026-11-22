package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.ece.blackrose.AbstractIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Tenant V56 (P4b-B2a): avans talebi, olay, sürücü ödemesi ve şirket ayarı tabloları; dolu V55
 * şeması üzerine çalışır, kısıtlar ve bileşik iş yeri–şirket FK'sı (MX5) vardır.
 */
class DriverAdvanceMigrationIT extends AbstractIntegrationTest {

  @Autowired DataSource dataSource;
  @Autowired JdbcTemplate jdbc;

  @Test
  void v56CreatesTablesWithConstraintsOnTopOfV55() {
    String schema = "dvmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(schema, "55").migrate();
    flyway(schema, "56").migrate();

    List<String> constraints =
        jdbc.queryForList(
            "select c.conname from pg_constraint c join pg_namespace n on n.oid = c.connamespace"
                + " where n.nspname = ?",
            String.class,
            schema);
    assertThat(constraints)
        .contains(
            "driver_advance_request_reject_reason_ck",
            "driver_advance_request_paid_ck",
            "driver_advance_request_branch_company_fk",
            "driver_payment_branch_company_fk",
            "driver_payment_kind_ck");
    List<String> indexes =
        jdbc.queryForList(
            "select indexname from pg_indexes where schemaname = ?", String.class, schema);
    assertThat(indexes)
        .contains(
            "driver_advance_request_no_uq",
            "driver_advance_request_client_uq",
            "driver_advance_request_settlement_uq",
            "driver_payment_settlement_uq");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from information_schema.tables where table_schema = ?"
                    + " and table_name in ('driver_advance_request_event', 'company_setting')",
                Integer.class,
                schema))
        .isEqualTo(2);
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
