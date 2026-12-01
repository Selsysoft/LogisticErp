package org.ece.blackrose.common.completeness;

import static org.ece.blackrose.common.completeness.CompletenessRule.TODAY_PARAM;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Severity.CRITICAL;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Severity.WARNING;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Subject.ACCOUNT;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Subject.ASSET_ASSIGNMENT;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Subject.DRIVER;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Subject.EXPENSE;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Subject.PAYMENT_EVIDENCE;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Subject.PERSONNEL;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Subject.SHIPMENT;
import static org.ece.blackrose.common.completeness.CompletenessTypes.Subject.VEHICLE;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.completeness.CompletenessTypes.Severity;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.shipment.repository.ShipmentInvoiceSql;

/**
 * Eksik kuralı kaydı (P5-B5). Kurallar yalnız burada, sabit SQL koşuluyla tanımlanır; firma ayarı
 * ({@code completeness_rule_setting}) yalnız açar/kapatır. Hiçbir kural işlemi engellemez.
 *
 * <p>Atlanan kurallar (mevcut şemada karşılığı yok): araç depo kapasitesi (kolon yok), taşeron
 * belgesi (alış faturası sefere bağlı değil), personel iş yeri (zorunlu kolon), personel belgesi
 * (belge yalnız sürücüye bağlı), cari şirket bağı (boş = tüm şirketler, geçerli durum). Ödeme
 * dekontu yalnız onay kutusundan ödenen taleplerde (ödeme izi) aranır (P6-B5).
 */
public final class CompletenessRules {

  private static final String DELIVERED = "s.status in ('DELIVERED', 'INVOICED', 'CLOSED')";
  private static final String OWN_VEHICLE = "v.ownership <> 'SUBCONTRACTED'";
  private static final String MOTOR_VEHICLE = OWN_VEHICLE + " and v.kind <> 'TRAILER'";
  private static final String TODAY = ":" + TODAY_PARAM;

  /** Fleet ayarındaki zorunlu belge listesinden geçerli belgesi olmayan var mı. */
  private static String requiredCompliance(String settingColumn, String subjectType, String alias) {
    return "exists (select 1 from fleet_settings cr_fs cross join lateral unnest(string_to_array(cr_fs."
        + settingColumn
        + ", ',')) as cr_rt(doc_type) where trim(cr_rt.doc_type) <> '' and not exists (select 1"
        + " from compliance_document cr_c where cr_c.subject_type = '"
        + subjectType
        + "' and cr_c.subject_id = "
        + alias
        + ".id and cr_c.doc_type = trim(cr_rt.doc_type) and cr_c.deleted = false"
        + " and cr_c.expires_on >= "
        + TODAY
        + "))";
  }

  /** Sefer dosyasının (stored_file takma adı) verilen türde olduğu koşul. */
  private static String shipmentFileOfType(String fileAlias, String typeCode) {
    return "exists (select 1 from shipment_file_info cr_m join shipment_document_type cr_t on"
        + " cr_t.id = cr_m.document_type_id where cr_m.file_id = "
        + fileAlias
        + ".id and cr_m.deleted = false and cr_t.code = '"
        + typeCode
        + "')";
  }

