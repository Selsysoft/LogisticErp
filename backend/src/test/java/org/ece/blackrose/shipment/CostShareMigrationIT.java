package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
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
 * Tenant V59 (P4b-B4): dolu V58 şeması üzerine çalışır. V54 "müşteriye yansıtılacak" satırları
 * {@code cost_share}'e göçer (kaynak başına tek CUSTOMER payı, %100): sefer gideri TRIP_COST,
 * sefere bağlı araç masrafı ve sefersiz araç masrafı VEHICLE_EXPENSE kaynağıyla. Faturadaki gider
 * INVOICED olur ve fatura kalemi paya bağlanır; ters çevrilmiş gider göçmez. Faturalanabilir tutar
 * göçten önce ve sonra aynıdır.
 */
class CostShareMigrationIT extends AbstractIntegrationTest {

  private static final String AUDIT = "'mig', now(), 'mig', now()";

  @Autowired DataSource dataSource;
  @Autowired JdbcTemplate jdbc;

  @Test
  void v59MigratesRebillRowsToCostSharesOnTopOfV58() {
    String schema = "csmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(schema, "58").migrate();

    String company =
        jdbc.queryForObject(
            "select id::text from " + schema + ".company where is_default", String.class);
    UUID branch = UUID.randomUUID();
    UUID customer = UUID.randomUUID();
    UUID supplier = UUID.randomUUID();
    UUID vehicle = UUID.randomUUID();
    UUID shipment = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.branch (id, company_id, code, name, created_by, created_at, updated_by,"
                + " updated_at) values (?, ?::uuid, 'B1', 'Merkez', "
                + AUDIT
                + ")")
            .formatted(schema),
        branch,
        company);
    UUID otherBranch = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.branch (id, company_id, code, name, created_by, created_at, updated_by,"
                + " updated_at) values (?, ?::uuid, 'B2', 'Şube', "
                + AUDIT
                + ")")
            .formatted(schema),
        otherBranch,
        company);
    account(schema, customer, "M1", "CUSTOMER");
    account(schema, supplier, "T1", "SUPPLIER");
    jdbc.update(
        ("insert into %s.vehicle (id, plate, kind, ownership, status, created_by, created_at,"
                + " updated_by, updated_at) values (?, '34CS01', 'TRUCK', 'OWNED', 'ACTIVE', "
                + AUDIT
                + ")")
            .formatted(schema),
        vehicle);
    jdbc.update(
        ("insert into %s.shipment (id, number, status, branch_id, account_id, origin, destination,"
                + " planned_pickup, planned_delivery, currency, net_amount, vat_amount,"
                + " withholding_amount, total_amount, breakdown, created_by, created_at,"
                + " updated_by, updated_at) values (?, 'S-1', 'DELIVERED', ?, ?, 'A', 'B', now(),"
                + " now(), 'TRY', 1000, 0, 0, 1000, '[]', "
                + AUDIT
                + ")")
            .formatted(schema),
        shipment,
        branch,
        customer);

    UUID openCost = tripCost(schema, shipment, supplier, null, "200", "CUSTOMER", customer, "OPEN");
    UUID billedCost =
        tripCost(schema, shipment, supplier, null, "150", "CUSTOMER", customer, "OPEN");
    UUID oursCost = tripCost(schema, shipment, supplier, null, "90", "OURS", null, "OPEN");
    UUID reversedCost =
        tripCost(schema, shipment, supplier, null, "70", "CUSTOMER", customer, "REVERSED");
    // Sefere bağlı araç masrafı başka iş yerinde girilmiş: pay masrafın iş yerini alır (yeni
    // kayıtlarla aynı).
    UUID linkedExpense = vehicleExpense(schema, vehicle, otherBranch, company, "120", customer);
    UUID linkedCost =
        tripCost(schema, shipment, null, linkedExpense, "120", "CUSTOMER", customer, "OPEN");
    UUID looseExpense = vehicleExpense(schema, vehicle, branch, company, "300", customer);
    UUID invoice = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.freight_invoice (id, number, shipment_id, account_id, branch_id,"
                + " company_id, invoice_date, due_date, currency, net_amount, vat_amount,"
                + " withholding_amount, total_amount, net_tl, status, created_by, created_at,"
                + " updated_by, updated_at) values (?, 'F-1', ?, ?, ?, ?::uuid, current_date,"
                + " current_date, 'TRY', 1150, 0, 0, 1150, 1150, 'ISSUED', "
                + AUDIT
                + ")")
            .formatted(schema),
        invoice,
        shipment,
        customer,
        branch,
        company);
    UUID line = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.freight_invoice_line (id, invoice_id, trip_cost_id, description,"
                + " currency, net_amount, vat_amount, withholding_amount, total_amount,"
                + " created_by, created_at, updated_by, updated_at) values (?, ?, ?, 'x', 'TRY',"
                + " 150, 0, 0, 150, "
                + AUDIT
                + ")")
            .formatted(schema),
        line,
        invoice,
        billedCost);
    BigDecimal before = unbilledBefore(schema);

    flyway(schema, "59").migrate();

    List<Map<String, Object>> shares =
        jdbc.queryForList(
            "select source_type, source_id, party, account_id, basis, percent, amount, currency,"
                + " tl_amount, status, branch_id, company_id::text as company from "
                + schema
                + ".cost_share where deleted = false order by amount");
    assertThat(shares).hasSize(4);
    assertThat(shares)
        .allSatisfy(
            s -> {
              assertThat(s.get("party")).isEqualTo("CUSTOMER");
              assertThat(s.get("account_id")).isEqualTo(customer);
              assertThat(s.get("basis")).isEqualTo("PERCENT");
              assertThat((BigDecimal) s.get("percent")).isEqualByComparingTo("100");
              assertThat(s.get("branch_id"))
                  .isEqualTo(linkedExpense.equals(s.get("source_id")) ? otherBranch : branch);
              assertThat(s.get("company")).isEqualTo(company);
            });
    assertThat(source(shares, openCost)).containsEntry("source_type", "TRIP_COST");
    assertThat(source(shares, openCost)).containsEntry("status", "OPEN");
    assertThat(source(shares, billedCost)).containsEntry("status", "INVOICED");
    // Sefere bağlı araç masrafının payı masrafın kendisinde (kaynaktan devralınır).
    assertThat(source(shares, linkedExpense)).containsEntry("source_type", "VEHICLE_EXPENSE");
    assertThat(source(shares, looseExpense)).containsEntry("source_type", "VEHICLE_EXPENSE");
    assertThat(shares)
        .noneMatch(
            s ->
                s.get("source_id").equals(oursCost)
                    || s.get("source_id").equals(reversedCost)
                    || s.get("source_id").equals(linkedCost));

    assertThat(
            jdbc.queryForObject(
                "select cs.source_id from "
                    + schema
                    + ".freight_invoice_line fl join "
                    + schema
                    + ".cost_share cs on cs.id = fl.cost_share_id where fl.id = ?",
                UUID.class,
                line))
        .isEqualTo(billedCost);

    // Faturalanabilir (açık müşteri payı) tutarı göçten önceki listeyle aynı: 200 + 120 + 300.
    BigDecimal after =
        jdbc.queryForObject(
            "select coalesce(sum(amount), 0) from "
                + schema
                + ".cost_share where party = 'CUSTOMER' and status = 'OPEN' and deleted = false",
            BigDecimal.class);
    assertThat(before).isEqualByComparingTo("620");
    assertThat(after).isEqualByComparingTo(before);

    assertThat(
            jdbc.queryForObject(
                "select selectable from "
                    + schema
                    + ".account_document_type where side = 'RECEIVABLE'"
                    + " and code = 'YANSITMA_FATURASI'",
                Boolean.class))
        .isFalse();
    assertThat(
            jdbc.queryForList(
                "select c.conname from pg_constraint c join pg_namespace n on n.oid ="
                    + " c.connamespace where n.nspname = ?",
                String.class,
                schema))
        .contains(
            "cost_share_branch_company_fk",
            "cost_share_account_ck",
            "cost_share_carrier_ck",
            "cost_share_percent_ck");
  }

  @Test
  void v58SeedsSystemExpenseItemsEvenWhenTheNameIsTaken() {
    String schema = "csmig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(schema, "57").migrate();
    jdbc.update(
        ("insert into %1$s.expense_item (id, expense_type_id, code, name, active, is_system,"
                + " created_by, created_at, updated_by, updated_at) select gen_random_uuid(),"
                + " t.id, 'MK-00091', 'Otopark', true, false, "
                + AUDIT
                + " from %1$s.expense_type t where t.code = 'VEHICLE'")
            .formatted(schema));

    flyway(schema, "58").migrate();

    List<Map<String, Object>> items =
        jdbc.queryForList(
            "select code, name from "
                + schema
                + ".expense_item where deleted = false and code in ('PARKING', 'MK-00091',"
                + " 'WASH', 'VEHICLE_OTHER') order by code");
    assertThat(items)
        .extracting(i -> i.get("code") + "=" + i.get("name"))
        .containsExactly(
            "MK-00091=Otopark",
            "PARKING=Otopark (PARKING)",
            "VEHICLE_OTHER=Diğer araç gideri",
            "WASH=Araç yıkama");
  }

  /** V54 "müşteriden tahsil edilecekler" toplamı (RebillQuery'nin göç öncesi koşulları). */
  private BigDecimal unbilledBefore(String schema) {
    return jdbc.queryForObject(
        ("select coalesce(sum(r.amount), 0) from ("
                + " select tc.amount from %1$s.trip_cost tc"
                + " join %1$s.shipment s on s.id = tc.shipment_id"
                + " left join %1$s.vehicle_expense ve on ve.id = tc.vehicle_expense_id"
                + " where tc.deleted = false and tc.rebill = 'CUSTOMER'"
                + " and tc.status <> 'REVERSED' and s.status <> 'CANCELLED'"
                + " and (tc.vehicle_expense_id is null or ve.deleted = false)"
                + " and not exists (select 1 from %1$s.freight_invoice_line fl"
                + " where fl.trip_cost_id = tc.id and fl.deleted = false)"
                + " union all"
                + " select ve.amount from %1$s.vehicle_expense ve"
                + " where ve.deleted = false and ve.rebill = 'CUSTOMER'"
                + " and not exists (select 1 from %1$s.trip_cost t"
                + " where t.vehicle_expense_id = ve.id and t.deleted = false)) r")
            .formatted(schema),
        BigDecimal.class);
  }

  private static Map<String, Object> source(List<Map<String, Object>> shares, UUID sourceId) {
    return shares.stream()
        .filter(s -> sourceId.equals(s.get("source_id")))
        .findFirst()
        .orElseThrow(() -> new AssertionError("pay yok: " + sourceId));
  }

  private void account(String schema, UUID id, String code, String type) {
    jdbc.update(
        ("insert into %s.account (id, code, name, type, sub_group, created_by, created_at,"
                + " updated_by, updated_at) values (?, ?, ?, ?, (select code from"
                + " %s.account_group where account_type = ? limit 1), "
                + AUDIT
                + ")")
            .formatted(schema, schema),
        id,
        code,
        code,
        type,
        type);
  }

  private UUID tripCost(
      String schema,
      UUID shipment,
      UUID account,
      UUID vehicleExpense,
      String amount,
      String rebill,
      UUID rebillAccount,
      String status) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.trip_cost (id, shipment_id, kind, account_id, vehicle_expense_id,"
                + " amount, currency, tl_amount, cost_date, status, reversed_on, rebill,"
                + " rebill_account_id, created_by, created_at, updated_by, updated_at) values"
                + " (?, ?, 'FUEL', ?, ?, ?::numeric, 'TRY', ?::numeric, current_date, ?, "
                + ("REVERSED".equals(status) ? "current_date" : "null")
                + ", ?, ?, "
                + AUDIT
                + ")")
            .formatted(schema),
        id,
        shipment,
        account,
        vehicleExpense,
        amount,
        amount,
        status,
        rebill,
        rebillAccount);
    return id;
  }

  private UUID vehicleExpense(
      String schema, UUID vehicle, UUID branch, String company, String amount, UUID customer) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.vehicle_expense (id, vehicle_id, kind, expense_date, amount, currency,"
                + " tl_amount, branch_id, company_id, paid_by, rebill, rebill_account_id,"
                + " created_by, created_at, updated_by, updated_at) values (?, ?, 'REPAIR',"
                + " current_date, ?::numeric, 'TRY', ?::numeric, ?, ?::uuid, 'FUND', 'CUSTOMER', ?, "
                + AUDIT
                + ")")
            .formatted(schema),
        id,
        vehicle,
        amount,
        amount,
        branch,
        company,
        customer);
    return id;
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
