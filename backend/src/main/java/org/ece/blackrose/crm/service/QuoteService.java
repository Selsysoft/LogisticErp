package org.ece.blackrose.crm.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.crm.domain.Contract;
import org.ece.blackrose.crm.domain.CrmTypes.OpportunityStage;
import org.ece.blackrose.crm.domain.CrmTypes.QuoteDeliveryStatus;
import org.ece.blackrose.crm.domain.CrmTypes.QuoteStatus;
import org.ece.blackrose.crm.domain.Quote;
import org.ece.blackrose.crm.domain.QuoteDelivery;
import org.ece.blackrose.crm.domain.QuoteLine;
import org.ece.blackrose.crm.repository.CrmRepositories.OpportunityRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.QuoteDeliveryRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.QuoteLineRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.QuoteRepository;
import org.ece.blackrose.crm.web.CrmDtos.AcceptQuoteRequest;
import org.ece.blackrose.crm.web.CrmDtos.AddQuoteLineRequest;
import org.ece.blackrose.crm.web.CrmDtos.EmailQuoteRequest;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.crm.web.CrmDtos.PriceRequest;
import org.ece.blackrose.crm.web.CrmDtos.QuoteDeliveryResponse;
import org.ece.blackrose.crm.web.CrmDtos.QuoteLineResponse;
import org.ece.blackrose.crm.web.CrmDtos.QuoteResponse;
import org.ece.blackrose.crm.web.CrmDtos.SaveQuoteRequest;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.files.FileService.Download;
import org.ece.blackrose.files.StoredFile;
import org.ece.blackrose.identity.service.AccountMailer;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyIdentityService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Taslak düzenlenebilir. Gönderilince fiyatlar ve PDF donar; değişiklik için yeni sürüm açılır.
 * Kabul, fırsatı kazanılmış yapar, adayı müşteriye çevirir ve sözleşme oluşturur.
 */
@Service
public class QuoteService {

  private static final String PDF_OWNER_TYPE = "QUOTE_PDF";
  private static final String PDF_TYPE = "application/pdf";

  public record RenderedPdf(String fileName, byte[] content) {}

  private final QuoteRepository quotes;
  private final QuoteLineRepository lines;
  private final OpportunityRepository opportunityRepository;
  private final OpportunityService opportunities;
  private final CustomerService customers;
  private final ContractService contracts;
  private final PricingService pricing;
  private final FileService files;
  private final CompanyIdentityService identities;
  private final ObjectMapper json;
  private final TenantClock clock;
  private final CompanyResolver companies;
  private final BranchScopeService scope;
  private final QuoteDeliveryRepository deliveries;
  private final AccountMailer mailer;

  public QuoteService(
      QuoteRepository quotes,
      QuoteLineRepository lines,
      OpportunityRepository opportunityRepository,
      OpportunityService opportunities,
      CustomerService customers,
      ContractService contracts,
      PricingService pricing,
      FileService files,
      CompanyIdentityService identities,
      ObjectMapper json,
      TenantClock clock,
      CompanyResolver companies,
      BranchScopeService scope,
      QuoteDeliveryRepository deliveries,
      AccountMailer mailer) {
    this.deliveries = deliveries;
    this.mailer = mailer;
    this.scope = scope;
    this.companies = companies;
    this.clock = clock;
    this.quotes = quotes;
    this.lines = lines;
    this.opportunityRepository = opportunityRepository;
    this.opportunities = opportunities;
    this.customers = customers;
    this.contracts = contracts;
    this.pricing = pricing;
    this.files = files;
    this.identities = identities;
    this.json = json;
  }

  @Transactional(readOnly = true)
  /**
   * Teklif listesi süzgeci (Paket 4 düzeltmesi). Boş liste/tarih/arama süzmez; tarih aralığı
   * geçerlilik tarihine uygulanır. İstenen şirketler kullanıcının kapsamıyla kesiştirilir.
   */
  @Schema(name = "QuoteServiceListQuery")
  public record ListQuery(
      List<QuoteStatus> statuses,
      List<UUID> accountIds,
      List<UUID> companyIds,
      List<String> currencies,
      LocalDate from,
      LocalDate to,
      String search) {}