  public static final List<CompletenessRule> ALL =
      List.of(
          // --- Sefer
          rule(
              "POD_MISSING",
              SHIPMENT,
              WARNING,
              "Teslim belgesi yok",
              // P6-B2: türlü dosyada yalnız teslim evrakı sayılır; türsüz (eski ya da sürücü
              // uygulamasının gönderdiği imza/fotoğraf) dosya eskisi gibi sayılır.
              DELIVERED
                  + " and not exists (select 1 from stored_file cr_f where cr_f.owner_type ="
                  + " 'SHIPMENT' and cr_f.owner_id = s.id and cr_f.deleted = false and"
                  + " (not exists (select 1 from shipment_file_info cr_m where cr_m.file_id ="
                  + " cr_f.id and cr_m.deleted = false) or "
                  + shipmentFileOfType("cr_f", "DELIVERY_DOCUMENT")
                  + "))"),
          rule(
              "INVOICE_MISSING",
              SHIPMENT,
              WARNING,
              "Teslim edildi, fatura kesilmedi",
              "s.status = 'DELIVERED' and not exists (select 1 from freight_invoice cr_i where"
                  + " cr_i.shipment_id = s.id and cr_i.status = 'ISSUED' and cr_i.deleted = false)"),
          rule(
              "INVOICE_DOCUMENT_MISSING",
              SHIPMENT,
              WARNING,
              "Fatura belgesi yok",
              // P6-B1: toplu faturada sefer başlıkta değil kalemdedir. P6-B2: seferde "fatura/fiş"
              // türünde dosya varsa fatura belgesi var sayılır.
              // D-28: başlık ve kalem bağı ayrı alt sorgu (OR biçimi her seferde tam tarıyordu).
              ShipmentInvoiceSql.invoiceExists(
                      "cr_i",
                      "s.id",
                      "cr_i.status = 'ISSUED' and cr_i.deleted = false and not exists (select 1"
                          + " from edocument cr_e where cr_e.source_type = 'FREIGHT_INVOICE' and"
                          + " cr_e.source_id = cr_i.id and cr_e.deleted = false)")
                  + " and not exists (select 1 from stored_file cr_rf where cr_rf.owner_type ="
                  + " 'SHIPMENT' and cr_rf.owner_id = s.id and cr_rf.deleted = false and "
                  + shipmentFileOfType("cr_rf", "INVOICE_RECEIPT")
                  + ")"),
          rule(
              "EXPENSE_DOCUMENT_MISSING",
              SHIPMENT,
              WARNING,
              "Gider belgesi yok",
              "exists (select 1 from expense cr_x where cr_x.shipment_id = s.id and cr_x.deleted ="
                  + " false and cr_x.status = 'POSTED' and not exists (select 1 from stored_file"
                  + " cr_f where cr_f.owner_type = 'EXPENSE' and cr_f.owner_id = cr_x.id and"
                  + " cr_f.deleted = false))"),
          rule(
              "LEG_RESOURCE_MISSING",
              SHIPMENT,
              WARNING,
              "Etapta araç ya da sürücü yok",
              "s.status <> 'CANCELLED' and exists (select 1 from shipment_leg cr_l where"
                  + " cr_l.shipment_id = s.id and cr_l.deleted = false and cr_l.carrier_account_id"
                  + " is null and (cr_l.vehicle_id is null or cr_l.driver_id is null))"),
          rule(
              "KM_MISSING",
              SHIPMENT,
              WARNING,
              "Km girilmedi",
              DELIVERED
                  + " and exists (select 1 from shipment_leg cr_l where cr_l.shipment_id = s.id and"
                  + " cr_l.deleted = false and cr_l.carrier_account_id is null and cr_l.vehicle_id"
                  + " is not null and cr_l.actual_km is null and cr_l.end_odometer is null)"),
          rule(
              "EXPENSE_APPROVAL_PENDING",
              SHIPMENT,
              WARNING,
              "Onay bekleyen masraf var",
              "exists (select 1 from driver_expense cr_d where cr_d.shipment_id = s.id and"
                  + " cr_d.deleted = false and cr_d.status = 'PENDING')"),
          rule(
              "SUBCONTRACT_ADVANCE_OPEN",
              SHIPMENT,
              WARNING,
              "Taşeron avansı açıkta",
              // P6-B8: açık avansın mahsup edileceği hakediş kalmadı (sefer iptal, etap silindi ya
              // da başka taşerona verildi).
              "exists (select 1 from subcontract_advance cr_sa left join shipment_leg cr_sl on"
                  + " cr_sl.id = cr_sa.leg_id where cr_sa.shipment_id = s.id and cr_sa.deleted ="
                  + " false and cr_sa.status = 'OPEN' and (s.status = 'CANCELLED' or cr_sl.deleted"
                  + " = true or cr_sl.carrier_account_id is distinct from"
                  + " cr_sa.carrier_account_id"
                  // Hakediş başka para biriminde yazıldı: avans mahsup edilemedi.
                  + " or exists (select 1 from trip_cost cr_tc where cr_tc.leg_id = cr_sa.leg_id"
                  + " and cr_tc.kind = 'SUBCONTRACTOR' and cr_tc.deleted = false"
                  + " and cr_tc.posted_at is not null"
                  + " and cr_tc.account_id = cr_sa.carrier_account_id"
                  + " and cr_tc.currency <> cr_sa.currency)))"),
          rule(
              "TRANSIT_OPEN",
              SHIPMENT,
              WARNING,
              "Açık transit belgesi var",
              // P10-B5: teslim/kapanışta kapatılmamış transit; teminat açık kalır, engellemez.
              DELIVERED
                  + " and exists (select 1 from transit_document cr_td where cr_td.shipment_id ="
                  + " s.id and cr_td.deleted = false and cr_td.status = 'OPEN')"),
          // --- Araç
          rule(
              "VEHICLE_DOCUMENT_MISSING",
              VEHICLE,
              CRITICAL,
              "Zorunlu belge eksik ya da süresi dolmuş",
              // Paket 15 K3: dorse kendi kümesine (required_trailer_documents) bakar.
              OWN_VEHICLE
                  + " and ((v.kind <> 'TRAILER' and "
                  + requiredCompliance("required_vehicle_documents", "VEHICLE", "v")
                  + ") or (v.kind = 'TRAILER' and "
                  + requiredCompliance("required_trailer_documents", "VEHICLE", "v")
                  + "))"),
          rule(
              "REGISTRATION_IMAGE_MISSING",
              VEHICLE,
              WARNING,
              "Ruhsat görseli yok",
              OWN_VEHICLE
                  + " and not exists (select 1 from compliance_document cr_c join stored_file cr_f"
                  + " on cr_f.owner_type = 'COMPLIANCE_DOCUMENT' and cr_f.owner_id = cr_c.id and"
                  + " cr_f.deleted = false where cr_c.subject_type = 'VEHICLE' and cr_c.subject_id"
                  + " = v.id and cr_c.doc_type = 'REGISTRATION' and cr_c.deleted = false)"),
          rule(
              "ODOMETER_MISSING",
              VEHICLE,
              WARNING,
              "Km kaydı yok",
              MOTOR_VEHICLE
                  + " and v.odometer_km is null and not exists (select 1 from"
                  + " vehicle_odometer_reading cr_o where cr_o.vehicle_id = v.id and cr_o.deleted ="
                  + " false)"),
          rule(
              "FIXED_DRIVER_MISSING",
              VEHICLE,
              WARNING,
              "Sabit sürücü yok",
              MOTOR_VEHICLE
                  + " and not exists (select 1 from vehicle_driver_assignment cr_a where"
                  + " cr_a.vehicle_id = v.id and cr_a.deleted = false and cr_a.valid_from <= "
                  + TODAY
                  + " and (cr_a.valid_to is null or cr_a.valid_to >= "
                  + TODAY
                  + "))"),
          // --- Sürücü
          rule(
              "DRIVER_DOCUMENT_MISSING",
              DRIVER,
              CRITICAL,
              "Zorunlu belge eksik ya da süresi dolmuş",
              "("
                  + requiredCompliance("required_driver_documents", "DRIVER", "d")
                  + " or exists (select 1 from personnel_document_type cr_t where cr_t.required ="
                  + " true and cr_t.active = true and cr_t.deleted = false and not exists (select 1"
                  + " from driver_document cr_dd where cr_dd.driver_id = d.id and"
                  + " cr_dd.document_type_id = cr_t.id and cr_dd.deleted = false and"
                  + " (cr_dd.expires_on is null or cr_dd.expires_on >= "
                  + TODAY
                  + "))))"),
          rule(
              "DRIVER_NATIONAL_ID_MISSING",
              DRIVER,
              WARNING,
              "T.C. kimlik no yok",
              "d.national_id_hash is null"),
          rule(
              "PERSONNEL_CARD_MISSING",
              DRIVER,
              WARNING,
              "Personel kartı bağı yok",
              "not exists (select 1 from personnel cr_p where cr_p.driver_id = d.id and"
                  + " cr_p.deleted = false)"),
          // --- Personel
          rule(
              "NATIONAL_ID_MISSING",
              PERSONNEL,
              WARNING,
              "T.C. kimlik no yok",
              "p.national_id_hash is null"),
          rule("IBAN_MISSING", PERSONNEL, WARNING, "IBAN yok", "p.iban_hash is null"),
          // --- Cari
          rule(
              "TAX_NUMBER_MISSING",
              ACCOUNT,
              WARNING,
              "Vergi no yok",
              "coalesce(a.tax_number, '') = '' and a.tax_number_hash is null"),
          rule(
              "TAX_OFFICE_MISSING",
              ACCOUNT,
              WARNING,
              "Vergi dairesi yok",
              "coalesce(a.tax_office, '') = ''"),
          rule("ADDRESS_MISSING", ACCOUNT, WARNING, "Adres yok", "a.address_enc is null"),
          // --- Masraf
          rule(
              "RECEIPT_MISSING",
              EXPENSE,
              WARNING,
              "Fiş ya da fatura belgesi yok",
              "not exists (select 1 from stored_file cr_f where cr_f.owner_type = 'EXPENSE' and"
                  + " cr_f.owner_id = e.id and cr_f.deleted = false)"),
          // --- Ödeme izi (onay kutusu, P6-B5)
          rule(
              "PAYMENT_EVIDENCE_MISSING",
              PAYMENT_EVIDENCE,
              WARNING,
              "Ödeme dekontu yok",
              "not exists (select 1 from stored_file cr_f where cr_f.owner_type ="
                  + " 'PAYMENT_EVIDENCE' and cr_f.owner_id = pe.id and cr_f.deleted = false)"),
          // --- Demirbaş zimmeti (P7-B7): iade/kayıp/hurda kapanışında tutanak ya da görsel
          rule(
              "ASSET_CLOSURE_DOCUMENT_MISSING",
              ASSET_ASSIGNMENT,
              WARNING,
              "Zimmet kapanış belgesi yok",
              "not exists (select 1 from stored_file cr_f where cr_f.owner_type ="
                  + " 'ASSET_ASSIGNMENT' and cr_f.owner_id = aa.id and cr_f.deleted = false)"));

  private static final Map<String, CompletenessRule> BY_CODE =
      ALL.stream().collect(Collectors.toMap(CompletenessRule::code, Function.identity()));

  private CompletenessRules() {}

  private static CompletenessRule rule(
      String code, Subject subject, Severity severity, String label, String condition) {
    return new CompletenessRule(code, subject, severity, label, condition, true);
  }

  public static Optional<CompletenessRule> byCode(String code) {
    return Optional.ofNullable(code == null ? null : BY_CODE.get(code));
  }

  public static List<CompletenessRule> of(Subject subject) {
    return ALL.stream().filter(rule -> rule.subject() == subject).toList();
  }
}
