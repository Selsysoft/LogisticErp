package org.ece.blackrose.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.junit.jupiter.api.Test;

/**
 * P4b-B1: denetim günlüğü sunucu süzgeci (tür çoklu, kullanıcı, tarih aralığı, arama) ve süzgeç
 * adetleri. Süzgeçsiz çağrı eskisi gibi yeniden eskiye sayfa döner.
 */
class AuditLogFilterIT extends SettlementTestSupport {

  private static final String AUDIT = "/api/v1/identity/audit-logs";

  @Test
  void turTarihVeAramaIleDogruSayfaDoner() throws Exception {
    World w = world("alf1");
    insertLog(w, "ROLE_CREATED", "ayse@alf.test", "ROLE:1", "rol kirmizi", "2020-03-01T10:00:00Z");
    insertLog(w, "ROLE_CREATED", "ali@alf.test", "ROLE:2", "rol mavi", "2020-03-05T10:00:00Z");
    insertLog(w, "ROLE_UPDATED", "ayse@alf.test", "ROLE:1", "rol kirmizi", "2020-03-06T10:00:00Z");
    insertLog(w, "ROLE_DELETED", "ayse@alf.test", "ROLE:3", "rol yesil", "2020-04-10T10:00:00Z");

    // Tür (çoklu) + tarih aralığı: Mart'taki üç ROLE_CREATED/ROLE_UPDATED, yeniden eskiye.
    JsonNode page =
        body(
            send(
                    w.t(),
                    null,
                    get(AUDIT)
                        .param("eventType", "ROLE_CREATED", "ROLE_UPDATED", "ROLE_DELETED")
                        .param("from", "2020-03-01")
                        .param("to", "2020-03-31")
                        .param("size", "2"))
                .andExpect(status().isOk()));
    assertThat(page.get("totalElements").asLong()).isEqualTo(3);
    assertThat(texts(page.get("content"), "details")).containsExactly("rol kirmizi", "rol mavi");
    assertThat(page.get("content").get(0).get("eventType").asText()).isEqualTo("ROLE_UPDATED");

    // Arama (büyük/küçük harf duyarsız) + kullanıcı.
    JsonNode searched =
        body(
            send(
                    w.t(),
                    null,
                    get(AUDIT)
                        .param("search", "KIRMIZI")
                        .param("actor", "ayse@alf.test")
                        .param("from", "2020-01-01")
                        .param("to", "2020-12-31"))
                .andExpect(status().isOk()));
    assertThat(searched.get("totalElements").asLong()).isEqualTo(2);
    assertThat(texts(searched.get("content"), "eventType"))
        .containsExactly("ROLE_UPDATED", "ROLE_CREATED");

    // Süzgeç adetleri: tür kendi süzgeci hariç (kaskad), tarih aralığıyla.
    JsonNode facets =
        body(
            send(
                    w.t(),
                    null,
                    get(AUDIT + "/facets")
                        .param("eventType", "ROLE_CREATED")
                        .param("from", "2020-01-01")
                        .param("to", "2020-12-31"))
                .andExpect(status().isOk()));
    JsonNode types = facet(facets, "eventType");
    assertThat(countOf(types, "ROLE_CREATED")).isEqualTo(2);
    assertThat(countOf(types, "ROLE_UPDATED")).isEqualTo(1);
    assertThat(countOf(types, "ROLE_DELETED")).isEqualTo(1);
    JsonNode actors = facet(facets, "actor");
    assertThat(countOf(actors, "ayse@alf.test")).isEqualTo(1);
    assertThat(countOf(actors, "ali@alf.test")).isEqualTo(1);

    // Süzgeçsiz çağrı: eski davranış, en yeni kayıt başta (dünya kurulum olayları).
    JsonNode all = body(send(w.t(), null, get(AUDIT).param("size", "50")));
    assertThat(all.get("totalElements").asLong()).isGreaterThan(4);
    assertThat(all.get("content").get(0).get("createdAt").asText()).doesNotStartWith("2020");
  }

  @Test
  void yetkisizKullanici403BilinmeyenSuzgec400() throws Exception {
    World w = world("alf2");
    String operations = userWithRole(w, "ops", "OPERATIONS");
    send(w.t(), operations, get(AUDIT)).andExpect(status().isForbidden());
    send(w.t(), operations, get(AUDIT + "/facets")).andExpect(status().isForbidden());
    expect(send(w.t(), null, get(AUDIT + "/facets").param("facet", "nope")), 400, "FACET_INVALID");
  }

  private void insertLog(
      World w, String type, String actor, String target, String details, String at) {
    update(
        w,
        "insert into %s.audit_log (id, event_type, actor_email, target, details, created_at)"
            + " values (?, ?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        type,
        actor,
        target,
        details,
        Timestamp.from(Instant.parse(at)));
  }

  private static List<String> texts(JsonNode array, String field) {
    List<String> result = new ArrayList<>();
    array.forEach(node -> result.add(node.get(field).asText()));
    return result;
  }

  private static JsonNode facet(JsonNode facets, String field) {
    for (JsonNode facet : facets) {
      if (field.equals(facet.get("field").asText())) {
        return facet.get("values");
      }
    }
    throw new AssertionError("Süzgeç yok: " + field);
  }

  private static long countOf(JsonNode values, String value) {
    for (JsonNode node : values) {
      if (value.equals(node.get("value").asText())) {
        return node.get("count").asLong();
      }
    }
    return 0;
  }
}
