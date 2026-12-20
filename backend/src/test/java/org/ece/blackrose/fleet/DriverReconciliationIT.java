package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Ayrılışta cari mutabakat (sofor.md §13, SFR-F11; A-3). */
class DriverReconciliationIT extends DriverAdvanceSupport {

  private static final String MINE = "/api/v1/driver/reconciliation";

  @Test
  void officeRequestsDriverDisputesOfficeRequestsAgainDriverAgrees() throws Exception {
    World w = world("mutabakat1");
    Drv a = linkedDriver(w, "A1");
    Drv b = linkedDriver(w, "B1");
    String request = "/api/v1/fleet/drivers/" + a.id() + "/reconciliation";

    // İstenmeden durum boş; yanıt verilemez.
    assertThat(body(as(w.t(), a.token(), get(MINE), null)).get("state").isNull()).isTrue();
    as(w.t(), a.token(), post(MINE), answer(UUID.randomUUID(), "AGREED", null))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("RECONCILIATION_NOT_OPEN"));

    // Salt görüntüleyen isteyemez; açık istek varken ikinci istek 409.
    String viewer = userWith(w.t(), "izleyici", Set.of("FLEET_VIEW"));
    as(w.t(), viewer, post(request), Map.of()).andExpect(status().isForbidden());
    owner(w.t(), post(request), Map.of("note", "Son gün")).andExpect(status().isOk());
    owner(w.t(), post(request), Map.of())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("RECONCILIATION_OPEN"));

    // Başka şoför istenmemiş durumunu görür; isteği yanıtlayamaz.
    assertThat(body(as(w.t(), b.token(), get(MINE), null)).get("state").isNull()).isTrue();

    // İtiraz gerekçe ister; aynı anahtar ikinci kayıt açmaz.
    as(w.t(), a.token(), post(MINE), answer(UUID.randomUUID(), "DISPUTED", " "))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("RECONCILIATION_REASON"));
    UUID key = UUID.randomUUID();
    as(w.t(), a.token(), post(MINE), answer(key, "DISPUTED", "Avans iade edildi"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.state").value("DISPUTED"));
    as(w.t(), a.token(), post(MINE), answer(key, "DISPUTED", "Avans iade edildi"))
        .andExpect(status().isOk());
    JsonNode queue = body(owner(w.t(), get("/api/v1/fleet/reconciliations"), null));
    assertThat(queue.findValuesAsText("note")).contains("Avans iade edildi");

    // Ofis yeniden ister, şoför mutabık; kuyruk boşalır, olaylar silinmez.
    owner(w.t(), post(request), Map.of()).andExpect(status().isOk());
    as(w.t(), a.token(), post(MINE), answer(UUID.randomUUID(), "AGREED", null))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.state").value("AGREED"));
    assertThat(body(owner(w.t(), get("/api/v1/fleet/reconciliations"), null))).isEmpty();
    JsonNode view = body(owner(w.t(), get(request), null));
    assertThat(view.get("events").findValuesAsText("kind"))
        .containsExactly("REQUESTED", "DISPUTED", "REQUESTED", "AGREED");
  }

  private static Map<String, Object> answer(UUID clientId, String decision, String note) {
    return note == null
        ? Map.of("clientId", clientId, "decision", decision)
        : Map.of("clientId", clientId, "decision", decision, "note", note);
  }
}