  public Page<QuoteResponse> list(ListQuery query, Pageable pageable) {
    List<UUID> visible = scope.limited() ? scope.visibleCompanyIds() : null;
    return quotes
        .search(
            ListFilters.all(query.statuses()),
            ListFilters.orPlaceholder(query.statuses(), QuoteStatus.DRAFT),
            ListFilters.all(query.accountIds()),
            ListFilters.orPlaceholder(query.accountIds(), BranchFilter.NONE),
            visible == null,
            visible == null || visible.isEmpty() ? List.of(BranchFilter.NONE) : visible,
            ListFilters.all(query.companyIds()),
            ListFilters.orPlaceholder(query.companyIds(), BranchFilter.NONE),
            ListFilters.all(query.currencies()),
            ListFilters.orPlaceholder(query.currencies(), ""),
            ListFilters.fromOrMin(query.from()),
            ListFilters.toOrMax(query.to()),
            ListFilters.likeTerm(query.search()),
            pageable)
        .map(this::toResponse);
  }

  @Transactional(readOnly = true)
  public QuoteResponse get(UUID id) {
    return toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public List<QuoteResponse> versions(UUID id) {
    return quotes.findByNumberOrderByVersion(find(id).getNumber()).stream()
        .map(this::toResponse)
        .toList();
  }

  @Transactional
  public QuoteResponse create(SaveQuoteRequest request) {
    customers.find(request.accountId());
    if (request.opportunityId() != null
        && !opportunityRepository.existsById(request.opportunityId())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "OPPORTUNITY_NOT_FOUND", "Fırsat bulunamadı.");
    }
    UUID companyId =
        companies.forNewDocument(
            request.companyId() != null
                ? request.companyId()
                : scope.defaultCompanyForNew(companies.defaultCompanyId()));
    scope.requireCompanyVisible(companyId);
    String number = "T-%d-%06d".formatted(clock.today().getYear(), quotes.nextNumber());
    return toResponse(
        quotes.save(
            new Quote(
                number,
                1,
                request.accountId(),
                companyId,
                request.opportunityId(),
                request.tariffId(),
                request.taxRateId(),
                request.currency(),
                request.validUntil(),
                request.notes())));
  }

