package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.files.FakeFileScannerConfig;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * DA-2 2.6: araç, dorse, sürücü, belge bitiş tarihleri ve güncel km için .xlsx toplu içe aktarma.
 * Önce önizleme (satır bazlı hata), sonra ya-hep-ya-hiç kayıt.
 */
@Import(FakeFileScannerConfig.class)
class FleetImportIT extends AbstractIntegrationTest {

  private static final String FLEET = "/api/v1/fleet";
  private static final String IMPORT = FLEET + "/import";
  private static final LocalDate TODAY = tenantToday();
  private static final String XLSX =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

  @Autowired TenantRepository tenants;
  @Autowired JdbcTemplate jdbc;

  private static final List<String> VEHICLE_HEADER =
      List.of(
          "Plaka*",
          "Tür*",
          "Sahiplik*",
          "Durum",
          "İş yeri kodu",
          "Marka",
          "Model yılı",
          "Kapasite ton",
          "Kasa tipi",
          "Soğutmalı",
          "Güncel km",
          "Muayene bitiş",
          "Trafik sigortası bitiş",
          "Sürücü kodu",
          "Dorse plaka");
  private static final List<String> DRIVER_HEADER =
      List.of(
          "Sürücü kodu*",
          "Ad soyad*",
          "İş yeri kodu*",
          "Telefon",
          "Ehliyet sınıfı",
          "İşe giriş",
          "Uyruk",
          "T.C. kimlik no",
          "Adres",
          "Ehliyet bitiş",
          "SRC bitiş");

  private record Ctx(String t, String branchId, String branchCode) {}

