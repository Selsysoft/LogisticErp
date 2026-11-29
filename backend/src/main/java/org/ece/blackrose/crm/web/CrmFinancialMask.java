package org.ece.blackrose.crm.web;

import java.util.List;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.crm.web.CrmDtos.PriceComponent;
import org.ece.blackrose.crm.web.CrmDtos.QuoteLineResponse;
import org.ece.blackrose.crm.web.CrmDtos.QuoteResponse;
import org.ece.blackrose.crm.web.CrmDtos.TariffLineResponse;
import org.ece.blackrose.crm.web.CrmDtos.TariffResponse;

/**
 * CRM mali alan maskesi (P6-B6, P5 devreden D-22): {@code FINANCIAL_VIEW} izni olmayan oturumda
 * teklif tutarları (başlık ve satır, fiyat kırılımı), tarife ücret/yüzde alanları, tarife satırı
 * birim fiyatı ve fiyat hesabı sonucu (bileşen tutarı ve dayanağı) null döner. Kimlik, numara,
 * güzergâh ve durum alanları kalır. Karar {@link FinancialMask}'tadır.
 */
final class CrmFinancialMask {

  private CrmFinancialMask() {}

  static QuoteResponse quote(QuoteResponse q) {
    if (FinancialMask.visible()) {
      return q;
    }
    return new QuoteResponse(
        q.id(),
        q.number(),
        q.version(),
        q.accountId(),
        q.companyId(),
        q.opportunityId(),
        q.tariffId(),
        q.taxRateId(),
        q.currency(),
        q.validUntil(),
        q.status(),
        null,
        null,
        null,
        null,
        q.notes(),
        q.lines() == null ? null : q.lines().stream().map(CrmFinancialMask::line).toList());
  }

  static List<QuoteResponse> quotes(List<QuoteResponse> quotes) {
    return FinancialMask.visible() ? quotes : quotes.stream().map(CrmFinancialMask::quote).toList();
  }

  private static QuoteLineResponse line(QuoteLineResponse l) {
    return new QuoteLineResponse(
        l.id(),
        l.origin(),
        l.destination(),
        l.vehicleType(),
        l.weightTon(),
        l.pallets(),
        l.distanceKm(),
        l.description(),
        null,
        null,
        null,
        null,
        null);
  }

  static TariffResponse tariff(TariffResponse t) {
    if (FinancialMask.visible()) {
      return t;
    }
    return new TariffResponse(
        t.id(),
        t.code(),
        t.name(),
        t.currency(),
        t.accountId(),
        t.validFrom(),
        t.validTo(),
        t.active(),
        null,
        null,
        null,
        null,
        null,
        t.taxRateId());
  }

  static TariffLineResponse tariffLine(TariffLineResponse l) {
    if (FinancialMask.visible()) {
      return l;
    }
    return new TariffLineResponse(
        l.id(),
        l.tariffId(),
        l.kind(),
        l.origin(),
        l.destination(),
        l.vehicleType(),
        l.unit(),
        null,
        null);
  }

  static PriceBreakdown price(PriceBreakdown p) {
    if (FinancialMask.visible()) {
      return p;
    }
    return new PriceBreakdown(
        p.source(),
        p.tariffId(),
        p.tariffCode(),
        p.contractId(),
        p.tariffLineId(),
        p.currency(),
        p.components() == null
            ? null
            : p.components().stream().map(c -> new PriceComponent(c.code(), null, null)).toList(),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }
}
