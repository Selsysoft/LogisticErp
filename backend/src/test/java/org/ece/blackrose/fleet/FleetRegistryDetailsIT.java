package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.TrackingProvider;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TrackingProviderRepository;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * DA-2 2.3–2.5, 2.8–2.12: araç kartı ayrıntıları (takip cihazı, şasi/ruhsat, kasa tipi, piyasa
 * aracı), sürücü kişisel verisi (şifreli/hash/maskeli), iş yeri zorunluluğu, personel belge tipi ve
 * sürücü belgesi, taşeron etabının araç bilgisi.
 */
class FleetRegistryDetailsIT extends AbstractIntegrationTest {

  private static final String FLEET = "/api/v1/fleet";
  private static final String TYPES = FLEET + "/personnel-document-types";
  private static final LocalDate TODAY = tenantToday();
  private static final String TCKN = "10000000146";
  private static final String TCKN_2 = "12345678950";
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

  @Autowired TrackingProviderRepository providers;
  @Autowired DriverRepository driverRepository;
  @Autowired PersonalDataProtector protector;
  @Autowired TenantRepository tenants;
  @Autowired PlatformTransactionManager transactionManager;

  private record Ctx(String t, String branch) {}

  // --- 2.3, 2.4, 2.5: araç kartı

  @Test
  void vehicleCardStoresTrackingDeviceRegistrationAndBody() throws Exception {
    Ctx c = ctx("veh");
    UUID enabled = provider(c, "Takip A", true);
    UUID disabled = provider(c, "Takip Pasif", false);

    JsonNode list = body(send(c.t(), null, get(FLEET + "/tracking-providers")));
    assertThat(list.findValuesAsText("name")).containsExactly("Takip A");
    assertThat(list.get(0).get("id").asText()).isEqualTo(enabled.toString());

    Map<String, Object> body = vehicleBody("06 krt 01", "TRUCK", "OWNED", c.branch());
    body.put("trackingProviderId", enabled.toString());
    body.put("trackingDeviceSerial", "SN-1001");
    body.put("chassisNo", "WDB9634031L123456");
    body.put("engineNo", "M-998877");
    body.put("registrationSerial", "AB 123456");
    body.put("registrationDate", "2020-04-01");
    body.put("bodyType", "REFRIGERATED");
    body.put("refrigerated", true);
    body.put("capacityTon", "24");
    body.put("description", "Soğutucu kamyon");
    JsonNode created =
        body(
            sendJson(c.t(), null, post(FLEET + "/vehicles"), body).andExpect(status().isCreated()));
    assertThat(created.get("trackingProviderId").asText()).isEqualTo(enabled.toString());
    assertThat(created.get("trackingDeviceSerial").asText()).isEqualTo("SN-1001");
    assertThat(created.get("chassisNo").asText()).isEqualTo("WDB9634031L123456");
    assertThat(created.get("engineNo").asText()).isEqualTo("M-998877");
    assertThat(created.get("registrationSerial").asText()).isEqualTo("AB 123456");
    assertThat(created.get("registrationDate").asText()).isEqualTo("2020-04-01");
    assertThat(created.get("bodyType").asText()).isEqualTo("REFRIGERATED");
    assertThat(created.get("refrigerated").asBoolean()).isTrue();
    assertThat(created.get("description").asText()).isEqualTo("Soğutucu kamyon");
    String id = created.get("id").asText();

    // Aynı sağlayıcıda aynı cihaz ikinci araçta olamaz.
    Map<String, Object> other = vehicleBody("06KRT02", "TRUCK", "OWNED", c.branch());
    other.put("trackingProviderId", enabled.toString());
    other.put("trackingDeviceSerial", "SN-1001");
    expect(sendJson(c.t(), null, post(FLEET + "/vehicles"), other), 409, "TRACKING_DEVICE_TAKEN");
    other.remove("trackingProviderId");
    expect(
        sendJson(c.t(), null, post(FLEET + "/vehicles"), other), 422, "TRACKING_PROVIDER_REQUIRED");
    other.put("trackingProviderId", disabled.toString());
    expect(
        sendJson(c.t(), null, post(FLEET + "/vehicles"), other), 422, "TRACKING_PROVIDER_INVALID");
    other.put("trackingProviderId", enabled.toString());
    other.put("bodyType", "UZAY_GEMISI");
    sendJson(c.t(), null, post(FLEET + "/vehicles"), other).andExpect(status().isBadRequest());

    // Güncelleme: aynı aracın kendi cihazı çakışma sayılmaz; alanlar değişir.
    body.put("chassisNo", "YENI-SASI");
    body.put("refrigerated", false);
    body.put("bodyType", "TARPAULIN");
    sendJson(c.t(), null, put(FLEET + "/vehicles/" + id), body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.chassisNo").value("YENI-SASI"))
        .andExpect(jsonPath("$.bodyType").value("TARPAULIN"))
        .andExpect(jsonPath("$.refrigerated").value(false))
        .andExpect(jsonPath("$.trackingDeviceSerial").value("SN-1001"));
  }

  // --- 2.8: piyasa aracı

  @Test
  void marketVehicleKeepsCarrierAccountAndDriver() throws Exception {
    Ctx c = ctx("mkt");
    String carrier = account(c, "CARRIER");
    String customer = account(c, "CUSTOMER");

    Map<String, Object> body = vehicleBody("34PYS01", "TRUCK", "SUBCONTRACTED", c.branch());
    body.put("carrierAccountId", carrier);
    body.put("marketDriverName", "Piyasa Şoför");
    body.put("marketDriverPhone", "05551112233");
    sendJson(c.t(), null, post(FLEET + "/vehicles"), body)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.carrierAccountId").value(carrier))
        .andExpect(jsonPath("$.marketDriverName").value("Piyasa Şoför"))
        .andExpect(jsonPath("$.marketDriverPhone").value("05551112233"));

    // D-14: liste satırında piyasa şoförü telefonu yok (ad kalır); detayda var.
    String listed =
        send(c.t(), null, get(FLEET + "/vehicles").param("search", "34PYS01"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(listed).contains("\"marketDriverName\":\"Piyasa Şoför\"");
    assertThat(listed).doesNotContain("marketDriverPhone").doesNotContain("05551112233");

    Map<String, Object> wrongCarrier = vehicleBody("34PYS02", "TRUCK", "SUBCONTRACTED", c.branch());
    wrongCarrier.put("carrierAccountId", customer);
    expect(sendJson(c.t(), null, post(FLEET + "/vehicles"), wrongCarrier), 422, "CARRIER_INVALID");

    Map<String, Object> owned = vehicleBody("34PYS03", "TRUCK", "OWNED", c.branch());
    owned.put("carrierAccountId", carrier);
    expect(
        sendJson(c.t(), null, post(FLEET + "/vehicles"), owned),
        422,
        "MARKET_VEHICLE_FIELDS_INVALID");
  }

  // --- 2.4, 2.10: sürücü kişisel verisi

  @Test
  void driverNationalIdAndAddressAreEncryptedHashedAndMasked() throws Exception {
    Ctx c = ctx("pii");
    Map<String, Object> body = driverBody("S1", c.branch());
    body.put("nationalId", TCKN);
    body.put("address", "Atatürk Cad. No: 1 Çankaya");
    body.put("hireDate", "2024-02-01");
    body.put("nationality", "TR");
    JsonNode created =
        body(sendJson(c.t(), null, post(FLEET + "/drivers"), body).andExpect(status().isCreated()));
    String id = created.get("id").asText();
    assertThat(created.get("nationalIdMasked").asText()).isEqualTo("*******0146");
    assertThat(created.get("hasAddress").asBoolean()).isTrue();
    assertThat(created.get("hireDate").asText()).isEqualTo("2024-02-01");
    assertThat(created.get("nationality").asText()).isEqualTo("TR");
    assertThat(created.has("nationalId")).isFalse();
    assertThat(created.has("address")).isFalse();
    assertThat(created.toString()).doesNotContain(TCKN).doesNotContain("Atatürk");

    String listed = body(send(c.t(), null, get(FLEET + "/drivers"))).toString();
    assertThat(listed).contains("*******0146").doesNotContain(TCKN).doesNotContain("Atatürk");
    String single = body(send(c.t(), null, get(FLEET + "/drivers/" + id))).toString();
    assertThat(single).doesNotContain(TCKN).doesNotContain("Atatürk");

    // Veritabanında düz değer yok; hash tekillik için sabit.
    Driver stored = inTenant(c, () -> driverRepository.findById(UUID.fromString(id)).orElseThrow());
    assertThat(stored.getNationalIdEnc()).isNotBlank().doesNotContain(TCKN);
    assertThat(protector.decrypt(stored.getNationalIdEnc())).isEqualTo(TCKN);
    assertThat(stored.getNationalIdHash()).isEqualTo(protector.hash(TCKN));
    assertThat(stored.getAddressEnc()).doesNotContain("Atatürk");

    // Düz değer yalnız ayrı uçta, denetim olayıyla.
    send(c.t(), null, get(FLEET + "/drivers/" + id + "/personal-data"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nationalId").value(TCKN))
        .andExpect(jsonPath("$.address").value("Atatürk Cad. No: 1 Çankaya"));
    JsonNode audit =
        body(send(c.t(), null, get("/api/v1/identity/audit-logs").param("size", "50")));
    assertThat(audit.get("content").findValuesAsText("eventType"))
        .contains("DRIVER_PERSONAL_DATA_VIEWED");
    assertThat(audit.toString()).doesNotContain(TCKN);

    // Hash ile arama.
    JsonNode found = body(send(c.t(), null, get(FLEET + "/drivers").param("search", TCKN)));
    assertThat(found.get("totalElements").asInt()).isEqualTo(1);

    // Geçersiz ve mükerrer kimlik no.
    Map<String, Object> second = driverBody("S2", c.branch());
    second.put("nationalId", "12345678901");
    expect(sendJson(c.t(), null, post(FLEET + "/drivers"), second), 422, "NATIONAL_ID_INVALID");
    second.put("nationalId", TCKN);
    expect(sendJson(c.t(), null, post(FLEET + "/drivers"), second), 409, "NATIONAL_ID_TAKEN");
    second.put("nationalId", TCKN_2);
    second.put("nationality", "tr");
    sendJson(c.t(), null, post(FLEET + "/drivers"), second).andExpect(status().isBadRequest());

    // Güncellemede boş (null) kimlik no/adres korunur; boş metin siler.
    Map<String, Object> update = updateBody(c.branch());
    sendJson(c.t(), null, put(FLEET + "/drivers/" + id), update)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nationalIdMasked").value("*******0146"))
        .andExpect(jsonPath("$.hasAddress").value(true));
    update.put("nationalId", "");
    update.put("address", "");
    sendJson(c.t(), null, put(FLEET + "/drivers/" + id), update)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nationalIdMasked").doesNotExist())
        .andExpect(jsonPath("$.hasAddress").value(false));
    update.put("nationalId", TCKN_2);
    sendJson(c.t(), null, put(FLEET + "/drivers/" + id), update)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nationalIdMasked").value("*******8950"));

    // Salt okuma rolü düz değeri göremez.
    String ops = inviteAndLogin(c.t(), "ops@" + c.t() + ".test", "OPERATIONS");
    send(c.t(), ops, get(FLEET + "/drivers/" + id)).andExpect(status().isOk());
    send(c.t(), ops, get(FLEET + "/drivers/" + id + "/personal-data"))
        .andExpect(status().isForbidden());
  }

  // --- 2.11: iş yeri zorunlu

  @Test
  void driverCannotBeSavedWithoutBranch() throws Exception {
    Ctx c = ctx("brn");
    Map<String, Object> body = driverBody("S1", null);
    body.remove("branchId");
    sendJson(c.t(), null, post(FLEET + "/drivers"), body).andExpect(status().isBadRequest());

    String id =
        created(sendJson(c.t(), null, post(FLEET + "/drivers"), driverBody("S1", c.branch())));
    Map<String, Object> update = updateBody(null);
    update.remove("branchId");
    sendJson(c.t(), null, put(FLEET + "/drivers/" + id), update).andExpect(status().isBadRequest());
  }

  // --- 2.9: personel belge tipi

  @Test
  void personnelDocumentTypesCanBeManaged() throws Exception {
    Ctx c = ctx("pdt");
    JsonNode seeded = body(send(c.t(), null, get(TYPES)));
    assertThat(seeded.findValuesAsText("code"))
        .contains("TACHOGRAPH_CARD", "CRIMINAL_RECORD", "EMPLOYMENT_CONTRACT", "SGK_ENTRY");

    JsonNode created =
        body(
            sendJson(c.t(), null, post(TYPES), typeBody("HEALTH_REPORT", "Sağlık raporu"))
                .andExpect(status().isCreated()));
    assertThat(created.get("hasExpiry").asBoolean()).isTrue();
    assertThat(created.get("warningDays").asInt()).isEqualTo(15);
    assertThat(created.get("active").asBoolean()).isTrue();
    String id = created.get("id").asText();

    expect(
        sendJson(c.t(), null, post(TYPES), typeBody("HEALTH_REPORT", "Başka")),
        409,
        "DOCUMENT_TYPE_CODE_TAKEN");
    expect(
        sendJson(c.t(), null, post(TYPES), typeBody("OTHER_CODE", "sağlık RAPORU")),
        409,
        "DOCUMENT_TYPE_NAME_TAKEN");
    sendJson(c.t(), null, post(TYPES), typeBody("kucuk harf", "X"))
        .andExpect(status().isBadRequest());
    Map<String, Object> badDays = typeBody("BAD_DAYS", "Kötü");
    badDays.put("warningDays", 400);
    sendJson(c.t(), null, post(TYPES), badDays).andExpect(status().isBadRequest());

    Map<String, Object> update = typeBody("IGNORED", "Sağlık raporu (yıllık)");
    update.put("active", false);
    sendJson(c.t(), null, put(TYPES + "/" + id), update)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("HEALTH_REPORT"))
        .andExpect(jsonPath("$.name").value("Sağlık raporu (yıllık)"))
        .andExpect(jsonPath("$.active").value(false));
    assertThat(
            body(send(c.t(), null, get(TYPES).param("activeOnly", "true")))
                .findValuesAsText("code"))
        .doesNotContain("HEALTH_REPORT");

    send(c.t(), null, delete(TYPES + "/" + id)).andExpect(status().isNoContent());
    assertThat(body(send(c.t(), null, get(TYPES))).findValuesAsText("code"))
        .doesNotContain("HEALTH_REPORT");
    JsonNode audit =
        body(send(c.t(), null, get("/api/v1/identity/audit-logs").param("size", "50")));
    assertThat(audit.get("content").findValuesAsText("eventType"))
        .contains("PERSONNEL_DOCUMENT_TYPE_SAVED", "PERSONNEL_DOCUMENT_TYPE_DELETED");

    // Kullanımdaki tip silinemez.
    String driver =
        created(sendJson(c.t(), null, post(FLEET + "/drivers"), driverBody("S1", c.branch())));
    String criminal = typeId(c, "CRIMINAL_RECORD");
    driverDocument(c.t(), null, driver, criminal, null).andExpect(status().isCreated());
    expect(send(c.t(), null, delete(TYPES + "/" + criminal)), 409, "DOCUMENT_TYPE_IN_USE");

    // Yetki: salt okuma rolü listeler, değiştiremez; LIMITED kullanıcı kiracı geneli tanımı
    // değiştiremez.
    String ops = inviteAndLogin(c.t(), "ops@" + c.t() + ".test", "OPERATIONS");
    send(c.t(), ops, get(TYPES)).andExpect(status().isOk());
    sendJson(c.t(), ops, post(TYPES), typeBody("OPS_TYPE", "Ops"))
        .andExpect(status().isForbidden());
    String limited = limitedUser(c, c.branch());
    expect(
        sendJson(c.t(), limited, post(TYPES), typeBody("LIM_TYPE", "Lim")),
        403,
        "BRANCH_SCOPE_ALL_REQUIRED");
  }

  @Test
  void driverDocumentsFollowTypeRulesAndFeedMissingBadge() throws Exception {
    Ctx c = ctx("ddoc");
    String driver =
        created(sendJson(c.t(), null, post(FLEET + "/drivers"), driverBody("S1", c.branch())));
    assertThat(missing(c, driver))
        .containsExactlyInAnyOrder("TACHOGRAPH_CARD", "EMPLOYMENT_CONTRACT", "SGK_ENTRY");

    String tachograph = typeId(c, "TACHOGRAPH_CARD");
    String contract = typeId(c, "EMPLOYMENT_CONTRACT");
    expect(driverDocument(c.t(), null, driver, tachograph, null), 422, "DOCUMENT_EXPIRY_REQUIRED");
    expect(
        driverDocument(c.t(), null, driver, contract, TODAY.plusDays(10)),
        422,
        "DOCUMENT_EXPIRY_NOT_ALLOWED");
    expect(
        driverDocument(c.t(), null, driver, UUID.randomUUID().toString(), null),
        422,
        "DOCUMENT_TYPE_INVALID");
    Map<String, Object> badDates = new HashMap<>();
    badDates.put("documentTypeId", tachograph);
    badDates.put("issuedOn", TODAY.toString());
    badDates.put("expiresOn", TODAY.minusDays(1).toString());
    expect(
        sendJson(
            c.t(), null, post(FLEET + "/drivers/" + driver + "/personnel-documents"), badDates),
        422,
        "DOCUMENT_DATES_INVALID");

    // Süresi geçmiş belge eksik sayılır.
    String expired = created(driverDocument(c.t(), null, driver, tachograph, TODAY.minusDays(1)));
    assertThat(missing(c, driver)).contains("TACHOGRAPH_CARD");
    Map<String, Object> renew = new HashMap<>();
    renew.put("documentTypeId", tachograph);
    renew.put("number", "TK-1");
    renew.put("expiresOn", TODAY.plusDays(365).toString());
    sendJson(c.t(), null, put(FLEET + "/personnel-documents/" + expired), renew)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.number").value("TK-1"))
        .andExpect(jsonPath("$.documentTypeCode").value("TACHOGRAPH_CARD"))
        .andExpect(jsonPath("$.documentTypeName").value("Takograf kartı"));
    String contractDoc = created(driverDocument(c.t(), null, driver, contract, null));
    assertThat(missing(c, driver)).containsExactly("SGK_ENTRY");

    JsonNode docs =
        body(send(c.t(), null, get(FLEET + "/drivers/" + driver + "/personnel-documents")));
    assertThat(docs.size()).isEqualTo(2);

    send(c.t(), null, delete(FLEET + "/personnel-documents/" + contractDoc))
        .andExpect(status().isNoContent());
    assertThat(missing(c, driver)).containsExactlyInAnyOrder("EMPLOYMENT_CONTRACT", "SGK_ENTRY");
    JsonNode audit =
        body(send(c.t(), null, get("/api/v1/identity/audit-logs").param("size", "50")));
    assertThat(audit.get("content").findValuesAsText("eventType"))
        .contains("DRIVER_DOCUMENT_DELETED");

    String ops = inviteAndLogin(c.t(), "ops@" + c.t() + ".test", "OPERATIONS");
    send(c.t(), ops, get(FLEET + "/drivers/" + driver + "/personnel-documents"))
        .andExpect(status().isOk());
    driverDocument(c.t(), ops, driver, contract, null).andExpect(status().isForbidden());
  }

  // --- LIMITED kapsam

  @Test
  void limitedUserCannotReachOtherBranchDriverDataOrDocuments() throws Exception {
    Ctx c = ctx("lim");
    String a2 = branch(c.t());
    Map<String, Object> other = driverBody("S2", a2);
    other.put("nationalId", TCKN);
    String otherDriver = created(sendJson(c.t(), null, post(FLEET + "/drivers"), other));
    String contract = typeId(c, "EMPLOYMENT_CONTRACT");
    String otherDoc = created(driverDocument(c.t(), null, otherDriver, contract, null));
    String own =
        created(sendJson(c.t(), null, post(FLEET + "/drivers"), driverBody("S1", c.branch())));
    String token = limitedUser(c, c.branch());

    JsonNode list = body(send(c.t(), token, get(FLEET + "/drivers")));
    assertThat(list.get("content").findValuesAsText("id")).containsExactly(own);
    assertThat(
            body(send(c.t(), token, get(FLEET + "/drivers").param("search", TCKN)))
                .get("totalElements")
                .asInt())
        .isZero();
    for (String path : List.of("", "/personal-data", "/personnel-documents")) {
      expect(
          send(c.t(), token, get(FLEET + "/drivers/" + otherDriver + path)),
          403,
          "BRANCH_OUT_OF_SCOPE");
    }
    expect(driverDocument(c.t(), token, otherDriver, contract, null), 403, "BRANCH_OUT_OF_SCOPE");
    Map<String, Object> doc = new HashMap<>();
    doc.put("documentTypeId", contract);
    expect(
        sendJson(c.t(), token, put(FLEET + "/personnel-documents/" + otherDoc), doc),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        send(c.t(), token, delete(FLEET + "/personnel-documents/" + otherDoc)),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(c.t(), token, post(FLEET + "/drivers"), driverBody("S3", a2)),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(c.t(), token, put(FLEET + "/drivers/" + otherDriver), updateBody(a2)),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(
            c.t(), token, post(FLEET + "/vehicles"), vehicleBody("06LIM9", "TRUCK", "OWNED", a2)),
        403,
        "BRANCH_OUT_OF_SCOPE");

    // Kendi iş yerinde çalışır.
    driverDocument(c.t(), token, own, contract, null).andExpect(status().isCreated());
    send(c.t(), token, get(FLEET + "/tracking-providers")).andExpect(status().isOk());
  }

  // --- 2.12: taşeron etabı

  @Test
  void carrierLegStoresPlateTrailerAndDriver() throws Exception {
    Ctx c = ctx("crr");
    String carrier = account(c, "CARRIER");
    Map<String, Object> market = vehicleBody("34PYS10", "TRUCK", "SUBCONTRACTED", c.branch());
    market.put("carrierAccountId", carrier);
    market.put("marketDriverName", "Piyasa Ali");
    market.put("marketDriverPhone", "05550001122");
    sendJson(c.t(), null, post(FLEET + "/vehicles"), market).andExpect(status().isCreated());
    String leg = leg(c);

    // Plaka piyasa aracıysa şoför adı/telefonu araç kartından gelir.
    Map<String, Object> assign = new HashMap<>();
    assign.put("carrierAccountId", carrier);
    assign.put("carrierCost", Map.of("amount", "5000", "currency", "TRY"));
    assign.put("carrierPlate", "34 pys 10");
    assign.put("carrierTrailerPlate", "34 drs 10");
    JsonNode assigned =
        body(sendJson(c.t(), null, post("/api/v1/shipment/legs/" + leg + "/assign"), assign)
                .andExpect(status().isOk()))
            .get("leg");
    assertThat(assigned.get("carrierPlate").asText()).isEqualTo("34PYS10");
    assertThat(assigned.get("carrierTrailerPlate").asText()).isEqualTo("34DRS10");
    assertThat(assigned.get("carrierDriverName").asText()).isEqualTo("Piyasa Ali");
    assertThat(assigned.get("carrierDriverPhone").asText()).isEqualTo("05550001122");

    // Yalnız maliyet değişirse araç bilgisi korunur.
    Map<String, Object> costOnly = new HashMap<>();
    costOnly.put("carrierAccountId", carrier);
    costOnly.put("carrierCost", Map.of("amount", "5500", "currency", "TRY"));
    assigned =
        body(sendJson(c.t(), null, post("/api/v1/shipment/legs/" + leg + "/assign"), costOnly)
                .andExpect(status().isOk()))
            .get("leg");
    assertThat(assigned.get("carrierPlate").asText()).isEqualTo("34PYS10");

    // Elle verilen şoför kart bilgisinin önüne geçer.
    assign.put("carrierDriverName", "Başka Şoför");
    assign.put("carrierDriverPhone", "05559998877");
    assigned =
        body(sendJson(c.t(), null, post("/api/v1/shipment/legs/" + leg + "/assign"), assign)
                .andExpect(status().isOk()))
            .get("leg");
    assertThat(assigned.get("carrierDriverName").asText()).isEqualTo("Başka Şoför");

    // Sevk Nakliye Masrafları detay sütunları.
    JsonNode rows =
        body(send(
                c.t(),
                null,
                get("/api/v1/shipment/subcontract-costs").param("carrierAccountId", carrier)))
            .get("rows");
    assertThat(rows.get(0).get("vehiclePlate").asText()).isEqualTo("34PYS10");
    assertThat(rows.get(0).get("trailerPlate").asText()).isEqualTo("34DRS10");
    assertThat(rows.get(0).get("driverName").asText()).isEqualTo("Başka Şoför");
  }

  // --- İnceleme düzeltmeleri

  @Test
  void vehicleWithLaterDisabledProviderCanStillBeSaved() throws Exception {
    Ctx c = ctx("pdis");
    UUID provider = provider(c, "Takip B", true);
    Map<String, Object> body = vehicleBody("06PD01", "TRUCK", "OWNED", c.branch());
    body.put("trackingProviderId", provider.toString());
    body.put("trackingDeviceSerial", "SN-77");
    String id = created(sendJson(c.t(), null, post(FLEET + "/vehicles"), body));
    inTenant(
        c,
        () -> {
          TrackingProvider stored = providers.findById(provider).orElseThrow();
          stored.update(stored.getName(), false);
          return null;
        });

    body.put("description", "yalnız açıklama");
    sendJson(c.t(), null, put(FLEET + "/vehicles/" + id), body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.trackingProviderId").value(provider.toString()));
    // Pasif sağlayıcıya yeni araç bağlanamaz.
    Map<String, Object> other = vehicleBody("06PD02", "TRUCK", "OWNED", c.branch());
    other.put("trackingProviderId", provider.toString());
    expect(
        sendJson(c.t(), null, post(FLEET + "/vehicles"), other), 422, "TRACKING_PROVIDER_INVALID");
  }

  @Test
  void nationalIdSearchHonoursPageNumber() throws Exception {
    Ctx c = ctx("tcpg");
    Map<String, Object> body = driverBody("S1", c.branch());
    body.put("nationalId", TCKN);
    sendJson(c.t(), null, post(FLEET + "/drivers"), body).andExpect(status().isCreated());

    JsonNode second =
        body(send(c.t(), null, get(FLEET + "/drivers").param("search", TCKN).param("page", "1")));
    assertThat(second.get("content").size()).isZero();
    assertThat(second.get("totalElements").asInt()).isEqualTo(1);
  }

  @Test
  void trackingDeviceConflictDoesNotRevealOutOfScopePlate() throws Exception {
    Ctx c = ctx("devl");
    UUID provider = provider(c, "Takip C", true);
    String a2 = branch(c.t());
    Map<String, Object> hidden = vehicleBody("06GZL01", "TRUCK", "OWNED", a2);
    hidden.put("trackingProviderId", provider.toString());
    hidden.put("trackingDeviceSerial", "SN-9");
    sendJson(c.t(), null, post(FLEET + "/vehicles"), hidden).andExpect(status().isCreated());
    String token = limitedUser(c, c.branch());

    Map<String, Object> mine = vehicleBody("06BNM01", "TRUCK", "OWNED", c.branch());
    mine.put("trackingProviderId", provider.toString());
    mine.put("trackingDeviceSerial", "SN-9");
    String message =
        body(sendJson(c.t(), token, post(FLEET + "/vehicles"), mine)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TRACKING_DEVICE_TAKEN")))
            .get("message")
            .asText();
    assertThat(message).doesNotContain("06GZL01");
    // Kapsamı tam kullanıcı plakayı görür.
    mine.put("branchId", c.branch());
    assertThat(body(sendJson(c.t(), null, post(FLEET + "/vehicles"), mine)).get("message").asText())
        .contains("06GZL01");
  }

  @Test
  void carrierChangeClearsPreviousCarrierVehicle() throws Exception {
    Ctx c = ctx("crc");
    String carrierA = account(c, "CARRIER");
    String carrierB = account(c, "CARRIER");
    String leg = leg(c);
    Map<String, Object> assign = new HashMap<>();
    assign.put("carrierAccountId", carrierA);
    assign.put("carrierCost", Map.of("amount", "5000", "currency", "TRY"));
    assign.put("carrierPlate", "34AAA1");
    assign.put("carrierDriverName", "Ali");
    sendJson(c.t(), null, post("/api/v1/shipment/legs/" + leg + "/assign"), assign)
        .andExpect(status().isOk());

    Map<String, Object> other = new HashMap<>();
    other.put("carrierAccountId", carrierB);
    other.put("carrierCost", Map.of("amount", "4000", "currency", "TRY"));
    JsonNode assigned =
        body(sendJson(c.t(), null, post("/api/v1/shipment/legs/" + leg + "/assign"), other)
                .andExpect(status().isOk()))
            .get("leg");
    assertThat(assigned.get("carrierAccountId").asText()).isEqualTo(carrierB);
    assertThat(assigned.get("carrierPlate").isNull()).isTrue();
    assertThat(assigned.get("carrierDriverName").isNull()).isTrue();
  }

  // --- yardımcılar

  private List<String> missing(Ctx c, String driver) throws Exception {
    JsonNode node = body(send(c.t(), null, get(FLEET + "/drivers/" + driver)));
    List<String> codes = new ArrayList<>();
    node.get("missingDocumentTypes").forEach(n -> codes.add(n.asText()));
    return codes;
  }

  private String typeId(Ctx c, String code) throws Exception {
    for (JsonNode type : body(send(c.t(), null, get(TYPES)))) {
      if (code.equals(type.get("code").asText())) {
        return type.get("id").asText();
      }
    }
    throw new AssertionError(code);
  }

  private static Map<String, Object> typeBody(String code, String name) {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("name", name);
    body.put("hasExpiry", true);
    body.put("warningDays", 15);
    body.put("required", false);
    body.put("driverOnly", true);
    return body;
  }

  private ResultActions driverDocument(
      String t, String token, String driver, String type, LocalDate expiresOn) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("documentTypeId", type);
    body.put("number", "N-1");
    if (expiresOn != null) {
      body.put("expiresOn", expiresOn.toString());
    }
    return sendJson(t, token, post(FLEET + "/drivers/" + driver + "/personnel-documents"), body);
  }

  private UUID provider(Ctx c, String name, boolean enabled) {
    return inTenant(
        c,
        () -> {
          TrackingProvider provider = new TrackingProvider(name);
          provider.update(name, enabled);
          return providers.save(provider).getId();
        });
  }

  private <T> T inTenant(Ctx c, Supplier<T> work) {
    TenantContext.set(c.t(), tenants.findByCode(c.t()).orElseThrow().getSchemaName());
    try {
      return new TransactionTemplate(transactionManager).execute(status -> work.get());
    } finally {
      TenantContext.clear();
    }
  }

  private Ctx ctx(String prefix) throws Exception {
    String t = "frd-" + prefix;
    createTenant(t);
    return new Ctx(t, branch(t));
  }

  private String branch(String t) throws Exception {
    return created(
        sendJson(
            t,
            null,
            post("/api/v1/organization/branches"),
            Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
  }

  private String account(Ctx c, String type) throws Exception {
    return created(
        sendJson(
            c.t(),
            null,
            post("/api/v1/finance/accounts"),
            Map.of("code", "C" + System.nanoTime(), "name", "Cari " + type, "type", type)));
  }

  private static Map<String, Object> vehicleBody(
      String plate, String kind, String ownership, String branch) {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", ownership);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return body;
  }

  private static Map<String, Object> driverBody(String code, String branch) {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", "Sürücü " + code);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return body;
  }

  private static Map<String, Object> updateBody(String branch) {
    Map<String, Object> body = new HashMap<>();
    body.put("fullName", "Sürücü Güncel");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return body;
  }

  /** Tek etaplı sefer açar, etabın kimliğini döner. */
  private String leg(Ctx c) throws Exception {
    String customer = account(c, "CUSTOMER");
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer);
    body.put("branchId", c.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", START.plus(2, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put(
        "cargo",
        List.of(
            Map.of(
                "description",
                "Kumaş",
                "quantity",
                "10",
                "packaging",
                "Palet",
                "weightKg",
                "500")));
    JsonNode shipment =
        body(
            sendJson(c.t(), null, post("/api/v1/shipment/shipments"), body)
                .andExpect(status().isCreated()));
    return shipment.get("legs").get(0).get("id").asText();
  }

  private String limitedUser(Ctx c, String branch) throws Exception {
    String role =
        created(
            sendJson(
                c.t(),
                null,
                post("/api/v1/identity/roles"),
                Map.of(
                    "code",
                    "SUBE_FILO",
                    "name",
                    "Şube filo",
                    "priority",
                    5,
                    "landingPath",
                    "/fleet",
                    "permissions",
                    List.of(
                        "FLEET_VIEW",
                        "FLEET_EDIT",
                        "SHIPMENT_VIEW",
                        "SHIPMENT_DISPATCH",
                        "BRANCH_VIEW"))));
    String email = "sube@" + c.t() + ".test";
    sendJson(
            c.t(),
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Şube", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(c.t(), email);
    String userId = null;
    for (JsonNode user :
        body(send(c.t(), null, get("/api/v1/identity/users").param("size", "100")))
            .get("content")) {
      if (email.equals(user.get("email").asText())) {
        userId = user.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    sendJson(c.t(), null, put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
        .andExpect(status().isOk());
    return token;
  }

  private String inviteAndLogin(String t, String email, String roleCode) throws Exception {
    String roleId = null;
    for (JsonNode role : body(send(t, null, get("/api/v1/identity/roles")))) {
      if (roleCode.equals(role.get("code").asText())) {
        roleId = role.get("id").asText();
      }
    }
    sendJson(
            t,
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Test", "roleIds", List.of(roleId)))
        .andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }

  private ResultActions send(String t, String token, MockHttpServletRequestBuilder request)
      throws Exception {
    return mvc.perform(request.with(token == null ? asOwner(t) : bearer(token)).with(tenant(t)));
  }

  private ResultActions sendJson(
      String t, String token, MockHttpServletRequestBuilder request, Object body) throws Exception {
    return send(
        t,
        token,
        request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
  }

  private String created(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private void expect(ResultActions actions, int status, String code) throws Exception {
    actions.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
  }
}
