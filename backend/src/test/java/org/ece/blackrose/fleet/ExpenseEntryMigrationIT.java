package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.ece.blackrose.AbstractIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Tenant V58 (P4b-B3): dolu V57 şeması üzerine çalışır. Mevcut araç masrafı {@code paid_by}'ı
 * tedarikçi/kasa alanından alır; mevcut sürücü masrafı seferin iş yeri ve şirketini, kanal
 * DRIVER_PWA alır; yeni gider kalemleri eklenir.
 */
class ExpenseEntryMigrationIT extends AbstractIntegrationTest {

  @Autowired DataSource dataSource;
  @Autowired JdbcTemplate jdbc;

  @Test
  void v58BackfillsExistingExpensesOnTopOfV57() {
    String schema = "exmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(schema, "57").migrate();

    String company =
        jdbc.queryForObject(
            "select id::text from " + schema + ".company where is_default", String.class);
    UUID branch = UUID.randomUUID();
    UUID account = UUID.randomUUID();
    UUID driver = UUID.randomUUID();
    UUID vehicle = UUID.randomUUID();
    UUID shipment = UUID.randomUUID();
    UUID vehicleExpense = UUID.randomUUID();
    UUID driverExpense = UUID.randomUUID();
    String audit = "'mig', now(), 'mig', now()";
    jdbc.update(
        ("insert into %s.branch (id, company_id, code, name, created_by, created_at, updated_by,"
                + " updated_at) values (?, ?::uuid, 'B1', 'Merkez', "
                + audit
                + ")")
            .formatted(schema),
        branch,
        company);
    jdbc.update(
        ("insert into %s.account (id, code, name, type, sub_group, created_by, created_at,"
                + " updated_by, updated_at) values (?, 'T1', 'Tedarikçi', 'SUPPLIER', (select code"
                + " from %s.account_group where account_type = 'SUPPLIER' limit 1), "
                + audit
                + ")")
            .formatted(schema, schema),
        account);
    jdbc.update(
        ("insert into %s.driver (id, code, full_name, status, account_id, branch_id, created_by,"
                + " created_at, updated_by, updated_at) values (?, 'S1', 'Sürücü', 'ACTIVE', ?, ?, "
                + audit
                + ")")
            .formatted(schema),
        driver,
        account,
        branch);
    jdbc.update(
        ("insert into %s.vehicle (id, plate, kind, ownership, status, created_by, created_at,"
                + " updated_by, updated_at) values (?, '34MIG01', 'TRUCK', 'OWNED', 'ACTIVE', "
                + audit
                + ")")
            .formatted(schema),
        vehicle);
    jdbc.update(
        ("insert into %s.shipment (id, number, status, branch_id, account_id, origin, destination,"
                + " planned_pickup, planned_delivery, currency, net_amount, vat_amount,"
                + " withholding_amount, total_amount, breakdown, created_by, created_at,"
                + " updated_by, updated_at) values (?, 'S-1', 'PLANNED', ?, ?, 'A', 'B', now(),"
                + " now(), 'TRY', 0, 0, 0, 0, '[]', "
                + audit
                + ")")
            .formatted(schema),
        shipment,
        branch,
        account);
    jdbc.update(
        ("insert into %s.vehicle_expense (id, vehicle_id, kind, expense_date, amount, currency,"
                + " tl_amount, branch_id, company_id, supplier_account_id, created_by, created_at,"
                + " updated_by, updated_at) values (?, ?, 'REPAIR', current_date, 100, 'TRY', 100,"
                + " ?, ?::uuid, ?, "
                + audit
                + ")")
            .formatted(schema),
        vehicleExpense,
        vehicle,
        branch,
        company,
        account);
    jdbc.update(
        ("insert into %s.driver_expense (id, driver_id, shipment_id, kind, amount, currency,"
                + " expense_date, status, created_by, created_at, updated_by, updated_at) values"
                + " (?, ?, ?, 'FUEL', 50, 'TRY', current_date, 'PENDING', "
                + audit
                + ")")
            .formatted(schema),
        driverExpense,
        driver,
        shipment);

    flyway(schema, "58").migrate();

    assertThat(
            jdbc.queryForObject(
                "select paid_by from " + schema + ".vehicle_expense where id = ?",
                String.class,
                vehicleExpense))
        .isEqualTo("SUPPLIER");
    Map<String, Object> row =
        jdbc.queryForMap(
            "select branch_id, company_id::text as company, channel, shipment_id from "
                + schema
                + ".driver_expense where id = ?",
            driverExpense);
    assertThat(row.get("branch_id")).isEqualTo(branch);
    assertThat(row.get("company")).isEqualTo(company);
    assertThat(row.get("channel")).isEqualTo("DRIVER_PWA");

    List<String> constraints =
        jdbc.queryForList(
            "select c.conname from pg_constraint c join pg_namespace n on n.oid = c.connamespace"
                + " where n.nspname = ?",
            String.class,
            schema);
    assertThat(constraints)
        .contains(
            "vehicle_expense_paid_by_ck",
            "vehicle_expense_driver_paid_ck",
            "driver_expense_branch_company_fk",
            "driver_expense_channel_ck");
    assertThat(
            jdbc.queryForList(
                "select code from " + schema + ".expense_item where deleted = false", String.class))
        .contains("WASH", "PARKING", "VEHICLE_OTHER", "TOLL", "FINE");
    // Sürücü masrafında sefer artık zorunlu değil.
    assertThat(
            jdbc.queryForObject(
                "select is_nullable from information_schema.columns where table_schema = ?"
                    + " and table_name = 'driver_expense' and column_name = 'shipment_id'",
                String.class,
                schema))
        .isEqualTo("YES");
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
