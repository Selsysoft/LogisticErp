package org.ece.blackrose.saas.domain;

public final class SaasTypes {

  private SaasTypes() {}

  public enum SubscriptionStatus {
    TRIAL,
    ACTIVE,
    PAST_DUE,
    SUSPENDED,
    CANCELLED
  }

  public enum SuspendReason {
    TRIAL_ENDED,
    PAYMENT,
    MANUAL
  }

  public enum SaasInvoiceStatus {
    ISSUED,
    PAID,
    VOID
  }

  public enum LimitedResource {
    USERS("kullanıcı"),
    VEHICLES("araç"),
    SHIPMENTS_MONTH("aylık sefer"),
    /** Aktif şirket (tüzel kişi) sayısı; pasifler sayılmaz. */
    COMPANIES("şirket"),
    /** Aktif iş yeri sayısı; pasifler sayılmaz. */
    BRANCHES("iş yeri"),
    /** Sürücü uygulaması hesabı (DRIVER_APP izinli kullanıcı); araç sınırından bağımsızdır. */
    DRIVER_SEATS("sürücü hesabı");

    private final String label;

    LimitedResource(String label) {
      this.label = label;
    }

    public String label() {
      return label;
    }
  }
}
