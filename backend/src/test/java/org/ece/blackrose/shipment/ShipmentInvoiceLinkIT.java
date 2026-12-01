package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.common.completeness.CompletenessRules;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.shipment.repository.ShipmentListQuery;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.SubcontractQueryRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.SubcontractRow;
import org.ece.blackrose.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;

/**
 * D-28 (yük düzeltmesi): sefer–fatura bağının yeni sorgu biçimi eski {@code fi.shipment_id = s.id
 * or exists (kalem)} biçimiyle aynı sonucu verir. Sefer listesi araması, "fatura belgesi yok" eksik
 * kuralı ve taşeron okumasındaki fatura no; başlıkta faturalı, kalemde faturalı, faturasız, iptal
 * faturalı, kalemi serbest bırakılmış, iptal toplu faturada ve silinmiş faturalı seferlerle.
 */
class ShipmentInvoiceLinkIT extends SettlementTestSupport {

  /** Değişiklikten önceki biçim (karşılaştırma için sabit). */
  private static final String OLD_SEARCH =
      "exists (select 1 from freight_invoice fi where (fi.shipment_id = s.id or exists (select 1"
          + " from freight_invoice_line fl where fl.invoice_id = fi.id and fl.shipment_id = s.id"
          + " and fl.deleted = false)) and lower(translate(fi.number, 'İIı', 'iii')) like ?)";

  private static final String OLD_INVOICE_DOCUMENT_MISSING =
      "s.deleted = false and exists (select 1 from freight_invoice cr_i where (cr_i.shipment_id ="
          + " s.id or exists (select 1 from freight_invoice_line cr_il where cr_il.invoice_id ="
          + " cr_i.id and cr_il.shipment_id = s.id and cr_il.deleted = false)) and cr_i.status ="
          + " 'ISSUED' and cr_i.deleted = false and not exists (select 1 from edocument cr_e where"
          + " cr_e.source_type = 'FREIGHT_INVOICE' and cr_e.source_id = cr_i.id and cr_e.deleted"
          + " = false))";

  @Autowired ShipmentListQuery listQuery;
  @Autowired SubcontractQueryRepository subcontracts;

  @Test
  void yeniBicimEskiBicimleAyniSeferleriBulur() throws Exception {
    World w = world("d28b");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID carrier = account(w, AccountType.SUPPLIER, null);
    String token = "d28f-" + Long.toString(System.nanoTime(), 36);
    Map<String, UUID> trips = new LinkedHashMap<>();
    for (String key : List.of("HEAD", "LINE", "NONE", "CANCELLED", "RELEASED", "BULK_CANCEL")) {
      trips.put(key, trip(w, customer, carrier, key));
    }
    trips.put("DELETED", trip(w, customer, carrier, "DELETED"));

    invoice(w, customer, token + "-a", trips.get("HEAD"), "ISSUED", "FREIGHT", false, 1);
    invoice(w, customer, token + "-d", trips.get("CANCELLED"), "CANCELLED", "FREIGHT", false, 1);
    invoice(w, customer, token + "-g", trips.get("DELETED"), "ISSUED", "FREIGHT", true, 1);
    UUID bulk = invoice(w, customer, token + "-b", null, "ISSUED", "BULK", false, 2);
    line(w, bulk, trips.get("LINE"), false);
    line(w, bulk, trips.get("RELEASED"), true);
    UUID cancelledBulk = invoice(w, customer, token + "-f", null, "CANCELLED", "BULK", false, 3);
    line(w, cancelledBulk, trips.get("BULK_CANCEL"), false);

    // Arama: fatura durumu ve silinmesi süzülmez; serbest bırakılan kalem bağ değildir.
    List<UUID> expectedSearch =
        sorted(
            trips.get("HEAD"),
            trips.get("LINE"),
            trips.get("CANCELLED"),
            trips.get("BULK_CANCEL"),
            trips.get("DELETED"));
    assertThat(ids(w, OLD_SEARCH, "%" + token + "%")).isEqualTo(expectedSearch);
    assertThat(sorted(search(w, token).toArray(UUID[]::new))).isEqualTo(expectedSearch);
    assertThat(search(w, "yok-" + token)).isEmpty();

    // Eksik kuralı: yalnız geçerli (kesilmiş, silinmemiş) fatura; başlıkta ya da kalemde.
    String rule = CompletenessRules.byCode("INVOICE_DOCUMENT_MISSING").orElseThrow().sql();
    List<UUID> expectedMissing = sorted(trips.get("HEAD"), trips.get("LINE"));
    assertThat(ids(w, OLD_INVOICE_DOCUMENT_MISSING, null)).isEqualTo(expectedMissing);
    assertThat(ids(w, rule, null)).isEqualTo(expectedMissing);

    // Taşeron okuması: iptal edilmemiş, silinmemiş en yeni fatura no.
    Map<UUID, String> numbers = subcontractInvoiceNumbers(w);
    Map<UUID, String> expectedNumbers = new HashMap<>();
    trips.values().forEach(id -> expectedNumbers.put(id, null));
    expectedNumbers.put(trips.get("HEAD"), token.toUpperCase() + "-A");
    expectedNumbers.put(trips.get("LINE"), token.toUpperCase() + "-B");
    assertThat(numbers).isEqualTo(expectedNumbers);
  }

