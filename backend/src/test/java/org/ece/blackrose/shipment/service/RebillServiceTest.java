package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.costshare.domain.CostShareTypes.InvoiceMode;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.RebillQuery.Row;
import org.ece.blackrose.shipment.web.ShipmentDtos.RebillCostResponse;
import org.junit.jupiter.api.Test;

class RebillServiceTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);
  private static final UUID ACCOUNT_A = UUID.randomUUID();
  private static final UUID ACCOUNT_B = UUID.randomUUID();

  private static Row row(
      UUID shipmentId, ShipmentStatus status, UUID customerId, String costCurrency) {
    return new Row(
        UUID.randomUUID(),
        "VEHICLE_EXPENSE",
        shipmentId,
        shipmentId == null ? null : "SV-2026-000010",
        status == null ? null : status.name(),
        customerId,
        "Müşteri A",
        UUID.randomUUID(),
        "Merkez",
        UUID.randomUUID(),
        "31BAT458",
        "TOLL",
        "Geçiş",
        new BigDecimal("100.00"),
        costCurrency,
        new BigDecimal("100.00"),
        TODAY.minusDays(2),
        shipmentId == null ? null : ACCOUNT_A,
        shipmentId == null ? null : "TRY",
        UUID.randomUUID());
  }

  @Test
  void unlinkedAndPostInvoiceSharesUseReflectionInvoiceAndAreInvoiceable() {
    RebillCostResponse unlinked =
        RebillService.toResponse(row(null, null, ACCOUNT_A, "TRY"), TODAY);
    assertThat(unlinked.invoiceable()).isTrue();
    assertThat(unlinked.invoiceMode()).isEqualTo(InvoiceMode.REFLECTION_INVOICE);

    RebillCostResponse invoiced =
        RebillService.toResponse(
            row(UUID.randomUUID(), ShipmentStatus.INVOICED, ACCOUNT_B, "USD"), TODAY);
    assertThat(invoiced.invoiceable()).isTrue();
    assertThat(invoiced.invoiceMode()).isEqualTo(InvoiceMode.REFLECTION_INVOICE);

    RebillCostResponse closed =
        RebillService.toResponse(
            row(UUID.randomUUID(), ShipmentStatus.CLOSED, ACCOUNT_A, "TRY"), TODAY);
    assertThat(closed.invoiceable()).isTrue();
    assertThat(closed.invoiceMode()).isEqualTo(InvoiceMode.REFLECTION_INVOICE);
  }

  @Test
  void preInvoiceTripSharesKeepFreightInvoiceRules() {
    RebillCostResponse waiting =
        RebillService.toResponse(
            row(UUID.randomUUID(), ShipmentStatus.IN_TRANSIT, ACCOUNT_A, "TRY"), TODAY);
    assertThat(waiting.invoiceable()).isFalse();
    assertThat(waiting.invoiceMode()).isEqualTo(InvoiceMode.FREIGHT_INVOICE);

    RebillCostResponse deliveredMatch =
        RebillService.toResponse(
            row(UUID.randomUUID(), ShipmentStatus.DELIVERED, ACCOUNT_A, "TRY"), TODAY);
    assertThat(deliveredMatch.invoiceable()).isTrue();
    assertThat(deliveredMatch.invoiceMode()).isEqualTo(InvoiceMode.FREIGHT_INVOICE);

    RebillCostResponse deliveredMismatch =
        RebillService.toResponse(
            row(UUID.randomUUID(), ShipmentStatus.DELIVERED, ACCOUNT_B, "TRY"), TODAY);
    assertThat(deliveredMismatch.invoiceable()).isFalse();
    assertThat(deliveredMismatch.invoiceMode()).isEqualTo(InvoiceMode.FREIGHT_INVOICE);
  }
}
