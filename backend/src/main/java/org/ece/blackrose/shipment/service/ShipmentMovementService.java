package org.ece.blackrose.shipment.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.MovementEffect;
import org.ece.blackrose.shipment.domain.ShipmentTypes.MovementType;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentCollectionRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentMovementListResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentMovementResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentMovementTypeCountResponse;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer hareketleri ve sefer tahsilatı (P6-B3, DA 1.19). Okuma tarafı: sefere bağlı tüm para
 * hareketleri tek kronolojik listede — navlun faturası (tek ve toplu kalem), sefer gideri ve
 * taşeron bedeli, sefer bağlamlı masraf, tahsilat/ödeme (sefer tahsilatı, sefer faturasına
 * eşleştirilen kayıt), sürücü avansı ve masraf payları. Ters çevrilen/iptal edilen kayıt özgün
 * satır + eksi ters satır olarak eşli görünür; toplamda birbirini götürür. Gelir/gider toplamı kâr
 * kartının ({@link TripFinanceService#profit}) gerçekleşen kısmıyla aynı kurallardan gelir.
 *
 * <p>Yazma tarafı: tahsilat yalnız {@link SettlementService#createByUser} yolundan; yeni defter
 * yolu yoktur. Sefer bağı settlement anahtarındadır ({@code shp:<sefer>:<istemci anahtarı>}); aynı
 * anahtarla ikinci istek ilk kaydı döner. Düzeltme mevcut settlement ters kayıt ucundandır.
 */
@Service
public class ShipmentMovementService {

  static final String KEY_PREFIX = "shp:";
  static final int KEY_MAX = 100;
  static final String REVERSAL_SUFFIX = ":R";

  private static final Locale TR = Locale.forLanguageTag("tr");
  private static final String USD = "USD";

  /**
   * Tek sorgu, sabit sütun düzeni: kaynak, kimlik, tür, alt tür, tarih, oluşturma anı, açıklama,
   * cari, cari adı, tutar, para birimi, TL, durum, ters kayıt tarihi, ters kayıt gerekçesi, etki.
   * Her değer bağlı parametredir.
   */
  static final String SQL =
      """
      select cast('TRIP_COST' as varchar) as src, tc.id,
             cast(case when tc.kind = 'SUBCONTRACTOR' then 'SUBCONTRACT' else 'TRIP_COST' end
                  as varchar) as mtype,
             cast(tc.kind as varchar) as subtype, tc.cost_date as mdate, tc.created_at as created,
             cast(tc.description as varchar) as description, tc.account_id, a.name as account_name,
             tc.amount, cast(tc.currency as varchar) as currency, tc.tl_amount as tl,
             cast(tc.status as varchar) as status, tc.reversed_on,
             cast(tc.reverse_reason as varchar) as reverse_reason,
             cast('COST' as varchar) as effect
        from trip_cost tc
        left join account a on a.id = tc.account_id
       where tc.shipment_id = :id
         and (tc.deleted = false or tc.status = 'REVERSED')
         and (tc.vehicle_expense_id is null
              or exists (select 1 from vehicle_expense ve
                          where ve.id = tc.vehicle_expense_id and ve.deleted = false))
      union all
      select 'EXPENSE', e.id, 'EXPENSE', cast(e.document_type as varchar), e.invoice_date,
             e.created_at, cast(coalesce(e.description, e.invoice_number) as varchar),
             e.supplier_account_id, a.name, e.net_amount, cast(e.currency as varchar),
             round(e.net_amount * e.exchange_rate, 2), cast(e.status as varchar), e.reversed_on,
             cast(e.reverse_reason as varchar), 'COST'
        from expense e
        left join account a on a.id = e.supplier_account_id
       where e.shipment_id = :id and (e.deleted = false or e.status = 'REVERSED')
      union all
      select 'FREIGHT_INVOICE', fi.id, 'FREIGHT_INVOICE', cast(fi.kind as varchar),
             fi.invoice_date, fi.created_at, cast(fi.number as varchar), fi.account_id, a.name,
             fi.net_amount, cast(fi.currency as varchar), fi.net_tl, cast(fi.status as varchar),
             case when fi.status = 'CANCELLED' then coalesce(
                 (select min(r.transaction_date) from account_transaction t
                    join account_transaction r on r.source_type = 'REVERSAL' and r.source_id = t.id
                   where t.source_type = 'FREIGHT_INVOICE' and t.source_id = fi.id),
                 cast(fi.updated_at as date)) end,
             cast(null as varchar), 'REVENUE'
        from freight_invoice fi
        left join account a on a.id = fi.account_id
       where fi.shipment_id = :id and fi.deleted = false
      union all
      select 'FREIGHT_INVOICE_LINE', l.id, 'BULK_INVOICE_LINE', cast(fi.number as varchar),
             fi.invoice_date, l.created_at, cast(l.description as varchar), fi.account_id, a.name,
             l.net_amount, cast(l.currency as varchar), l.net_tl, cast(fi.status as varchar),
             case when fi.status = 'CANCELLED' then coalesce(
                 (select min(r.transaction_date) from account_transaction t
                    join account_transaction r on r.source_type = 'REVERSAL' and r.source_id = t.id
                   where t.source_type = 'FREIGHT_INVOICE' and t.source_id = fi.id),
                 cast(fi.updated_at as date)) end,
             cast(null as varchar), 'REVENUE'
        from freight_invoice_line l
        join freight_invoice fi on fi.id = l.invoice_id
        left join account a on a.id = fi.account_id
       where fi.kind = 'BULK'
         and (l.shipment_id = :id
              or l.trip_cost_id in (select c.id from trip_cost c where c.shipment_id = :id))
         and (l.deleted = false or fi.status = 'CANCELLED')
      union all
      select 'SETTLEMENT', s.id,
             case when exists (select 1 from driver_advance_request d
                                where d.settlement_id = s.id and d.shipment_id = :id)
                  then 'DRIVER_ADVANCE' else cast(s.type as varchar) end,
             cast(s.method as varchar), s.settlement_date, s.created_at,
             cast(coalesce(s.description, s.document_no) as varchar), s.account_id, a.name,
             s.amount, cast(s.currency as varchar),
             coalesce((select min(t.tl_amount) from account_transaction t
                        where t.source_type = 'SETTLEMENT' and t.source_id = s.id),
                      case when s.currency = 'TRY' then s.amount end),
             cast(s.status as varchar), s.reversed_on, cast(s.reverse_reason as varchar), 'NONE'
        from settlement s
        left join account a on a.id = s.account_id
       where s.deleted = false
         and (s.idempotency_key like :key
              or s.id in (select d.settlement_id from driver_advance_request d
                           where d.shipment_id = :id and d.settlement_id is not null)
              or s.id in (select sa.settlement_id from settlement_allocation sa
                            join freight_invoice f on f.id = sa.freight_invoice_id
                           where sa.deleted = false and f.shipment_id = :id))
      union all
      select 'COST_SHARE', cs.id, 'COST_SHARE', cast(cs.party as varchar), cs.share_date,
             cs.created_at, cast(cs.source_type as varchar), cs.account_id, a.name, cs.amount,
             cast(cs.currency as varchar), cs.tl_amount, cast(cs.status as varchar),
             cast(null as date), cast(null as varchar), 'NONE'
        from cost_share cs
        left join account a on a.id = cs.account_id
       where cs.deleted = false and cs.status <> 'REVERSED' and cs.party <> 'OURS'
         and ((cs.source_type = 'TRIP_COST'
               and cs.source_id in (select c.id from trip_cost c where c.shipment_id = :id))
              or (cs.source_type = 'EXPENSE'
                  and cs.source_id in (select x.id from expense x where x.shipment_id = :id)))
      """;

  /** Sorgunun ham satırı. */
  record Raw(
      String source,
      UUID id,
      MovementType type,
      String subtype,
      LocalDate date,
      Instant created,
      String description,
      UUID accountId,
      String accountName,
      BigDecimal amount,
      String currency,
      BigDecimal tl,
      String status,
      LocalDate reversedOn,
      String reverseReason,
      MovementEffect effect) {

    static Raw of(Object[] row, Function<Instant, LocalDate> dateOf) {
      Instant created = toInstant(row[5]);
      LocalDate date = toDate(row[4]);
      return new Raw(
          (String) row[0],
          toUuid(row[1]),
          MovementType.valueOf((String) row[2]),
          (String) row[3],
          date != null || created == null ? date : dateOf.apply(created),
          created,
          (String) row[6],
          toUuid(row[7]),
          (String) row[8],
          (BigDecimal) row[9],
          (String) row[10],
          (BigDecimal) row[11],
          (String) row[12],
          toDate(row[13]),
          (String) row[14],
          MovementEffect.valueOf((String) row[15]));
    }
  }

  /** Sıralama ve toplam için satır: yanıt + sıralama anı. */
  private record Line(ShipmentMovementResponse response, Instant created) {}

  @PersistenceContext private EntityManager entityManager;

  private final ShipmentService shipments;
  private final SettlementService settlements;
  private final BranchScopeService scope;
  private final TenantClock clock;
  private final ExchangeRateService rates;

  public ShipmentMovementService(
      ShipmentService shipments,
      SettlementService settlements,
      BranchScopeService scope,
      TenantClock clock,
      ExchangeRateService rates) {
    this.shipments = shipments;
    this.settlements = settlements;
    this.scope = scope;
    this.clock = clock;
    this.rates = rates;
  }

  /**
   * Seferin hareketleri; {@code types} boşsa tümü, {@code q} açıklama/cari/alt türde arar. Sefer
   * kapsam dışıysa 403, yoksa 404.
   */
  @Transactional(readOnly = true)
  public ShipmentMovementListResponse movements(
      UUID shipmentId, Collection<MovementType> types, String q) {
    Shipment shipment = shipments.get(shipmentId);
    @SuppressWarnings("unchecked")
    List<Object[]> rows =
        entityManager
            .createNativeQuery(SQL)
            .setParameter("id", shipment.getId())
            .setParameter("key", keyPrefix(shipment.getId()) + "%")
            .getResultList();
    List<Raw> raws = rows.stream().map(row -> Raw.of(row, clock::dateOf)).toList();
    boolean financial = FinancialMask.visible();
    return withUsd(assemble(raws, types, q, financial), international(shipment), financial);
  }

  /** Yükleme ya da varış ülkesi TR dışı (boş ülke yurt içi sayılır). */
  static boolean international(Shipment shipment) {
    return isForeign(shipment.getOriginCountry()) || isForeign(shipment.getDestinationCountry());
  }

  private static boolean isForeign(String country) {
    return country != null && !country.isBlank() && !"TR".equalsIgnoreCase(country.strip());
  }

  /**
   * DA-20b USD görünümü: her satır kendi tarihindeki USD kuruyla (günlük elle kur → TCMB) çevrilir;
   * USD satır kendi tutarıyla girer. Kayıt yazılmaz (tek finans motoru: hareket TL + asıl para
   * birimiyle saklıdır).
   */
  private ShipmentMovementListResponse withUsd(
      ShipmentMovementListResponse list, boolean international, boolean financial) {
    if (!financial) {
      return new ShipmentMovementListResponse(
          list.items(), list.typeCounts(), null, null, null, international, null, null, null, 0);
    }
    Set<LocalDate> days = new java.util.HashSet<>();
    list.items().stream()
        .filter(item -> item.date() != null && item.tlAmount() != null)
        .forEach(item -> days.add(item.date()));
    Map<LocalDate, java.util.Optional<BigDecimal>> usd = rates.findRates(USD, days);
    List<ShipmentMovementResponse> items = new ArrayList<>();
    int missing = 0;
    for (ShipmentMovementResponse item : list.items()) {
      ShipmentMovementResponse converted = item;
      if (USD.equals(item.currency()) && item.amount() != null) {
        BigDecimal rate =
            item.tlAmount() == null || item.amount().signum() == 0
                ? null
                : item.tlAmount().divide(item.amount(), 6, RoundingMode.HALF_UP).abs();
        converted = item.withUsd(item.amount(), rate);
      } else if (item.tlAmount() != null && item.date() != null) {
        BigDecimal rate = usd.getOrDefault(item.date(), java.util.Optional.empty()).orElse(null);
        if (rate == null || rate.signum() == 0) {
          missing++;
        } else {
          converted = item.withUsd(item.tlAmount().divide(rate, 2, RoundingMode.HALF_UP), rate);
        }
      }
      items.add(converted);
    }
    BigDecimal revenue = usdTotal(items, MovementEffect.REVENUE);
    BigDecimal cost = usdTotal(items, MovementEffect.COST);
    return new ShipmentMovementListResponse(
        items,
        list.typeCounts(),
        list.revenueTl(),
        list.costTl(),
        list.marginTl(),
        international,
        revenue,
        cost,
        revenue.subtract(cost),
        missing);
  }

  private static BigDecimal usdTotal(List<ShipmentMovementResponse> items, MovementEffect effect) {
    return items.stream()
        .filter(item -> item.effect() == effect && item.usdAmount() != null)
        .map(ShipmentMovementResponse::usdAmount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /**
   * Satırları kurar: ters tarihi olan kayda eksi tutarlı ters satır eklenir (karşılıklı eş),
   * kronolojik sıralanır; süzgeç ve arama uygulanır; tür sayıları süzgeçten önce, toplamlar
   * gösterilen satırlardan. Mali alan izni yoksa tutarlar ve toplamlar null.
   */
  static ShipmentMovementListResponse assemble(
      List<Raw> raws, Collection<MovementType> types, String q, boolean financial) {
    List<Line> lines = new ArrayList<>();
    for (Raw raw : raws) {
      String id = raw.source() + ":" + raw.id();
      boolean reversed = raw.reversedOn() != null;
      String reversalId = id + REVERSAL_SUFFIX;
      lines.add(
          new Line(
              response(
                  raw,
                  id,
                  raw.date(),
                  raw.description(),
                  1,
                  raw.status(),
                  false,
                  reversed ? reversalId : null,
                  financial),
              raw.created()));
      if (reversed) {
        String text = raw.reverseReason() == null ? "İptal kayıt" : raw.reverseReason();
        lines.add(
            new Line(
                response(
                    raw, reversalId, raw.reversedOn(), text, -1, "REVERSAL", true, id, financial),
                null));
      }
    }
    lines.sort(
        Comparator.comparing(
                (Line line) -> line.response().date(),
                Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(line -> line.response().reversal())
            .thenComparing(Line::created, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(line -> line.response().id()));
    Map<MovementType, Long> counts = new EnumMap<>(MovementType.class);
    lines.forEach(line -> counts.merge(line.response().type(), 1L, Long::sum));
    Set<MovementType> wanted = types == null || types.isEmpty() ? null : Set.copyOf(types);
    String needle = q == null || q.isBlank() ? null : q.strip().toLowerCase(TR);
    List<ShipmentMovementResponse> items =
        lines.stream()
            .map(Line::response)
            .filter(item -> wanted == null || wanted.contains(item.type()))
            .filter(item -> needle == null || matches(item, needle))
            .toList();
    List<ShipmentMovementTypeCountResponse> typeCounts =
        counts.entrySet().stream()
            .map(entry -> new ShipmentMovementTypeCountResponse(entry.getKey(), entry.getValue()))
            .toList();
    if (!financial) {
      return new ShipmentMovementListResponse(items, typeCounts, null, null, null);
    }
    BigDecimal revenue = total(items, MovementEffect.REVENUE);
    BigDecimal cost = total(items, MovementEffect.COST);
    return new ShipmentMovementListResponse(
        items, typeCounts, revenue, cost, revenue.subtract(cost));
  }

  private static ShipmentMovementResponse response(
      Raw raw,
      String id,
      LocalDate date,
      String description,
      int sign,
      String status,
      boolean reversal,
      String pairId,
      boolean financial) {
    return new ShipmentMovementResponse(
        id,
        raw.type(),
        raw.source(),
        raw.id(),
        raw.subtype(),
        date,
        description,
        raw.accountId(),
        raw.accountName(),
        financial ? signed(raw.amount(), sign) : null,
        raw.currency(),
        financial ? signed(raw.tl(), sign) : null,
        status,
        raw.effect(),
        reversal,
        pairId,
        null,
        null);
  }

  private static BigDecimal signed(BigDecimal value, int sign) {
    return value == null || sign > 0 ? value : value.negate();
  }

  private static boolean matches(ShipmentMovementResponse item, String needle) {
    return contains(item.description(), needle)
        || contains(item.accountName(), needle)
        || contains(item.subtype(), needle);
  }

  private static boolean contains(String text, String needle) {
    return text != null && text.toLowerCase(TR).contains(needle);
  }

  private static BigDecimal total(List<ShipmentMovementResponse> items, MovementEffect effect) {
    return items.stream()
        .filter(item -> item.effect() == effect && item.tlAmount() != null)
        .map(ShipmentMovementResponse::tlAmount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /**
   * Sefer çekmecesinden tahsilat: cari seferin müşterisi, iş yeri seferinki; {@link
   * SettlementService#createByUser} (kapı, uyarı onayı, eşleştirme, cari ve fon hareketi). Kapsam:
   * sefer görünür olmalı ve iş yeri yeni kayda açık. Anahtar boşsa her istek yeni kayıttır.
   */
  @Transactional
  public Settlement collect(
      UUID shipmentId, ShipmentCollectionRequest body, String idempotencyKey) {
    String key = collectionKey(shipmentId, idempotencyKey);
    Shipment shipment = shipments.get(shipmentId);
    scope.requireNew(shipment.getBranchId());
    String description =
        body.description() == null || body.description().isBlank()
            ? "Sefer " + shipment.getNumber() + " tahsilatı"
            : body.description().strip();
    SettlementRequest request =
        new SettlementRequest(
            body.method(),
            shipment.getAccountId(),
            shipment.getBranchId(),
            body.fundAccountId(),
            null,
            null,
            body.instrument(),
            body.money(),
            body.date(),
            description,
            body.exchangeRate(),
            body.confirmWarnings(),
            body.documentNo(),
            body.channel(),
            body.counterpartyBankAccountId(),
            body.allocations());
    return settlements.createByUser(SettlementType.COLLECTION, request, key);
  }

  /**
   * Sefere bağlı settlement anahtarı: {@code shp:<sefer>:<istemci anahtarı>}; istemci anahtarı
   * yoksa rastgele. Sütun 100 karakter: istemci anahtarı en çok 59 karakter (400 {@code
   * IDEMPOTENCY_KEY_INVALID}).
   */
  static String collectionKey(UUID shipmentId, String clientKey) {
    String client =
        clientKey == null || clientKey.isBlank() ? UUID.randomUUID().toString() : clientKey.strip();
    String key = keyPrefix(shipmentId) + client;
    if (key.length() > KEY_MAX) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "IDEMPOTENCY_KEY_INVALID",
          "İşlem anahtarı en çok "
              + (KEY_MAX - keyPrefix(shipmentId).length())
              + " karakter olabilir.");
    }
    return key;
  }

  static String keyPrefix(UUID shipmentId) {
    return KEY_PREFIX + shipmentId + ":";
  }

  private static UUID toUuid(Object value) {
    if (value == null || value instanceof UUID) {
      return (UUID) value;
    }
    return UUID.fromString(value.toString());
  }

  private static LocalDate toDate(Object value) {
    return switch (value) {
      case null -> null;
      case LocalDate date -> date;
      case java.sql.Date date -> date.toLocalDate();
      default -> LocalDate.parse(value.toString());
    };
  }

  private static Instant toInstant(Object value) {
    return switch (value) {
      case null -> null;
      case Instant instant -> instant;
      case OffsetDateTime time -> time.toInstant();
      case Timestamp timestamp -> timestamp.toInstant();
      default -> Instant.parse(value.toString());
    };
  }
}
