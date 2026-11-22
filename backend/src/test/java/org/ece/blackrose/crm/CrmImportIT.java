package org.ece.blackrose.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.common.TaxNumbers;
import org.ece.blackrose.files.FakeFileScannerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * P5-B7: müşteri kartı ve tarife .csv içe aktarma. Şablon, önizleme, satır bazlı hata, "güncelle"
 * seçeneği ve tekrar yüklemede çift kayıt açılmaması.
 */
@Import(FakeFileScannerConfig.class)
class CrmImportIT extends AbstractIntegrationTest {

  private static final String IMPORT = "/api/v1/crm/import";
  private static final String VKN_A = "1234567890";
  private static final String BOM = "﻿";
  private static final String CUSTOMER_HEADER =
      "Unvan*;Cari kodu;Vergi no;Vergi dairesi;Adres;İl;İlçe;Telefon;E-posta;Şirket;İş yeri kodu";
  private static final String TARIFF_HEADER =
      "Müşteri kodu*;Çıkış*;Varış*;Araç tipi;Birim;Fiyat*;Para birimi*;Geçerlilik başlangıç*;"
          + "Geçerlilik bitiş;Asgari tutar;Tarife kodu";

  private record Ctx(String t, String company) {}

  @Test
  void sablonlarBomluNoktaliVirgulluBaslikTasir() throws Exception {
    Ctx c = ctx("tpl");
    byte[] customers =
        send(c.t(), null, get(IMPORT + "/customers/template"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
            .andExpect(
                header()
                    .string(
                        "Content-Disposition",
                        org.hamcrest.Matchers.containsString("musteri-karti-sablonu.csv")))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(new String(customers, StandardCharsets.UTF_8))
        .isEqualTo(BOM + CUSTOMER_HEADER + "\r\n");
    byte[] tariffs =
        send(c.t(), null, get(IMPORT + "/tariffs/template"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(new String(tariffs, StandardCharsets.UTF_8)).isEqualTo(BOM + TARIFF_HEADER + "\r\n");
    send(c.t(), null, get(IMPORT + "/araclar/template"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CRM_IMPORT_TYPE"));
  }

  @Test
  void musteriSablonDoldurYukleTuruVeIkinciYuklemeCiftKayitAcmaz() throws Exception {
    Ctx c = ctx("cus");
    String vknB = anotherVkn();
    String tckn = tckn(123456789);
    String file =
        BOM
            + CUSTOMER_HEADER
            + "\r\n"
            + "Çağrı Nakliyat Şti.;CAG-001;"
            + VKN_A
            + ";Kadıköy;Şişli Mah. Ömür Sk. 5;İstanbul;Şişli;0212 555 00 01;info@cagri.test;"
            + c.company()
            + ";\r\n"
            + "Işık Lojistik;;"
            + vknB
            + ";;;Ankara;Çankaya;;;;\r\n"
            + "Ayşe Güneş;;"
            + tckn
            + ";;;İzmir;;;;;\r\n";
    byte[] bytes = file.getBytes(StandardCharsets.UTF_8);

    JsonNode preview =
        body(upload(c.t(), null, "customers", "/preview", bytes).andExpect(status().isOk()));
    assertThat(preview.get("applied").asBoolean()).isFalse();
    assertThat(preview.get("created").asInt()).isEqualTo(3);
    assertThat(preview.get("errors").asInt()).isZero();
    assertThat(customerTotal(c.t())).isZero();

    JsonNode applied =
        body(upload(c.t(), null, "customers", "/commit", bytes).andExpect(status().isOk()));
    assertThat(applied.get("applied").asBoolean()).isTrue();
    assertThat(applied.get("created").asInt()).isEqualTo(3);
    assertThat(customerTotal(c.t())).isEqualTo(3);

    JsonNode cagri = findCustomer(c.t(), "CAG-001");
    assertThat(cagri.get("name").asText()).isEqualTo("Çağrı Nakliyat Şti.");
    JsonNode account =
        body(send(c.t(), null, get("/api/v1/finance/accounts/" + cagri.get("id").asText())));
    assertThat(account.get("address").asText()).isEqualTo("Şişli Mah. Ömür Sk. 5");
    assertThat(account.get("city").asText()).isEqualTo("İstanbul");
    assertThat(account.get("district").asText()).isEqualTo("Şişli");
    assertThat(account.get("taxOffice").asText()).isEqualTo("Kadıköy");
    assertThat(account.get("phone").asText()).isEqualTo("0212 555 00 01");
    assertThat(account.get("companyId").asText()).isNotBlank();
    assertThat(findCustomer(c.t(), "Işık Lojistik").get("name").asText())
        .isEqualTo("Işık Lojistik");

    // İkinci yükleme: kod ya da vergi no eşleşir, güncelle kapalıyken atlanır, çift kayıt yok.
    JsonNode again =
        body(upload(c.t(), null, "customers", "/commit", bytes).andExpect(status().isOk()));
    assertThat(again.get("created").asInt()).isZero();
    assertThat(again.get("skipped").asInt()).isEqualTo(3);
    assertThat(again.get("rows").get(0).get("message").asText())
        .contains("güncelleme seçeneği kapalı");
    assertThat(customerTotal(c.t())).isEqualTo(3);

    // Güncelle açık: ad ve telefon değişir, boş bırakılan adres/il silinmez.
    String changed =
        BOM
            + CUSTOMER_HEADER
            + "\r\n"
            + "Çağrı Taşımacılık A.Ş.;;"
            + VKN_A
            + ";;;;;0212 555 99 99;;;\r\n";
    JsonNode updated =
        body(
            upload(
                    c.t(),
                    null,
                    "customers",
                    "/commit",
                    changed.getBytes(StandardCharsets.UTF_8),
                    "true")
                .andExpect(status().isOk()));
    assertThat(updated.get("updated").asInt()).isEqualTo(1);
    assertThat(updated.get("errors").asInt()).isZero();
    assertThat(customerTotal(c.t())).isEqualTo(3);
    JsonNode after =
        body(send(c.t(), null, get("/api/v1/finance/accounts/" + cagri.get("id").asText())));
    assertThat(after.get("name").asText()).isEqualTo("Çağrı Taşımacılık A.Ş.");
    assertThat(after.get("code").asText()).isEqualTo("CAG-001");
    assertThat(after.get("phone").asText()).isEqualTo("0212 555 99 99");
    assertThat(after.get("address").asText()).isEqualTo("Şişli Mah. Ömür Sk. 5");
    assertThat(after.get("city").asText()).isEqualTo("İstanbul");
  }

  @Test
  void hataliSatirDigerleriniEngellemezVeNedeniOnizlemedeYazar() throws Exception {
    Ctx c = ctx("bad");
    String file =
        BOM
            + CUSTOMER_HEADER
            + "\r\n"
            + "Geçerli Müşteri;GEC-1;;;;;;;;;\r\n"
            + ";GEC-2;;;;;;;;;\r\n"
            + "Hatalı Vergi;GEC-3;123;;;;;;;;\r\n"
            + "Hatalı E-posta;GEC-4;;;;;;;mail-degil;;\r\n"
            + "Kopya Kod;GEC-1;;;;;;;;;\r\n"
            + "Şirketsiz;GEC-5;;;;;;;;YOK-SIRKET;\r\n"
            + "İş Yeri Yok;GEC-6;;;;;;;;;YOK-IY\r\n"
            + "İkinci Geçerli;GEC-7;;;;;;;;;\r\n";
    byte[] bytes = file.getBytes(StandardCharsets.UTF_8);

    JsonNode preview =
        body(upload(c.t(), null, "customers", "/preview", bytes).andExpect(status().isOk()));
    assertThat(preview.get("created").asInt()).isEqualTo(2);
    assertThat(preview.get("errors").asInt()).isEqualTo(6);
    List<String> messages = messages(preview);
    assertThat(messages)
        .anyMatch(m -> m.contains("Unvan boş"))
        .anyMatch(m -> m.contains("Vergi no geçersiz"))
        .anyMatch(m -> m.contains("E-posta geçersiz"))
        .anyMatch(m -> m.contains("Cari kodu dosyada iki kez"))
        .anyMatch(m -> m.contains("Şirket bulunamadı: YOK-SIRKET"))
        .anyMatch(m -> m.contains("İş yeri bulunamadı: YOK-IY"));

    JsonNode applied =
        body(upload(c.t(), null, "customers", "/commit", bytes).andExpect(status().isOk()));
    assertThat(applied.get("created").asInt()).isEqualTo(2);
    assertThat(applied.get("errors").asInt()).isEqualTo(6);
    assertThat(customerTotal(c.t())).isEqualTo(2);
    findCustomer(c.t(), "GEC-1");
    findCustomer(c.t(), "GEC-7");
  }

  @Test
  void kodVeVergiNoFarkliKartlaraAitseSatirHatalidirVeVergiNoylaEslesir() throws Exception {
    Ctx c = ctx("mix");
    String vknB = anotherVkn();
    String seed =
        BOM
            + CUSTOMER_HEADER
            + "\r\n"
            + "Bir;K-1;"
            + VKN_A
            + ";;;;;;;;\r\n"
            + "İki;K-2;"
            + vknB
            + ";;;;;;;;\r\n";
    body(
        upload(c.t(), null, "customers", "/commit", seed.getBytes(StandardCharsets.UTF_8))
            .andExpect(status().isOk()));

    String file =
        BOM
            + CUSTOMER_HEADER
            + "\r\n"
            + "Karışık;K-1;"
            + vknB
            + ";;;;;;;;\r\n"
            + "Yalnız Vergi No;;"
            + VKN_A
            + ";;;;;;;;\r\n";
    JsonNode result =
        body(
            upload(
                    c.t(),
                    null,
                    "customers",
                    "/commit",
                    file.getBytes(StandardCharsets.UTF_8),
                    "true")
                .andExpect(status().isOk()));
    assertThat(result.get("errors").asInt()).isEqualTo(1);
    assertThat(result.get("updated").asInt()).isEqualTo(1);
    assertThat(messages(result)).anyMatch(m -> m.contains("carisine ait"));
    assertThat(findCustomer(c.t(), "K-1").get("name").asText()).isEqualTo("Yalnız Vergi No");
    assertThat(customerTotal(c.t())).isEqualTo(2);
  }

  @Test
  void tarifeTuruOndalikVirgulBelirsizTutarVeGuncelleSecenegi() throws Exception {
    Ctx c = ctx("tar");
    String customer = createCustomer(c.t(), "MUS-1", "Çelik Yapı A.Ş.");
    String file =
        BOM
            + TARIFF_HEADER
            + "\r\n"
            + "MUS-1;İstanbul;Ankara;Tır;Sefer;12.500,75;TL;01.01.2027;31.12.2027;1000,5;\r\n"
            + "MUS-1;İzmir;Bursa;;Ton;450,25;try;01.01.2027;31.12.2027;;\r\n"
            + "MUS-1;İstanbul;Ankara;Tır;Sefer;13000;TRY;01.01.2027;31.12.2027;;\r\n"
            + "MUS-1;Adana;Mersin;;;1.500;TRY;01.01.2027;31.12.2027;;\r\n"
            + "YOK-9;Adana;Mersin;;;100;TRY;01.01.2027;;;\r\n"
            + "MUS-1;Adana;Mersin;;Litre;100;TRY;01.01.2027;;;\r\n"
            + "MUS-1;Adana;Mersin;;;100;TRY;01.01.2027;01.01.2026;;\r\n"
            + "MUS-1;Çorum;Sivas;;Palet;-5;TRY;01.01.2027;31.12.2027;;\r\n"
            + "MUS-1;Muğla;Aydın;;Km;9,5;EUR;15.03.2027;;;\r\n";
    byte[] bytes = file.getBytes(StandardCharsets.UTF_8);

    JsonNode preview =
        body(upload(c.t(), null, "tariffs", "/preview", bytes).andExpect(status().isOk()));
    assertThat(preview.get("created").asInt()).isEqualTo(3);
    assertThat(preview.get("errors").asInt()).isEqualTo(6);
    assertThat(messages(preview))
        .anyMatch(m -> m.contains("aynı güzergâh ve araç tipi dosyada iki kez"))
        .anyMatch(m -> m.contains("Fiyat belirsiz: 1.500"))
        .anyMatch(m -> m.contains("Müşteri bulunamadı"))
        .anyMatch(m -> m.contains("Birim geçersiz: Litre"))
        .anyMatch(m -> m.contains("bitişi başlangıçtan önce olamaz"))
        .anyMatch(m -> m.contains("Fiyat eksi olamaz"));
    assertThat(tariffCount(c.t())).isZero();

    JsonNode applied =
        body(upload(c.t(), null, "tariffs", "/commit", bytes).andExpect(status().isOk()));
    assertThat(applied.get("created").asInt()).isEqualTo(3);
    assertThat(applied.get("errors").asInt()).isEqualTo(6);

    JsonNode tariffs = body(send(c.t(), null, get("/api/v1/crm/tariffs")));
    assertThat(tariffs).hasSize(2);
    JsonNode tryTariff = tariffByCode(tariffs, "ICE-MUS-1-TRY-20270101-20271231");
    assertThat(tryTariff.get("accountId").asText()).isEqualTo(customer);
    assertThat(tryTariff.get("currency").asText()).isEqualTo("TRY");
    assertThat(tryTariff.get("validFrom").asText()).isEqualTo("2027-01-01");
    assertThat(tryTariff.get("validTo").asText()).isEqualTo("2027-12-31");
    tariffByCode(tariffs, "ICE-MUS-1-EUR-20270315");
    JsonNode lines =
        body(
            send(
                c.t(),
                null,
                get("/api/v1/crm/tariffs/" + tryTariff.get("id").asText() + "/lines")));
    assertThat(lines).hasSize(2);
    JsonNode first = lineOf(lines, "İstanbul");
    assertThat(first.get("destination").asText()).isEqualTo("Ankara");
    assertThat(first.get("vehicleType").asText()).isEqualTo("Tır");
    assertThat(first.get("unit").asText()).isEqualTo("TRIP");
    assertThat(first.get("unitPrice").decimalValue()).isEqualByComparingTo("12500.75");
    assertThat(first.get("minAmount").decimalValue()).isEqualByComparingTo("1000.5");
    JsonNode second = lineOf(lines, "İzmir");
    assertThat(second.get("unit").asText()).isEqualTo("TON");
    assertThat(second.get("unitPrice").decimalValue()).isEqualByComparingTo("450.25");

    // Aynı dosya yeniden: kayıtlı güzergâhlar atlanır, tarife ve satır sayısı değişmez.
    String twice =
        BOM
            + TARIFF_HEADER
            + "\r\n"
            + "MUS-1;İstanbul;Ankara;Tır;Sefer;12.500,75;TRY;01.01.2027;31.12.2027;1000,5;\r\n"
            + "MUS-1;İzmir;Bursa;;Ton;450,25;TRY;01.01.2027;31.12.2027;;\r\n";
    JsonNode again =
        body(
            upload(c.t(), null, "tariffs", "/commit", twice.getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isOk()));
    assertThat(again.get("created").asInt()).isZero();
    assertThat(again.get("skipped").asInt()).isEqualTo(2);
    assertThat(
            body(
                send(
                    c.t(),
                    null,
                    get("/api/v1/crm/tariffs/" + tryTariff.get("id").asText() + "/lines"))))
        .hasSize(2);

    // Güncelle açık: fiyat değişir, aynı güzergâh çoğalmaz; yeni güzergâh eklenir.
    String update =
        BOM
            + TARIFF_HEADER
            + "\r\n"
            + "MUS-1;İstanbul;Ankara;Tır;Sefer;14.000,00;TRY;01.01.2027;31.12.2027;;\r\n"
            + "MUS-1;Konya;Kayseri;;;800;TRY;01.01.2027;31.12.2027;;\r\n";
    JsonNode updated =
        body(
            upload(
                    c.t(),
                    null,
                    "tariffs",
                    "/commit",
                    update.getBytes(StandardCharsets.UTF_8),
                    "true")
                .andExpect(status().isOk()));
    assertThat(updated.get("updated").asInt()).isEqualTo(1);
    assertThat(updated.get("created").asInt()).isEqualTo(1);
    JsonNode afterLines =
        body(
            send(
                c.t(),
                null,
                get("/api/v1/crm/tariffs/" + tryTariff.get("id").asText() + "/lines")));
    assertThat(afterLines).hasSize(3);
    assertThat(lineOf(afterLines, "İstanbul").get("unitPrice").decimalValue())
        .isEqualByComparingTo("14000");
  }

  @Test
  void tarifeKoduAciklaYazilirVeBaskaMusteriyeAitseHatali() throws Exception {
    Ctx c = ctx("code");
    createCustomer(c.t(), "MUS-A", "Birinci");
    createCustomer(c.t(), "MUS-B", "İkinci");
    String file =
        BOM
            + TARIFF_HEADER
            + "\r\n"
            + "MUS-A;Rize;Artvin;;;100;TRY;01.01.2027;;;ORTAK-1\r\n"
            + "MUS-B;Rize;Artvin;;;100;TRY;01.01.2027;;;ORTAK-1\r\n";
    JsonNode result =
        body(
            upload(c.t(), null, "tariffs", "/commit", file.getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isOk()));
    assertThat(result.get("created").asInt()).isEqualTo(1);
    assertThat(result.get("errors").asInt()).isEqualTo(1);
    assertThat(messages(result)).anyMatch(m -> m.contains("Tarife kodu dosyada farklı müşteri"));

    String other =
        BOM + TARIFF_HEADER + "\r\n" + "MUS-B;Rize;Hopa;;;100;TRY;01.01.2027;;;ORTAK-1\r\n";
    JsonNode registered =
        body(
            upload(c.t(), null, "tariffs", "/preview", other.getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isOk()));
    assertThat(messages(registered))
        .anyMatch(m -> m.contains("başka müşteri, para birimi ya da geçerlilikle kayıtlı"));

    String longCode = "U".repeat(50);
    createCustomer(c.t(), longCode, "Uzun Kodlu");
    String tooLong =
        BOM + TARIFF_HEADER + "\r\n" + longCode + ";Rize;Hopa;;;100;TRY;01.01.2027;;;\r\n";
    JsonNode long1 =
        body(
            upload(c.t(), null, "tariffs", "/preview", tooLong.getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isOk()));
    assertThat(messages(long1)).anyMatch(m -> m.contains("Tarife kodu üretilemedi"));
  }

  @Test
  void windows1254DosyasiTurkceKarakterleriDogruOkur() throws Exception {
    Ctx c = ctx("w54");
    String file =
        CUSTOMER_HEADER + "\r\n" + "Öğüt Çiçekçilik Ltd. Şti.;W-1;;;;İstanbul;Üsküdar;;;;\r\n";
    byte[] bytes = file.getBytes(Charset.forName("windows-1254"));
    body(upload(c.t(), null, "customers", "/commit", bytes).andExpect(status().isOk()));
    assertThat(findCustomer(c.t(), "W-1").get("name").asText())
        .isEqualTo("Öğüt Çiçekçilik Ltd. Şti.");
  }

  @Test
  void dosyaTuruBasligiBoslukVeTaramaDenetlenir() throws Exception {
    Ctx c = ctx("val");
    expect(
        mvc.perform(
            multipart(IMPORT + "/customers/preview")
                .file(
                    new MockMultipartFile(
                        "file", "m.xlsx", "application/octet-stream", "a".getBytes()))
                .with(asOwner(c.t()))
                .with(tenant(c.t()))),
        400,
        "CRM_IMPORT_FILE_TYPE");
    expect(upload(c.t(), null, "customers", "/preview", new byte[0]), 400, "CRM_IMPORT_FILE_EMPTY");
    expect(
        upload(
            c.t(),
            null,
            "customers",
            "/preview",
            "Ad;Kod\r\nx;y\r\n".getBytes(StandardCharsets.UTF_8)),
        400,
        "CRM_IMPORT_HEADER");
    expect(
        upload(
            c.t(),
            null,
            "tariffs",
            "/preview",
            (BOM + TARIFF_HEADER + "\r\n").getBytes(StandardCharsets.UTF_8)),
        400,
        "CRM_IMPORT_EMPTY");
    expect(
        upload(
            c.t(),
            null,
            "customers",
            "/preview",
            (CUSTOMER_HEADER + "\r\n;;;;;;;;;;\r\n").getBytes(StandardCharsets.UTF_8)),
        400,
        "CRM_IMPORT_EMPTY");
    StringBuilder many = new StringBuilder(CUSTOMER_HEADER).append("\r\n");
    for (int i = 0; i <= 2000; i++) {
      many.append("Ünvan ").append(i).append(";;;;;;;;;;\r\n");
    }
    expect(
        upload(
            c.t(), null, "customers", "/preview", many.toString().getBytes(StandardCharsets.UTF_8)),
        400,
        "CRM_IMPORT_TOO_LARGE");
    expect(
        upload(c.t(), null, "customers", "/preview", new byte[5 * 1024 * 1024 + 1]),
        400,
        "CRM_IMPORT_FILE_TOO_LARGE");
    expect(
        upload(
            c.t(),
            null,
            "customers",
            "/preview",
            ("Unvan*\r\n" + FakeFileScannerConfig.THREAT_MARKER).getBytes(StandardCharsets.UTF_8)),
        422,
        "FILE_INFECTED");
    expect(
        upload(
            c.t(),
            null,
            "customers",
            "/preview",
            ("Unvan*\r\n" + FakeFileScannerConfig.OUTAGE_MARKER).getBytes(StandardCharsets.UTF_8)),
        503,
        "FILE_SCAN_UNAVAILABLE");
    expect(upload(c.t(), null, "faturalar", "/preview", new byte[1]), 404, "CRM_IMPORT_TYPE");
  }

  @Test
  void yetkisizKullaniciIceAktaramaz() throws Exception {
    Ctx c = ctx("auth");
    String viewer =
        userWithPermissions(c.t(), "CRM_GORUNTULE", "viewer", List.of("CRM_VIEW", "BRANCH_VIEW"));
    byte[] file = (BOM + CUSTOMER_HEADER + "\r\nX;;;;;;;;;;\r\n").getBytes(StandardCharsets.UTF_8);
    for (String type : List.of("customers", "tariffs")) {
      upload(c.t(), viewer, type, "/preview", file).andExpect(status().isForbidden());
      upload(c.t(), viewer, type, "/commit", file).andExpect(status().isForbidden());
      send(c.t(), viewer, get(IMPORT + "/" + type + "/template")).andExpect(status().isForbidden());
    }
    assertThat(customerTotal(c.t())).isZero();
  }

  @Test
  void sinirliKullaniciYalnizKendiIsYerineMusteriAcarVeDigerKartiGuncelleyemez() throws Exception {
    Ctx c = ctx("lim");
    String otherCode = "IY-B" + System.nanoTime() % 100000;
    String otherId =
        created(
            sendJson(
                c.t(),
                null,
                post("/api/v1/organization/branches"),
                Map.of("code", otherCode, "name", "Öteki")));
    String ownCode = "IY-A" + System.nanoTime() % 100000;
    String ownId =
        created(
            sendJson(
                c.t(),
                null,
                post("/api/v1/organization/branches"),
                Map.of("code", ownCode, "name", "Kendi")));
    Map<String, Object> foreign = new HashMap<>();
    foreign.put("code", "DIS-1");
    foreign.put("name", "Dış İş Yeri Müşterisi");
    foreign.put("type", "CUSTOMER");
    foreign.put("branchId", otherId);
    created(sendJson(c.t(), null, post("/api/v1/finance/accounts"), foreign));

    String limited = limitedCrmUser(c.t(), ownId);
    String file =
        BOM
            + CUSTOMER_HEADER
            + "\r\n"
            + "Kendi;L-1;;;;;;;;;"
            + ownCode
            + "\r\n"
            + "Başka;L-2;;;;;;;;;"
            + otherCode
            + "\r\n"
            + "İş Yerisiz;L-3;;;;;;;;;\r\n"
            + "Dışı Güncelle;DIS-1;;;;;;;;;\r\n";
    JsonNode result =
        body(
            upload(
                    c.t(),
                    limited,
                    "customers",
                    "/commit",
                    file.getBytes(StandardCharsets.UTF_8),
                    "true")
                .andExpect(status().isOk()));
    assertThat(result.get("created").asInt()).isEqualTo(1);
    assertThat(result.get("errors").asInt()).isEqualTo(3);
    assertThat(messages(result))
        .anyMatch(m -> m.contains("İş yeri kapsamınız dışında: " + otherCode))
        .anyMatch(m -> m.contains("İş yeri kodu boş"))
        .anyMatch(m -> m.contains("Kayıtlı cari iş yeri kapsamınız dışında"));
    assertThat(findCustomer(c.t(), "L-1").get("name").asText()).isEqualTo("Kendi");
    assertThat(findCustomer(c.t(), "DIS-1").get("name").asText())
        .isEqualTo("Dış İş Yeri Müşterisi");
  }

  @Test
  void personelCarisiMusteriKartiOlarakGuncellenmez() throws Exception {
    Ctx c = ctx("emp");
    Map<String, Object> employee = new HashMap<>();
    employee.put("code", "PER-1");
    employee.put("name", "Personel Cari");
    employee.put("type", "EMPLOYEE");
    created(sendJson(c.t(), null, post("/api/v1/finance/accounts"), employee));
    String file = BOM + CUSTOMER_HEADER + "\r\nDeğişsin;PER-1;;;;;;;;;\r\n";
    JsonNode result =
        body(
            upload(
                    c.t(),
                    null,
                    "customers",
                    "/preview",
                    file.getBytes(StandardCharsets.UTF_8),
                    "true")
                .andExpect(status().isOk()));
    assertThat(result.get("errors").asInt()).isEqualTo(1);
    assertThat(messages(result)).anyMatch(m -> m.contains("müşteri kartı olarak içe aktarılamaz"));
  }

  // --- yardımcılar

  private Ctx ctx(String prefix) throws Exception {
    String t = "cim-" + prefix;
    createTenant(t);
    JsonNode companies = body(send(t, null, get("/api/v1/organization/companies"))).get("content");
    return new Ctx(t, companies.get(0).get("code").asText());
  }

  private static String anotherVkn() {
    for (int n = 987654321; n < 987654400; n++) {
      for (int last = 0; last < 10; last++) {
        String vkn = n + Integer.toString(last);
        if (!vkn.equals(VKN_A) && TaxNumbers.isValidVkn(vkn)) {
          return vkn;
        }
      }
    }
    throw new IllegalStateException("geçerli VKN üretilemedi");
  }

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

  private String createCustomer(String t, String code, String name) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("name", name);
    body.put("type", "CUSTOMER");
    return created(sendJson(t, null, post("/api/v1/finance/accounts"), body));
  }

  private long customerTotal(String t) throws Exception {
    return body(send(t, null, get("/api/v1/crm/customers").param("size", "1")))
        .get("totalElements")
        .asLong();
  }

  private JsonNode findCustomer(String t, String codeOrName) throws Exception {
    for (JsonNode node :
        body(send(t, null, get("/api/v1/crm/customers").param("size", "200"))).get("content")) {
      if (codeOrName.equals(node.get("code").asText())
          || codeOrName.equals(node.get("name").asText())) {
        return node;
      }
    }
    throw new AssertionError(codeOrName + " bulunamadı");
  }

  private int tariffCount(String t) throws Exception {
    return body(send(t, null, get("/api/v1/crm/tariffs"))).size();
  }

  private static JsonNode tariffByCode(JsonNode tariffs, String code) {
    for (JsonNode node : tariffs) {
      if (code.equals(node.get("code").asText())) {
        return node;
      }
    }
    throw new AssertionError("Tarife yok: " + code);
  }

  private static JsonNode lineOf(JsonNode lines, String origin) {
    for (JsonNode node : lines) {
      if (origin.equals(node.get("origin").asText())) {
        return node;
      }
    }
    throw new AssertionError("Satır yok: " + origin);
  }

  private static List<String> messages(JsonNode result) {
    List<String> messages = new ArrayList<>();
    result.get("rows").forEach(row -> messages.add(row.path("message").asText("")));
    return messages;
  }

  private String userWithPermissions(
      String t, String roleCode, String local, List<String> permissions) throws Exception {
    String role =
        created(
            sendJson(
                t,
                null,
                post("/api/v1/identity/roles"),
                Map.of(
                    "code",
                    roleCode,
                    "name",
                    roleCode,
                    "priority",
                    5,
                    "landingPath",
                    "/crm",
                    "permissions",
                    permissions)));
    String email = local + "@" + t + ".test";
    sendJson(
            t,
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", local, "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }

  private String limitedCrmUser(String t, String branchId) throws Exception {
    String token =
        userWithPermissions(t, "SUBE_CRM", "sube", List.of("CRM_VIEW", "CRM_EDIT", "BRANCH_VIEW"));
    String userId = null;
    for (JsonNode user :
        body(send(t, null, get("/api/v1/identity/users").param("size", "100"))).get("content")) {
      if (("sube@" + t + ".test").equals(user.get("email").asText())) {
        userId = user.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branchId));
    scope.put("defaultBranchId", branchId);
    sendJson(t, null, put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
        .andExpect(status().isOk());
    return token;
  }

  private ResultActions upload(String t, String token, String type, String action, byte[] content)
      throws Exception {
    return upload(t, token, type, action, content, null);
  }

  private ResultActions upload(
      String t, String token, String type, String action, byte[] content, String updateExisting)
      throws Exception {
    MockHttpServletRequestBuilder request =
        multipart(IMPORT + "/" + type + action)
            .file(new MockMultipartFile("file", "icerik.csv", "text/csv", content));
    if (updateExisting != null) {
      request.param("updateExisting", updateExisting);
    }
    return send(t, token, request);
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
