package org.ece.blackrose.crm.web;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.changelog.EntityChangeLogDtos.EntityChangeLogResponse;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.crm.domain.Contact;
import org.ece.blackrose.crm.domain.CrmTypes.OpportunityStage;
import org.ece.blackrose.crm.domain.CrmTypes.QuoteStatus;
import org.ece.blackrose.crm.repository.CrmRepositories.ContactRepository;
import org.ece.blackrose.crm.service.ContractService;
import org.ece.blackrose.crm.service.CustomerService;
import org.ece.blackrose.crm.service.OpportunityService;
import org.ece.blackrose.crm.service.PricingService;
import org.ece.blackrose.crm.service.QuoteService;
import org.ece.blackrose.crm.service.QuoteService.RenderedPdf;
import org.ece.blackrose.crm.service.QuoteToShipmentService;
import org.ece.blackrose.crm.service.TariffService;
import org.ece.blackrose.crm.web.CrmDtos.AcceptQuoteRequest;
import org.ece.blackrose.crm.web.CrmDtos.ActivityResponse;
import org.ece.blackrose.crm.web.CrmDtos.AddQuoteLineRequest;
import org.ece.blackrose.crm.web.CrmDtos.ContactResponse;
import org.ece.blackrose.crm.web.CrmDtos.ContractResponse;
import org.ece.blackrose.crm.web.CrmDtos.ContractStatusRequest;
import org.ece.blackrose.crm.web.CrmDtos.ConvertQuoteRequest;
import org.ece.blackrose.crm.web.CrmDtos.CrmDashboardResponse;
import org.ece.blackrose.crm.web.CrmDtos.CustomerResponse;
import org.ece.blackrose.crm.web.CrmDtos.EmailQuoteRequest;
import org.ece.blackrose.crm.web.CrmDtos.MoveStageRequest;
import org.ece.blackrose.crm.web.CrmDtos.OpportunityResponse;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.crm.web.CrmDtos.PriceRequest;
import org.ece.blackrose.crm.web.CrmDtos.QuoteConversionResponse;
import org.ece.blackrose.crm.web.CrmDtos.QuoteDeliveryResponse;
import org.ece.blackrose.crm.web.CrmDtos.QuoteResponse;
import org.ece.blackrose.crm.web.CrmDtos.SaveActivityRequest;
import org.ece.blackrose.crm.web.CrmDtos.SaveContactRequest;
import org.ece.blackrose.crm.web.CrmDtos.SaveContractRequest;
import org.ece.blackrose.crm.web.CrmDtos.SaveCustomerRequest;
import org.ece.blackrose.crm.web.CrmDtos.SaveOpportunityRequest;
import org.ece.blackrose.crm.web.CrmDtos.SavePriceAdjustmentRequest;
import org.ece.blackrose.crm.web.CrmDtos.SaveQuoteRequest;
import org.ece.blackrose.crm.web.CrmDtos.SaveTariffLineRequest;
import org.ece.blackrose.crm.web.CrmDtos.SaveTariffRequest;
import org.ece.blackrose.crm.web.CrmDtos.SaveTaxRateRequest;
import org.ece.blackrose.crm.web.CrmDtos.TariffLineResponse;
import org.ece.blackrose.crm.web.CrmDtos.TariffResponse;
import org.ece.blackrose.crm.web.CrmDtos.TaxRateResponse;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/crm")
public class CrmController {

  private static final String VIEW = "hasAuthority('CRM_VIEW')";
  private static final String EDIT = "hasAuthority('CRM_EDIT')";
  private static final String VIEW_FINANCIAL =
      "hasAuthority('CRM_VIEW') and hasAuthority('FINANCIAL_VIEW')";
  private static final String EDIT_FINANCIAL =
      "hasAuthority('CRM_EDIT') and hasAuthority('FINANCIAL_VIEW')";

  private final CustomerService customers;
  private final ContactRepository contacts;
  private final OpportunityService opportunities;
  private final TariffService tariffs;
  private final PricingService pricing;
  private final QuoteService quotes;
  private final ContractService contracts;
  private final CrmMapper mapper;
  private final TenantClock clock;
  private final QuoteToShipmentService conversions;

  public CrmController(
      CustomerService customers,
      ContactRepository contacts,
      OpportunityService opportunities,
      TariffService tariffs,
      PricingService pricing,
      QuoteService quotes,
      ContractService contracts,
      CrmMapper mapper,
      TenantClock clock,
      QuoteToShipmentService conversions) {
    this.conversions = conversions;
    this.clock = clock;
    this.customers = customers;
    this.contacts = contacts;
    this.opportunities = opportunities;
    this.tariffs = tariffs;
    this.pricing = pricing;
    this.quotes = quotes;
    this.contracts = contracts;
    this.mapper = mapper;
  }

