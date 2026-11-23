package org.ece.blackrose.common.completeness;

import io.swagger.v3.oas.annotations.media.Schema;

/** Eksik durum çatısının (P5-B5, DA 1.10/1.12/R.68/R.17) türleri. */
public final class CompletenessTypes {

  private CompletenessTypes() {}

  /** Eksik ciddiyeti: uyarı (sarı) ya da kritik (kırmızı). */
  public enum Severity {
    WARNING,
    CRITICAL
  }

  /** Liste süzgecinin "Durum" değeri: eksik var / tam. */
  public enum Status {
    MISSING,
    COMPLETE
  }

  /**
   * Kuralların uygulandığı varlık türü. SQL parçaları sabit metindir: tablo, takma ad (kural
   * koşulları bu takma adı kullanır), görünen ad ifadesi, iş yeri sütunu ve temel koşul
   * (silinmemiş, etkin kayıt). {@code branchOptional} = iş yeri boş kayıt herkese açık.
   */
  public enum Subject {
    SHIPMENT("shipment", "s", "s.number", "s.branch_id", false, "s.deleted = false"),
    VEHICLE("vehicle", "v", "v.plate", "v.branch_id", true, "v.deleted = false"),
    DRIVER(
        "driver",
        "d",
        "d.full_name",
        "d.branch_id",
        false,
        "d.deleted = false and d.status <> 'LEFT'"),
    PERSONNEL(
        "personnel",
        "p",
        "p.full_name",
        "p.branch_id",
        false,
        "p.deleted = false and p.status = 'ACTIVE'"),
    ACCOUNT(
        "account",
        "a",
        "a.name",
        "a.branch_id",
        true,
        "a.deleted = false and a.active = true and a.type in ('CUSTOMER', 'SUPPLIER', 'CARRIER')"),
    EXPENSE(
        "expense",
        "e",
        "coalesce(e.invoice_number, to_char(e.invoice_date, 'DD.MM.YYYY'))",
        "e.branch_id",
        false,
        "e.deleted = false and e.status = 'POSTED'"),
    /** Onay kutusundan ödenmiş talebin ödeme izi (P6-B5); adı kaynağın numarası ya da kişisi. */
    PAYMENT_EVIDENCE(
        "payment_evidence",
        "pe",
        "coalesce((select cr_r.request_no from driver_advance_request cr_r where cr_r.id ="
            + " pe.source_id), (select cr_a.name from payment_plan cr_p join account cr_a on"
            + " cr_a.id = cr_p.account_id where cr_p.id = pe.source_id), (select cr_d.full_name"
            + " from driver_expense cr_e join driver cr_d on cr_d.id = cr_e.driver_id where"
            + " cr_e.id = pe.source_id), '')",
        "pe.branch_id",
        false,
        "pe.deleted = false and pe.paid_at is not null"),
    /** Kapanmış demirbaş zimmeti (P7-B7); adı demirbaşın adı. */
    ASSET_ASSIGNMENT(
        "fleet_asset_assignment",
        "aa",
        "coalesce((select cr_fa.name from fleet_asset cr_fa where cr_fa.id = aa.asset_id), '')",
        "aa.branch_id",
        false,
        "aa.deleted = false and aa.status <> 'ACTIVE'");

    private final String table;
    private final String alias;
    private final String nameExpression;
    private final String branchColumn;
    private final boolean branchOptional;
    private final String base;

    Subject(
        String table,
        String alias,
        String nameExpression,
        String branchColumn,
        boolean branchOptional,
        String base) {
      this.table = table;
      this.alias = alias;
      this.nameExpression = nameExpression;
      this.branchColumn = branchColumn;
      this.branchOptional = branchOptional;
      this.base = base;
    }

    public String table() {
      return table;
    }

    public String alias() {
      return alias;
    }

    public String nameExpression() {
      return nameExpression;
    }

    public String branchColumn() {
      return branchColumn;
    }

    public boolean branchOptional() {
      return branchOptional;
    }

    public String base() {
      return base;
    }
  }

  /** Liste satırındaki tek eksik: kod ve ciddiyet. */
  @Schema(name = "CompletenessMissingItem")
  public record MissingItem(String code, Severity severity) {}
}
