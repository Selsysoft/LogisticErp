package org.ece.blackrose.shipment.repository;

/**
 * Seferin navlun faturası bağı için yerel SQL parçaları (D-28). Sefer faturaya ya başlıkta ({@code
 * freight_invoice.shipment_id}) ya da toplu faturanın silinmemiş kaleminde ({@code
 * freight_invoice_line.shipment_id}) bağlıdır. Eski biçim {@code fi.shipment_id = s.id or exists
 * (kalem)} indeks kullanamıyor, her sefer için fatura tablosunu baştan tarıyordu; burada iki bağ
 * ayrı alt sorgudur (sonuç kümesi aynı: başlık ∪ kalem).
 */
public final class ShipmentInvoiceSql {

  private ShipmentInvoiceSql() {}

  /**
   * {@code shipment} seferine bağlı, {@code condition} koşulunu sağlayan bir fatura var mı. Koşul
   * faturaya {@code invoice} takma adıyla başvurur; iki alt sorguda da aynı takma ad kullanılır.
   */
  public static String invoiceExists(String invoice, String shipment, String condition) {
    return "(exists (select 1 from freight_invoice "
        + invoice
        + " where "
        + invoice
        + ".shipment_id = "
        + shipment
        + " and "
        + condition
        + ") or exists (select 1 from freight_invoice_line "
        + invoice
        + "_l join freight_invoice "
        + invoice
        + " on "
        + invoice
        + ".id = "
        + invoice
        + "_l.invoice_id where "
        + invoice
        + "_l.shipment_id = "
        + shipment
        + " and "
        + invoice
        + "_l.deleted = false and "
        + condition
        + "))";
  }
}