  // Müşteri ve kişi

  @GetMapping("/customers")
  @PreAuthorize(VIEW)
  PageResponse<CustomerResponse> listCustomers(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<AccountType> type,
      @RequestParam(required = false) List<String> segment,
      @RequestParam(required = false) List<String> tag,
      Pageable pageable) {
    return customers.list(new CustomerService.ListQuery(search, type, segment, tag), pageable);
  }

  @GetMapping("/customers/{id}")
  @PreAuthorize(VIEW)
  CustomerResponse getCustomer(@PathVariable UUID id) {
    return customers.get(id);
  }

  @PostMapping("/customers")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  CustomerResponse createCustomer(@Valid @RequestBody SaveCustomerRequest request) {
    return customers.create(request);
  }

  @PutMapping("/customers/{id}")
  @PreAuthorize(EDIT)
  CustomerResponse updateCustomer(
      @PathVariable UUID id, @Valid @RequestBody SaveCustomerRequest request) {
    return customers.update(id, request);
  }

  /** P9-B4: müşteri fiyat çarpanı (iskonto eksi, zam artı); mali izin gerekir. */
  @PutMapping("/customers/{id}/price-adjustment")
  @PreAuthorize(EDIT_FINANCIAL)
  CustomerResponse changePriceAdjustment(
      @PathVariable UUID id, @Valid @RequestBody SavePriceAdjustmentRequest request) {
    return customers.changePriceAdjustment(id, request.percent());
  }

  /** Müşteri kartının alan düzeyi değişiklik günlüğü (P9-B4); mali değerler mali izne bağlı. */
  @GetMapping("/customers/{id}/change-log")
  @PreAuthorize(VIEW)
  List<EntityChangeLogResponse> customerChangeLog(@PathVariable UUID id) {
    return customers.changeLogOf(id);
  }

  @GetMapping("/customers/{id}/contacts")
  @PreAuthorize(VIEW)
  List<ContactResponse> listContacts(@PathVariable UUID id) {
    customers.findInScope(id);
    return contacts.findByAccountIdOrderByFullName(id).stream().map(mapper::toResponse).toList();
  }

  @PostMapping("/customers/{id}/contacts")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  ContactResponse createContact(
      @PathVariable UUID id, @Valid @RequestBody SaveContactRequest request) {
    customers.findInScope(id);
    requireEmailForNotice(request);
    return mapper.toResponse(
        contacts.save(
            new Contact(
                id,
                request.fullName(),
                request.title(),
                request.email(),
                request.phone(),
                request.notifyDepartures(),
                request.notifyDeliveries())));
  }

  @PutMapping("/contacts/{id}")
  @PreAuthorize(EDIT)
  ContactResponse updateContact(
      @PathVariable UUID id, @Valid @RequestBody SaveContactRequest request) {
    requireEmailForNotice(request);
    Contact contact = contact(id);
    contact.update(
        request.fullName(),
        request.title(),
        request.email(),
        request.phone(),
        request.notifyDepartures(),
        request.notifyDeliveries());
    return mapper.toResponse(contacts.save(contact));
  }

