package org.ece.blackrose.crm.service;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.crm.domain.CrmTypes.QuoteStatus;
import org.ece.blackrose.crm.domain.Quote;
import org.ece.blackrose.crm.domain.QuoteLine;
import org.ece.blackrose.crm.repository.CrmRepositories.QuoteLineRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.QuoteRepository;
import org.ece.blackrose.crm.web.CrmDtos.ConvertQuoteRequest;
import org.ece.blackrose.crm.web.CrmDtos.ConvertedShipment;
import org.ece.blackrose.crm.web.CrmDtos.QuoteConversionResponse;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.service.ShipmentService;
import org.ece.blackrose.shipment.web.ShipmentDtos.CargoRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.CreateShipmentRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kabul edilmiş tekliften tek eylemle sefer (DA-1 1.5). Her teklif satırı bir sefer olur; müşteri,
 * güzergâh, araç tipi, mesafe, yük ve fiyat satırdan gelir, yalnız iş yeri ve tarihler sorulur.
 * Sefer {@link ShipmentService#create} ile açılır (plan sınırı, fiyatın tekliften taşınması, şirket
 * eşleşmesi orada denetlenir). Bir satır yalnız bir kez dönüştürülür.
 */
@Service
public class QuoteToShipmentService {

  private static final BigDecimal KG_PER_TON = BigDecimal.valueOf(1000);

  private final QuoteRepository quotes;
  private final QuoteLineRepository lines;
  private final ShipmentRepository shipmentRepository;
  private final ShipmentService shipments;
  private final BranchScopeService scope;

  public QuoteToShipmentService(
      QuoteRepository quotes,
      QuoteLineRepository lines,
      ShipmentRepository shipmentRepository,
      ShipmentService shipments,
      BranchScopeService scope) {
    this.quotes = quotes;
    this.lines = lines;
    this.shipmentRepository = shipmentRepository;
    this.shipments = shipments;
    this.scope = scope;
  }

  @Transactional
  public QuoteConversionResponse convert(UUID quoteId, ConvertQuoteRequest request) {
    // Teklif kilidi aynı teklifin eşzamanlı iki dönüştürmesini sıraya koyar.
    Quote quote =
        quotes
            .findForUpdate(quoteId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "QUOTE_NOT_FOUND", "Teklif bulunamadı."));
    scope.requireCompanyVisible(quote.getCompanyId());
    scope.requireNew(request.branchId());
    if (quote.getStatus() != QuoteStatus.ACCEPTED) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "QUOTE_NOT_ACCEPTED",
          "Yalnız kabul edilmiş teklif sefere dönüştürülür.");
    }
    List<QuoteLine> selected = select(quoteId, request.lineIds());
    if (shipmentRepository.existsByQuoteLineIdInAndQuoteIdIsNotNull(
        selected.stream().map(QuoteLine::getId).toList())) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "QUOTE_ALREADY_CONVERTED",
          "Bu teklif (ya da seçilen satırı) daha önce sefere dönüştürüldü.");
    }
    List<ConvertedShipment> created =
        selected.stream()
            .map(
                line -> {
                  Shipment shipment = shipments.create(shipmentRequest(quote, line, request));
                  shipment.markConvertedFrom(quote.getId());
                  return new ConvertedShipment(
                      shipment.getId(), shipment.getNumber(), line.getId());
                })
            .toList();
    return new QuoteConversionResponse(quote.getId(), created);
  }

  private List<QuoteLine> select(UUID quoteId, List<UUID> lineIds) {
    List<QuoteLine> all = lines.findByQuoteIdOrderByCreatedAt(quoteId);
    if (lineIds == null || lineIds.isEmpty()) {
      if (all.isEmpty()) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "QUOTE_EMPTY", "Satırı olmayan teklif sefere dönüştürülemez.");
      }
      return all;
    }
    Set<UUID> wanted = new HashSet<>(lineIds);
    List<QuoteLine> selected = all.stream().filter(line -> wanted.contains(line.getId())).toList();
    if (selected.size() != wanted.size()) {
      throw new BusinessException(
          HttpStatus.NOT_FOUND, "QUOTE_LINE_NOT_FOUND", "Teklif satırı bulunamadı.");
    }
    return selected;
  }

  private static CreateShipmentRequest shipmentRequest(
      Quote quote, QuoteLine line, ConvertQuoteRequest request) {
    return new CreateShipmentRequest(
        quote.getAccountId(),
        request.branchId(),
        null,
        null,
        null,
        null,
        line.getOrigin(),
        line.getDestination(),
        request.plannedPickup(),
        request.plannedDelivery(),
        line.getVehicleType(),
        line.getDistanceKm(),
        null,
        null,
        line.getPallets(),
        null,
        false,
        line.getId(),
        null,
        quote.getTaxRateId(),
        null,
        quote.getCurrency(),
        "Teklif %s-v%d".formatted(quote.getNumber(), quote.getVersion()),
        List.of(cargo(quote, line)),
        null,
        request.confirmDuplicate());
  }

  private static CargoRequest cargo(Quote quote, QuoteLine line) {
    String description =
        line.getDescription() != null && !line.getDescription().isBlank()
            ? line.getDescription()
            : "Teklif " + quote.getNumber() + " yükü";
    return new CargoRequest(
        description,
        line.getPallets() == null ? null : BigDecimal.valueOf(line.getPallets()),
        line.getPallets() == null ? null : "Palet",
        line.getWeightTon() == null ? null : line.getWeightTon().multiply(KG_PER_TON),
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }
}
