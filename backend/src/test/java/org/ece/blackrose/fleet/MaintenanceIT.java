package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.notification.DailyDigestMailer;
import org.ece.blackrose.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * P7-B5 (7.9, 7.14, 7.20): servis kaydı (parça, garanti, bakım aralığı), lastik takma/sökme ve
 * arıza/duruş. Servis bir araç masrafı üretir (ayrı defter yolu yok); garanti boşsa +1 yıl; iki
 * bakım arası km ve sonraki bakım önerisi; sonraki bakım km'si geçilince araç bakım durumunda ve
 * günlük özette uyarı; lastik km'si takma–sökmeden; duruş araç müsaitliğine ve araç durumuna
 * yansır; dökümde servis/lastik/arıza satırları; yetki ve iş yeri kapsamı.
 */
class MaintenanceIT extends SettlementTestSupport {

  private static final String BASE = "/api/v1/fleet/maintenance";

  @Autowired DailyDigestMailer digest;

  @Test
  void servisMasrafUretirGarantiVarsayilaniVeBakimAraligi() throws Exception {
    World w = world("mnt1");
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34MT01");

    // (1) Garanti bitişi boş gönderilince servis tarihi + 1 yıl; dolu gönderilen korunur.
    Map<String, Object> first = service(w, vehicle, "PERIODIC_MAINTENANCE", "100000", "3000");
    first.put("date", TODAY.minusDays(60).toString());
    first.put("supplierAccountId", supplier.toString());
    first.put("serviceName", "Yetkili Servis");
    first.put("nextDueKm", "110000");
    first.put(
        "parts",
        List.of(
            Map.of("name", "Yağ filtresi", "quantity", "1", "unitPrice", "400"),
            Map.of(
                "name",
                "Akü",
                "quantity",
                "1",
                "unitPrice",
                "1500",
                "warrantyUntil",
                TODAY.plusYears(2).toString())));
    JsonNode created =
        body(
            sendJson(w.t(), null, post(BASE + "/services"), first).andExpect(status().isCreated()));
    String firstId = created.get("id").asText();
    JsonNode parts = created.get("parts");
    assertThat(parts.get(0).get("warrantyUntil").asText())
        .isEqualTo(TODAY.minusDays(60).plusYears(1).toString());
    assertThat(parts.get(1).get("warrantyUntil").asText()).isEqualTo(TODAY.plusYears(2).toString());
    assertThat(created.get("expenseKind").asText()).isEqualTo("MAINTENANCE");
    assertThat(created.get("kmSincePrevious").isNull()).isTrue();
    String expense = created.get("vehicleExpenseId").asText();
    assertThat(
            count(
                w,
                "select count(*) from %s.vehicle_expense where id = ?::uuid and kind = 'MAINTENANCE'"
                    + " and amount = 3000 and odometer_km = 100000 and next_due_km = 110000",
                expense))
        .isEqualTo(1);
    assertThat(accountNet(w, supplier)).isEqualByComparingTo("-3000");
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where source_type <> 'VEHICLE_EXPENSE'"))
        .isZero();

    // (2) İki bakım arası km; sonraki bakım boşsa önceki aralıktan önerilir (10.000 km).
    JsonNode suggestion =
        body(
            send(
                    w.t(),
                    null,
                    get(BASE + "/services/suggestion")
                        .param("vehicleId", vehicle)
                        .param("odometerKm", "110500")
                        .param("date", TODAY.minusDays(10).toString()))
                .andExpect(status().isOk()));
    assertThat(suggestion.get("previousKm").decimalValue()).isEqualByComparingTo("100000");
    assertThat(suggestion.get("kmSincePrevious").decimalValue()).isEqualByComparingTo("10500");
    assertThat(suggestion.get("suggestedNextDueKm").decimalValue()).isEqualByComparingTo("120500");
    assertThat(suggestion.get("defaultWarrantyUntil").asText())
        .isEqualTo(TODAY.minusDays(10).plusYears(1).toString());

    Map<String, Object> second = service(w, vehicle, "PERIODIC_MAINTENANCE", "110500", "2000");
    second.put("date", TODAY.minusDays(10).toString());
    second.put("fundAccountId", w.fundA1());
    JsonNode next =
        body(
            sendJson(w.t(), null, post(BASE + "/services"), second)
                .andExpect(status().isCreated()));
    assertThat(next.get("previousKm").decimalValue()).isEqualByComparingTo("100000");
    assertThat(next.get("kmSincePrevious").decimalValue()).isEqualByComparingTo("10500");
    assertThat(next.get("nextDueKm").decimalValue()).isEqualByComparingTo("120500");
    assertThat(next.get("nextDueKmSuggested").asBoolean()).isTrue();
    assertThat(fundNet(w, w.fundA1())).isEqualByComparingTo("-2000");

    JsonNode before = maintenance(w, vehicle);
    assertThat(before.get("state").asText()).isEqualTo("OK");
    assertThat(before.get("kmRemaining").decimalValue()).isEqualByComparingTo("10000");

    // Sonraki bakım km'si geçildi: araç bakım durumunda gecikti, günlük özette bakım satırı.
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/vehicles/" + vehicle + "/odometer-readings"),
            Map.of("readingDate", TODAY.toString(), "odometerKm", "120600"))
        .andExpect(status().isCreated());
    JsonNode overdue = maintenance(w, vehicle);
    assertThat(overdue.get("state").asText()).isEqualTo("OVERDUE");
    assertThat(overdue.get("kmSinceLastService").decimalValue()).isEqualByComparingTo("10100");
    assertThat(overdue.get("lastServiceKm").decimalValue()).isEqualByComparingTo("110500");
    JsonNode due = body(send(w.t(), null, get(BASE + "/due")).andExpect(status().isOk()));
    assertThat(due).hasSize(1);
    assertThat(due.get(0).get("plate").asText()).isEqualTo("34MT01");

