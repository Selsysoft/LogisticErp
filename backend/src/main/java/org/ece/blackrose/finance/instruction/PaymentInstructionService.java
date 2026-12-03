package org.ece.blackrose.finance.instruction;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalSource;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalStatus;
import org.ece.blackrose.finance.domain.FinanceTypes.FundKind;
import org.ece.blackrose.finance.domain.FundAccount;
import org.ece.blackrose.finance.domain.PaymentEvidence;
import org.ece.blackrose.finance.domain.PaymentPlan;
import org.ece.blackrose.finance.repository.ApprovalInboxQuery;
import org.ece.blackrose.finance.repository.ApprovalInboxQuery.Criteria;
import org.ece.blackrose.finance.repository.ApprovalInboxQuery.Row;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.PaymentPlanRepository;
import org.ece.blackrose.finance.repository.PaymentEvidenceRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DA 13.4 ödeme talimat listesi (nötr biçim). Birleşik onay kutusunda onaylanmış ve henüz ödenmemiş
 * (durum {@code APPROVED} ya da {@code INSTRUCTED}) avans, sürücü masrafı ve ödeme talepleri,
 * seçilen banka hesabının şirketi ve para birimiyle süzülür; satırda alıcı IBAN'ı (talimatta
 * yazıldıysa), alıcı adı, tutar, para birimi, açıklama ve vade bulunur. Para hareketi YAZMAZ: ödeme
 * yine onay kutusunun "öde" adımıyla (SettlementService) kaydedilir.
 *
 * <p>Bankaya özel dosya biçimi yoktur; banka dosya biçimi gelince {@link PaymentInstructionFormat}
 * gerçeklemesi eklenir. Düz IBAN yalnız dosyada açılır ve dışa aktarım denetime yazılır; ön izleme
 * yanıtı maskelidir.
 */
@Service
public class PaymentInstructionService {

  static final String ORDER = "x.requested_at asc";
  private static final List<String> SOURCES =
      List.of(
          ApprovalSource.PAYMENT_REQUEST.name(),
          ApprovalSource.ADVANCE_REQUEST.name(),
          ApprovalSource.DRIVER_EXPENSE.name());
  private static final List<String> PAYABLE =
      List.of(ApprovalStatus.APPROVED.name(), ApprovalStatus.INSTRUCTED.name());

  /** Talimat satırı; {@code iban} dosyada düz, ön izlemede maskeli (talimatsızda boş). */
  @Schema(name = "PaymentInstructionLine")
  public record InstructionLine(
      ApprovalSource sourceType,
      UUID sourceId,
      String referenceNo,
      ApprovalStatus status,
      String payeeName,
      String iban,
      String holder,
      BigDecimal amount,
      String currency,
      String description,
      LocalDate dueDate,
      LocalDate requestedOn,
      boolean self) {}

  /** Seçilen banka hesabından verilecek talimatların listesi. */
  @Schema(name = "PaymentInstructionBatch")
  public record InstructionBatch(
      UUID bankAccountId,
      String bankAccountName,
      String bankName,
      String debitIban,
      String currency,
      UUID companyId,
      LocalDate from,
      LocalDate to,
      List<InstructionLine> lines,
      BigDecimal total,
      long missingIbanCount) {}

  private final ApprovalInboxQuery query;
  private final FundAccountRepository funds;
  private final PaymentEvidenceRepository evidences;
  private final PaymentPlanRepository plans;
  private final BranchScopeService scope;
  private final PersonalDataProtector protector;
  private final AuditService audit;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public PaymentInstructionService(
      ApprovalInboxQuery query,
      FundAccountRepository funds,
      PaymentEvidenceRepository evidences,
      PaymentPlanRepository plans,
      BranchScopeService scope,
      PersonalDataProtector protector,
      AuditService audit,
      TenantClock clock) {
    this.query = query;
    this.funds = funds;
    this.evidences = evidences;
    this.plans = plans;
    this.scope = scope;
    this.protector = protector;
    this.audit = audit;
    this.clock = clock;
  }

  /** Ön izleme: IBAN maskeli. */
  @Transactional(readOnly = true)
  public InstructionBatch preview(UUID bankAccountId, LocalDate from, LocalDate to) {
    return build(bankAccountId, from, to, false);
  }