  @Transactional
  public QuoteResponse addLine(UUID quoteId, AddQuoteLineRequest request) {
    Quote quote = lockDraft(quoteId);
    PriceBreakdown price = priceLine(quote, request);
    if (!quote.getCurrency().equals(price.currency())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CURRENCY_MISMATCH",
          "Tarifenin para birimi teklifin para birimiyle aynı olmalıdır.");
    }
    lines.save(
        new QuoteLine(
            quote.getId(),
            request.origin(),
            request.destination(),
            request.vehicleType(),
            request.weightTon(),
            request.pallets(),
            request.distanceKm(),
            request.description(),
            price.net(),
            price.vat(),
            price.withholding(),
            price.total(),
            write(price)));
    recalculate(quote);
    return toResponse(quote);
  }

  @Transactional
  public QuoteResponse removeLine(UUID quoteId, UUID lineId) {
    Quote quote = lockDraft(quoteId);
    QuoteLine line =
        lines
            .findById(lineId)
            .filter(candidate -> candidate.getQuoteId().equals(quoteId))
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "QUOTE_LINE_NOT_FOUND", "Teklif satırı bulunamadı."));
    line.markDeleted();
    lines.flush();
    recalculate(quote);
    return toResponse(quote);
  }

  @Transactional
  public QuoteResponse send(UUID id) {
    Quote quote = lockDraft(id);
    List<QuoteLine> quoteLines = lines.findByQuoteIdOrderByCreatedAt(id);
    if (quoteLines.isEmpty()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "QUOTE_EMPTY", "Satırı olmayan teklif gönderilemez.");
    }
    if (quote.getOpportunityId() != null) {
      opportunities.advanceToQuote(quote.getOpportunityId());
    }
    byte[] pdf = render(quote, quoteLines);
    StoredFile file =
        files.storeGenerated(PDF_OWNER_TYPE, quote.getId(), fileName(quote), PDF_TYPE, pdf);
    quote.attachPdf(file.getId());
    quote.moveTo(QuoteStatus.SENT);
    return toResponse(quote);
  }

  /**
   * Teklif PDF'ini her alıcıya ayrı e-postayla, ek olarak gönderir; adresler birbirine görünmez.
   * Taslak teklif önce gönderilmiş sayılır (PDF donar). Her alıcı için sonuç kaydı tutulur;
   * gönderilemeyen alıcı {@code FAILED} olur, iş akışı durmaz.
   */
  @Transactional
  public List<QuoteDeliveryResponse> email(UUID id, EmailQuoteRequest request) {
    Quote quote = lock(id);
    if (quote.getStatus() == QuoteStatus.DRAFT) {
      send(id);
    } else if (quote.getStatus() != QuoteStatus.SENT && quote.getStatus() != QuoteStatus.ACCEPTED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "QUOTE_INVALID_STATE",
          "Yalnız gönderilmiş veya kabul edilmiş teklif e-postayla gönderilir.");
    }
    RenderedPdf pdf = pdf(id);
    String subject =
        request.subject() == null || request.subject().isBlank()
            ? "Teklif " + quote.getNumber()
            : request.subject().replaceAll("[\r\n]+", " ").strip();
    String text = emailText(quote, request.message());
    AccountMailer.Attachment attachment =
        new AccountMailer.Attachment(pdf.fileName(), PDF_TYPE, pdf.content());
    return request.recipients().stream()
        .map(String::strip)
        .distinct()
        .map(
            recipient ->
                deliveries.save(
                    new QuoteDelivery(
                        id,
                        recipient,
                        subject,
                        pdf.fileName(),
                        mailer.sendNoticeWithAttachment(recipient, subject, text, attachment)
                            ? QuoteDeliveryStatus.SENT
                            : QuoteDeliveryStatus.FAILED)))
        .map(QuoteService::toResponse)
        .toList();
  }

  @Transactional(readOnly = true)
  public List<QuoteDeliveryResponse> deliveries(UUID id) {
    find(id);
    return deliveries.findByQuoteIdOrderByCreatedAtDesc(id).stream()
        .map(QuoteService::toResponse)
        .toList();
  }

  private String emailText(Quote quote, String message) {
    StringBuilder text = new StringBuilder();
    if (message != null && !message.isBlank()) {
      text.append(message.strip()).append("\n\n");
    }
    text.append(quote.getNumber())
        .append(" numaralı teklifimiz ektedir.\n\n")
        .append(identities.of(quote.getCompanyId()).title());
    return text.toString();
  }

  private static QuoteDeliveryResponse toResponse(QuoteDelivery delivery) {
    return new QuoteDeliveryResponse(
        delivery.getId(),
        delivery.getRecipient(),
        delivery.getSubject(),
        delivery.getFileName(),
        delivery.getStatus(),
        delivery.getCreatedBy(),
        delivery.getCreatedAt());
  }

  /** Gönderilmiş veya reddedilmiş teklifin üzerine yeni taslak sürüm açar. */
  @Transactional
  public QuoteResponse newVersion(UUID id) {
    Quote current = lock(id);
    if (current.getStatus() != QuoteStatus.SENT && current.getStatus() != QuoteStatus.REJECTED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "QUOTE_INVALID_STATE",
          "Yalnız gönderilmiş veya reddedilmiş teklifin yeni sürümü açılabilir.");
    }
    Quote next =
        quotes.save(
            new Quote(
                current.getNumber(),
                current.getVersion() + 1,
                current.getAccountId(),
                current.getCompanyId(),
                current.getOpportunityId(),
                current.getTariffId(),
                current.getTaxRateId(),
                current.getCurrency(),
                current.getValidUntil(),
                current.getNotes()));
    List<QuoteLine> copies =
        lines.findByQuoteIdOrderByCreatedAt(id).stream()
            .map(line -> line.copyTo(next.getId()))
            .toList();
    lines.saveAll(copies);
    next.recalculate(copies);
    current.moveTo(QuoteStatus.SUPERSEDED);
    return toResponse(next);
  }

  @Transactional
  public QuoteResponse reject(UUID id) {
    Quote quote = lock(id);
    requireSent(quote);
    quote.moveTo(QuoteStatus.REJECTED);
    return toResponse(quote);
  }

  @Transactional
  public Contract accept(UUID id, AcceptQuoteRequest request, LocalDate today) {
    Quote quote = lock(id);
    requireSent(quote);
    if (quote.getValidUntil().isBefore(today)) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "QUOTE_EXPIRED", "Teklifin geçerlilik süresi dolmuş.");
    }
    quote.moveTo(QuoteStatus.ACCEPTED);
    customers.promoteLead(quote.getAccountId());
    if (quote.getOpportunityId() != null) {
      opportunities.move(
          quote.getOpportunityId(), OpportunityStage.WON, "Teklif " + quote.getNumber());
    }
    return contracts.create(
        quote.getAccountId(),
        quote.getCompanyId(),
        quote.getId(),
        request.tariffId() != null ? request.tariffId() : quote.getTariffId(),
        request.startDate(),
        request.endDate(),
        request.paymentTermDays(),
        request.fuelSurchargePercent(),
        request.waitingHourlyFee(),
        request.specialTerms());
  }

  /** Gönderilmiş teklifte arşivdeki belge, taslakta anlık önizleme döner. */
  @Transactional(readOnly = true)
  public RenderedPdf pdf(UUID id) {
    Quote quote = find(id);
    if (quote.getPdfFileId() != null) {
      Download download = files.openGenerated(quote.getPdfFileId());
      try (var content = download.content()) {
        return new RenderedPdf(download.file().getFileName(), content.readAllBytes());
      } catch (java.io.IOException ex) {
        throw new java.io.UncheckedIOException(ex);
      }
    }
    return new RenderedPdf(fileName(quote), render(quote, lines.findByQuoteIdOrderByCreatedAt(id)));
  }

  private PriceBreakdown priceLine(Quote quote, AddQuoteLineRequest request) {
    if (request.manualNet() != null) {
      return pricing.manual(request.manualNet(), quote.getCurrency(), quote.getTaxRateId());
    }
    return pricing.price(
        new PriceRequest(
            quote.getAccountId(),
            quote.getTariffId(),
            quote.getTaxRateId(),
            clock.today(),
            request.origin(),
            request.destination(),
            request.vehicleType(),
            request.weightTon(),
            request.pallets(),
            request.distanceKm(),
            request.waitingHours(),
            request.extraStops(),
            request.adr(),
            request.tollAmount(),
            quote.getCompanyId()));
  }

  private byte[] render(Quote quote, List<QuoteLine> quoteLines) {
    return QuotePdf.render(
        quote,
        quoteLines,
        customers.find(quote.getAccountId()).getName(),
        identities.of(quote.getCompanyId()));
  }

  private static String fileName(Quote quote) {
    return "%s-v%d.pdf".formatted(quote.getNumber(), quote.getVersion());
  }

  private void recalculate(Quote quote) {
    quote.recalculate(lines.findByQuoteIdOrderByCreatedAt(quote.getId()));
  }

  private static void requireSent(Quote quote) {
    if (quote.getStatus() != QuoteStatus.SENT) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "QUOTE_INVALID_STATE",
          "Bu işlem yalnız gönderilmiş teklifte yapılır.");
    }
  }

  private Quote lockDraft(UUID id) {
    Quote quote = lock(id);
    if (quote.getStatus() != QuoteStatus.DRAFT) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "QUOTE_LOCKED",
          "Gönderilmiş teklif değiştirilemez; yeni sürüm açın.");
    }
    return quote;
  }

  private Quote lock(UUID id) {
    return visible(quotes.findForUpdate(id).orElseThrow(QuoteService::notFound));
  }

  private Quote find(UUID id) {
    return visible(quotes.findById(id).orElseThrow(QuoteService::notFound));
  }

  /** Teklif PDF'i şirketin unvan ve logosunu taşır; LIMITED kullanıcıda şirket görünür olmalı. */
  private Quote visible(Quote quote) {
    scope.requireCompanyVisible(quote.getCompanyId());
    return quote;
  }

  private static BusinessException notFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "QUOTE_NOT_FOUND", "Teklif bulunamadı.");
  }

  private QuoteResponse toResponse(Quote quote) {
    List<QuoteLineResponse> lineResponses =
        lines.findByQuoteIdOrderByCreatedAt(quote.getId()).stream()
            .map(
                line ->
                    new QuoteLineResponse(
                        line.getId(),
                        line.getOrigin(),
                        line.getDestination(),
                        line.getVehicleType(),
                        line.getWeightTon(),
                        line.getPallets(),
                        line.getDistanceKm(),
                        line.getDescription(),
                        line.getNetAmount(),
                        line.getVatAmount(),
                        line.getWithholdingAmount(),
                        line.getTotalAmount(),
                        read(line.getBreakdown())))
            .toList();
    return new QuoteResponse(
        quote.getId(),
        quote.getNumber(),
        quote.getVersion(),
        quote.getAccountId(),
        quote.getCompanyId(),
        quote.getOpportunityId(),
        quote.getTariffId(),
        quote.getTaxRateId(),
        quote.getCurrency(),
        quote.getValidUntil(),
        quote.getStatus(),
        quote.getNet(),
        quote.getVat(),
        quote.getWithholding(),
        quote.getTotal(),
        quote.getNotes(),
        lineResponses);
  }

  private String write(PriceBreakdown breakdown) {
    try {
      return json.writeValueAsString(breakdown);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private PriceBreakdown read(String value) {
    try {
      return json.readValue(value, PriceBreakdown.class);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