  private UUID trip(World w, UUID customer, UUID carrier, String key) {
    UUID shipment =
        insert(
            w,
            "shipment",
            Map.of(
                "number",
                "D28S-" + key + "-" + UUID.randomUUID().toString().substring(0, 6),
                "account_id",
                customer,
                "branch_id",
                UUID.fromString(w.a1()),
                "status",
                "DELIVERED",
                "planned_pickup",
                Timestamp.from(Instant.now())));
    insert(
        w,
        "shipment_leg",
        Map.of(
            "shipment_id",
            shipment,
            "sequence_no",
            1,
            "carrier_account_id",
            carrier,
            "transport_mode",
            "ROAD",
            "planned_start",
            Timestamp.from(Instant.now())));
    return shipment;
  }

  private UUID invoice(
      World w,
      UUID customer,
      String number,
      UUID shipment,
      String status,
      String kind,
      boolean deleted,
      int daysAgo) {
    Map<String, Object> values = new HashMap<>();
    values.put("number", number.toUpperCase());
    values.put("shipment_id", shipment);
    values.put("account_id", customer);
    values.put("branch_id", UUID.fromString(w.a1()));
    values.put("company_id", UUID.fromString(w.companyA()));
    values.put("status", status);
    values.put("kind", kind);
    values.put("deleted", deleted);
    values.put("invoice_date", TODAY.minusDays(daysAgo));
    values.put("created_at", Timestamp.from(Instant.now().minus(daysAgo, ChronoUnit.DAYS)));
    return insert(w, "freight_invoice", values);
  }

  private void line(World w, UUID invoice, UUID shipment, boolean deleted) {
    insert(
        w,
        "freight_invoice_line",
        Map.of("invoice_id", invoice, "shipment_id", shipment, "deleted", deleted));
  }

  private List<UUID> search(World w, String token) {
    TenantContext.set(w.t(), w.schema());
    try {
      ShipmentListQuery.Criteria criteria =
          new ShipmentListQuery.Criteria(
              BranchFilter.all(null),
              null,
              null,
              token,
              null,
              null,
              null,
              null,
              null,
              null,
              null,
              null,
              null,
              null,
              null,
              null);
      assertThat(listQuery.count(criteria))
          .isEqualTo(listQuery.ids(criteria, "s.number", 50, 0).size());
      return listQuery.ids(criteria, "s.number", 50, 0);
    } finally {
      TenantContext.clear();
    }
  }

  private Map<UUID, String> subcontractInvoiceNumbers(World w) {
    TenantContext.set(w.t(), w.schema());
    try {
      Map<UUID, String> numbers = new HashMap<>();
      for (SubcontractRow row :
          subcontracts.rows(
              Instant.now().minus(1, ChronoUnit.DAYS), BranchFilter.all(null), null, null)) {
        numbers.put(row.getShipmentId(), row.getFreightInvoiceNumber());
      }
      return numbers;
    } finally {
      TenantContext.clear();
    }
  }

  /** Kiracı şemasında {@code predicate} koşulunu sağlayan seferler, kimliğe göre sıralı. */
  private List<UUID> ids(World w, String predicate, String parameter) {
    return jdbc.execute(
        (ConnectionCallback<List<UUID>>)
            connection -> {
              String previous = connection.getSchema();
              connection.setSchema(w.schema());
              try (PreparedStatement statement =
                  connection.prepareStatement(
                      "select s.id from shipment s where " + predicate + " order by s.id")) {
                if (parameter != null) {
                  statement.setString(1, parameter);
                }
                List<UUID> result = new ArrayList<>();
                try (ResultSet rows = statement.executeQuery()) {
                  while (rows.next()) {
                    result.add(rows.getObject(1, UUID.class));
                  }
                }
                return result.stream().sorted().toList();
              } finally {
                connection.setSchema(previous);
              }
            });
  }

  private static List<UUID> sorted(UUID... ids) {
    return java.util.Arrays.stream(ids).sorted().toList();
  }
}
