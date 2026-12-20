package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.files.FakeFileScannerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** Zimmet teslim onayı ve şoför talepleri (sofor.md §14, SFR-F07-001…004). */
@Import(FakeFileScannerConfig.class)
class AssetRequestIT extends DriverAdvanceSupport {

  private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
  private static final LocalDate TODAY = tenantToday();

  @Test
  void receiveNeedsFileLossIsQuotedShownToDriverThenApprovedThroughClosure() throws Exception {
    World w = world("asreq1");
    Drv a = linkedDriver(w, "A1");
    Drv b = linkedDriver(w, "B1");
    String assignment = assign(w, a.id(), "Telsiz");

    // Teslim aldım: dosyasız kayıt yok; başka şoför göremez; tekrar çağrı ilk kaydı döner.
    as(w.t(), a.token(), multipart(receive(assignment)), null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("FILE_REQUIRED"));
    as(w.t(), b.token(), multipart(receive(assignment)).file(photo()), null)
        .andExpect(status().isNotFound());
    JsonNode received =
        body(
            as(w.t(), a.token(), multipart(receive(assignment)).file(photo()), null)
                .andExpect(status().isOk()));
    assertThat(received.get("fileId").isNull()).isFalse();
    JsonNode again = body(as(w.t(), a.token(), multipart(receive(assignment)).file(photo()), null));
    assertThat(again.get("fileId").asText()).isEqualTo(received.get("fileId").asText());
    JsonNode mine = body(as(w.t(), a.token(), get("/api/v1/driver/assets"), null));
    assertThat(mine.get(0).get("receivedAt").isNull()).isFalse();

    // Talep: aynı clientId ikinci kayıt açmaz; zimmet başına tek açık talep.
    UUID key = UUID.randomUUID();
    String request =
        id(as(w.t(), a.token(), request(assignment, key, "LOSS").param("note", "Kayboldu"), null));
    JsonNode same = body(as(w.t(), a.token(), request(assignment, key, "LOSS"), null));
    assertThat(same.get("id").asText()).isEqualTo(request);
    as(w.t(), a.token(), request(assignment, UUID.randomUUID(), "DAMAGE"), null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ASSET_REQUEST_OPEN"));
    // Talep zimmeti değiştirmez.
    assertThat(
            body(as(w.t(), a.token(), get("/api/v1/driver/assets"), null))
                .get(0)
                .get("status")
                .asText())
        .isEqualTo("ACTIVE");

    // Ofis kuyruğu; yetkisiz karar 403.
    JsonNode queue = body(owner(w.t(), get("/api/v1/fleet/asset-requests"), null));
    assertThat(queue.findValuesAsText("id")).contains(request);
    String viewer = userWith(w.t(), "izleyici", Set.of("FLEET_VIEW"));
    as(w.t(), viewer, post(decide(request, "reject")), Map.of("note", "x"))
        .andExpect(status().isForbidden());

    // Kesinti teklifi şoföre görünür, sohbete ve bildirime düşer.
    owner(
            w.t(),
            post(decide(request, "quote")),
            Map.of("deduction", money("750"), "chargeDriver", true))
        .andExpect(status().isOk());
    JsonNode driverView =
        body(as(w.t(), a.token(), get("/api/v1/driver/asset-requests"), null)).get(0);
    assertThat(driverView.get("status").asText()).isEqualTo("QUOTED");
    assertThat(new BigDecimal(driverView.get("deduction").get("amount").asText()))
        .isEqualByComparingTo("750");
    JsonNode chat =
        body(
            as(
                w.t(),
                a.token(),
                get("/api/v1/driver/messages")
                    .param("contextType", "ASSET_REQUEST")
                    .param("contextId", request),
                null));
    assertThat(chat).hasSize(2);
    JsonNode inbox = body(as(w.t(), a.token(), get("/api/v1/notifications/inbox"), null));
    assertThat(inbox.get("content").get(0).get("kind").asText()).isEqualTo("ASSET_DECISION");

    // Onay mevcut kapanışı çalıştırır: zimmet kayıp, kesinti şoför carisinde.
    Map<String, Object> approve = new HashMap<>();
    approve.put("outcome", "LOST");
    approve.put("date", TODAY.toString());
    owner(w.t(), post(decide(request, "approve")), approve).andExpect(status().isOk());
    JsonNode closed = body(as(w.t(), a.token(), get("/api/v1/driver/assets"), null)).get(0);
    assertThat(closed.get("status").asText()).isEqualTo("LOST");
    JsonNode office =
        body(owner(w.t(), get("/api/v1/fleet/asset-assignments/" + assignment), null));
    assertThat(new BigDecimal(office.get("deduction").get("amount").asText()))
        .isEqualByComparingTo("750");
    owner(w.t(), post(decide(request, "reject")), Map.of("note", "geç"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ASSET_REQUEST_DECIDED"));
  }

  @Test
  void returnCannotCarryDeductionAndRejectedRequestLeavesAssignmentOpen() throws Exception {
    World w = world("asreq2");
    Drv a = linkedDriver(w, "A1");
    String assignment = assign(w, a.id(), "Zincir");
    String request =
        id(as(w.t(), a.token(), request(assignment, UUID.randomUUID(), "RETURN"), null));

    owner(w.t(), post(decide(request, "quote")), Map.of("deduction", money("10")))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("ASSET_DEDUCTION_OUTCOME_INVALID"));
    owner(w.t(), post(decide(request, "reject")), Map.of("note", "Önce depoya getirin"))
        .andExpect(status().isOk());
    JsonNode mine = body(as(w.t(), a.token(), get("/api/v1/driver/asset-requests"), null)).get(0);
    assertThat(mine.get("status").asText()).isEqualTo("REJECTED");
    assertThat(mine.get("decisionNote").asText()).isEqualTo("Önce depoya getirin");
    assertThat(
            body(as(w.t(), a.token(), get("/api/v1/driver/assets"), null))
                .get(0)
                .get("status")
                .asText())
        .isEqualTo("ACTIVE");
    // Reddedilen talepten sonra yenisi açılabilir.
    as(w.t(), a.token(), request(assignment, UUID.randomUUID(), "RETURN"), null)
        .andExpect(status().isCreated());
  }

  private String assign(World w, String driverId, String name) throws Exception {
    String asset =
        id(
            owner(
                w.t(),
                post("/api/v1/fleet/assets"),
                Map.of(
                    "name", name, "category", "Ekipman", "quantity", 2, "branchId", w.branch())));
    Map<String, Object> give = new HashMap<>();
    give.put("driverId", driverId);
    give.put("quantity", 1);
    give.put("date", TODAY.toString());
    return id(owner(w.t(), post("/api/v1/fleet/assets/" + asset + "/assignments"), give));
  }

  private static String receive(String assignment) {
    return "/api/v1/driver/assets/" + assignment + "/receive";
  }

  private static MockMultipartHttpServletRequestBuilder request(
      String assignment, UUID clientId, String kind) {
    return (MockMultipartHttpServletRequestBuilder)
        multipart("/api/v1/driver/assets/" + assignment + "/requests")
            .param("clientId", clientId.toString())
            .param("kind", kind);
  }

  private static String decide(String request, String action) {
    return "/api/v1/fleet/asset-requests/" + request + "/" + action;
  }

  private static MockMultipartFile photo() {
    return new MockMultipartFile("file", "teslim.jpg", "image/jpeg", JPEG);
  }
}
