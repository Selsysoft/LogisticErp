package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.files.FakeFileScannerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** Evraklarım (sofor.md §17, SFR-F08-001…003, 005). */
@Import(FakeFileScannerConfig.class)
class DocumentSubmissionIT extends DriverAdvanceSupport {

  private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1', '.', '4'};
  private static final LocalDate TODAY = tenantToday();

  @Test
  void driverSubmitsLicenseOfficeRejectsThenApprovesNewVersionKeepsOld() throws Exception {
    World w = world("evrak1");
    Drv a = driverWithoutComplianceDocs(w, "A1");
    Drv b = linkedDriver(w, "B1");

    JsonNode before = body(as(w.t(), a.token(), get("/api/v1/driver/documents"), null));
    JsonNode license = row(before, "LICENSE");
    assertThat(license.get("state").asText()).isEqualTo("MISSING");

    // Dosyasız başvuru yok.
    as(w.t(), a.token(), submit(UUID.randomUUID(), "LICENSE"), null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("FILE_REQUIRED"));
    UUID key = UUID.randomUUID();
    String first = id(as(w.t(), a.token(), submit(key, "LICENSE").file(pdf()), null));
    // Aynı anahtar aynı kayıt; aynı türde ikinci açık başvuru 409.
    assertThat(
            body(as(w.t(), a.token(), submit(key, "LICENSE").file(pdf()), null)).get("id").asText())
        .isEqualTo(first);
    as(w.t(), a.token(), submit(UUID.randomUUID(), "LICENSE").file(pdf()), null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DOCUMENT_SUBMISSION_OPEN"));

    // Kuyruk; salt görüntüleyen karar veremez; ret gerekçe ister.
    JsonNode queue = body(owner(w.t(), get("/api/v1/fleet/document-submissions"), null));
    assertThat(queue.findValuesAsText("id")).contains(first);
    String viewer = userWith(w.t(), "izleyici", Set.of("FLEET_VIEW"));
    as(w.t(), viewer, post(decide(first, "approve")), Map.of()).andExpect(status().isForbidden());
    owner(w.t(), post(decide(first, "reject")), Map.of("note", ""))
        .andExpect(status().isBadRequest());
    owner(w.t(), post(decide(first, "reject")), Map.of("note", "Arka yüz yok"))
        .andExpect(status().isOk());
    JsonNode rejected =
        row(body(as(w.t(), a.token(), get("/api/v1/driver/documents"), null)), "LICENSE");
    assertThat(rejected.get("latest").get("status").asText()).isEqualTo("REJECTED");
    assertThat(rejected.get("latest").get("decisionNote").asText()).isEqualTo("Arka yüz yok");

    // Yeniden başvuru ve onay: uygunluk belgesine yeni kayıt.
    String second =
        id(as(w.t(), a.token(), submit(UUID.randomUUID(), "LICENSE").file(pdf()), null));
    owner(w.t(), post(decide(second, "approve")), Map.of()).andExpect(status().isOk());
    JsonNode after =
        row(body(as(w.t(), a.token(), get("/api/v1/driver/documents"), null)), "LICENSE");
    assertThat(after.get("state").asText()).isEqualTo("VALID");
    assertThat(after.get("number").asText()).isEqualTo("E-123");
    assertThat(after.get("latest").get("status").asText()).isEqualTo("APPROVED");
    owner(w.t(), post(decide(second, "reject")), Map.of("note", "geç"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DOCUMENT_SUBMISSION_DECIDED"));

    // Şoför kendi dosyasını açar; başka şoför açamaz.
    String fileId = after.get("latest").get("fileIds").get(0).asText();
    String url = "/api/v1/driver/documents/submissions/" + second + "/files/" + fileId;
    as(w.t(), a.token(), get(url), null).andExpect(status().isOk());
    as(w.t(), b.token(), get(url), null).andExpect(status().isNotFound());
    // Sohbete bağlamlı satırlar düşer.
    JsonNode chat =
        body(
            as(
                w.t(),
                a.token(),
                get("/api/v1/driver/messages")
                    .param("contextType", "DRIVER_DOCUMENT")
                    .param("contextId", second),
                null));
    assertThat(chat).hasSize(2);
    // Eksik tarihli başvuru onay sırasında düzenlenerek onaylanabilir.
    String third =
        id(
            as(
                w.t(),
                a.token(),
                multipart("/api/v1/driver/documents/submissions")
                    .file(pdf())
                    .param("clientId", UUID.randomUUID().toString())
                    .param("complianceType", "SRC")
                    .param("issuedOn", TODAY.toString()),
                null));
    owner(
            w.t(),
            post(decide(third, "approve")),
            Map.of(
                "number", "SRC-42",
                "expiresOn", TODAY.plusYears(3).toString(),
                "note", "Tarih tamamlandı"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.number").value("SRC-42"))
        .andExpect(jsonPath("$.expiresOn").value(TODAY.plusYears(3).toString()))
        .andExpect(jsonPath("$.hasExpiry").value(true));
  }

  private Drv driverWithoutComplianceDocs(World w, String code) throws Exception {
    String driverId =
        id(
            owner(
                w.t(),
                post("/api/v1/fleet/drivers"),
                Map.of(
                    "code",
                    code,
                    "fullName",
                    "Sürücü " + code,
                    "status",
                    "ACTIVE",
                    "branchId",
                    w.branch())));
    String accountId =
        body(mvc.perform(get("/api/v1/fleet/drivers/" + driverId).with(asOwner(w.t()))))
            .get("accountId")
            .asText();
    String email = code.toLowerCase(java.util.Locale.ROOT) + "@" + w.t() + ".test";
    invite(w.t(), email, "Sürücü " + code, roleId(w.t(), "DRIVER"));
    String token = acceptInviteAndLogin(w.t(), email);
    owner(
            w.t(),
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                "/api/v1/fleet/drivers/" + driverId + "/user"),
            Map.of("email", email))
        .andExpect(status().isOk());
    return new Drv(driverId, accountId, token);
  }

  private MockMultipartHttpServletRequestBuilder submit(UUID clientId, String complianceType) {
    return (MockMultipartHttpServletRequestBuilder)
        multipart("/api/v1/driver/documents/submissions")
            .param("clientId", clientId.toString())
            .param("complianceType", complianceType)
            .param("number", "E-123")
            .param("issuedOn", TODAY.minusYears(1).toString())
            .param("expiresOn", TODAY.plusYears(5).toString());
  }

  private static MockMultipartFile pdf() {
    return new MockMultipartFile("file", "ehliyet.pdf", "application/pdf", PDF);
  }

  private static String decide(String id, String action) {
    return "/api/v1/fleet/document-submissions/" + id + "/" + action;
  }

  private static JsonNode row(JsonNode rows, String code) {
    for (JsonNode row : rows) {
      if (code.equals(row.get("code").asText())) {
        return row;
      }
    }
    throw new AssertionError("satır yok: " + code);
  }
}
