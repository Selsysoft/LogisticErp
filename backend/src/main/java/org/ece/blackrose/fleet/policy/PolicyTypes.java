package org.ece.blackrose.fleet.policy;

import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;

/** Poliçe/MTV kaydının türleri (P7-B6, V74 {@code vehicle_policy_type_ck}). */
public final class PolicyTypes {

  private PolicyTypes() {}

  /**
   * Kayıt türü; trafik sigortası, kasko ve CMR sigortası aracın ilgili belgesini yeniler, MTV belge
   * üretmez.
   */
  public enum PolicyType {
    TRAFFIC_INSURANCE("Trafik sigortası", DocumentType.TRAFFIC_INSURANCE),
    CASCO("Kasko", DocumentType.KASKO),
    /** Paket 15 K3: CMR sigortası dorsenin CMR belgesini yeniler. */
    CMR_INSURANCE("CMR sigortası", DocumentType.CMR_INSURANCE),
    MTV("MTV", null),
    /** DA-20b P1: muayene; aracın muayene belgesini yeniler, sigortacı istemez. */
    INSPECTION("Muayene", DocumentType.INSPECTION);

    private final String label;
    private final DocumentType documentType;

    PolicyType(String label, DocumentType documentType) {
      this.label = label;
      this.documentType = documentType;
    }

    public String label() {
      return label;
    }

    /** Sigorta türü mü (sigorta şirketi zorunlu). */
    public boolean insurance() {
      return this == TRAFFIC_INSURANCE || this == CASCO || this == CMR_INSURANCE;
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