  private static void requireEmailForNotice(SaveContactRequest request) {
    boolean notified = request.notifyDepartures() || request.notifyDeliveries();
    if (notified && (request.email() == null || request.email().isBlank())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CONTACT_EMAIL_REQUIRED",
          "Sefer bildirimi için kişinin e-postası girilmelidir.");
    }
  }

  /** Kişi; başka iş yerinin carisinin kişisi kısıtlı kullanıcıya 404 (P9-B5). */
  private Contact contact(UUID id) {
    return contacts
        .findById(id)
        .filter(found -> customers.inScope(found.getAccountId()))
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "CONTACT_NOT_FOUND", "Kişi bulunamadı."));
  }

  @DeleteMapping("/contacts/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void deleteContact(@PathVariable UUID id) {
    Contact contact = contact(id);
    contact.markDeleted();
    contacts.save(contact);
  }

  // Fırsat ve aktivite

  @GetMapping("/opportunities")
  @PreAuthorize(VIEW)
  PageResponse<OpportunityResponse> listOpportunities(
      @RequestParam(required = false) OpportunityStage stage, Pageable pageable) {
    return PageResponse.from(opportunities.list(stage, pageable), mapper::toResponse);
  }

  @PostMapping("/opportunities")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  OpportunityResponse createOpportunity(@Valid @RequestBody SaveOpportunityRequest request) {
    return mapper.toResponse(opportunities.create(request));
  }

  @PutMapping("/opportunities/{id}")
  @PreAuthorize(EDIT)
  OpportunityResponse updateOpportunity(
      @PathVariable UUID id, @Valid @RequestBody SaveOpportunityRequest request) {
    return mapper.toResponse(opportunities.update(id, request));
  }

  @PostMapping("/opportunities/{id}/stage")
  @PreAuthorize(EDIT)
  OpportunityResponse moveOpportunity(
      @PathVariable UUID id, @Valid @RequestBody MoveStageRequest request) {
    return mapper.toResponse(opportunities.move(id, request.stage(), request.note()));
  }

  @GetMapping("/opportunities/{id}/history")
  @PreAuthorize(VIEW)
  List<ActivityResponse> opportunityHistory(@PathVariable UUID id) {
    return opportunities.history(id).stream().map(mapper::toResponse).toList();
  }

  @GetMapping("/customers/{id}/activities")
  @PreAuthorize(VIEW)
  PageResponse<ActivityResponse> customerActivities(@PathVariable UUID id, Pageable pageable) {
    return PageResponse.from(opportunities.activitiesOf(id, pageable), mapper::toResponse);
  }

  @PostMapping("/activities")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  ActivityResponse addActivity(@Valid @RequestBody SaveActivityRequest request) {
    return mapper.toResponse(opportunities.addActivity(request));
  }

  @PostMapping("/activities/{id}/complete")
  @PreAuthorize(EDIT)
  ActivityResponse completeActivity(@PathVariable UUID id) {
    return mapper.toResponse(opportunities.completeActivity(id));
  }

  @GetMapping("/dashboard")
  @PreAuthorize(VIEW)
  CrmDashboardResponse dashboard(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate today) {
    return opportunities.dashboard(today);
  }

  // Vergi ve tarife

  @GetMapping("/tax-rates")
  @PreAuthorize(VIEW)
  List<TaxRateResponse> listTaxRates() {
    return tariffs.listTaxRates().stream().map(mapper::toResponse).toList();
  }

  @PostMapping("/tax-rates")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  TaxRateResponse createTaxRate(@Valid @RequestBody SaveTaxRateRequest request) {
    return mapper.toResponse(tariffs.createTaxRate(request));
  }

  @GetMapping("/tariffs")
  @PreAuthorize(VIEW)
  List<TariffResponse> listTariffs() {
    return tariffs.list().stream().map(mapper::toResponse).map(CrmFinancialMask::tariff).toList();
  }

  @PostMapping("/tariffs")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  TariffResponse createTariff(@Valid @RequestBody SaveTariffRequest request) {
    return CrmFinancialMask.tariff(mapper.toResponse(tariffs.create(request)));
  }

  @PutMapping("/tariffs/{id}")
  @PreAuthorize(EDIT)
  TariffResponse updateTariff(
      @PathVariable UUID id, @Valid @RequestBody SaveTariffRequest request) {
    return CrmFinancialMask.tariff(mapper.toResponse(tariffs.update(id, request)));
  }

  /** Tarifenin alan düzeyi değişiklik günlüğü (P9-B1); ücret değerleri mali izne bağlı. */
  @GetMapping("/tariffs/{id}/change-log")
  @PreAuthorize(VIEW)
  List<EntityChangeLogResponse> tariffChangeLog(@PathVariable UUID id) {
    return tariffs.changeLogOf(id);
  }

  @GetMapping("/tariffs/{id}/lines")
  @PreAuthorize(VIEW)
  List<TariffLineResponse> listTariffLines(@PathVariable UUID id) {
    return tariffs.linesOf(id).stream()
        .map(mapper::toResponse)
        .map(CrmFinancialMask::tariffLine)
        .toList();
  }

  @PostMapping("/tariffs/{id}/lines")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  TariffLineResponse addTariffLine(
      @PathVariable UUID id, @Valid @RequestBody SaveTariffLineRequest request) {
    return CrmFinancialMask.tariffLine(mapper.toResponse(tariffs.addLine(id, request)));
  }

  @DeleteMapping("/tariff-lines/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  void deleteTariffLine(@PathVariable UUID id) {
    tariffs.deleteLine(id);
  }

  @PostMapping("/pricing/calculate")
  @PreAuthorize(VIEW)
  PriceBreakdown calculatePrice(@Valid @RequestBody PriceRequest request) {
    return CrmFinancialMask.price(pricing.price(request));
  }

  // Teklif

  @GetMapping("/quotes")
  @PreAuthorize(VIEW)
  PageResponse<QuoteResponse> listQuotes(
      @RequestParam(required = false) List<QuoteStatus> status,
      @RequestParam(required = false) List<UUID> accountId,
      @RequestParam(required = false) List<UUID> companyId,
      @RequestParam(required = false) List<String> currency,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String search,
      Pageable pageable) {
    var query =
        new QuoteService.ListQuery(status, accountId, companyId, currency, from, to, search);
    return PageResponse.from(quotes.list(query, pageable), CrmFinancialMask::quote);
  }

  @GetMapping("/quotes/{id}")
  @PreAuthorize(VIEW)
  QuoteResponse getQuote(@PathVariable UUID id) {
    return CrmFinancialMask.quote(quotes.get(id));
  }

  @GetMapping("/quotes/{id}/versions")
  @PreAuthorize(VIEW)
  List<QuoteResponse> quoteVersions(@PathVariable UUID id) {
    return CrmFinancialMask.quotes(quotes.versions(id));
  }

  @PostMapping("/quotes")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  QuoteResponse createQuote(@Valid @RequestBody SaveQuoteRequest request) {
    return CrmFinancialMask.quote(quotes.create(request));
  }

  @PostMapping("/quotes/{id}/lines")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  QuoteResponse addQuoteLine(
      @PathVariable UUID id, @Valid @RequestBody AddQuoteLineRequest request) {
    return CrmFinancialMask.quote(quotes.addLine(id, request));
  }

  @DeleteMapping("/quotes/{id}/lines/{lineId}")
  @PreAuthorize(EDIT)
  QuoteResponse removeQuoteLine(@PathVariable UUID id, @PathVariable UUID lineId) {
    return CrmFinancialMask.quote(quotes.removeLine(id, lineId));
  }

  @PostMapping("/quotes/{id}/send")
  @PreAuthorize(EDIT)
  QuoteResponse sendQuote(@PathVariable UUID id) {
    return CrmFinancialMask.quote(quotes.send(id));
  }

  /**
   * Teklif PDF'ini alıcılara ek olarak gönderir; taslak teklif gönderilmiş sayılır. Tutarlı belge:
   * {@code FINANCIAL_VIEW} gerekir (P6-B6).
   */
  @PostMapping("/quotes/{id}/email")
  @PreAuthorize(EDIT_FINANCIAL)
  List<QuoteDeliveryResponse> emailQuote(
      @PathVariable UUID id, @Valid @RequestBody EmailQuoteRequest request) {
    return quotes.email(id, request);
  }

  @GetMapping("/quotes/{id}/deliveries")
  @PreAuthorize(VIEW)
  List<QuoteDeliveryResponse> quoteDeliveries(@PathVariable UUID id) {
    return quotes.deliveries(id);
  }

  /** Kabul edilmiş tekliften sefer açar (sefer açma izni gerekir); bir satır bir kez dönüşür. */
  @PostMapping("/quotes/{id}/shipments")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAuthority('SHIPMENT_DISPATCH')")
  QuoteConversionResponse convertQuote(
      @PathVariable UUID id, @Valid @RequestBody ConvertQuoteRequest request) {
    return conversions.convert(id, request);
  }

  @PostMapping("/quotes/{id}/new-version")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  QuoteResponse newQuoteVersion(@PathVariable UUID id) {
    return CrmFinancialMask.quote(quotes.newVersion(id));
  }

  @PostMapping("/quotes/{id}/reject")
  @PreAuthorize(EDIT)
  QuoteResponse rejectQuote(@PathVariable UUID id) {
    return CrmFinancialMask.quote(quotes.reject(id));
  }

  @PostMapping("/quotes/{id}/accept")
  @PreAuthorize(EDIT)
  ContractResponse acceptQuote(
      @PathVariable UUID id, @Valid @RequestBody AcceptQuoteRequest request) {
    return mapper.toResponse(quotes.accept(id, request, clock.today()));
  }

  /** Tutarlı belge: {@code FINANCIAL_VIEW} gerekir (P6-B6). */
  @GetMapping("/quotes/{id}/pdf")
  @PreAuthorize(VIEW_FINANCIAL)
  ResponseEntity<byte[]> quotePdf(@PathVariable UUID id) {
    RenderedPdf pdf = quotes.pdf(id);
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(pdf.fileName(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .contentType(MediaType.APPLICATION_PDF)
        .body(pdf.content());
  }

  // Sözleşme

  @GetMapping("/contracts")
  @PreAuthorize(VIEW)
  PageResponse<ContractResponse> listContracts(
      @RequestParam(required = false) UUID accountId, Pageable pageable) {
    return PageResponse.from(contracts.list(accountId, pageable), mapper::toResponse);
  }

  @PostMapping("/contracts")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  ContractResponse createContract(@Valid @RequestBody SaveContractRequest request) {
    return mapper.toResponse(contracts.create(request));
  }

  @PostMapping("/contracts/{id}/status")
  @PreAuthorize(EDIT)
  ContractResponse changeContractStatus(
      @PathVariable UUID id, @Valid @RequestBody ContractStatusRequest request) {
    return mapper.toResponse(contracts.changeStatus(id, request.status()));
  }
}