    TenantContext.set(w.t(), w.schema());
    try {
      assertThat(digest.sendForCurrentTenant(TODAY)).isPositive();
    } finally {
      TenantContext.clear();
    }
    List<Notice> mine =
        SENT_NOTICES.stream().filter(n -> n.email().equals(ownerEmail(w.t()))).toList();
    assertThat(mine).isNotEmpty();
    assertThat(mine.get(mine.size() - 1).text()).contains("34MT01 — Bakım, 120500");

    // Dökümde servis satırı (tutar masraf satırında; ikinci kez sayılmaz).
    JsonNode rows =
        body(send(w.t(), null, get("/api/v1/fleet/vehicles/" + vehicle + "/ledger"))
                .andExpect(status().isOk()))
            .get("content");
    assertThat(types(rows)).contains("SERVICE_RECORD", "MAINTENANCE");
    for (JsonNode row : rows) {
      if ("SERVICE_RECORD".equals(row.get("type").asText())) {
        assertThat(row.get("amountTl").isNull()).isTrue();
      }
    }

    // Liste: aramalı süzgeç (plaka, servis adı, parça adı).
    assertThat(listTotal(w, null, BASE + "/services", Map.of("search", "akü"))).isEqualTo(1);
    assertThat(listTotal(w, null, BASE + "/services", Map.of("search", "34mt01"))).isEqualTo(2);
    assertThat(listTotal(w, null, BASE + "/services", Map.of("type", "REPAIR"))).isZero();

