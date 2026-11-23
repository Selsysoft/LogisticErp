package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/**
 * P7-B7 (8.1, 8.2, 8.3): demirbaş ve zimmet. Adetli kalemde eldeki adet etkin zimmetlerden türer;
 * kayıp/hurda stoktan düşer, iade geri getirir; seri numaralı kalem iki yere zimmetlenemez; zimmet
 * araç ve sürücü dökümünde görünür; kapanış belgesi olmayan kapanmış zimmet eksik sayılır; yetki ve
 * iş yeri kapsamı.
 */
class FleetAssetIT extends SettlementTestSupport {

  private static final String ASSETS = "/api/v1/fleet/assets";
  private static final String ASSIGNMENTS = "/api/v1/fleet/asset-assignments";

  @Test
  void adetliKalemZimmetKayipVeIadeStoguDogruTasir() throws Exception {
    World w = world("ast1");
    String vehicle = vehicle(w, "34AS01");
    String driver = driver(w, "AS1", w.a1());
    Map<String, Object> request = asset(w, "Reflektör", "Ekipman", null, 10);
    request.put("value", Map.of("amount", "150", "currency", "TRY"));
    request.put("code", "DMR-01");
    JsonNode created =
        body(sendJson(w.t(), null, post(ASSETS), request).andExpect(status().isCreated()));
    String asset = created.get("id").asText();
    assertThat(created.get("quantity").asInt()).isEqualTo(10);
    assertThat(created.get("availableQuantity").asInt()).isEqualTo(10);
    assertThat(created.get("companyId").asText()).isEqualTo(w.companyA());
    assertThat(created.get("status").asText()).isEqualTo("ACTIVE");

    // (1) 3 adet zimmet → eldeki 7.
    JsonNode three =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(ASSETS + "/" + asset + "/assignments"),
                    give(vehicle, driver, 3))
                .andExpect(status().isCreated()));
    assertThat(three.get("plate").asText()).isEqualTo("34AS01");
    assertThat(three.get("driverName").asText()).isEqualTo("Sürücü AS1");
    assertThat(three.get("status").asText()).isEqualTo("ACTIVE");
    JsonNode afterGive = getAsset(w, asset);
    assertThat(afterGive.get("assignedQuantity").asInt()).isEqualTo(3);
    assertThat(afterGive.get("availableQuantity").asInt()).isEqualTo(7);
    expect(
        sendJson(w.t(), null, post(ASSETS + "/" + asset + "/assignments"), give(vehicle, null, 8)),
        422,
        "ASSET_STOCK_INSUFFICIENT");

    // İade: eldeki 10'a döner, toplam stok değişmez.
    close(w, three.get("id").asText(), "RETURNED", "Sağlam teslim alındı")
        .andExpect(status().isOk());
    JsonNode afterReturn = getAsset(w, asset);
    assertThat(afterReturn.get("quantity").asInt()).isEqualTo(10);
    assertThat(afterReturn.get("availableQuantity").asInt()).isEqualTo(10);

    // Kayıp: 1 adet zimmet kaybolur → stok 9.
    String one =
        id(
            sendJson(
                w.t(), null, post(ASSETS + "/" + asset + "/assignments"), give(null, driver, 1)));
    JsonNode lost = body(close(w, one, "LOST", "Yolda düştü").andExpect(status().isOk()));
    assertThat(lost.get("status").asText()).isEqualTo("LOST");
    assertThat(lost.get("closedOn").asText()).isEqualTo(TODAY.toString());
    JsonNode afterLoss = getAsset(w, asset);
    assertThat(afterLoss.get("quantity").asInt()).isEqualTo(9);
    assertThat(afterLoss.get("availableQuantity").asInt()).isEqualTo(9);
    assertThat(audits(w, "ASSET_WRITTEN_OFF", "ASSET_ASSIGNMENT:" + one)).isEqualTo(1);
    expect(close(w, one, "RETURNED", null), 409, "ASSET_ASSIGNMENT_CLOSED");

    // Hurda: 2 adet daha düşer → 7; kayıt silinmez.
    String two =
        id(
            sendJson(
                w.t(), null, post(ASSETS + "/" + asset + "/assignments"), give(vehicle, null, 2)));
    close(w, two, "SCRAPPED", "Kırıldı").andExpect(status().isOk());
    assertThat(getAsset(w, asset).get("quantity").asInt()).isEqualTo(7);
    assertThat(
            count(
                w,
                "select count(*) from %s.fleet_asset_assignment where asset_id = ?::uuid",
                asset))
        .isEqualTo(3);

    // Liste süzgeçleri: kategori, şirket, durum, zimmetli mi.
    String other =
        id(sendJson(w.t(), null, post(ASSETS), asset(w, "Telsiz", "Elektronik", "TS-1", 1)));
    sendJson(w.t(), null, post(ASSETS + "/" + other + "/assignments"), give(null, driver, 1))
        .andExpect(status().isCreated());
    assertThat(names(list(w, ASSETS + "?category=Ekipman"))).containsExactly("Reflektör");
    assertThat(names(list(w, ASSETS + "?assigned=true"))).containsExactly("Telsiz");
    assertThat(names(list(w, ASSETS + "?assigned=false"))).containsExactly("Reflektör");
    assertThat(names(list(w, ASSETS + "?companyId=" + w.companyB()))).isEmpty();
    assertThat(names(list(w, ASSETS + "?search=tels"))).containsExactly("Telsiz");
    assertThat(names(list(w, ASSETS + "?status=PASSIVE"))).isEmpty();
    assertThat(
            body(send(w.t(), null, get(ASSETS + "/categories")).andExpect(status().isOk()))
                .toString())
        .contains("Ekipman", "Elektronik");

    // Zimmet listesi: araç, sürücü, durum süzgeçleri.
    assertThat(list(w, ASSIGNMENTS + "?vehicleId=" + vehicle).size()).isEqualTo(2);
    assertThat(list(w, ASSIGNMENTS + "?driverId=" + driver).size()).isEqualTo(3);
    assertThat(list(w, ASSIGNMENTS + "?status=LOST").size()).isEqualTo(1);
    assertThat(list(w, ASSIGNMENTS + "?status=ACTIVE&search=telsiz").size()).isEqualTo(1);
    assertThat(list(w, ASSIGNMENTS + "?assetId=" + asset).size()).isEqualTo(3);

    // Pasife alma: etkin zimmeti olan alınamaz; olmayan alınır, zimmet verilemez, denetim yazılır.
    expect(
        send(w.t(), null, post(ASSETS + "/" + other + "/deactivate")),
        422,
        "ASSET_HAS_ACTIVE_ASSIGNMENTS");
    JsonNode passive =
        body(
            send(w.t(), null, post(ASSETS + "/" + asset + "/deactivate"))
                .andExpect(status().isOk()));
    assertThat(passive.get("status").asText()).isEqualTo("PASSIVE");
    assertThat(audits(w, "ASSET_DEACTIVATED", "ASSET:" + asset)).isEqualTo(1);
    expect(
        sendJson(w.t(), null, post(ASSETS + "/" + asset + "/assignments"), give(vehicle, null, 1)),
        422,
        "ASSET_INACTIVE");
    assertThat(names(list(w, ASSETS + "?status=PASSIVE"))).containsExactly("Reflektör");
  }

  @Test
  void seriNumaraliKalemIkiYereZimmetlenemezGuncellemeKurallari() throws Exception {
    World w = world("ast2");
    String vehicle = vehicle(w, "34AS02");
    String driver = driver(w, "AS2", w.a1());
    String laptop =
        id(sendJson(w.t(), null, post(ASSETS), asset(w, "Dizüstü", "Elektronik", "SN-001", 1)));

    String first =
        id(
            sendJson(
                w.t(), null, post(ASSETS + "/" + laptop + "/assignments"), give(null, driver, 1)));
    // (2) seri numaralı kalem ikinci kez zimmetlenemez.
    expect(
        sendJson(w.t(), null, post(ASSETS + "/" + laptop + "/assignments"), give(vehicle, null, 1)),
        409,
        "ASSET_ALREADY_ASSIGNED");
    expect(
        sendJson(w.t(), null, post(ASSETS + "/" + laptop + "/assignments"), give(vehicle, null, 2)),
        422,
        "ASSET_SERIAL_QUANTITY");
    // Aynı seri no ikinci kartta olamaz; seri no + adet > 1 olamaz.
    expect(
        sendJson(w.t(), null, post(ASSETS), asset(w, "Kopya", "Elektronik", "sn-001", 1)),
        409,
        "ASSET_SERIAL_DUPLICATE");
    expect(
        sendJson(w.t(), null, post(ASSETS), asset(w, "Çoklu", "Elektronik", "SN-009", 3)),
        422,
        "ASSET_SERIAL_QUANTITY");

    // İadeden sonra yeniden zimmetlenebilir.
    close(w, first, "RETURNED", null).andExpect(status().isOk());
    sendJson(w.t(), null, post(ASSETS + "/" + laptop + "/assignments"), give(vehicle, null, 1))
        .andExpect(status().isCreated());

    // Güncelleme: adet etkin zimmetin altına inemez; zimmeti olan kartın iş yeri değişmez.
    String stock = id(sendJson(w.t(), null, post(ASSETS), asset(w, "Zincir", "Ekipman", null, 5)));
    sendJson(w.t(), null, post(ASSETS + "/" + stock + "/assignments"), give(vehicle, null, 4))
        .andExpect(status().isCreated());
    Map<String, Object> update = asset(w, "Kar zinciri", "Ekipman", null, 3);
    expect(
        sendJson(w.t(), null, put(ASSETS + "/" + stock), update),
        422,
        "ASSET_QUANTITY_BELOW_ASSIGNED");
    update.put("quantity", 6);
    update.put("endDate", TODAY.plusYears(2).toString());
    JsonNode updated =
        body(sendJson(w.t(), null, put(ASSETS + "/" + stock), update).andExpect(status().isOk()));
    assertThat(updated.get("name").asText()).isEqualTo("Kar zinciri");
    assertThat(updated.get("availableQuantity").asInt()).isEqualTo(2);
    update.put("branchId", w.a2());
    expect(sendJson(w.t(), null, put(ASSETS + "/" + stock), update), 422, "ASSET_BRANCH_LOCKED");

    // Doğrulama: hedefsiz zimmet, ACTIVE kapanış, eski tarihli kapanış, eksik ad.
    expect(
        sendJson(w.t(), null, post(ASSETS + "/" + stock + "/assignments"), give(null, null, 1)),
        400,
        "ASSET_TARGET_REQUIRED");
    String open =
        id(
            sendJson(
                w.t(), null, post(ASSETS + "/" + stock + "/assignments"), give(null, driver, 1)));
    expect(close(w, open, "ACTIVE", null), 400, "ASSET_CLOSURE_OUTCOME_INVALID");
    expect(
        sendJson(
            w.t(),
            null,
            post(ASSIGNMENTS + "/" + open + "/close"),
            Map.of("outcome", "RETURNED", "date", TODAY.minusDays(1).toString())),
        400,
        "ASSET_CLOSURE_DATE_INVALID");
    Map<String, Object> nameless = asset(w, "x", "Ekipman", null, 1);
    nameless.remove("name");
    sendJson(w.t(), null, post(ASSETS), nameless).andExpect(status().isBadRequest());
    expect(
        sendJson(
            w.t(),
            null,
            post(ASSETS + "/" + stock + "/assignments"),
            Map.of(
                "vehicleId",
                UUID.randomUUID().toString(),
                "quantity",
                1,
                "date",
                TODAY.toString())),
        404,
        "VEHICLE_NOT_FOUND");
    expect(
        sendJson(
            w.t(),
            null,
            post(ASSETS + "/" + stock + "/assignments"),
            Map.of("driverId", UUID.randomUUID().toString(), "date", TODAY.toString())),
        404,
        "DRIVER_NOT_FOUND");
    expect(send(w.t(), null, get(ASSETS + "/" + UUID.randomUUID())), 404, "ASSET_NOT_FOUND");
    expect(
        send(w.t(), null, get(ASSIGNMENTS + "/" + UUID.randomUUID())),
        404,
        "ASSET_ASSIGNMENT_NOT_FOUND");
  }

  @Test
  void zimmetDokumdeGorunurKapanisBelgesiYoksaEksikUyarisi() throws Exception {
    World w = world("ast3");
    String vehicle = vehicle(w, "34AS03");
    String driver = driver(w, "AS3", w.a1());
    String asset =
        id(sendJson(w.t(), null, post(ASSETS), asset(w, "Takograf kartı", "Ekipman", "TK-9", 1)));
    String assignment =
        id(
            sendJson(
                w.t(),
                null,
                post(ASSETS + "/" + asset + "/assignments"),
                give(vehicle, driver, 1)));

    // (3) Araç ve sürücü dökümü, araç ve sürücü başına zimmet listesi.
    JsonNode vehicleRows = ledger(w, "/api/v1/fleet/vehicles/" + vehicle + "/ledger");
    JsonNode row = ofType(vehicleRows, "ASSET_ASSIGNMENT");
    assertThat(row.get("id").asText()).isEqualTo(assignment);
    assertThat(row.get("description").asText()).contains("Takograf kartı");
    assertThat(row.get("reference").asText()).isEqualTo("TK-9");
    assertThat(row.get("status").asText()).isEqualTo("ACTIVE");
    assertThat(row.get("expense").asBoolean()).isFalse();
    assertThat(
            ofType(ledger(w, "/api/v1/fleet/drivers/" + driver + "/ledger"), "ASSET_ASSIGNMENT")
                .get("id")
                .asText())
        .isEqualTo(assignment);
    assertThat(
            body(send(w.t(), null, get("/api/v1/fleet/vehicles/" + vehicle + "/asset-assignments"))
                    .andExpect(status().isOk()))
                .size())
        .isEqualTo(1);
    assertThat(
            body(send(w.t(), null, get("/api/v1/fleet/drivers/" + driver + "/asset-assignments"))
                    .andExpect(status().isOk()))
                .get(0)
                .get("assetName")
                .asText())
        .isEqualTo("Takograf kartı");

    // (4) Kapanmış, belgesiz zimmet eksik; belge yüklenince tam.
    JsonNode active =
        body(send(w.t(), null, get(ASSIGNMENTS + "/" + assignment)).andExpect(status().isOk()));
    assertThat(active.get("missing").size()).isZero();
    JsonNode closed = body(close(w, assignment, "LOST", "Kayıp").andExpect(status().isOk()));
    assertThat(closed.get("missing").findValuesAsText("code"))
        .containsExactly("ASSET_CLOSURE_DOCUMENT_MISSING");
    JsonNode report =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/reports/completeness").param("subject", "ASSET_ASSIGNMENT"))
                .andExpect(status().isOk()));
    assertThat(report.toString()).contains(assignment, "ASSET_CLOSURE_DOCUMENT_MISSING");
    upload(w, null, assignment).andExpect(status().is2xxSuccessful());
    JsonNode documented =
        body(send(w.t(), null, get(ASSIGNMENTS + "/" + assignment)).andExpect(status().isOk()));
    assertThat(documented.get("missing").size()).isZero();
    assertThat(
            ofType(ledger(w, "/api/v1/fleet/vehicles/" + vehicle + "/ledger"), "ASSET_ASSIGNMENT")
                .get("status")
                .asText())
        .isEqualTo("LOST");
  }

  @Test
  void yetkiVeIsYeriKapsami() throws Exception {
    World w = world("ast4");
    String vehicle = vehicle(w, "34AS04");
    String asset =
        id(sendJson(w.t(), null, post(ASSETS), asset(w, "Yangın tüpü", "Ekipman", null, 4)));
    String assignment =
        id(
            sendJson(
                w.t(), null, post(ASSETS + "/" + asset + "/assignments"), give(vehicle, null, 1)));

    String warehouse = userWithRole(w, "depo", "WAREHOUSE");
    send(w.t(), warehouse, get(ASSETS)).andExpect(status().isForbidden());
    send(w.t(), warehouse, get(ASSETS + "/categories")).andExpect(status().isForbidden());
    send(w.t(), warehouse, get(ASSIGNMENTS)).andExpect(status().isForbidden());
    sendJson(w.t(), warehouse, post(ASSETS), asset(w, "x", "Ekipman", null, 1))
        .andExpect(status().isForbidden());
    sendJson(w.t(), warehouse, post(ASSETS + "/" + asset + "/assignments"), give(vehicle, null, 1))
        .andExpect(status().isForbidden());
    closeAs(w, warehouse, assignment, "RETURNED").andExpect(status().isForbidden());
    send(w.t(), warehouse, post(ASSETS + "/" + asset + "/deactivate"))
        .andExpect(status().isForbidden());
    send(w.t(), warehouse, get("/api/v1/fleet/vehicles/" + vehicle + "/asset-assignments"))
        .andExpect(status().isForbidden());

    String limited = limitedUser(w, "filo", "FLEET_MANAGER", List.of(w.a2()));
    expect(send(w.t(), limited, get(ASSETS + "/" + asset)), 403, "BRANCH_OUT_OF_SCOPE");
    expect(send(w.t(), limited, get(ASSIGNMENTS + "/" + assignment)), 403, "BRANCH_OUT_OF_SCOPE");
    assertThat(list(w, limited, ASSETS).size()).isZero();
    assertThat(list(w, limited, ASSIGNMENTS).size()).isZero();
    expect(
        sendJson(w.t(), limited, post(ASSETS), asset(w, "Yabancı", "Ekipman", null, 1)),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(
            w.t(), limited, post(ASSETS + "/" + asset + "/assignments"), give(vehicle, null, 1)),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(closeAs(w, limited, assignment, "RETURNED"), 403, "BRANCH_OUT_OF_SCOPE");
    expect(upload(w, limited, assignment), 403, "BRANCH_OUT_OF_SCOPE");
    assertThat(
            body(send(
                        w.t(),
                        limited,
                        get("/api/v1/fleet/vehicles/" + vehicle + "/asset-assignments"))
                    .andExpect(status().isOk()))
                .size())
        .isZero();

    Map<String, Object> own = asset(w, "Kendi", "Ekipman", null, 2);
    own.put("branchId", w.a2());
    String mine = id(sendJson(w.t(), limited, post(ASSETS), own));
    assertThat(names(list(w, limited, ASSETS))).containsExactly("Kendi");
    sendJson(w.t(), limited, post(ASSETS + "/" + mine + "/assignments"), give(vehicle, null, 1))
        .andExpect(status().isCreated());
    assertThat(list(w, limited, ASSIGNMENTS).size()).isEqualTo(1);
  }

  // --- yardımcılar

  private static Map<String, Object> asset(
      World w, String name, String category, String serialNo, int quantity) {
    Map<String, Object> body = new HashMap<>();
    body.put("name", name);
    body.put("category", category);
    body.put("quantity", quantity);
    body.put("branchId", w.a1());
    if (serialNo != null) {
      body.put("serialNo", serialNo);
    }
    return body;
  }

  private static Map<String, Object> give(String vehicle, String driver, int quantity) {
    Map<String, Object> body = new HashMap<>();
    if (vehicle != null) {
      body.put("vehicleId", vehicle);
    }
    if (driver != null) {
      body.put("driverId", driver);
    }
    body.put("quantity", quantity);
    body.put("date", TODAY.toString());
    return body;
  }

  private org.springframework.test.web.servlet.ResultActions close(
      World w, String assignment, String outcome, String note) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("outcome", outcome);
    body.put("date", TODAY.toString());
    if (note != null) {
      body.put("note", note);
    }
    return sendJson(w.t(), null, post(ASSIGNMENTS + "/" + assignment + "/close"), body);
  }

  private org.springframework.test.web.servlet.ResultActions closeAs(
      World w, String token, String assignment, String outcome) throws Exception {
    return sendJson(
        w.t(),
        token,
        post(ASSIGNMENTS + "/" + assignment + "/close"),
        Map.of("outcome", outcome, "date", TODAY.toString()));
  }

  private org.springframework.test.web.servlet.ResultActions upload(
      World w, String token, String assignment) throws Exception {
    return send(
        w.t(),
        token,
        multipart("/api/v1/files")
            .file(
                new MockMultipartFile(
                    "file",
                    "kayip-tutanagi.pdf",
                    "application/pdf",
                    "%PDF-1.4 tutanak".getBytes(StandardCharsets.UTF_8)))
            .param("ownerType", "ASSET_ASSIGNMENT")
            .param("ownerId", assignment));
  }

  private JsonNode getAsset(World w, String asset) throws Exception {
    return body(send(w.t(), null, get(ASSETS + "/" + asset)).andExpect(status().isOk()));
  }

  private JsonNode list(World w, String url) throws Exception {
    return list(w, null, url);
  }

  private JsonNode list(World w, String token, String url) throws Exception {
    return body(send(w.t(), token, get(url)).andExpect(status().isOk())).get("content");
  }

  private JsonNode ledger(World w, String url) throws Exception {
    return body(send(w.t(), null, get(url)).andExpect(status().isOk())).get("content");
  }

  private static List<String> names(JsonNode rows) {
    return StreamSupport.stream(rows.spliterator(), false)
        .map(r -> r.get("name").asText())
        .toList();
  }

  private static JsonNode ofType(JsonNode rows, String type) {
    for (JsonNode row : rows) {
      if (type.equals(row.get("type").asText())) {
        return row;
      }
    }
    throw new AssertionError("satır yok: " + type);
  }

  private String driver(World w, String code, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", "Sürücü " + code);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return id(sendJson(w.t(), null, post("/api/v1/fleet/drivers"), body));
  }
}
