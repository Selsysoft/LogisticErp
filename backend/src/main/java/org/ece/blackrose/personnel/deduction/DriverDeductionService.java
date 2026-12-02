package org.ece.blackrose.personnel.deduction;

import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.domain.FundAccount;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.FundService;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.service.SettlementReversedEvent;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.personnel.deduction.DeductionDtos.DriverDeductionRequest;
import org.ece.blackrose.personnel.deduction.DeductionDtos.DriverDeductionResponse;
import org.ece.blackrose.personnel.deduction.DeductionDtos.DriverDeductionReverseRequest;
import org.ece.blackrose.personnel.deduction.DeductionRepositories.DriverDeductionRepository;
import org.ece.blackrose.personnel.deduction.DeductionTypes.DeductionStatus;
import org.ece.blackrose.personnel.service.PersonnelService;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücü kesintisi (K9; 14 §5.4 "haciz ya da icra ödemesi: şirket şoför adına öder, ondan keser").
 * Kesinti sürücünün personel carisine BORÇ yazılır. Kasadan/bankadan ödendiyse tek {@link
 * SettlementService} ödemesi (anahtar {@code gded:<id>}) hem fon çıkışını hem cari borcunu yazar;
 * ödemesiz kayıtta {@link LedgerService} kaynağı {@code DRIVER_DEDUCTION}/id. {@code
 * Idempotency-Key} aynı kaydı döner. İptal ters kayıttır: ödemeli kayıtta settlement ters çevrilir
 * (finans ekranından ters çevrilse de {@link SettlementReversedEvent} kaydı günceller).
 */
@Service
public class DriverDeductionService {

  /** Ödemesiz kesintinin defter kaynağı. */
  public static final String SOURCE = "DRIVER_DEDUCTION";

  /** Settlement anahtarı öneki (SettlementService sürücü anahtarları listesinde). */
  public static final String KEY = "gded:";

  private static final String CLIENT_INDEX = "driver_deduction_client_uq";
  private static final String PAYMENT_AUTHORITY = "FINANCE_PAYMENT_CREATE";

  private final DriverDeductionRepository deductions;
  private final DriverRepository drivers;
  private final BranchScopeService scope;
  private final CompanyResolver companies;
  private final FundService funds;
  private final FundAccountRepository fundAccounts;
  private final SettlementService settlements;
  private final LedgerService ledger;
  private final PersonnelService personnel;
  private final AuditService audit;