    // Etkin servis kaydının masrafı tek başına ters çevrilemez.
    expect(
        sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/expenses/" + expense + "/reverse"),
            Map.of("date", TODAY.toString())),
        422,
        "SERVICE_EXPENSE");
    // İptal ters kayıttır: cari sıfırlanır, masraf silinmiş sayılır, kayıt REVERSED.
    JsonNode reversed =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(BASE + "/services/" + firstId + "/reverse"),
                    Map.of("date", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(reversed.get("status").asText()).isEqualTo("REVERSED");
    assertThat(accountNet(w, supplier)).isEqualByComparingTo("0");
    assertThat(
            count(
                w,
                "select count(*) from %s.vehicle_expense where id = ?::uuid and deleted",
                expense))
        .isEqualTo(1);
    expect(
        sendJson(
            w.t(),
            null,
            post(BASE + "/services/" + firstId + "/reverse"),
            Map.of("date", TODAY.toString())),
        409,
        "SERVICE_REVERSED");

    // Doğrulama: parça toplamı tutarı aşamaz; sonraki bakım km'si servis km'sinden büyük olmalı.
    Map<String, Object> tooMuch = service(w, vehicle, "REPAIR", "120700", "100");
    tooMuch.put("supplierAccountId", supplier.toString());
    tooMuch.put("parts", List.of(Map.of("name", "Fren", "quantity", "2", "unitPrice", "80")));
    expect(sendJson(w.t(), null, post(BASE + "/services"), tooMuch), 422, "PARTS_EXCEED_TOTAL");
    Map<String, Object> badNext = service(w, vehicle, "REPAIR", "120700", "100");
    badNext.put("supplierAccountId", supplier.toString());
    badNext.put("nextDueKm", "120000");
    expect(sendJson(w.t(), null, post(BASE + "/services"), badNext), 422, "NEXT_DUE_KM_INVALID");
    Map<String, Object> future = service(w, vehicle, "REPAIR", "120700", "100");
    future.put("supplierAccountId", supplier.toString());
    future.put("date", TODAY.plusDays(1).toString());
    expect(sendJson(w.t(), null, post(BASE + "/services"), future), 422, "SERVICE_DATE_FUTURE");
    Map<String, Object> noVehicle = service(w, vehicle, "REPAIR", "120700", "100");
    noVehicle.remove("vehicleId");
    sendJson(w.t(), null, post(BASE + "/services"), noVehicle).andExpect(status().isBadRequest());
    expect(
        send(w.t(), null, get(BASE + "/services/" + UUID.randomUUID())), 404, "SERVICE_NOT_FOUND");
  }

  @Test
  void lastikKmTakmaSokmeIleIkiAracaAyniAndaTakilamaz() throws Exception {
    World w = world("mnt2");
    String truck = vehicle(w, "34TY01");
    String other = vehicle(w, "34TY02");
    odometer(w, truck, "100000", TODAY.minusDays(40));
    odometer(w, other, "50000", TODAY.minusDays(40));

    JsonNode tyre =
        body(
            sendJson(w.t(), null, post(BASE + "/tyres"), tyre(w, "SN-001"))
                .andExpect(status().isCreated()));
    String id = tyre.get("id").asText();
    assertThat(tyre.get("mounted").asBoolean()).isFalse();
    expect(
        sendJson(w.t(), null, post(BASE + "/tyres"), tyre(w, "sn-001")), 409, "TYRE_SERIAL_EXISTS");

    JsonNode mounted =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(BASE + "/tyres/" + id + "/mount"),
                    Map.of(
                        "vehicleId",
                        truck,
                        "date",
                        TODAY.minusDays(30).toString(),
                        "km",
                        "100000",
                        "position",
                        "Ön sol"))
                .andExpect(status().isOk()));
    assertThat(mounted.get("mounted").asBoolean()).isTrue();
    assertThat(mounted.get("currentPlate").asText()).isEqualTo("34TY01");
    expect(
        sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + id + "/mount"),
            Map.of("vehicleId", other, "date", TODAY.toString(), "km", "50000")),
        409,
        "TYRE_ALREADY_MOUNTED");

    // Takılıyken kat edilen km = güncel km − takma km.
    odometer(w, truck, "103000", TODAY.minusDays(5));
    JsonNode truckStatus = maintenance(w, truck);
    assertThat(truckStatus.get("mountedTyres")).hasSize(1);
    assertThat(truckStatus.get("mountedTyres").get(0).get("kmUsed").decimalValue())
        .isEqualByComparingTo("3000");
    assertThat(truckStatus.get("tyreUsageKm").decimalValue()).isEqualByComparingTo("3000");

    expect(
        sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + id + "/unmount"),
            Map.of("date", TODAY.toString(), "km", "99000")),
        422,
        "TYRE_KM_INVALID");
    JsonNode removed =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(BASE + "/tyres/" + id + "/unmount"),
                    Map.of("date", TODAY.minusDays(2).toString(), "km", "105000"))
                .andExpect(status().isOk()));
    assertThat(removed.get("mounted").asBoolean()).isFalse();
    assertThat(removed.get("totalKm").decimalValue()).isEqualByComparingTo("5000");
    expect(
        sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + id + "/unmount"),
            Map.of("date", TODAY.toString(), "km", "105000")),
        409,
        "TYRE_NOT_MOUNTED");

    // Söküldükten sonra başka araca takılabilir; toplam km iki takmanın toplamı.
    sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + id + "/mount"),
            Map.of("vehicleId", other, "date", TODAY.minusDays(1).toString(), "km", "50000"))
        .andExpect(status().isOk());
    odometer(w, other, "50800", TODAY);
    JsonNode again = body(send(w.t(), null, get(BASE + "/tyres/" + id)).andExpect(status().isOk()));
    assertThat(again.get("totalKm").decimalValue()).isEqualByComparingTo("5800");
    assertThat(again.get("mounts")).hasSize(2);
    assertThat(maintenance(w, truck).get("mountedTyres")).isEmpty();

    assertThat(listTotal(w, null, BASE + "/tyres", Map.of("search", "sn-001"))).isEqualTo(1);
    assertThat(listTotal(w, null, BASE + "/tyres", Map.of("mounted", "false"))).isZero();
    assertThat(listTotal(w, null, BASE + "/tyres", Map.of("vehicleId", other))).isEqualTo(1);

    JsonNode rows =
        body(send(w.t(), null, get("/api/v1/fleet/vehicles/" + truck + "/ledger"))).get("content");
    assertThat(types(rows)).contains("TYRE_MOUNT");
  }

  @Test
  void durusAracMusaitliginiVeDurumunuEtkiler() throws Exception {
    World w = world("mnt3");
    String vehicle = vehicle(w, "34BD01");
    Instant occurred = Instant.now().minus(2, ChronoUnit.HOURS);

    Map<String, Object> request = new HashMap<>();
    request.put("vehicleId", vehicle);
    request.put("branchId", w.a1());
    request.put("type", "ENGINE");
    request.put("occurredAt", occurred.toString());
    request.put("locationKind", "ON_ROAD");
    request.put("location", "TEM Bolu");
    JsonNode created =
        body(
            sendJson(w.t(), null, post(BASE + "/breakdowns"), request)
                .andExpect(status().isCreated()));
    String id = created.get("id").asText();
    assertThat(created.get("open").asBoolean()).isTrue();
    assertThat(created.get("downtimeMinutes").asLong()).isBetween(119L, 121L);

    // (4) Süren duruş: araç müsait değil (BUSY) ve araç durumu bakımda.
    assertThat(issues(w, vehicle, TODAY.toString(), TODAY.plusDays(3).toString())).contains("BUSY");
    assertThat(
            body(send(w.t(), null, get("/api/v1/fleet/vehicles/" + vehicle)))
                .get("operation")
                .get("status")
                .asText())
        .isEqualTo("IN_MAINTENANCE");
    assertThat(maintenance(w, vehicle).get("openBreakdown").get("id").asText()).isEqualTo(id);

    // Servisten çıkış: duruş kapanır, sonraki günlerde müsait, süre olaydan çıkışa.
    Instant in = occurred.plus(30, ChronoUnit.MINUTES);
    Instant out = occurred.plus(90, ChronoUnit.MINUTES);
    request.put("serviceInAt", in.toString());
    request.put("serviceOutAt", out.toString());
    JsonNode closed =
        body(
            sendJson(w.t(), null, put(BASE + "/breakdowns/" + id), request)
                .andExpect(status().isOk()));
    assertThat(closed.get("open").asBoolean()).isFalse();
    assertThat(closed.get("downtimeMinutes").asLong()).isEqualTo(90L);
    assertThat(issues(w, vehicle, TODAY.plusDays(1).toString(), TODAY.plusDays(3).toString()))
        .doesNotContain("BUSY");
    assertThat(
            body(send(w.t(), null, get("/api/v1/fleet/vehicles/" + vehicle)))
                .get("operation")
                .get("status")
                .asText())
        .isNotEqualTo("IN_MAINTENANCE");
    assertThat(maintenance(w, vehicle).get("openBreakdown").isNull()).isTrue();

    // Doğrulama: servise çıkış girişten önce olamaz; ileri tarihli arıza girilemez.
    Map<String, Object> wrong = new HashMap<>(request);
    wrong.put("serviceOutAt", occurred.minus(1, ChronoUnit.HOURS).toString());
    expect(
        sendJson(w.t(), null, put(BASE + "/breakdowns/" + id), wrong),
        422,
        "BREAKDOWN_TIMES_INVALID");
    Map<String, Object> ahead = new HashMap<>(request);
    ahead.remove("serviceInAt");
    ahead.remove("serviceOutAt");
    ahead.put("occurredAt", Instant.now().plus(2, ChronoUnit.DAYS).toString());
    expect(sendJson(w.t(), null, post(BASE + "/breakdowns"), ahead), 422, "BREAKDOWN_FUTURE");

    assertThat(listTotal(w, null, BASE + "/breakdowns", Map.of("search", "bolu"))).isEqualTo(1);
    assertThat(listTotal(w, null, BASE + "/breakdowns", Map.of("open", "true"))).isZero();
    JsonNode rows =
        body(send(w.t(), null, get("/api/v1/fleet/vehicles/" + vehicle + "/ledger")))
            .get("content");
    assertThat(types(rows)).contains("BREAKDOWN");
  }

  @Test
  void yetkiVeKapsam() throws Exception {
    World w = world("mnt4");
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34YK01");
    Map<String, Object> body = service(w, vehicle, "REPAIR", "1000", "100");
    body.put("supplierAccountId", supplier.toString());
    String serviceId = id(sendJson(w.t(), null, post(BASE + "/services"), body));
    String tyreId = id(sendJson(w.t(), null, post(BASE + "/tyres"), tyre(w, null)));

    String warehouse = userWithRole(w, "depo", "WAREHOUSE");
    send(w.t(), warehouse, get(BASE + "/services")).andExpect(status().isForbidden());
    sendJson(w.t(), warehouse, post(BASE + "/services"), body).andExpect(status().isForbidden());
    send(w.t(), warehouse, get(BASE + "/tyres")).andExpect(status().isForbidden());
    send(w.t(), warehouse, get(BASE + "/breakdowns")).andExpect(status().isForbidden());
    send(w.t(), warehouse, get(BASE + "/vehicles/" + vehicle)).andExpect(status().isForbidden());
    send(w.t(), warehouse, get(BASE + "/due")).andExpect(status().isForbidden());

    String limited = limitedUser(w, "filo", "FLEET_MANAGER", List.of(w.a2()));
    expect(send(w.t(), limited, get(BASE + "/services/" + serviceId)), 403, "BRANCH_OUT_OF_SCOPE");
    assertThat(listTotal(w, limited, BASE + "/services", Map.of())).isZero();
    expect(send(w.t(), limited, get(BASE + "/tyres/" + tyreId)), 403, "BRANCH_OUT_OF_SCOPE");
    assertThat(listTotal(w, limited, BASE + "/tyres", Map.of())).isZero();
    expect(sendJson(w.t(), limited, post(BASE + "/services"), body), 403, "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(
            w.t(),
            limited,
            post(BASE + "/services/" + serviceId + "/reverse"),
            Map.of("date", TODAY.toString())),
        403,
        "BRANCH_OUT_OF_SCOPE");
    Map<String, Object> own = new HashMap<>(body);
    own.put("branchId", w.a2());
    sendJson(w.t(), limited, post(BASE + "/services"), own).andExpect(status().isCreated());
    assertThat(listTotal(w, limited, BASE + "/services", Map.of())).isEqualTo(1);
  }

  @Test
  void hataYollariVeKenarDurumlar() throws Exception {
    World w = world("mnt5");
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34HY01");

    // Servis: tarih ve garanti kuralları; sıralama beyaz listeden; önceki bakım yoksa öneri boş.
    Map<String, Object> badDate = service(w, vehicle, "PERIODIC_MAINTENANCE", "1000", "100");
    badDate.put("supplierAccountId", supplier.toString());
    badDate.put("nextDueDate", TODAY.toString());
    expect(sendJson(w.t(), null, post(BASE + "/services"), badDate), 422, "NEXT_DUE_DATE_INVALID");
    Map<String, Object> badWarranty = service(w, vehicle, "REPAIR", "1000", "100");
    badWarranty.put("supplierAccountId", supplier.toString());
    badWarranty.put(
        "parts",
        List.of(
            Map.of(
                "name",
                "Conta",
                "quantity",
                "1",
                "unitPrice",
                "10",
                "warrantyUntil",
                TODAY.minusDays(1).toString())));
    expect(
        sendJson(w.t(), null, post(BASE + "/services"), badWarranty), 422, "WARRANTY_DATE_INVALID");
    Map<String, Object> plain = service(w, vehicle, "PERIODIC_MAINTENANCE", "1000", "100");
    plain.put("supplierAccountId", supplier.toString());
    plain.put("nextDueDate", TODAY.plusDays(10).toString());
    JsonNode created =
        body(
            sendJson(w.t(), null, post(BASE + "/services"), plain).andExpect(status().isCreated()));
    assertThat(created.get("nextDueKmSuggested").asBoolean()).isFalse();
    assertThat(created.get("nextDueKm").isNull()).isTrue();
    JsonNode soon = maintenance(w, vehicle);
    assertThat(soon.get("state").asText()).isEqualTo("DUE_SOON");
    assertThat(soon.get("daysRemaining").asLong()).isEqualTo(10L);
    assertThat(
            body(send(w.t(), null, get(BASE + "/services/" + created.get("id").asText())))
                .get("plate")
                .asText())
        .isEqualTo("34HY01");
    assertThat(
            listTotal(
                w, null, BASE + "/services", Map.of("sort", "amount,desc", "vehicleId", vehicle)))
        .isEqualTo(1);
    assertThat(listTotal(w, null, BASE + "/services", Map.of("sort", "bilinmeyen,asc")))
        .isEqualTo(1);
    JsonNode none =
        body(
            send(
                    w.t(),
                    null,
                    get(BASE + "/services/suggestion")
                        .param("vehicleId", vehicle)
                        .param("odometerKm", "500"))
                .andExpect(status().isOk()));
    assertThat(none.get("previousKm").isNull()).isTrue();
    assertThat(none.get("defaultWarrantyUntil").asText()).isEqualTo(TODAY.plusYears(1).toString());
    expect(
        send(
            w.t(),
            null,
            get(BASE + "/services/suggestion")
                .param("vehicleId", UUID.randomUUID().toString())
                .param("odometerKm", "500")),
        404,
        "VEHICLE_NOT_FOUND");

    // Lastik: alım masrafı yalnız lastik türünde; tarih kuralları; bulunamayan kayıt.
    Map<String, Object> withExpense = tyre(w, null);
    withExpense.put("vehicleExpenseId", UUID.randomUUID().toString());
    expect(sendJson(w.t(), null, post(BASE + "/tyres"), withExpense), 404, "EXPENSE_NOT_FOUND");
    withExpense.put("vehicleExpenseId", vehicleExpense(w, vehicle, w.a1(), w.fundA1(), "50"));
    expect(sendJson(w.t(), null, post(BASE + "/tyres"), withExpense), 422, "TYRE_EXPENSE_INVALID");
    Map<String, Object> purchase = new HashMap<>();
    purchase.put("kind", "TIRE");
    purchase.put("date", TODAY.toString());
    purchase.put("branchId", w.a1());
    purchase.put("fundAccountId", w.fundA1());
    purchase.put("money", Map.of("amount", "4000", "currency", "TRY"));
    String tireExpense =
        id(
            sendJson(
                w.t(), null, post("/api/v1/fleet/vehicles/" + vehicle + "/expenses"), purchase));
    withExpense.put("vehicleExpenseId", tireExpense);
    withExpense.put("quantity", 4);
    JsonNode linked =
        body(
            sendJson(w.t(), null, post(BASE + "/tyres"), withExpense)
                .andExpect(status().isCreated()));
    assertThat(linked.get("vehicleExpenseId").asText()).isEqualTo(tireExpense);
    assertThat(linked.get("quantity").asInt()).isEqualTo(4);
    String tyreId = linked.get("id").asText();
    expect(
        sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + tyreId + "/mount"),
            Map.of("vehicleId", vehicle, "date", TODAY.plusDays(1).toString(), "km", "1000")),
        422,
        "TYRE_DATE_FUTURE");
    expect(
        sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + tyreId + "/mount"),
            Map.of("vehicleId", UUID.randomUUID().toString(), "date", TODAY.toString(), "km", "1")),
        404,
        "VEHICLE_NOT_FOUND");
    sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + tyreId + "/mount"),
            Map.of("vehicleId", vehicle, "date", TODAY.minusDays(5).toString(), "km", "1000"))
        .andExpect(status().isOk());
    expect(
        sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + tyreId + "/unmount"),
            Map.of("date", TODAY.minusDays(6).toString(), "km", "1000")),
        422,
        "TYRE_DATE_INVALID");
    sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + tyreId + "/unmount"),
            Map.of("date", TODAY.minusDays(2).toString(), "km", "1200"))
        .andExpect(status().isOk());
    expect(
        sendJson(
            w.t(),
            null,
            post(BASE + "/tyres/" + tyreId + "/mount"),
            Map.of("vehicleId", vehicle, "date", TODAY.minusDays(3).toString(), "km", "1200")),
        422,
        "TYRE_DATE_INVALID");
    expect(send(w.t(), null, get(BASE + "/tyres/" + UUID.randomUUID())), 404, "TYRE_NOT_FOUND");
    sendJson(w.t(), null, post(BASE + "/tyres"), Map.of("branchId", w.a1(), "brand", "X"))
        .andExpect(status().isBadRequest());

    // Arıza: tek kayıt, bulunamayan kayıt ve sefer, sürücü müsaitliği etkilenmez.
    Map<String, Object> breakdown = new HashMap<>();
    breakdown.put("vehicleId", vehicle);
    breakdown.put("branchId", w.a1());
    breakdown.put("type", "BRAKE");
    breakdown.put("occurredAt", Instant.now().minus(3, ChronoUnit.DAYS).toString());
    breakdown.put("locationKind", "AT_FACILITY");
    breakdown.put("description", "Fren balatası");
    breakdown.put("serviceInAt", Instant.now().minus(3, ChronoUnit.DAYS).toString());
    breakdown.put("serviceOutAt", Instant.now().minus(2, ChronoUnit.DAYS).toString());
    String bd = id(sendJson(w.t(), null, post(BASE + "/breakdowns"), breakdown));
    JsonNode one =
        body(send(w.t(), null, get(BASE + "/breakdowns/" + bd)).andExpect(status().isOk()));
    assertThat(one.get("plate").asText()).isEqualTo("34HY01");
    assertThat(one.get("open").asBoolean()).isFalse();
    assertThat(
            listTotal(
                w,
                null,
                BASE + "/breakdowns",
                Map.of(
                    "type",
                    "BRAKE",
                    "vehicleId",
                    vehicle,
                    "from",
                    TODAY.minusDays(7).toString(),
                    "to",
                    TODAY.toString(),
                    "open",
                    "false")))
        .isEqualTo(1);
    Map<String, Object> withShipment = new HashMap<>(breakdown);
    withShipment.put("shipmentId", UUID.randomUUID().toString());
    expect(
        sendJson(w.t(), null, post(BASE + "/breakdowns"), withShipment), 404, "SHIPMENT_NOT_FOUND");
    expect(
        send(w.t(), null, get(BASE + "/breakdowns/" + UUID.randomUUID())),
        404,
        "BREAKDOWN_NOT_FOUND");
    send(
            w.t(),
            null,
            get("/api/v1/fleet/availability")
                .param("type", "DRIVER")
                .param("from", TODAY.toString())
                .param("to", TODAY.toString()))
        .andExpect(status().isOk());
    expect(
        send(w.t(), null, get(BASE + "/vehicles/" + UUID.randomUUID())), 404, "VEHICLE_NOT_FOUND");
  }

  // --- yardımcılar

  private static Map<String, Object> service(
      World w, String vehicle, String type, String km, String amount) {
    Map<String, Object> body = new HashMap<>();
    body.put("vehicleId", vehicle);
    body.put("branchId", w.a1());
    body.put("type", type);
    body.put("date", TODAY.toString());
    body.put("odometerKm", km);
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    return body;
  }

  private static Map<String, Object> tyre(World w, String serial) {
    Map<String, Object> body = new HashMap<>();
    body.put("branchId", w.a1());
    body.put("brand", "Michelin");
    body.put("size", "315/80 R22.5");
    if (serial != null) {
      body.put("serialNo", serial);
    }
    return body;
  }

  private void odometer(World w, String vehicle, String km, java.time.LocalDate date)
      throws Exception {
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/vehicles/" + vehicle + "/odometer-readings"),
            Map.of("readingDate", date.toString(), "odometerKm", km))
        .andExpect(status().isCreated());
  }

  private JsonNode maintenance(World w, String vehicle) throws Exception {
    return body(send(w.t(), null, get(BASE + "/vehicles/" + vehicle)).andExpect(status().isOk()));
  }

  private long listTotal(World w, String token, String url, Map<String, String> params)
      throws Exception {
    var request = get(url);
    params.forEach(request::param);
    return body(send(w.t(), token, request).andExpect(status().isOk()))
        .get("totalElements")
        .asLong();
  }

  private List<String> issues(World w, String vehicle, String from, String to) throws Exception {
    JsonNode rows =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/fleet/availability")
                        .param("type", "VEHICLE")
                        .param("from", from)
                        .param("to", to))
                .andExpect(status().isOk()));
    for (JsonNode row : rows) {
      if (vehicle.equals(row.get("subjectId").asText())) {
        return texts(row.get("issues"));
      }
    }
    throw new AssertionError("araç yok: " + vehicle);
  }

  private static List<String> types(JsonNode rows) {
    return StreamSupport.stream(rows.spliterator(), false)
        .map(r -> r.get("type").asText())
        .toList();
  }
}