  @Test
  void sablonIndirilirVeIkiSayfaBasliklariTasir() throws Exception {
    Ctx c = ctx("tpl");
    byte[] content =
        send(c.t(), null, get(IMPORT + "/template"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", XLSX))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
      assertThat(workbook.getSheet("Araçlar").getRow(0).getCell(0).getStringCellValue())
          .isEqualTo("Plaka*");
      assertThat(workbook.getSheet("Sürücüler").getRow(0).getCell(0).getStringCellValue())
          .isEqualTo("Sürücü kodu*");
      assertThat(workbook.getSheet("Kodlar")).isNotNull();
    }
  }

  @Test
  void yetmisBesSatirOnizlenirVeTekIslemdeKaydedilir() throws Exception {
    Ctx c = ctx("ok");
    List<List<Object>> vehicles = new ArrayList<>();
    List<List<Object>> drivers = new ArrayList<>();
    for (int i = 1; i <= 75; i++) {
      drivers.add(
          List.of(
              "D%03d".formatted(i),
              "Sürücü " + i,
              c.branchCode(),
              "0532000%04d".formatted(i),
              "E",
              TODAY.minusYears(1),
              "TR",
              tckn(100000000 + i),
              "Adres " + i,
              TODAY.plusYears(5),
              TODAY.plusYears(2)));
    }
    // 15 dorse, 60 çekici; ilk 15 çekici bir dorse çeker; her çekicinin sorumlu sürücüsü var.
    for (int i = 1; i <= 15; i++) {
      vehicles.add(
          List.of(
              "34 DR %03d".formatted(i),
              "Dorse",
              "Özmal",
              "",
              c.branchCode(),
              "Tırsan",
              2020,
              "",
              "Tenteli",
              "Hayır",
              "",
              TODAY.plusMonths(6),
              TODAY.plusMonths(3),
              "",
              ""));
    }
    for (int i = 1; i <= 60; i++) {
      vehicles.add(
          List.of(
              "34ck%03d".formatted(i),
              "TRACTOR",
              "OWNED",
              "Aktif",
              c.branchCode(),
              "Volvo",
              2021,
              24.5,
              "",
              "",
              100000 + i,
              TODAY.plusMonths(6),
              TODAY.plusMonths(3),
              "D%03d".formatted(i),
              i <= 15 ? "34DR%03d".formatted(i) : ""));
    }
    byte[] file = workbook(vehicles, drivers);

    JsonNode preview = body(upload(c.t(), null, "/preview", file).andExpect(status().isOk()));
    assertThat(preview.get("valid").asBoolean()).isTrue();
    assertThat(preview.get("applied").asBoolean()).isFalse();
    assertThat(preview.get("vehicles").asInt()).isEqualTo(75);
    assertThat(preview.get("drivers").asInt()).isEqualTo(75);
    assertThat(preview.get("assignments").asInt()).isEqualTo(75);
    assertThat(preview.get("odometerReadings").asInt()).isEqualTo(60);
    assertThat(preview.get("documents").asInt()).isEqualTo(75 * 2 + 75 * 2);
    assertThat(preview.get("rows")).hasSize(150);
    // Önizleme hiçbir şey yazmaz.
    assertThat(total(c.t(), "/vehicles")).isZero();

    // Deneme planı 25 araç: 26. araçta plan sınırı, tek işlem olduğundan hiçbiri yazılmaz.
    upload(c.t(), null, "", file)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PLAN_LIMIT_EXCEEDED"))
        .andExpect(jsonPath("$.message", org.hamcrest.Matchers.startsWith("Araçlar satır 27:")));
    assertThat(total(c.t(), "/vehicles")).isZero();
    assertThat(total(c.t(), "/drivers")).isZero();
    assignPlan(c.t(), vehiclePlan(100));

    JsonNode applied = body(upload(c.t(), null, "", file).andExpect(status().isOk()));
    assertThat(applied.get("applied").asBoolean()).isTrue();
    assertThat(total(c.t(), "/vehicles")).isEqualTo(75);
    assertThat(total(c.t(), "/drivers")).isEqualTo(75);

    JsonNode tractor = find(c.t(), "/vehicles", "plate", "34CK001");
    String tractorId = tractor.get("id").asText();
    assertThat(tractor.get("branchId").asText()).isEqualTo(c.branchId());
    assertThat(tractor.get("odometerKm").decimalValue().intValue()).isEqualTo(100001);
    JsonNode assignment =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + tractorId + "/current-assignment")));
    assertThat(assignment.get("driverName").asText()).isEqualTo("Sürücü 1");
    assertThat(assignment.get("trailerPlate").asText()).isEqualTo("34DR001");
    JsonNode readings =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + tractorId + "/odometer-readings")));
    assertThat(readings.get("content").get(0).get("source").asText()).isEqualTo("IMPORT");
    JsonNode documents =
        body(send(c.t(), null, get(FLEET + "/VEHICLE/" + tractorId + "/documents")));
    assertThat(documents).hasSize(2);

    JsonNode driver = find(c.t(), "/drivers", "code", "D001");
    assertThat(driver.get("nationalIdMasked").asText()).doesNotContain(tckn(100000001));
    assertThat(driver.get("hasAddress").asBoolean()).isTrue();
    JsonNode personal =
        body(
            send(
                c.t(),
                null,
                get(FLEET + "/drivers/" + driver.get("id").asText() + "/personal-data")));
    assertThat(personal.get("nationalId").asText()).isEqualTo(tckn(100000001));
    assertThat(
            body(
                send(
                    c.t(),
                    null,
                    get(FLEET + "/DRIVER/" + driver.get("id").asText() + "/documents"))))
        .hasSize(2);

    // Aynı dosya ikinci kez: kayıtlı plaka ve sürücü kodu satır hatasıdır.
    JsonNode again = body(upload(c.t(), null, "/preview", file).andExpect(status().isOk()));
    assertThat(again.get("valid").asBoolean()).isFalse();
    assertThat(errors(again)).anyMatch(e -> e.contains("zaten kayıtlı"));
  }

  @Test
  void hataliSatirVarsaHicbiriYazilmaz() throws Exception {
    Ctx c = ctx("bad");
    List<List<Object>> drivers =
        List.of(
            driverRow("D1", c.branchCode(), "12345678901"),
            driverRow("D2", "YOK-IY", ""),
            driverRow("D1", c.branchCode(), ""));
    List<List<Object>> vehicles =
        List.of(
            vehicleRow("34AA001", "TRACTOR", c.branchCode(), "D1", ""),
            vehicleRow("34 aa 001", "TRACTOR", c.branchCode(), "", ""),
            vehicleRow("34AA002", "UÇAK", c.branchCode(), "", ""),
            vehicleRow("34AA003", "TRACTOR", c.branchCode(), "D9", "34AA004"),
            vehicleRow("34AA004", "TRUCK", c.branchCode(), "", ""),
            vehicleRow("34AA005", "TRAILER", c.branchCode(), "D1", ""),
            vehicleRow("34AA006", "TRUCK", c.branchCode(), "", ""));
    byte[] file = workbook(vehicles, drivers);

    JsonNode preview = body(upload(c.t(), null, "/preview", file).andExpect(status().isOk()));
    assertThat(preview.get("valid").asBoolean()).isFalse();
    List<String> errors = errors(preview);
    assertThat(errors)
        .anyMatch(e -> e.contains("T.C. kimlik numarası geçersiz"))
        .anyMatch(e -> e.contains("İş yeri bulunamadı: YOK-IY"))
        .anyMatch(e -> e.contains("Sürücü kodu dosyada iki kez"))
        .anyMatch(e -> e.contains("Plaka dosyada iki kez"))
        .anyMatch(e -> e.contains("Tür geçersiz"))
        .anyMatch(e -> e.contains("Sürücü bulunamadı: D9"))
        .anyMatch(e -> e.contains("dorse değil"))
        .anyMatch(e -> e.contains("Dorseye sürücü atanmaz"));
    // Son araç satırı hatasız.
    JsonNode last = preview.get("rows").get(preview.get("rows").size() - 1);
    assertThat(last.get("key").asText()).isEqualTo("34AA006");
    assertThat(last.get("status").asText()).isEqualTo("READY");

    upload(c.t(), null, "", file)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("FLEET_IMPORT_INVALID"));
    assertThat(total(c.t(), "/vehicles")).isZero();
    assertThat(total(c.t(), "/drivers")).isZero();
  }

  @Test
  void dosyaTuruBasligiVeTaramaDenetlenir() throws Exception {
    Ctx c = ctx("val");
    expect(
        mvc.perform(
            multipart(IMPORT + "/preview")
                .file(new MockMultipartFile("file", "araclar.csv", "text/csv", "a;b".getBytes()))
                .with(asOwner(c.t()))
                .with(tenant(c.t()))),
        400,
        "FLEET_IMPORT_FILE_TYPE");
    expect(upload(c.t(), null, "/preview", new byte[0]), 400, "FLEET_IMPORT_FILE_EMPTY");
    expect(
        upload(c.t(), null, "/preview", "bozuk".getBytes(StandardCharsets.UTF_8)),
        400,
        "FLEET_IMPORT_FILE_INVALID");
    expect(
        upload(
            c.t(),
            null,
            "/preview",
            ("PK" + FakeFileScannerConfig.THREAT_MARKER).getBytes(StandardCharsets.ISO_8859_1)),
        422,
        "FILE_INFECTED");
    byte[] noHeader =
        workbook(List.of("Açıklama"), List.of(List.of("x")), DRIVER_HEADER, List.of());
    expect(upload(c.t(), null, "/preview", noHeader), 400, "FLEET_IMPORT_HEADER");
    expect(
        upload(c.t(), null, "/preview", workbook(List.of(), List.of())), 400, "FLEET_IMPORT_EMPTY");
  }

  @Test
  void alanBicimleriSatirdaToplanir() throws Exception {
    Ctx c = ctx("fmt");
    List<String> vehicleHeader =
        List.of(
            "Plaka*",
            "Tür*",
            "Sahiplik*",
            "İş yeri kodu",
            "Model yılı",
            "Kapasite ton",
            "Kapasite palet",
            "Kasa tipi",
            "Soğutmalı",
            "Güncel km",
            "Muayene bitiş",
            "Dorse plaka");
    List<List<Object>> vehicles =
        List.of(
            List.of(
                "34FM001",
                "Çekici",
                "Kiralık",
                c.branchCode(),
                1800,
                -1,
                2.5,
                "Uzay",
                "belki",
                "1,25",
                "32.13.2026",
                "34FM003"),
            List.of(
                "34FM002", "TRACTOR", "", c.branchCode(), "", "", "", "", "", "", "", "34FM003"),
            List.of(
                "34FM003",
                "Dorse",
                "Taşeron",
                c.branchCode(),
                "",
                "",
                "",
                "Tenteli",
                "Evet",
                "",
                "",
                "34FM001"));
    List<List<Object>> drivers =
        List.of(
            List.of("DF1", "Sürücü", c.branchCode(), "", "", "", "TUR", "", "", "", ""),
            List.of("DF2", "Sürücü 2", c.branchCode(), "", "", "", "", tckn(100000001), "", "", ""),
            List.of(
                "DF3", "Sürücü 3", c.branchCode(), "", "", "", "", tckn(100000001), "", "", ""));
    JsonNode preview =
        body(
            upload(
                    c.t(),
                    null,
                    "/preview",
                    workbook(vehicleHeader, vehicles, DRIVER_HEADER, drivers))
                .andExpect(status().isOk()));
    assertThat(errors(preview))
        .anyMatch(e -> e.contains("Uyruk iki harfli"))
        .anyMatch(e -> e.contains("dosyada iki kez var") && !e.contains("Sürücü kodu"))
        .anyMatch(e -> e.contains("Model yılı 1950 ile"))
        .anyMatch(e -> e.contains("Kapasite ton eksi olamaz"))
        .anyMatch(e -> e.contains("Kapasite palet tam sayı olmalı"))
        .anyMatch(e -> e.contains("Kasa tipi geçersiz: Uzay"))
        .anyMatch(e -> e.contains("Soğutmalı geçersiz: belki"))
        .anyMatch(e -> e.contains("Güncel km en çok 1 ondalık"))
        .anyMatch(e -> e.contains("Muayene bitiş okunamadı"))
        .anyMatch(e -> e.contains("Sahiplik boş"))
        .anyMatch(e -> e.contains("birden çok çekiciye"))
        .anyMatch(e -> e.contains("Dorseye dorse bağlanamaz"));

    // Kayıtlı T.C. kimlik no ikinci sürücüde kullanılamaz.
    body(
        upload(
                c.t(),
                null,
                "",
                workbook(List.of(), List.of(driverRow("DK1", c.branchCode(), tckn(100000002)))))
            .andExpect(status().isOk()));
    JsonNode taken =
        body(
            upload(
                    c.t(),
                    null,
                    "/preview",
                    workbook(List.of(), List.of(driverRow("DK2", c.branchCode(), tckn(100000002)))))
                .andExpect(status().isOk()));
    assertThat(errors(taken)).anyMatch(e -> e.contains("başka bir sürücüde kayıtlı"));

    expect(
        upload(
            c.t(),
            null,
            "/preview",
            ("PK" + FakeFileScannerConfig.OUTAGE_MARKER).getBytes(StandardCharsets.ISO_8859_1)),
        503,
        "FILE_SCAN_UNAVAILABLE");
  }

  @Test
  void yetkisizKullaniciIceAktaramaz() throws Exception {
    Ctx c = ctx("auth");
    String ops = inviteAndLogin(c.t(), "ops@" + c.t() + ".test", "OPERATIONS");
    byte[] file =
        workbook(List.of(vehicleRow("34YY001", "TRUCK", c.branchCode(), "", "")), List.of());
    upload(c.t(), ops, "/preview", file).andExpect(status().isForbidden());
    upload(c.t(), ops, "", file).andExpect(status().isForbidden());
    send(c.t(), ops, get(IMPORT + "/template")).andExpect(status().isForbidden());
  }

  @Test
  void sinirliKullaniciYalnizKendiIsYerineAktarir() throws Exception {
    Ctx c = ctx("lim");
    String otherCode = "IY-B" + System.nanoTime() % 100000;
    String otherId =
        created(
            sendJson(
                c.t(),
                null,
                post("/api/v1/organization/branches"),
                Map.of("code", otherCode, "name", "Diğer")));
    // Diğer iş yerinde kayıtlı sürücü ve dorse sınırlı kullanıcıya görünmez.
    Map<String, Object> driver = new HashMap<>();
    driver.put("code", "DX");
    driver.put("fullName", "Diğer Sürücü");
    driver.put("status", "ACTIVE");
    driver.put("branchId", otherId);
    created(sendJson(c.t(), null, post(FLEET + "/drivers"), driver));
    Map<String, Object> trailer = new HashMap<>();
    trailer.put("plate", "34DX001");
    trailer.put("kind", "TRAILER");
    trailer.put("ownership", "OWNED");
    trailer.put("status", "ACTIVE");
    trailer.put("branchId", otherId);
    created(sendJson(c.t(), null, post(FLEET + "/vehicles"), trailer));

    String limited = limitedUser(c);
    byte[] bad =
        workbook(
            List.of(
                vehicleRow("34LM001", "TRUCK", otherCode, "", ""),
                vehicleRow("34LM002", "TRUCK", "", "", ""),
                vehicleRow("34LM003", "TRACTOR", c.branchCode(), "DX", "34DX001")),
            List.of(driverRow("DL1", otherCode, "")));
    JsonNode preview = body(upload(c.t(), limited, "/preview", bad).andExpect(status().isOk()));
    List<String> errors = errors(preview);
    assertThat(errors)
        .anyMatch(e -> e.contains("İş yeri kapsamınız dışında"))
        .anyMatch(e -> e.contains("İş yeri kodu boş"))
        .anyMatch(e -> e.contains("Sürücü bulunamadı: DX"))
        .anyMatch(e -> e.contains("Dorse bulunamadı: 34DX001"));
    assertThat(statuses(preview)).doesNotContain("READY");
    upload(c.t(), limited, "", bad).andExpect(status().isBadRequest());

    byte[] good =
        workbook(
            List.of(vehicleRow("34LM009", "TRUCK", c.branchCode(), "DL9", "")),
            List.of(driverRow("DL9", c.branchCode(), "")));
    body(upload(c.t(), limited, "", good).andExpect(status().isOk()));
    assertThat(find(c.t(), "/vehicles", "plate", "34LM009").get("branchId").asText())
        .isEqualTo(c.branchId());
  }

  // --- yardımcılar

  private String vehiclePlan(int maxVehicles) throws Exception {
    Map<String, Object> plan = new HashMap<>();
    plan.put("code", "FIM" + Long.toString(System.nanoTime(), 36).toUpperCase(Locale.ROOT));
    plan.put("name", "Araç sınırı");
    plan.put("monthlyPrice", "0");
    plan.put("currency", "TRY");
    plan.put("maxVehicles", maxVehicles);
    plan.put("active", true);
    return body(mvc.perform(
                post("/api/v1/admin/plans")
                    .with(bearer(saasToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(plan)))
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private void assignPlan(String t, String planId) throws Exception {
    mvc.perform(
            put("/api/v1/admin/tenants/" + tenants.findByCode(t).orElseThrow().getId() + "/plan")
                .with(bearer(saasToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("planId", planId))))
        .andExpect(status().isNoContent());
  }

  private static List<Object> vehicleRow(
      String plate, String kind, String branch, String driver, String trailer) {
    return List.of(
        plate, kind, "OWNED", "", branch, "", "", "", "", "", "", "", "", driver, trailer);
  }

  private static List<Object> driverRow(String code, String branch, String nationalId) {
    return List.of(code, "Sürücü " + code, branch, "", "", "", "", nationalId, "", "", "");
  }

  /** Geçerli T.C. kimlik no: ilk 9 hane verilir, son iki hane algoritmayla. */
  static String tckn(int nine) {
    String base = Integer.toString(nine);
    int[] d = base.chars().map(ch -> ch - '0').toArray();
    int odd = d[0] + d[2] + d[4] + d[6] + d[8];
    int even = d[1] + d[3] + d[5] + d[7];
    int tenth = ((odd * 7 - even) % 10 + 10) % 10;
    int sum = tenth;
    for (int x : d) {
      sum += x;
    }
    return base + tenth + (sum % 10);
  }

  private byte[] workbook(List<List<Object>> vehicles, List<List<Object>> drivers)
      throws Exception {
    return workbook(VEHICLE_HEADER, vehicles, DRIVER_HEADER, drivers);
  }

  private byte[] workbook(
      List<String> vehicleHeader,
      List<List<Object>> vehicles,
      List<String> driverHeader,
      List<List<Object>> drivers)
      throws Exception {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      short dateFormat = workbook.createDataFormat().getFormat("dd.mm.yyyy");
      var dateStyle = workbook.createCellStyle();
      dateStyle.setDataFormat(dateFormat);
      fill(workbook.createSheet("Araçlar"), vehicleHeader, vehicles, dateStyle);
      fill(workbook.createSheet("Sürücüler"), driverHeader, drivers, dateStyle);
      workbook.write(out);
      return out.toByteArray();
    }
  }

  private static void fill(
      Sheet sheet,
      List<String> header,
      List<List<Object>> rows,
      org.apache.poi.ss.usermodel.CellStyle dateStyle) {
    Row first = sheet.createRow(0);
    for (int i = 0; i < header.size(); i++) {
      first.createCell(i).setCellValue(header.get(i));
    }
    for (int r = 0; r < rows.size(); r++) {
      Row row = sheet.createRow(r + 1);
      List<Object> values = rows.get(r);
      for (int i = 0; i < values.size(); i++) {
        Object value = values.get(i);
        if (value instanceof LocalDate date) {
          var cell = row.createCell(i);
          cell.setCellValue(date);
          cell.setCellStyle(dateStyle);
        } else if (value instanceof Number number) {
          row.createCell(i).setCellValue(number.doubleValue());
        } else if (value != null && !value.toString().isEmpty()) {
          row.createCell(i).setCellValue(value.toString());
        }
      }
    }
  }

  private ResultActions upload(String t, String token, String path, byte[] content)
      throws Exception {
    return upload(t, token, path, content, false);
  }

  private ResultActions upload(
      String t, String token, String path, byte[] content, boolean updateExisting)
      throws Exception {
    return send(
        t,
        token,
        multipart(IMPORT + path)
            .file(new MockMultipartFile("file", "filo.xlsx", XLSX, content))
            .param("updateExisting", Boolean.toString(updateExisting)));
  }

  private long total(String t, String path) throws Exception {
    return body(send(t, null, get(FLEET + path).param("size", "1"))).get("totalElements").asLong();
  }

  private JsonNode find(String t, String path, String field, String value) throws Exception {
    for (JsonNode node :
        body(send(t, null, get(FLEET + path).param("size", "200"))).get("content")) {
      if (value.equals(node.get(field).asText())) {
        return node;
      }
    }
    throw new AssertionError(value + " bulunamadı");
  }

  private static List<String> errors(JsonNode result) {
    List<String> errors = new ArrayList<>();
    result.get("rows").forEach(row -> errors.add(row.path("error").asText("")));
    return errors;
  }

  @Test
  void kayitliSurucuVeDorseninMevcutEslemesiOnizlemedeUyarilir() throws Exception {
    Ctx c = ctx("warn");
    String truck = vehicle(c, "34XYZ01", "TRACTOR");
    String trailer = vehicle(c, "34XYZ02", "TRAILER");
    String driver =
        created(
            sendJson(
                c.t(),
                null,
                post(FLEET + "/drivers"),
                Map.of(
                    "code",
                    "S001",
                    "fullName",
                    "Ali",
                    "status",
                    "ACTIVE",
                    "branchId",
                    c.branchId())));
    String from = TODAY.minusDays(5).toString();
    sendJson(
            c.t(),
            null,
            post(FLEET + "/vehicles/" + truck + "/drivers"),
            Map.of("driverId", driver, "validFrom", from))
        .andExpect(status().isCreated());
    sendJson(
            c.t(),
            null,
            post(FLEET + "/vehicles/" + truck + "/trailers"),
            Map.of("trailerId", trailer, "validFrom", from))
        .andExpect(status().isCreated());

    byte[] file =
        workbook(
            List.of(vehicleRow("34NEW01", "TRACTOR", c.branchCode(), "S001", "34XYZ02")),
            List.of());
    JsonNode preview = body(upload(c.t(), null, "/preview", file).andExpect(status().isOk()));
    JsonNode row = preview.get("rows").get(0);
    assertThat(row.get("status").asText()).isEqualTo("READY");
    assertThat(row.get("warning").asText())
        .contains("S001")
        .contains("34XYZ01")
        .contains("34XYZ02");
  }

  /**
   * Paket 15 K3: müşterinin dorse ve çekici Excel başlıkları (Türkçe karakterli, farklı yazımlı)
   * takma adla eşlenir; şirket ad ya da kodla bulunur, bulunamazsa satır hatasıdır; soğutucu ünite,
   * L2, seyir, CMR ve takip cihazı alanları yazılır.
   */
  @Test
  void musteriBasliklariylaDorseVeCekiciAktarilir() throws Exception {
    Ctx c = ctx("cus");
    JsonNode company =
        body(send(c.t(), null, get("/api/v1/organization/companies"))).get("content").get(0);
    String companyId = company.get("id").asText();
    String companyName = company.get("shortName").asText();
    String schema = tenants.findByCode(c.t()).orElseThrow().getSchemaName();
    jdbc.update(
        ("insert into \"%s\".tracking_provider (id, name, enabled, created_by, created_at,"
                + " updated_by, updated_at) values (gen_random_uuid(), 'Arvento', true, 'test',"
                + " now(), 'test', now())")
            .formatted(schema));

    List<String> trailerHeader =
        List.of(
            "KAYITLI FİRMA",
            "Plaka",
            "Tür",
            "Sahiplik",
            "İş yeri kodu",
            "Marka",
            "Model yılı",
            "Şase no",
            "Thermoking kimde takıldığı",
            "TAKILAN EMTİA (MOTOR)",
            "L2 firma",
            "Kasko bitiş",
            "Muayene tarihi",
            "CMR",
            "CMR bitiş",
            "Takip sağlayıcı",
            "Takip cihaz no");
    List<List<Object>> trailers =
        List.of(
            List.of(
                companyName.toLowerCase(Locale.forLanguageTag("tr")),
                "34 MD 001",
                "Dorse",
                "Özmal",
                c.branchCode(),
                "Krone",
                2012,
                "WKESD000000123456",
                "Thermo King",
                "SLX E300",
                "SIRKET1",
                TODAY.plusMonths(4),
                TODAY.plusMonths(6),
                "Allianz",
                TODAY.plusMonths(8),
                "arvento",
                "AR-1"),
            List.of(
                "SIRKET1",
                "34 MD 002",
                "Dorse",
                "Özmal",
                c.branchCode(),
                "Tırsan",
                2014,
                "",
                "Carrier",
                "VECTOR 1850 2012",
                "",
                "",
                "",
                "Anadolu Sigorta",
                "",
                "",
                ""));
    byte[] file = workbook(trailerHeader, trailers, DRIVER_HEADER, List.of());
    JsonNode preview = body(upload(c.t(), null, "/preview", file).andExpect(status().isOk()));
    assertThat(preview.get("valid").asBoolean()).as(preview.toString()).isTrue();
    // Bitişsiz CMR sigortacısı yalnız bilgidir: açıklamaya yazılır, satır uyarı taşır.
    assertThat(preview.get("rows").get(1).get("warning").asText()).contains("CMR");
    JsonNode applied = body(upload(c.t(), null, "", file).andExpect(status().isOk()));
    assertThat(applied.get("vehicles").asInt()).isEqualTo(2);

    String first = find(c.t(), "/vehicles", "plate", "34MD001").get("id").asText();
    JsonNode detail = body(send(c.t(), null, get(FLEET + "/vehicles/" + first)));
    assertThat(detail.get("registeredCompanyId").asText()).isEqualTo(companyId);
    assertThat(detail.get("authorityCompanyId").asText()).isEqualTo(companyId);
    assertThat(detail.get("chassisNo").asText()).isEqualTo("WKESD000000123456");
    assertThat(detail.get("coolingUnitBrand").asText()).isEqualTo("Thermo King");
    assertThat(detail.get("coolingUnitModel").asText()).isEqualTo("SLX E300");
    assertThat(detail.get("trackingDeviceSerial").asText()).isEqualTo("AR-1");
    assertThat(detail.get("trackingProviderId").isNull()).isFalse();
    Map<String, JsonNode> docs = new HashMap<>();
    body(send(c.t(), null, get(FLEET + "/VEHICLE/" + first + "/documents")))
        .forEach(d -> docs.put(d.get("docType").asText(), d));
    assertThat(docs).containsOnlyKeys("KASKO", "INSPECTION", "CMR_INSURANCE");
    assertThat(docs.get("CMR_INSURANCE").get("number").asText()).isEqualTo("Allianz");
    assertThat(docs.get("CMR_INSURANCE").get("expiresOn").asText())
        .isEqualTo(TODAY.plusMonths(8).toString());
    String second = find(c.t(), "/vehicles", "plate", "34MD002").get("id").asText();
    JsonNode secondDetail = body(send(c.t(), null, get(FLEET + "/vehicles/" + second)));
    assertThat(secondDetail.get("description").asText()).contains("Anadolu Sigorta");
    assertThat(secondDetail.get("coolingUnitModel").asText()).isEqualTo("VECTOR 1850 2012");

    // Çekici başlıkları; bilinmeyen firma ve sağlayıcı satır hatası, aynı cihaz iki kez olamaz.
    List<String> tractorHeader =
        List.of(
            "Firma",
            "Plaka",
            "Tür",
            "Sahiplik",
            "İş yeri kodu",
            "Marka",
            "Şase no",
            "Motor no",
            "Model yılı",
            "Seri no",
            "Seyir",
            "L2 firması",
            "Muayene bitiş",
            "Trafik bitiş tarihi",
            "Kasko bitiş tarihi",
            "Takip sağlayıcı",
            "Takip cihaz no");
    List<Object> good =
        List.of(
            "SIRKET1",
            "34 MC 001",
            "Çekici",
            "Özmal",
            c.branchCode(),
            "Volvo",
            "YV2RT40A0KB123456",
            "D13K-1",
            2019,
            "AB 123456",
            "Avrupa",
            companyName,
            TODAY.plusMonths(3),
            TODAY.plusMonths(5),
            TODAY.plusMonths(7),
            "",
            "");
    List<Object> badCompany = new ArrayList<>(good);
    badCompany.set(0, "Olmayan Firma");
    badCompany.set(1, "34 MC 002");
    List<Object> badProvider = new ArrayList<>(good);
    badProvider.set(1, "34 MC 003");
    badProvider.set(15, "Yok Sağlayıcı");
    badProvider.set(16, "X-1");
    List<Object> takenDevice = new ArrayList<>(good);
    takenDevice.set(1, "34 MC 004");
    takenDevice.set(15, "Arvento");
    takenDevice.set(16, "AR-1");
    byte[] tractors =
        workbook(
            tractorHeader,
            List.of(good, badCompany, badProvider, takenDevice),
            DRIVER_HEADER,
            List.of());
    JsonNode checked = body(upload(c.t(), null, "/preview", tractors).andExpect(status().isOk()));
    List<String> errors = errors(checked);
    assertThat(errors.get(0)).isEmpty();
    assertThat(errors.get(1)).contains("Kayıtlı firma bulunamadı");
    assertThat(errors.get(2)).contains("Takip sağlayıcı bulunamadı");
    assertThat(errors.get(3)).contains("Takip cihazı");

    byte[] onlyGood = workbook(tractorHeader, List.of(good), DRIVER_HEADER, List.of());
    upload(c.t(), null, "", onlyGood).andExpect(status().isOk());
    String tractor = find(c.t(), "/vehicles", "plate", "34MC001").get("id").asText();
    JsonNode tractorDetail = body(send(c.t(), null, get(FLEET + "/vehicles/" + tractor)));
    assertThat(tractorDetail.get("seyirInfo").asText()).isEqualTo("Avrupa");
    assertThat(tractorDetail.get("registrationSerial").asText()).isEqualTo("AB 123456");
    assertThat(tractorDetail.get("engineNo").asText()).isEqualTo("D13K-1");
    assertThat(tractorDetail.get("authorityCompanyId").asText()).isEqualTo(companyId);
    List<String> types = new ArrayList<>();
    body(send(c.t(), null, get(FLEET + "/VEHICLE/" + tractor + "/documents")))
        .forEach(d -> types.add(d.get("docType").asText()));
    assertThat(types).containsExactlyInAnyOrder("INSPECTION", "TRAFFIC_INSURANCE", "KASKO");

    // "Eşleşirse güncelle": yeni alanlar da güncellenir, boş hücre mevcut değeri korur.
    List<Object> changed = new ArrayList<>(good);
    changed.set(10, "Yurt içi");
    changed.set(11, "");
    upload(
            c.t(),
            null,
            "",
            workbook(tractorHeader, List.of(changed), DRIVER_HEADER, List.of()),
            true)
        .andExpect(status().isOk());
    JsonNode afterUpdate = body(send(c.t(), null, get(FLEET + "/vehicles/" + tractor)));
    assertThat(afterUpdate.get("seyirInfo").asText()).isEqualTo("Yurt içi");
    assertThat(afterUpdate.get("authorityCompanyId").asText()).isEqualTo(companyId);
  }

  private static final List<String> UPDATE_VEHICLE_HEADER =
      List.of("Plaka*", "Tür*", "Sahiplik*", "İş yeri kodu", "Marka", "Model yılı", "Güncel km");
  private static final List<String> UPDATE_DRIVER_HEADER =
      List.of(
          "Sürücü kodu*",
          "Ad soyad*",
          "İş yeri kodu*",
          "Telefon",
          "Ehliyet sınıfı",
          "T.C. kimlik no",
          "Belge türü",
          "Belge no",
          "Belge bitiş");

  private String docType(Ctx c, String code, String name, boolean hasExpiry) throws Exception {
    return created(
        sendJson(
            c.t(),
            null,
            post(FLEET + "/personnel-document-types"),
            Map.of(
                "code",
                code,
                "name",
                name,
                "hasExpiry",
                hasExpiry,
                "warningDays",
                30,
                "required",
                false,
                "driverOnly",
                true)));
  }

  private String driver(Ctx c, String code, String name, String phone, String nationalId)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", name);
    body.put("status", "ACTIVE");
    body.put("branchId", c.branchId());
    body.put("nationalId", nationalId);
    if (phone != null) {
      body.put("phone", phone);
    }
    return created(sendJson(c.t(), null, post(FLEET + "/drivers"), body));
  }

  @Test
  void eslesenSatirGuncellenirEslesmeyenEklenirSurucuBelgesiYazilir() throws Exception {
    Ctx c = ctx("upd");
    vehicle(c, "34UPD01", "TRACTOR");
    String tckn = tckn(200000001);
    String driverId = driver(c, "S001", "Ali", "0532 000 00 01", tckn);
    docType(c, "ZZTK1", "Deneme takograf", true);

    List<List<Object>> vehicles =
        List.of(
            List.of("34UPD01", "TRACTOR", "OWNED", c.branchCode(), "Yeni Marka", 2022, 1500),
            List.of("34UPD02", "TRUCK", "OWNED", c.branchCode(), "Ikinci", 2021, ""));
    // S999 kodlu satır T.C. kimlik no ile S001 sürücüsüne eşleşir (kod değişmez, boş telefon
    // korunur).
    List<List<Object>> drivers =
        List.of(
            List.of(
                "S999",
                "Ali Veli",
                c.branchCode(),
                "",
                "E",
                tckn,
                "Deneme takograf",
                "TK-1",
                TODAY.plusYears(1)),
            List.of("S002", "Yeni Sürücü", c.branchCode(), "", "", tckn(200000002), "", "", ""));
    byte[] file = workbook(UPDATE_VEHICLE_HEADER, vehicles, UPDATE_DRIVER_HEADER, drivers);

    // Seçenek kapalıyken kayıtlı plaka ve kimlik no hata sayılır.
    JsonNode strict = body(upload(c.t(), null, "/preview", file).andExpect(status().isOk()));
    assertThat(strict.get("valid").asBoolean()).isFalse();

    JsonNode preview = body(upload(c.t(), null, "/preview", file, true).andExpect(status().isOk()));
    assertThat(preview.get("valid").asBoolean()).isTrue();
    assertThat(preview.get("updated").asInt()).isEqualTo(2);
    assertThat(preview.get("drivers").asInt()).isEqualTo(2);
    assertThat(preview.get("vehicles").asInt()).isEqualTo(2);
    List<String> actions = new ArrayList<>();
    preview.get("rows").forEach(row -> actions.add(row.get("action").asText()));
    assertThat(actions).containsExactly("UPDATE", "CREATE", "UPDATE", "CREATE");
    assertThat(preview.get("rows").get(0).get("key").asText()).isEqualTo("S001");
    assertThat(preview.get("rows").get(0).get("warning").asText()).contains("S001");

    JsonNode applied = body(upload(c.t(), null, "", file, true).andExpect(status().isOk()));
    assertThat(applied.get("applied").asBoolean()).isTrue();
    assertThat(total(c.t(), "/vehicles")).isEqualTo(2);
    assertThat(total(c.t(), "/drivers")).isEqualTo(2);
    JsonNode updated = find(c.t(), "/vehicles", "plate", "34UPD01");
    assertThat(updated.get("brand").asText()).isEqualTo("Yeni Marka");
    assertThat(updated.get("modelYear").asInt()).isEqualTo(2022);
    assertThat(updated.get("odometerKm").decimalValue()).isEqualByComparingTo("1500");
    assertThat(find(c.t(), "/vehicles", "plate", "34UPD02").get("brand").asText())
        .isEqualTo("Ikinci");
    JsonNode driver = find(c.t(), "/drivers", "code", "S001");
    assertThat(driver.get("id").asText()).isEqualTo(driverId);
    assertThat(driver.get("fullName").asText()).isEqualTo("Ali Veli");
    assertThat(driver.get("phone").asText()).isEqualTo("0532 000 00 01");
    assertThat(find(c.t(), "/drivers", "code", "S002").get("fullName").asText())
        .isEqualTo("Yeni Sürücü");
    String docsPath = FLEET + "/drivers/" + driverId + "/personnel-documents";
    JsonNode docs = body(send(c.t(), null, get(docsPath)));
    assertThat(docs).hasSize(1);
    assertThat(docs.get(0).get("number").asText()).isEqualTo("TK-1");
    assertThat(docs.get(0).get("expiresOn").asText()).isEqualTo(TODAY.plusYears(1).toString());

    // Aynı dosya yeniden yüklenince çoğalma olmaz: belge tekrar yazılmaz, kayıt sayısı aynı kalır.
    upload(c.t(), null, "", file, true).andExpect(status().isOk());
    assertThat(total(c.t(), "/vehicles")).isEqualTo(2);
    assertThat(total(c.t(), "/drivers")).isEqualTo(2);
    assertThat(body(send(c.t(), null, get(docsPath)))).hasSize(1);
  }

  @Test
  void guncellemedeTurVeKimlikCakismasiSatirHatasiOlur() throws Exception {
    Ctx c = ctx("updx");
    vehicle(c, "34UPX01", "TRACTOR");
    driver(c, "S001", "Ali", null, tckn(200000011));
    driver(c, "S002", "Veli", null, tckn(200000012));
    byte[] file =
        workbook(
            UPDATE_VEHICLE_HEADER,
            List.of(List.of("34UPX01", "TRUCK", "OWNED", c.branchCode(), "", "", "")),
            UPDATE_DRIVER_HEADER,
            // Kod S001'in, kimlik no S002'nin: çelişki.
            List.of(List.of("S001", "Ali", c.branchCode(), "", "", tckn(200000012), "", "", "")));
    JsonNode preview = body(upload(c.t(), null, "/preview", file, true).andExpect(status().isOk()));
    assertThat(preview.get("valid").asBoolean()).isFalse();
    assertThat(errors(preview).get(0)).contains("farklı sürücülere");
    assertThat(errors(preview).get(1)).contains("türü değiştirilemez");
    expect(upload(c.t(), null, "", file, true), 400, "FLEET_IMPORT_INVALID");
  }

  @Test
  void sinirliKullaniciGuncellemedeKapsamDisiKaydaDokunamaz() throws Exception {
    Ctx c = ctx("updl");
    String other =
        created(
            sendJson(
                c.t(),
                null,
                post("/api/v1/organization/branches"),
                Map.of("code", "IY-B" + System.nanoTime() % 100000, "name", "Diğer")));
    Map<String, Object> body = new HashMap<>();
    body.put("plate", "34UPL01");
    body.put("kind", "TRACTOR");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", other);
    created(sendJson(c.t(), null, post(FLEET + "/vehicles"), body));
    String token = limitedUser(c);
    byte[] file =
        workbook(
            UPDATE_VEHICLE_HEADER,
            List.of(List.of("34UPL01", "TRACTOR", "OWNED", c.branchCode(), "Hack", "", "")),
            UPDATE_DRIVER_HEADER,
            List.of());
    JsonNode preview =
        body(upload(c.t(), token, "/preview", file, true).andExpect(status().isOk()));
    assertThat(preview.get("valid").asBoolean()).isFalse();
    assertThat(errors(preview).get(0)).contains("kapsamınız dışında");
  }

  @Test
  void surucuBelgeSutunlariDenetlenir() throws Exception {
    Ctx c = ctx("pdoc");
    docType(c, "ZZADLI", "Deneme adli", false);
    docType(c, "ZZTAKO", "Deneme tako", true);
    List<List<Object>> drivers =
        List.of(
            List.of("D1", "A", c.branchCode(), "", "", "", "Yok Tür", "", ""),
            List.of("D2", "B", c.branchCode(), "", "", "", "", "N-1", ""),
            List.of("D3", "C", c.branchCode(), "", "", "", "ZZTAKO", "N-2", ""),
            List.of("D4", "D", c.branchCode(), "", "", "", "ZZADLI", "N-3", TODAY.plusYears(1)),
            List.of("D5", "E", c.branchCode(), "", "", "", "deneme adli", "N-4", ""));
    JsonNode preview =
        body(
            upload(
                    c.t(),
                    null,
                    "/preview",
                    workbook(UPDATE_VEHICLE_HEADER, List.of(), UPDATE_DRIVER_HEADER, drivers))
                .andExpect(status().isOk()));
    List<String> errors = errors(preview);
    assertThat(errors.get(0)).contains("Belge türü bulunamadı");
    assertThat(errors.get(1)).contains("Belge türü boş");
    assertThat(errors.get(2)).contains("bitiş tarihi girilmelidir");
    assertThat(errors.get(3)).contains("süresiz");
    assertThat(errors.get(4)).isEmpty();
  }

  private String vehicle(Ctx c, String plate, String kind) throws Exception {
    return created(
        sendJson(
            c.t(),
            null,
            post(FLEET + "/vehicles"),
            Map.of(
                "plate",
                plate,
                "kind",
                kind,
                "ownership",
                "OWNED",
                "status",
                "ACTIVE",
                "branchId",
                c.branchId())));
  }

  private static List<String> statuses(JsonNode result) {
    List<String> statuses = new ArrayList<>();
    result.get("rows").forEach(row -> statuses.add(row.get("status").asText()));
    return statuses;
  }

  private Ctx ctx(String prefix) throws Exception {
    String t = "fim-" + prefix;
    createTenant(t);
    String code = "IY-A" + System.nanoTime() % 100000;
    String id =
        created(
            sendJson(
                t,
                null,
                post("/api/v1/organization/branches"),
                Map.of("code", code, "name", "Merkez")));
    return new Ctx(t, id, code);
  }

  private String limitedUser(Ctx c) throws Exception {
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
                    List.of("FLEET_VIEW", "FLEET_EDIT", "BRANCH_VIEW"))));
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
    scope.put("branchIds", List.of(c.branchId()));
    scope.put("defaultBranchId", c.branchId());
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
