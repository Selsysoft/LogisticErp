package org.ece.blackrose.costshare;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.ece.blackrose.finance.SettlementTestSupport;

/** P4b-B4 paylaştırma testlerinin ortak yardımcıları. */
abstract class CostShareSupport extends SettlementTestSupport {

  static final String SHARES = "/api/v1/costs/shares";
  static final String REBILL = "/api/v1/shipment/rebill-costs";

  /** Pay satırı: {@code party} + anahtar/değer çiftleri. */
  static Map<String, Object> share(String party, Object... pairs) {
    Map<String, Object> share = new HashMap<>();
    share.put("party", party);
    for (int i = 0; i < pairs.length; i += 2) {
      share.put((String) pairs[i], pairs[i + 1].toString());
    }
    return share;
  }

  static JsonNode partyOf(JsonNode shares, String party) {
    for (JsonNode share : shares) {
      if (party.equals(share.get("party").asText())) {
        return share;
      }
    }
    throw new AssertionError("pay yok: " + party);
  }

  static BigDecimal amountOf(JsonNode shares, String party) {
    return new BigDecimal(partyOf(shares, party).get("money").get("amount").asText());
  }

  /** Sürücü kaydı (carisi otomatik açılır); id ve accountId döner. */
  Map<String, String> driver(World w, String code, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", "Sürücü " + code);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    String id = id(sendJson(w.t(), null, post("/api/v1/fleet/drivers"), body));
    String account =
        body(send(w.t(), null, get("/api/v1/fleet/drivers/" + id)).andExpect(status().isOk()))
            .get("accountId")
            .asText();
    return Map.of("id", id, "accountId", account);
  }
}
