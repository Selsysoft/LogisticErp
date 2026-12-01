package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.domain.FundAccount;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.finance.service.CompanyIdentityRule;
import org.ece.blackrose.finance.service.FundService;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.service.SettlementReversedEvent;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.SubcontractAdvance;
import org.ece.blackrose.shipment.domain.SubcontractAdvance.Kind;
import org.ece.blackrose.shipment.domain.SubcontractAdvance.Status;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.SubcontractAdvanceRepository;
import org.ece.blackrose.shipment.web.SubcontractAdvanceDtos.CreateSubcontractAdvanceRequest;
import org.ece.blackrose.shipment.web.SubcontractAdvanceDtos.ReverseSubcontractAdvanceRequest;
import org.ece.blackrose.shipment.web.SubcontractAdvanceDtos.SubcontractAdvanceListResponse;
import org.ece.blackrose.shipment.web.SubcontractAdvanceDtos.SubcontractAdvanceResponse;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Taşeron yakıt/nakit avansı (P6-B8, 11.19). Avans etaba ve etabın taşeronuna bağlanır.
 *
 * <ul>
 *   <li>CASH: ödeme kaydı ({@link SettlementService}) taşeron carisine BORÇ ve fona ÇIKIŞ'ı bir kez
 *       yazar (cari {@code LedgerService}, fon {@code FundLedgerService}; kaynak {@code
 *       SETTLEMENT}).
 *   <li>FUEL: fon hareketi yok; taşeron carisi BORÇ ({@value #SOURCE}), istasyon carisi ALACAK
 *       ({@value #SOURCE_STATION}), kaynak kimliği avans.
 * </ul>
 *
 * Hakediş (taşeron gideri) cariye yazılınca açık avans mahsup edilir ({@link
 * SubcontractAdvanceOffsets}). Etap iptal edilir/silinirse avans açıkta kalır ve uyarı verir (eksik
 * kuralı {@code SUBCONTRACT_ADVANCE_OPEN}). Silme yok: ters kayıt. {@code Idempotency-Key} aynı
 * kaydı döner. Kilit sırası: sefer → fon → avans/defter.
 */
@Service
public class SubcontractAdvanceService {

  /** Taşeron carisi borcu (yakıt avansı) kaynağı. */
  public static final String SOURCE = "SUBCONTRACT_ADVANCE";

  /** İstasyon carisi alacağı (yakıt avansı) kaynağı. */
  public static final String SOURCE_STATION = "SUBCONTRACT_ADVANCE_STATION";

  static final String IDEMPOTENCY_INDEX = "subcontract_advance_idempotency_uq";

  private static final String AUDIT_TARGET = "SUBCONTRACT_ADVANCE:";

  private final ShipmentService shipments;
  private final ShipmentLegRepository legs;
  private final SubcontractAdvanceRepository advances;
  private final AccountRepository accounts;
  private final FundService funds;
  private final FundAccountRepository fundAccounts;
  private final SettlementService settlements;
  private final LedgerService ledger;
  private final CompanyResolver companies;
  private final CompanyIdentityRule identityRule;
  private final AccountAccess access;
  private final AuditService audit;

  @SuppressWarnings("java:S107")
  public SubcontractAdvanceService(
      ShipmentService shipments,
      ShipmentLegRepository legs,
      SubcontractAdvanceRepository advances,
      AccountRepository accounts,
      FundService funds,
      FundAccountRepository fundAccounts,
      SettlementService settlements,
      LedgerService ledger,
      CompanyResolver companies,
      CompanyIdentityRule identityRule,
      AccountAccess access,
      AuditService audit) {
    this.shipments = shipments;
    this.legs = legs;
    this.advances = advances;
    this.accounts = accounts;
    this.funds = funds;
    this.fundAccounts = fundAccounts;
    this.settlements = settlements;
    this.ledger = ledger;
    this.companies = companies;
    this.identityRule = identityRule;
    this.access = access;
    this.audit = audit;
  }

  // --- yazım

  /** Yeni avans; aynı {@code idempotencyKey} ilk kaydı döner. */
  @Transactional
  public SubcontractAdvanceResponse create(
      UUID legId, CreateSubcontractAdvanceRequest request, String idempotencyKey) {
    if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > 100)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "IDEMPOTENCY_KEY_INVALID",
          "İşlem anahtarı 1–100 karakter olmalı.");
    }
    ShipmentLeg leg = legs.findById(legId).orElseThrow(SubcontractAdvanceService::legNotFound);
    Shipment shipment = shipments.lock(leg.getShipmentId());
    if (idempotencyKey != null) {
      SubcontractAdvance existing = advances.findByIdempotencyKey(idempotencyKey).orElse(null);
      if (existing != null) {
        if (!existing.getLegId().equals(legId)) {
          throw new BusinessException(
              HttpStatus.UNPROCESSABLE_ENTITY,
              "IDEMPOTENCY_KEY_REUSED",
              "Bu işlem anahtarı başka bir kayıt için kullanılmış.");
        }
        return toResponse(existing, shipment, leg, names(List.of(existing)));
      }
    }
    if (shipment.getStatus() == ShipmentStatus.CANCELLED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "SHIPMENT_CANCELLED", "İptal edilmiş sefere avans verilemez.");
    }
    UUID carrierId = leg.getCarrierAccountId();
    if (carrierId == null) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "LEG_NOT_SUBCONTRACTED", "Etap taşerona verilmemiş.");
    }
    validate(request);
    UUID companyId = companies.companyOf(shipment.getBranchId());
    identityRule.require(existing(carrierId), companyId);
    if (request.kind() == Kind.FUEL) {
      if (request.stationAccountId().equals(carrierId)) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "STATION_IS_CARRIER",
            "Yakıt veren istasyon etabın taşeronu olamaz.");
      }
      // Kullanıcı girişli cari (R-SEC ORTA-2): pasif kart 422, izinsize personel carisi 404,
      // kart–şirket kilidi (SEC-12.1-04).
      identityRule.require(access.usableLocked(request.stationAccountId()), companyId);
    }
    SubcontractAdvance advance =
        insert(
            new SubcontractAdvance(
                new SubcontractAdvance.Values(
                    companyId,
                    shipment.getBranchId(),
                    shipment.getId(),
                    legId,
                    carrierId,
                    request.kind(),
                    request.money(),
                    request.exchangeRate(),
                    request.fundAccountId(),
                    request.stationAccountId(),
                    request.date(),
                    blankToNull(request.description()),
                    idempotencyKey)));
    String text = description(advance, shipment, leg);
    if (advance.getKind() == Kind.CASH) {
      FundAccount fund = funds.findVisible(request.fundAccountId());
      FundService.requireActive(fund);
      fundAccounts.lockAll(List.of(fund.getId()));
      Settlement settlement =
          settlements.create(
              SettlementType.PAYMENT,
              new SettlementRequest(
                  SettlementMethod.valueOf(fund.getKind().name()),
                  carrierId,
                  shipment.getBranchId(),
                  fund.getId(),
                  null,
                  null,
                  null,
                  advance.getMoney(),
                  advance.getAdvanceDate(),
                  text,
                  advance.getExchangeRate()),
              "sca:" + advance.getId(),
              null);
      advance.paidWith(settlement.getId());
    } else {
      post(advance, carrierId, Direction.DEBIT, SOURCE, text);
      post(advance, advance.getStationAccountId(), Direction.CREDIT, SOURCE_STATION, text);
    }
    return toResponse(advance, shipment, leg, names(List.of(advance)));
  }

  /**
   * Ters kayıt: nakit avansta ödeme kaydı, yakıt avansında iki cari hareketi ters çevrilir. Ters
   * çevrilmişse olduğu gibi döner; hakedişe mahsup edilmişse 409 {@code ADVANCE_OFFSET} (önce
   * taşeron gideri iptal edilir).
   */
  @Transactional
  public SubcontractAdvanceResponse reverse(UUID id, ReverseSubcontractAdvanceRequest request) {
    SubcontractAdvance advance =
        advances.findById(id).orElseThrow(SubcontractAdvanceService::advanceNotFound);
    Shipment shipment = shipments.lock(advance.getShipmentId());
    if (advance.getStatus() == Status.OFFSET) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "ADVANCE_OFFSET",
          "Hakedişe mahsup edilmiş avans ters çevrilemez; önce taşeron giderini iptal edin.");
    }
    if (advance.getStatus() == Status.OPEN) {
      if (request.date().isBefore(advance.getAdvanceDate())) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "REVERSE_DATE_INVALID",
            "Ters kayıt tarihi avans tarihinden önce olamaz.");
      }
      String reason = request.reason().strip();
      if (advance.getKind() == Kind.CASH) {
        settlements.reverseManaged(advance.getSettlementId(), request.date(), reason);
      } else {
        String text = "İptal: " + reason;
        ledger.reverseSource(SOURCE, advance.getId(), request.date(), text);
        ledger.reverseSource(SOURCE_STATION, advance.getId(), request.date(), text);
      }
      advance.reverse(request.date(), reason);
      audit.record(AuditEvent.SETTLEMENT_REVERSED, AUDIT_TARGET + advance.getId(), "reversed");
    }
    return toResponse(
        advance, shipment, legs.findById(advance.getLegId()).orElse(null), names(List.of(advance)));
  }

  /** Nakit avansın ödeme kaydı finans ekranından ters çevrildi: avans da kapanır. */
  @EventListener
  public void onSettlementReversed(SettlementReversedEvent event) {
    advances
        .findBySettlementId(event.settlementId())
        .filter(advance -> advance.getStatus() != Status.REVERSED)
        .ifPresent(advance -> advance.reverse(event.date(), event.reason()));
  }

  // --- okuma

  /** Etabın avansları (silinmiş etabınkiler de) ve açıkta kalan avans uyarıları. */
  @Transactional(readOnly = true)
  public SubcontractAdvanceListResponse list(UUID legId) {
    ShipmentLeg leg = legs.findById(legId).orElse(null);
    List<SubcontractAdvance> rows = advances.findByLegIdOrderByAdvanceDateAscCreatedAtAsc(legId);
    UUID shipmentId =
        leg != null ? leg.getShipmentId() : rows.isEmpty() ? null : rows.get(0).getShipmentId();
    if (shipmentId == null) {
      throw legNotFound();
    }
    Shipment shipment = shipments.get(shipmentId);
    Map<UUID, String> names = names(rows);
    List<SubcontractAdvanceResponse> items =
        rows.stream().map(advance -> toResponse(advance, shipment, leg, names)).toList();
    List<String> warnings =
        items.stream().map(SubcontractAdvanceResponse::warning).filter(Objects::nonNull).toList();
    return new SubcontractAdvanceListResponse(legId, items, warnings);
  }

  /**
   * Seferin açıkta kalmış avanslarının uyarıları (iptal/etap silme yanıtları için). Sefer çağıranda
   * kilitlenmiş ve kapsamı denetlenmiştir.
   */
  @Transactional(readOnly = true)
  public List<String> openWarnings(UUID shipmentId, ShipmentStatus status) {
    List<SubcontractAdvance> open = advances.findByShipmentIdAndStatus(shipmentId, Status.OPEN);
    if (open.isEmpty()) {
      return List.of();
    }
    Map<UUID, String> names = names(open);
    List<String> warnings = new ArrayList<>();
    for (SubcontractAdvance advance : open) {
      ShipmentLeg leg = legs.findById(advance.getLegId()).orElse(null);
      String warning = warning(advance, status, leg, names);
      if (warning != null) {
        warnings.add(warning);
      }
    }
    return warnings;
  }

  // --- yardımcılar

  private SubcontractAdvance insert(SubcontractAdvance advance) {
    try {
      return advances.saveAndFlush(advance);
    } catch (DataIntegrityViolationException ex) {
      if (String.valueOf(ex.getMostSpecificCause().getMessage()).contains(IDEMPOTENCY_INDEX)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "IDEMPOTENCY_IN_PROGRESS",
            "İstek işleniyor; lütfen tekrar deneyin.");
      }
      throw ex;
    }
  }

  private void post(
      SubcontractAdvance advance, UUID accountId, Direction direction, String source, String text) {
    ledger.post(
        new Posting(
            accountId,
            advance.getBranchId(),
            direction,
            advance.getMoney(),
            advance.getAdvanceDate(),
            text,
            source,
            advance.getId(),
            advance.getExchangeRate()));
  }

  private static void validate(CreateSubcontractAdvanceRequest request) {
    if (request.money().amount() == null || request.money().amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    boolean cash = request.kind() == Kind.CASH;
    boolean valid =
        cash
            ? request.fundAccountId() != null && request.stationAccountId() == null
            : request.stationAccountId() != null && request.fundAccountId() == null;
    if (!valid) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "ADVANCE_SOURCE_INVALID",
          cash
              ? "Nakit avansta yalnız kasa/banka hesabı seçilir."
              : "Yakıt avansında yalnız istasyon carisi seçilir.");
    }
  }

  private Account existing(UUID accountId) {
    return accounts
        .findById(accountId)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı."));
  }

  /** "Taşeron yakıt avansı · SF-1 etap 1 · taşeron · açıklama". */
  private String description(SubcontractAdvance advance, Shipment shipment, ShipmentLeg leg) {
    StringBuilder text =
        new StringBuilder(
                advance.getKind() == Kind.FUEL ? "Taşeron yakıt avansı · " : "Taşeron avansı · ")
            .append(shipment.getNumber())
            .append(" etap ")
            .append(leg.getSequenceNo());
    if (advance.getDescription() != null) {
      text.append(" · ").append(advance.getDescription());
    }
    return LedgerDescriptions.fit(text.toString());
  }

  private Map<UUID, String> names(List<SubcontractAdvance> rows) {
    Set<UUID> ids = new HashSet<>();
    for (SubcontractAdvance advance : rows) {
      ids.add(advance.getCarrierAccountId());
      if (advance.getStationAccountId() != null) {
        ids.add(advance.getStationAccountId());
      }
    }
    Map<UUID, String> names = new HashMap<>();
    accounts.findAllById(ids).forEach(a -> names.put(a.getId(), a.getName()));
    return names;
  }

  /** Açık avans mahsup edilecek hakedişini kaybettiyse uyarı metni, değilse null. */
  static String warning(
      SubcontractAdvance advance, ShipmentStatus status, ShipmentLeg leg, Map<UUID, String> names) {
    if (advance.getStatus() != Status.OPEN) {
      return null;
    }
    String reason;
    if (status == ShipmentStatus.CANCELLED) {
      reason = "sefer iptal edildi";
    } else if (leg == null) {
      reason = "etap silindi";
    } else if (!advance.getCarrierAccountId().equals(leg.getCarrierAccountId())) {
      reason = "etap başka taşerona verildi";
    } else {
      return null;
    }
    return names.getOrDefault(advance.getCarrierAccountId(), "Taşeron")
        + " avansı açıkta: "
        + reason
        + "; avansı ters kaydedin ya da taşerondan tahsil edin.";
  }

  private SubcontractAdvanceResponse toResponse(
      SubcontractAdvance a, Shipment shipment, ShipmentLeg leg, Map<UUID, String> names) {
    Money money = FinancialMask.value(a.getMoney());
    BigDecimal rate = FinancialMask.value(a.getExchangeRate());
    return new SubcontractAdvanceResponse(
        a.getId(),
        a.getShipmentId(),
        a.getLegId(),
        a.getCarrierAccountId(),
        names.get(a.getCarrierAccountId()),
        a.getKind(),
        money,
        rate,
        a.getFundAccountId(),
        a.getStationAccountId(),
        a.getStationAccountId() == null ? null : names.get(a.getStationAccountId()),
        a.getSettlementId(),
        a.getAdvanceDate(),
        a.getDescription(),
        a.getStatus(),
        a.getOffsetCostId(),
        a.getOffsetOn(),
        a.getReversedOn(),
        warning(a, shipment.getStatus(), leg, names));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static BusinessException legNotFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "LEG_NOT_FOUND", "Etap bulunamadı.");
  }

  private static BusinessException advanceNotFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "SUBCONTRACT_ADVANCE_NOT_FOUND", "Taşeron avansı bulunamadı.");
  }
}
