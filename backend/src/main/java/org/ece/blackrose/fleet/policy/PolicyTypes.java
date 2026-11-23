package org.ece.blackrose.fleet.policy;

import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;

/** Poliçe/MTV kaydının türleri (P7-B6, V74 {@code vehicle_policy_type_ck}). */
public final class PolicyTypes {

  private PolicyTypes() {}

  /** Kayıt türü; trafik sigortası ve kasko aracın ilgili belgesini yeniler, MTV belge üretmez. */
  public enum PolicyType {
    TRAFFIC_INSURANCE("Trafik sigortası", DocumentType.TRAFFIC_INSURANCE),
    CASCO("Kasko", DocumentType.KASKO),
    MTV("MTV", null);

    private final String label;
    private final DocumentType documentType;

    PolicyType(String label, DocumentType documentType) {
      this.label = label;
      this.documentType = documentType;
    }

    public String label() {
      return label;
    }

    /** Yenilenen araç belgesi; MTV'de boş. */
    public DocumentType documentType() {
      return documentType;
    }
  }

  /** Silme yok: iptal edilen kayıt REVERSED olur, masrafı ters kayıtla kapanır. */
  public enum PolicyStatus {
    ACTIVE,
    REVERSED
  }
}
