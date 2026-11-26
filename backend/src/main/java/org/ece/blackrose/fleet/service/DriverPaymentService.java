package org.ece.blackrose.fleet.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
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
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.DriverPaymentKind;
import org.ece.blackrose.fleet.domain.DriverPayment;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.DriverPaymentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.DriverPaymentRequest;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.DriverPaymentResponse;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.personnel.service.PersonnelService;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücüye basit ödeme (P4b-B2a, karar 8, K-3): maaş (resmi/elden), prim, harcırah. Ödeme {@link
 * SettlementService} ile (cari BORÇ, kasa/banka ÇIKIŞ), aynı tutarda tahakkuk {@link LedgerService}
 * ile (cari ALACAK, kaynak {@code DRIVER_PAYMENT}/id) yazılır; sürücü carisi sıfır kalır. Bordro
 * motoru değildir (DA-9). Ödemenin ters kaydı tahakkuku da ters çevirir. P5-B4: ödeme ve tahakkuk
 * sürücünün personel kartının, sürücünün şirketine bağlı carisine yazılır (kart yoksa açılır).
 */
@Service
public class DriverPaymentService {

  /** Tahakkukun defter kaynağı. */
  public static final String SOURCE = "DRIVER_PAYMENT";

  private static final String KEY = "dpay:";

  /**
   * P8-B2: maaş türleri bu basit ödemede kapandı (yeni kayıt 409 {@code SALARY_USE_PAYROLL}); eski
   * kayıtlar kalır. Prim ve harcırah sürer.
   */
  static final Set<DriverPaymentKind> SALARY_KINDS =
      EnumSet.of(DriverPaymentKind.SALARY_OFFICIAL, DriverPaymentKind.SALARY_CASH);

  /** Maaş ekranı. */
  static final String PAYROLL_ROUTE = "/personnel/payroll";

  private static final String CLIENT_INDEX = "driver_payment_client_uq";

  private final DriverPaymentRepository payments;
  private final DriverRepository drivers;
  private final UserAccountRepository users;
  private final BranchScopeService scope;
  private final CompanyResolver companies;
  private final FundService funds;
  private final FundAccountRepository fundAccounts;
  private final SettlementService settlements;
  private final LedgerService ledger;
  private final PersonnelService personnel;

  @PersistenceContext private EntityManager entityManager;

  @SuppressWarnings("java:S107")
  public DriverPaymentService(
      DriverPaymentRepository payments,
      DriverRepository drivers,
      UserAccountRepository users,
      BranchScopeService scope,
      CompanyResolver companies,
      FundService funds,
      FundAccountRepository fundAccounts,
      SettlementService settlements,
      LedgerService ledger,
      PersonnelService personnel) {
    this.payments = payments;
    this.drivers = drivers;
    this.users = users;
    this.scope = scope;
    this.companies = companies;
    this.funds = funds;
    this.fundAccounts = fundAccounts;
    this.settlements = settlements;
    this.ledger = ledger;
    this.personnel = personnel;
  }

  /**
   * Ödeme + tahakkuk. İş yeri sürücüden türetilir; fon görünür, etkin ve aynı şirketten olmalı
   * (başka şirket 422 {@code COMPANY_MISMATCH}). {@code Idempotency-Key} aynı ödemeyi döner.
   */
  @Transactional
  public DriverPaymentResponse pay(
      UUID driverId, DriverPaymentRequest body, String idempotencyKey) {
    Driver driver =
        drivers
            .findById(driverId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    String key = idempotencyKey == null ? null : KEY + "c:" + idempotencyKey;
    if (key != null) {
      DriverPayment existing = payments.findByClientKey(key).orElse(null);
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
    if (SALARY_KINDS.contains(body.kind())) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SALARY_USE_PAYROLL",
          "Maaş ödemesi Maaş ekranından yapılır (Maaş hesapla, tahakkuk ve ödeme).",
          List.of("route=" + PAYROLL_ROUTE));
    }
    if (body.kind() == DriverPaymentKind.PER_DIEM && hasOpenPerDiem(driverId)) {
      // P8 düzeltme: onaylı sefer harcırahı varken bu basit yol cariyi ikinci kez alacaklandırırdı.
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "PER_DIEM_USE_SHIPMENT",
          "Bu sürücünün onaylı, ödenmemiş sefer harcırahı var; ödeme sefer kartındaki Harcırah"
              + " bölümünden yapılır.");
    }
    UUID accountId = personnel.accountForDriver(driverId);
    FundAccount fund = funds.findVisible(body.fundAccountId());
    FundService.requireActive(fund);
    fundAccounts.lockAll(List.of(fund.getId()));
    UUID payer = AuthenticatedUser.require().id();
    DriverPayment payment =
        new DriverPayment(
            driver,
            companies.companyOf(driver.getBranchId()),
            body.kind(),
            body.money(),
            body.date(),
            blankToNull(body.note()),
            key,
            payer);
    try {
      payments.saveAndFlush(payment);
    } catch (DataIntegrityViolationException ex) {
      if (String.valueOf(ex.getMostSpecificCause().getMessage()).contains(CLIENT_INDEX)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "IDEMPOTENCY_IN_PROGRESS",
            "İstek işleniyor; lütfen tekrar deneyin.");
      }
      throw ex;
    }
    String suffix =
        " · "
            + driver.getFullName()
            + " · ödeyen: "
            + users.findById(payer).map(u -> u.getFullName()).orElse("—");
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
                LedgerDescriptions.fit(body.kind().paymentText() + suffix),
                body.exchangeRate()),
            KEY + payment.getId(),
            null);
    payment.linkSettlement(settlement.getId());
    payments.save(payment);
    ledger.post(
        new Posting(
            accountId,
            driver.getBranchId(),
            Direction.CREDIT,
            body.money(),
            body.date(),
            LedgerDescriptions.fit(body.kind().accrualText() + suffix),
            SOURCE,
            payment.getId(),
            body.exchangeRate()));
    return toResponse(payment);
  }

  /** Sürücünün onaylı, ödenmemiş sefer harcırahı (P8-B3) var mı? */
  private boolean hasOpenPerDiem(UUID driverId) {
    return !entityManager
        .createNativeQuery(
            "select 1 from per_diem where driver_id = :driver and status = 'APPROVED'"
                + " and deleted = false limit 1")
        .setParameter("driver", driverId)
        .getResultList()
        .isEmpty();
  }

  /** Ödemenin settlement'ı ters çevrildi: tahakkuk da aynı tarihle ters çevrilir. */
  @EventListener
  public void onSettlementReversed(SettlementReversedEvent event) {
    payments
        .findBySettlementId(event.settlementId())
        .ifPresent(
            payment -> {
              ledger.reverseSource(
                  SOURCE,
                  payment.getId(),
                  event.date(),
                  LedgerDescriptions.fit("Tahakkuk iptali: " + payment.getKind().accrualText()));
              payment.reversed();
              payments.save(payment);
            });
  }

  private static DriverPaymentResponse toResponse(DriverPayment payment) {
    return new DriverPaymentResponse(
        payment.getId(),
        payment.getDriverId(),
        payment.getKind(),
        payment.getAmount(),
        payment.getCurrency(),
        payment.getPaymentDate(),
        payment.getNote(),
        payment.getStatus(),
        payment.getSettlementId());
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