  /** Dosya için: IBAN düz; dışa aktarım denetime yazılır (ayrıntıda IBAN yok). */
  @Transactional
  public InstructionBatch forExport(UUID bankAccountId, LocalDate from, LocalDate to) {
    InstructionBatch batch = build(bankAccountId, from, to, true);
    audit.record(
        AuditEvent.PAYMENT_INSTRUCTIONS_EXPORTED,
        "PAYMENT_INSTRUCTIONS:" + bankAccountId,
        batch.lines().size() + " satır");
    return batch;
  }

  private InstructionBatch build(UUID bankAccountId, LocalDate from, LocalDate to, boolean plain) {
    if (from != null && to != null && from.isAfter(to)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Başlangıç bitişten sonra olamaz.");
    }
    FundAccount fund = visibleFund(bankAccountId);
    if (fund.getKind() != FundKind.BANK) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "INSTRUCTION_BANK_REQUIRED",
          "Talimat listesi yalnız banka hesabı için üretilir.");
    }
    String currency = fund.getCurrency().trim();
    Criteria criteria =
        new Criteria(
            scope.allowedOrNull(),
            null,
            SOURCES,
            PAYABLE,
            null,
            List.of(fund.getCompanyId()),
            from == null ? null : clock.startOf(from),
            to == null ? null : clock.startOf(to.plusDays(1)));
    List<Row> rows =
        query.page(criteria, ORDER, TableDownload.MAX_ROWS + 1, 0).stream()
            .filter(r -> currency.equals(r.currency()))
            .toList();
    TableDownload.requireWithinLimit(rows.size());
    Map<UUID, PaymentEvidence> byEvidence =
        evidences
            .findAllById(rows.stream().map(Row::evidenceId).filter(id -> id != null).toList())
            .stream()
            .collect(Collectors.toMap(PaymentEvidence::getId, Function.identity()));
    Set<UUID> planIds =
        rows.stream()
            .filter(r -> ApprovalSource.PAYMENT_REQUEST.name().equals(r.sourceType()))
            .map(Row::sourceId)
            .collect(Collectors.toSet());
    Map<UUID, LocalDate> dues =
        planIds.isEmpty()
            ? Map.of()
            : plans.findAllById(planIds).stream()
                .collect(Collectors.toMap(PaymentPlan::getId, PaymentPlan::getDueDate));
    List<InstructionLine> lines = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    long missing = 0;
    for (Row r : rows) {
      PaymentEvidence e = r.evidenceId() == null ? null : byEvidence.get(r.evidenceId());
      String iban = iban(e, plain);
      if (iban == null) {
        missing++;
      }
      Instant requested = r.requestedAt();
      lines.add(
          new InstructionLine(
              ApprovalSource.valueOf(r.sourceType()),
              r.sourceId(),
              r.referenceNo(),
              ApprovalStatus.valueOf(r.status()),
              r.subjectName(),
              iban,
              e == null || e.getInstructionHolder() == null
                  ? r.subjectName()
                  : e.getInstructionHolder(),
              r.amount(),
              r.currency(),
              description(r, e),
              dues.get(r.sourceId()),
              requested == null ? null : clock.dateOf(requested),
              e != null && e.isInstructionSelf()));
      total = total.add(r.amount());
    }
    return new InstructionBatch(
        fund.getId(),
        fund.getName(),
        fund.getBankName(),
        fund.getIban(),
        currency,
        fund.getCompanyId(),
        from,
        to,
        lines,
        total,
        missing);
  }

  /** Kapsam dışı ya da silinmiş fon 404 (varlık sızdırılmaz). */
  private FundAccount visibleFund(UUID id) {
    FundAccount fund =
        funds
            .findById(id)
            .filter(f -> !f.isDeleted())
            .orElseThrow(PaymentInstructionService::fundNotFound);
    Set<UUID> allowed = scope.allowedOrNull();
    if (allowed != null && !allowed.contains(fund.getBranchId())) {
      throw fundNotFound();
    }
    return fund;
  }

  private String iban(PaymentEvidence e, boolean plain) {
    if (e == null || e.getInstructionIbanEnc() == null) {
      return null;
    }
    return plain ? protector.decrypt(e.getInstructionIbanEnc()) : e.getInstructionIbanMasked();
  }

  private static String description(Row r, PaymentEvidence e) {
    String note = e == null ? null : e.getInstructionNote();
    if (note != null && !note.isBlank()) {
      return note;
    }
    return r.description() != null && !r.description().isBlank()
        ? r.description()
        : r.referenceNo();
  }

  private static BusinessException fundNotFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "FUND_NOT_FOUND", "Banka hesabı bulunamadı.");
  }
}
