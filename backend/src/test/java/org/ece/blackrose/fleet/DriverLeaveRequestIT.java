package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * P4b-B2b izin talebi: sürücü talebi (çift gönderim anahtarı, çakışma), ofis kaydı (telefon/ofis),
 * onay/ret, sürücü kilidi, LIMITED iş yeri kapsamı, facet'li liste, türetilen {@code
 * activity=ON_LEAVE}, {@code pendingLeaveRequests} ve etap atamasında {@code DRIVER_ON_LEAVE}
 * uyarısı.
 */
class DriverLeaveRequestIT extends DriverAdvanceSupport {

  private static final String DRIVER = "/api/v1/driver";
  private static final String FLEET = "/api/v1/fleet";
  private static final Set<String> FLEET_EDITOR = Set.of("FLEET_VIEW", "FLEET_EDIT");

  @Test
  void driverRequestIsApprovedAndDriverAppearsOnLeave() throws Exception {
    World w = world("leave-flow");
    Drv d = linkedDriver(w, "S1");
    Drv other = linkedDriver(w, "S2");
    String fleet = userWith(w.t(), "filo", FLEET_EDITOR);

    String clientId = UUID.randomUUID().toString();
    Map<String, Object> body = leave("PAID", TODAY, TODAY.plusDays(2));
    body.put("reason", "Aile ziyareti");
    body.put("clientId", clientId);
    body.put("channel", "PHONE");
    JsonNode created =
        body(
            as(w.t(), d.token(), post(DRIVER + "/leave-requests"), body)
                .andExpect(status().isCreated()));
    String id = created.get("id").asText();
    assertThat(created.get("status").asText()).isEqualTo("SUBMITTED");
    assertThat(created.get("channel").asText()).isEqualTo("DRIVER_WEB");
    assertThat(created.get("leaveType").asText()).isEqualTo("PAID");
    assertThat(created.get("days").asInt()).isEqualTo(3);

    // Aynı anahtar ilk talebi döner; başka sürücünün anahtarı 409.
    JsonNode again =
        body(
            as(w.t(), d.token(), post(DRIVER + "/leave-requests"), body)
                .andExpect(status().isCreated()));
    assertThat(again.get("id").asText()).isEqualTo(id);
    as(w.t(), other.token(), post(DRIVER + "/leave-requests"), body)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CLIENT_ID_CONFLICT"));

    // Çakışan ikinci talep 409; ters tarih 400.
    as(
            w.t(),
            d.token(),
            post(DRIVER + "/leave-requests"),
            leave("UNPAID", TODAY.plusDays(2), TODAY.plusDays(4)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("LEAVE_OVERLAP"));
    as(
            w.t(),
            d.token(),
            post(DRIVER + "/leave-requests"),
            leave("UNPAID", TODAY.plusDays(9), TODAY.plusDays(8)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("LEAVE_DATES_INVALID"));

    // Sürücü yalnız kendi taleplerini görür; başkasının talebini iptal edemez (404).
    assertThat(body(as(w.t(), d.token(), get(DRIVER + "/leave-requests"), null))).hasSize(1);
    assertThat(body(as(w.t(), other.token(), get(DRIVER + "/leave-requests"), null))).isEmpty();
    as(w.t(), other.token(), post(DRIVER + "/leave-requests/" + id + "/cancel"), null)
        .andExpect(status().isNotFound());

    // Liste: bekleyen izin talebi sayısı; henüz izinde değil.
    JsonNode row = driverRow(w, "S1");
    assertThat(row.get("pendingLeaveRequests").asInt()).isEqualTo(1);
    assertThat(row.get("activity").asText()).isEqualTo("AVAILABLE");

    // Ofis listesi + facet.
    JsonNode list =
        body(
            as(w.t(), fleet, get(FLEET + "/leave-requests").param("status", "SUBMITTED"), null)
                .andExpect(status().isOk()));
    assertThat(list.get("totalElements").asInt()).isEqualTo(1);
    JsonNode first = list.get("content").get(0);
    assertThat(first.get("driverName").asText()).isEqualTo("Sürücü S1");
    assertThat(first.get("branchName").asText()).isNotBlank();
    JsonNode facets =
        body(
            as(w.t(), fleet, get(FLEET + "/leave-requests/facets").param("facet", "status"), null)
                .andExpect(status().isOk()));
    assertThat(facets.get(0).get("field").asText()).isEqualTo("status");
    assertThat(facets.get(0).get("values").get(0).get("value").asText()).isEqualTo("SUBMITTED");
    assertThat(facets.get(0).get("values").get(0).get("count").asInt()).isEqualTo(1);
    as(w.t(), fleet, get(FLEET + "/leave-requests/facets").param("facet", "nope"), null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("FACET_INVALID"));
    as(w.t(), fleet, get(FLEET + "/leave-requests").param("sort", "secret,asc"), null)
        .andExpect(status().isBadRequest());
    JsonNode all = body(owner(w.t(), get(FLEET + "/leave-requests/facets"), null));
    List<String> fields = new ArrayList<>();
    all.forEach(f -> fields.add(f.get("field").asText()));
    assertThat(fields).containsExactlyInAnyOrder("status", "driver", "branch", "type");

    // Onay → bugün izinde; bekleyen sayısı düşer.
    JsonNode approved =
        body(
            as(w.t(), fleet, post(FLEET + "/leave-requests/" + id + "/approve"), null)
                .andExpect(status().isOk()));
    assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
    assertThat(approved.get("decidedByName").asText()).isEqualTo("Kullanıcı filo");
    row = driverRow(w, "S1");
    assertThat(row.get("activity").asText()).isEqualTo("ON_LEAVE");
    assertThat(row.get("pendingLeaveRequests").asInt()).isZero();
    JsonNode single = body(owner(w.t(), get(FLEET + "/drivers/" + d.id()), null));
    assertThat(single.get("activity").asText()).isEqualTo("ON_LEAVE");

    // Başlamış onaylı izin sürücüce iptal edilemez; ikinci onay 409.
    as(w.t(), d.token(), post(DRIVER + "/leave-requests/" + id + "/cancel"), null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("LEAVE_STATUS_INVALID"));
    as(w.t(), fleet, post(FLEET + "/leave-requests/" + id + "/approve"), null)
        .andExpect(status().isConflict());
  }

  @Test
  void officeRecordsPhoneRequestRejectsWithReasonAndPermissionsHold() throws Exception {
    World w = world("leave-office");
    Drv d = linkedDriver(w, "S1");
    String fleet = userWith(w.t(), "filo", FLEET_EDITOR);
    String viewer = userWith(w.t(), "izleyen", Set.of("FLEET_VIEW"));

    Map<String, Object> body = leave("UNPAID", TODAY.plusDays(10), TODAY.plusDays(12));
    body.put("channel", "DRIVER_WEB");
    as(w.t(), fleet, post(FLEET + "/drivers/" + d.id() + "/leave-requests"), body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHANNEL_INVALID"));
    body.put("channel", "PHONE");
    as(w.t(), viewer, post(FLEET + "/drivers/" + d.id() + "/leave-requests"), body)
        .andExpect(status().isForbidden());
    JsonNode created =
        body(
            as(w.t(), fleet, post(FLEET + "/drivers/" + d.id() + "/leave-requests"), body)
                .andExpect(status().isCreated()));
    String id = created.get("id").asText();
    assertThat(created.get("channel").asText()).isEqualTo("PHONE");
    assertThat(created.get("requestedByName").asText()).isEqualTo("Kullanıcı filo");

    // Okuma FLEET_VIEW ile; karar FLEET_EDIT ister.
    as(w.t(), viewer, get(FLEET + "/leave-requests/" + id), null).andExpect(status().isOk());
    assertThat(body(as(w.t(), viewer, get(FLEET + "/drivers/" + d.id() + "/leave-requests"), null)))
        .hasSize(1);
    as(w.t(), viewer, post(FLEET + "/leave-requests/" + id + "/approve"), null)
        .andExpect(status().isForbidden());
    as(w.t(), d.token(), get(FLEET + "/leave-requests"), null).andExpect(status().isForbidden());

    // Ret nedeni zorunlu; sürücü nedeni görür.
    as(w.t(), fleet, post(FLEET + "/leave-requests/" + id + "/reject"), Map.of("reason", " "))
        .andExpect(status().isBadRequest());
    as(
            w.t(),
            fleet,
            post(FLEET + "/leave-requests/" + id + "/reject"),
            Map.of("reason", "Yoğun dönem"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REJECTED"));
    JsonNode mine = body(as(w.t(), d.token(), get(DRIVER + "/leave-requests"), null));
    assertThat(mine.get(0).get("rejectReason").asText()).isEqualTo("Yoğun dönem");
    assertThat(mine.get(0).get("channel").asText()).isEqualTo("PHONE");

    // Reddedilen talep çakışma sayılmaz; gelecekteki onaylı izni sürücü iptal edebilir.
    JsonNode next =
        body(
            as(
                    w.t(),
                    d.token(),
                    post(DRIVER + "/leave-requests"),
                    leave("PAID", TODAY.plusDays(10), TODAY.plusDays(11)))
                .andExpect(status().isCreated()));
    String nextId = next.get("id").asText();
    as(w.t(), fleet, post(FLEET + "/leave-requests/" + nextId + "/approve"), null)
        .andExpect(status().isOk());
    as(w.t(), d.token(), post(DRIVER + "/leave-requests/" + nextId + "/cancel"), null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));

    // Bağsız kullanıcı 403.
    String unlinked = userWith(w.t(), "bagsiz", Set.of("DRIVER_APP"));
    as(w.t(), unlinked, get(DRIVER + "/leave-requests"), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("DRIVER_NOT_LINKED"));
  }

  @Test
  void limitedUserSeesOnlyOwnBranchLeaveRequests() throws Exception {
    World w = world("leave-lim");
    String far = newBranch(w.t(), "UZAK");
    Drv near = linkedDriver(w, "S1");
    Drv away = linkedDriver(w, "S2", far);
    submit(w, near, TODAY.plusDays(3));
    String farId = submit(w, away, TODAY.plusDays(3));

    String limited = userWith(w.t(), "sinirli", FLEET_EDITOR);
    String userId = null;
    for (JsonNode u :
        body(owner(w.t(), get("/api/v1/identity/users").param("size", "100"), null))
            .get("content")) {
      if (u.get("email").asText().startsWith("sinirli@")) {
        userId = u.get("id").asText();
      }
    }
    owner(
            w.t(),
            put("/api/v1/identity/users/" + userId + "/branch-scope"),
            Map.of(
                "scope",
                "LIMITED",
                "branchIds",
                List.of(w.branch()),
                "defaultBranchId",
                w.branch()))
        .andExpect(status().isOk());
    limited =
        login(w.t(), "sinirli@" + w.t() + ".test", PASSWORD, null).get("accessToken").asText();

    JsonNode list = body(as(w.t(), limited, get(FLEET + "/leave-requests"), null));
    assertThat(list.get("content")).hasSize(1);
    JsonNode facets =
        body(
            as(
                w.t(),
                limited,
                get(FLEET + "/leave-requests/facets").param("facet", "driver"),
                null));
    assertThat(facets.get(0).get("values")).hasSize(1);
    as(w.t(), limited, get(FLEET + "/leave-requests/" + farId), null)
        .andExpect(status().isForbidden());
    as(w.t(), limited, post(FLEET + "/leave-requests/" + farId + "/approve"), null)
        .andExpect(status().isForbidden());
    as(w.t(), limited, get(FLEET + "/drivers/" + away.id() + "/leave-requests"), null)
        .andExpect(status().isForbidden());
    Map<String, Object> body = leave("PAID", TODAY.plusDays(20), TODAY.plusDays(21));
    body.put("channel", "OFFICE");
    as(w.t(), limited, post(FLEET + "/drivers/" + away.id() + "/leave-requests"), body)
        .andExpect(status().isForbidden());
  }

  @Test
  void assigningLegDuringApprovedLeaveWarnsButDoesNotBlock() throws Exception {
    World w = world("leave-warn");
    Drv d = linkedDriver(w, "S1");
    LocalDate day = TODAY.plusDays(5);
    String id = submit(w, d, day);
    owner(w.t(), post(FLEET + "/leave-requests/" + id + "/approve"), null)
        .andExpect(status().isOk());

    Instant pickup = day.atTime(9, 0).atZone(TENANT_ZONE).toInstant();
    Map<String, Object> shipment = new HashMap<>();
    shipment.put("accountId", w.customer());
    shipment.put("branchId", w.branch());
    shipment.put("shipperName", "Gönderici");
    shipment.put("consigneeName", "Alıcı");
    shipment.put("origin", "İstanbul");
    shipment.put("destination", "Ankara");
    shipment.put("plannedPickup", pickup.toString());
    shipment.put("plannedDelivery", pickup.plus(8, ChronoUnit.HOURS).toString());
    shipment.put("currency", "TRY");
    shipment.put("manualNet", "1000");
    JsonNode created =
        body(
            owner(w.t(), post("/api/v1/shipment/shipments"), shipment)
                .andExpect(status().isCreated()));
    String vehicle = vehicle(w, "34LW01");
    JsonNode assigned =
        body(
            owner(
                    w.t(),
                    post(
                        "/api/v1/shipment/legs/"
                            + created.get("legs").get(0).get("id").asText()
                            + "/assign"),
                    Map.of("vehicleId", vehicle, "driverId", d.id()))
                .andExpect(status().isOk()));
    List<String> warnings = new ArrayList<>();
    assigned.get("warnings").forEach(x -> warnings.add(x.asText()));
    assertThat(warnings).anyMatch(text -> text.endsWith("DRIVER_ON_LEAVE"));
    assertThat(warnings).anyMatch(text -> text.startsWith("Sürücü S1"));
  }

  private String submit(World w, Drv d, LocalDate start) throws Exception {
    return body(as(w.t(), d.token(), post(DRIVER + "/leave-requests"), leave("PAID", start, start))
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private JsonNode driverRow(World w, String code) throws Exception {
    for (JsonNode row : body(owner(w.t(), get(FLEET + "/drivers"), null)).get("content")) {
      if (code.equals(row.get("code").asText())) {
        return row;
      }
    }
    throw new IllegalStateException("sürücü yok: " + code);
  }

  private static Map<String, Object> leave(String type, LocalDate start, LocalDate end) {
    Map<String, Object> body = new HashMap<>();
    body.put("leaveType", type);
    body.put("startDate", start.toString());
    body.put("endDate", end.toString());
    return body;
  }
}