  @SuppressWarnings("java:S107")
  public DriverDeductionService(
      DriverDeductionRepository deductions,
      DriverRepository drivers,
      BranchScopeService scope,
      CompanyResolver companies,
      FundService funds,
      FundAccountRepository fundAccounts,
      SettlementService settlements,
      LedgerService ledger,
      PersonnelService personnel,
      AuditService audit) {
    this.deductions = deductions;
    this.drivers = drivers;
    this.scope = scope;
    this.companies = companies;
    this.funds = funds;
    this.fundAccounts = fundAccounts;
    this.settlements = settlements;
    this.ledger = ledger;
    this.personnel = personnel;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<DriverDeductionResponse> list(UUID driverId) {
    visibleDriver(driverId);
    return deductions
        .findByDriverIdAndDeletedFalseOrderByDeductionDateDescCreatedAtDesc(driverId)
        .stream()
        .map(DriverDeductionService::toResponse)
        .toList();
  }

  @Transactional
  public DriverDeductionResponse create(
      UUID driverId, DriverDeductionRequest body, String idempotencyKey) {
    Driver driver = visibleDriver(driverId);
    requireFinancialView();
    String key = idempotencyKey == null ? null : KEY + "c:" + idempotencyKey;
    if (key != null) {
      DriverDeduction existing = deductions.findByClientKey(key).orElse(null);
      if (existing != null) {
        if (!existing.getDriverId().equals(driverId)) {
          throw new BusinessException(
              HttpStatus.UNPROCESSABLE_ENTITY,
              "IDEMPOTENCY_KEY_REUSED",
              "Bu işlem anahtarı başka bir kayıt için kullanılmış.");
        }
        return toResponse(existing);
      }
    }
    if (body.money().amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    FundAccount fund = null;
    if (body.fundAccountId() != null) {
      if (!has(PAYMENT_AUTHORITY)) {
        throw new BusinessException(
            HttpStatus.FORBIDDEN,
            "PAYMENT_PERMISSION_REQUIRED",
            "Kasadan/bankadan ödeme için ödeme oluşturma izni gerekir.");
      }
      fund = funds.findVisible(body.fundAccountId());
      FundService.requireActive(fund);
      fundAccounts.lockAll(List.of(fund.getId()));
    }
    UUID accountId = personnel.accountForDriver(driverId);
    String description = body.description().trim();
    String fileNo = blankToNull(body.fileNo());
    DriverDeduction deduction =
        new DriverDeduction(
            driverId,
            companies.companyOf(driver.getBranchId()),
            driver.getBranchId(),
            accountId,
            body.kind(),
            body.money(),
            body.date(),
            description,
            fileNo,
            fund == null ? null : fund.getId(),
            key);
    try {
      deductions.saveAndFlush(deduction);
    } catch (DataIntegrityViolationException ex) {
      if (String.valueOf(ex.getMostSpecificCause().getMessage()).contains(CLIENT_INDEX)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "IDEMPOTENCY_IN_PROGRESS",
            "İstek işleniyor; lütfen tekrar deneyin.");
      }
      throw ex;
    }
    String text =
        LedgerDescriptions.fit(
            body.kind().label()
                + (fileNo == null ? "" : " · dosya " + fileNo)
                + " · "
                + driver.getFullName()
                + " · "
                + description);
    if (fund != null) {
      Settlement settlement =
          settlements.create(
              SettlementType.PAYMENT,
              new SettlementRequest(
                  SettlementMethod.valueOf(fund.getKind().name()),
                  accountId,
                  driver.getBranchId(),
                  fund.getId(),
                  null,
                  null,
                  null,
                  body.money(),
                  body.date(),
                  text,
                  body.exchangeRate()),
              KEY + deduction.getId(),
              null);
      deduction.linkSettlement(settlement.getId());
      deductions.save(deduction);
    } else {
      ledger.post(
          new Posting(
              accountId,
              driver.getBranchId(),
              Direction.DEBIT,
              body.money(),
              body.date(),
              text,
              SOURCE,
              deduction.getId(),
              body.exchangeRate()));
    }
    return toResponse(deduction);
  }

  /**
   * Ters kayıt: ödemeli kesintide settlement ters çevrilir (fon + cari), ödemesizde defter satırı.
   * Tarih kesinti tarihinden önce olamaz (422 {@code DEDUCTION_REVERSE_DATE_INVALID}); tekrar çağrı
   * olduğu gibi döner.
   */
  @Transactional
  public DriverDeductionResponse reverse(UUID id, DriverDeductionReverseRequest request) {
    DriverDeduction deduction =
        deductions
            .findById(id)
            .filter(d -> !d.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "DRIVER_DEDUCTION_NOT_FOUND",
                        "Sürücü kesintisi bulunamadı."));
    scope.requireVisible(deduction.getBranchId());
    requireFinancialView();
    if (deduction.getStatus() == DeductionStatus.REVERSED) {
      return toResponse(deduction);
    }
    if (request.date().isBefore(deduction.getDeductionDate())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DEDUCTION_REVERSE_DATE_INVALID",
          "İptal tarihi kesinti tarihinden önce olamaz.");
    }
    String reason = blankToNull(request.reason());
    String text =
        LedgerDescriptions.fit(
            deduction.getKind().label() + " iptali" + (reason == null ? "" : ": " + reason));
    if (deduction.getSettlementId() != null) {
      if (!has(PAYMENT_AUTHORITY)) {
        throw new BusinessException(
            HttpStatus.FORBIDDEN,
            "PAYMENT_PERMISSION_REQUIRED",
            "Ödemeli kesintiyi iptal etmek için ödeme oluşturma izni gerekir.");
      }
      // Olay dinleyicisi kaydı REVERSED yapar; gerekçe burada da saklanır.
      settlements.reverse(deduction.getSettlementId(), request.date(), text);
    } else {
      ledger.reverseSource(SOURCE, deduction.getId(), request.date(), text);
    }
    deduction.reversed(request.date(), reason);
    deductions.save(deduction);
    audit.record(
        AuditEvent.DRIVER_DEDUCTION_REVERSED,
        "DRIVER_DEDUCTION:" + id,
        "date="
            + request.date()
            + " "
            + deduction.getAmount().stripTrailingZeros().toPlainString()
            + " "
            + deduction.getCurrency());
    return toResponse(deduction);
  }

  /** Ödemeli kesintinin settlement'ı (finans ekranından da) ters çevrildi: kayıt iptal olur. */
  @EventListener
  public void onSettlementReversed(SettlementReversedEvent event) {
    deductions
        .findBySettlementId(event.settlementId())
        .filter(d -> d.getStatus() == DeductionStatus.POSTED)
        .ifPresent(
            d -> {
              d.reversed(event.date(), blankToNull(event.reason()));
              deductions.save(d);
            });
  }

  // --- iç

  private Driver visibleDriver(UUID driverId) {
    Driver driver =
        drivers
            .findById(driverId)
            .filter(d -> !d.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    return driver;
  }

  static void requireFinancialView() {
    if (!FinancialMask.visible()) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "FINANCIAL_VIEW_REQUIRED",
          "Kesinti tutarı girmek için mali alanları görme izni gerekir.");
    }
  }

  static boolean has(String authority) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth != null
        && auth.getAuthorities().stream().anyMatch(a -> authority.equals(a.getAuthority()));
  }

  static DriverDeductionResponse toResponse(DriverDeduction d) {
    return new DriverDeductionResponse(
        d.getId(),
        d.getDriverId(),
        d.getKind(),
        FinancialMask.value(d.getAmount()),
        d.getCurrency(),
        d.getDeductionDate(),
        d.getDescription(),
        d.getFileNo(),
        d.getFundAccountId(),
        d.getSettlementId(),
        d.getStatus(),
        d.getReversedOn(),
        d.getReverseReason(),
        d.getCreatedBy(),
        d.getCreatedAt());
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
