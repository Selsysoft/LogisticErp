package org.ece.blackrose.fleet.service;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import org.ece.blackrose.common.error.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * Araç ve sürücü dökümünün satır türleri (P7-B3). Yeni kaynak (ceza P7-B4, servis/lastik/arıza
 * P7-B5, zimmet P7-B7) yeni bir değer ve bir {@link LedgerEntrySource} ekleyerek bağlanır. {@code
 * expense} gider sayılan türlerdir ("yalnız giderler" görünümü ve net kâr bunları toplar); sefer,
 * masraf payı (geri kazanım) ve avans gider değildir.
 */
public enum LedgerEntryType {
  TRIP(false),
  FUEL(true),
  MAINTENANCE(true),
  REPAIR(true),
  SPARE_PART(true),
  TIRE(true),
  TOLL(true),
  FINE(true),
  WASH(true),
  PARKING(true),
  INSPECTION(true),
  CONSUMABLE(true),
  /** AdBlue araç masrafı (Paket 16b). */
  ADBLUE(true),
  /** Demirbaş / ekipman alımı (araca zimmetlenebilir). */
  EQUIPMENT(true),
  OTHER(true),
  TRIP_COST(true),
  DRIVER_EXPENSE(true),
  COST_SHARE(false),
  DRIVER_ADVANCE(false),
  PER_DIEM(true),
  BONUS(true),
  /** Ceza ve hasar/kaza (P7-B4); bağlı araç masrafı ayrıca sayılmaz. */
  INCIDENT(true),
  /**
   * Servis kaydı (P7-B5); tutarsız bilgi satırıdır, tutar bağlı bakım/onarım masrafı satırındadır.
   */
  SERVICE_RECORD(false),
  /** Lastik takma/sökme (P7-B5); km bilgisi, tutar yok. */
  TYRE_MOUNT(false),
  /** Arıza/duruş (P7-B5); duruş bilgisi, tutar yok. */
  BREAKDOWN(false),
  /** Demirbaş zimmeti (P7-B7); zimmet tarihinde bilgi satırı, durum güncel kapanış, tutar yok. */
  ASSET_ASSIGNMENT(false),
  /**
   * Kayıp/hurda kesintisi (P11-B2): kapanış tarihinde tutarlı satır; gider değil, sürücüden geri
   * kazanımdır (TL tutar yalnız TL kesintide).
   */
  ASSET_LOSS(false),
  /** Haciz/icra ödemesi (K9): şirketin sürücü adına ödediği, sürücüden geri alınan tutar. */
  GARNISHMENT(false),
  /** Diğer sürücü kesintisi (K9); gider değildir. */
  DRIVER_DEDUCTION(false);

  /** {@code type=EXPENSE} süzgeç değeri: tüm gider türleri. */
  public static final String EXPENSE_FILTER = "EXPENSE";

  private final boolean expense;

  LedgerEntryType(boolean expense) {
    this.expense = expense;
  }

  public boolean isExpense() {
    return expense;
  }

  /** Boş: tüm türler; {@code EXPENSE}: gider türleri; aksi halde tek tür. */
  public static Set<LedgerEntryType> parse(String filter) {
    if (filter == null || filter.isBlank()) {
      return EnumSet.allOf(LedgerEntryType.class);
    }
    String value = filter.trim().toUpperCase(Locale.ROOT);
    if (EXPENSE_FILTER.equals(value)) {
      EnumSet<LedgerEntryType> expenses = EnumSet.noneOf(LedgerEntryType.class);
      Arrays.stream(values()).filter(LedgerEntryType::isExpense).forEach(expenses::add);
      return expenses;
    }
    try {
      return EnumSet.of(valueOf(value));
    } catch (IllegalArgumentException ex) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "LEDGER_TYPE_INVALID", "Döküm türü geçersiz.");
    }
  }
}
