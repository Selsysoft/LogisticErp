package org.ece.blackrose.finance.domain;

/** Finans modülünün sabit değer listeleri. */
public final class FinanceTypes {

  private FinanceTypes() {}

  public enum AccountType {
    CUSTOMER,
    CARRIER,
    SUPPLIER,
    EMPLOYEE,
    BANK,
    LEAD,
    /** Grup şirketi carisi; yalnız şirket kartından açılır (12.1a). */
    INTERCOMPANY;

    /** Türün varsayılan hesap grubu (V27 {@code account_group.type_default} tohumuyla birebir). */
    public String defaultSubGroup() {
      return switch (this) {
        case CUSTOMER -> "MUSTERI";
        case CARRIER -> "TASERON_NAKLIYECI";
        case SUPPLIER -> "GENEL";
        case EMPLOYEE -> "SURUCU";
        case BANK -> "BANKA";
        case LEAD -> "ADAY";
        case INTERCOMPANY -> "GRUP_SIRKETI";
      };
    }
  }

  /** Yön firmanın bakışıyla yazılır: pozitif bakiye "cari bize borçlu" demektir. */
  public enum Direction {
    DEBIT,
    CREDIT;

    public Direction opposite() {
      return this == DEBIT ? CREDIT : DEBIT;
    }
  }

  public enum FundKind {
    BANK,
    CASH
  }

  public enum FundDirection {
    IN,
    OUT;

    public FundDirection opposite() {
      return this == IN ? OUT : IN;
    }
  }

  public enum InstrumentKind {
    CHECK,
    NOTE
  }

  public enum InstrumentDirection {
    RECEIVED,
    ISSUED
  }

  public enum InstrumentStatus {
    PORTFOLIO,
    AT_BANK,
    COLLECTED,
    ENDORSED,
    COLLECTED_TO_CASH,
    BOUNCED,
    ISSUED,
    PAID,
    /** Köken ödeme/tahsilat kaydı iptal edildi (yalnız iptal yolundan; 12.3 §3.4). */
    CANCELLED,
    /** Alınan çek/senet keşideciye iade edildi (cari DEBIT; 12.3 §3.0). */
    RETURNED,
    /** Senet teminata verildi (yalnız NOTE + RECEIVED; defter etkisiz; 12.3 §3.1). */
    COLLATERAL,
    /** Senet protesto edildi (defter etkisi BOUNCED ile aynı; 12.3 §3.1). */
    PROTESTED
  }

  /** Senet türü (V37 {@code instrument.note_type}; ZTO varsayılanı Adi Senet = PLAIN). */
  public enum NoteType {
    PLAIN,
    ORDER,
    BOND
  }

  /** Çek koçanı yaprağının durumu (V38 {@code check_leaf.status}). */
  public enum CheckLeafStatus {
    UNUSED,
    USED,
    VOID
  }

  public enum SettlementType {
    PAYMENT,
    COLLECTION
  }

  public enum SettlementMethod {
    CASH,
    BANK,
    CHECK
  }

  public enum SettlementStatus {
    POSTED,
    REVERSED
  }

  public enum InvoiceStatus {
    OPEN,
    CANCELLED
  }

  public enum PlanStatus {
    DRAFT,
    PENDING,
    APPROVED,
    REJECTED,
    PAID,
    CANCELLED
  }

  public enum DensityLevel {
    LOW,
    MEDIUM,
    HIGH,
    VERY_HIGH
  }

  public enum HeatmapPeriod {
    DAY,
    MONTH
  }

  public enum AgingType {
    RECEIVABLE,
    PAYABLE
  }

  /**
   * Yaşlandırma tabanı (12.8 §3.4.2): işlem tarihi ya da kaynak belgenin vadesi (yoksa işlem
   * tarihi). Vade tabanında vadesi gelmemiş kalem "Güncel" ({@code notDue}) kovasındadır.
   */
  public enum AgingBasis {
    TRANSACTION,
    DUE
  }

  /** Borç/Alacak Ekle belgesinin yönü: RECEIVABLE → DEBIT, PAYABLE → CREDIT. */
  public enum AccountDocumentSide {
    RECEIVABLE,
    PAYABLE
  }

  public enum AccountDocumentStatus {
    OPEN,
    CANCELLED
  }

  /** Belge türünün hangi cari kitlesine açık olduğu (ZTO listeleri hesap grubuna bağlı). */
  public enum DocumentAudience {
    ALL,
    CUSTOMER,
    OTHER
  }

  public enum DocumentPaymentMethod {
    CASH,
    BANK,
    CHECK,
    NOTE,
    CREDIT_CARD,
    OTHER
  }

  /** ZTO Bireysel / Kurumsal. */
  public enum CompanyType {
    INDIVIDUAL,
    CORPORATE
  }

  /** Vadeli / Vadesiz / Birikim / Kurumsal. */
  public enum BankAccountKind {
    TIME,
    DEMAND,
    SAVINGS,
    CORPORATE
  }

  /** Ana Hesap / Yan Hesap. */
  public enum BankAccountCategory {
    MAIN,
    SUB
  }

  /** Çek/senet hareketi: durum geçişi ya da cari taşıma (durum değişmez). */
  public enum InstrumentMovementType {
    STATUS,
    TRANSFERRED
  }

  public enum AccountTransferStatus {
    POSTED,
    REVERSED
  }

  /** Hareket türü (sekmeler ve rozetler): Borç, Ödeme, Alacak, Tahsilat. */
  public enum TransactionKind {
    DEBT,
    PAYMENT,
    RECEIVABLE,
    COLLECTION
  }

  public enum BalanceGroupBy {
    CURRENCY,
    COMPANY,
    BRANCH
  }

  public enum DateBasis {
    TRANSACTION,
    DOCUMENT
  }

  public enum InvoiceDirection {
    PURCHASE,
    SALES
  }

  // --- Faz 12.2 (banka/kasa, transfer merkezi, uyarılar; 12.2_TASARIM §2.1)

  /** Banka hesabı türü (ZTO AccountType). Kasa yalnız {@link #DEMAND} olur (V31 CHECK). */
  public enum FundAccountType {
    DEMAND,
    CREDIT,
    DEPOSIT,
    INVESTMENT
  }

  public enum FundOpeningStatus {
    POSTED,
    REVERSED
  }

  /** Şirket içi transfer türü; şirketler arası virmanda {@link #VIREMENT} ve FX yoktur. */
  public enum FundTransferType {
    VIREMENT,
    EFT,
    WIRE,
    FX_EXCHANGE,
    BANK_TO_CASH,
    CASH_TO_BANK,
    CASH_TO_CASH
  }

  /** Döviz bozumunda kurun uygulanışı: hedef = kaynak × kur ya da kaynak ÷ kur. */
  public enum RateOperation {
    MULTIPLY,
    DIVIDE
  }

  /** Döviz bozumunda kullanıcının girdiği iki değerden üçüncünün hesaplanışı. */
  public enum FxCalcMode {
    SOURCE_RATE,
    RATE_TARGET,
    SOURCE_TARGET
  }

  public enum TransferStatus {
    POSTED,
    REVERSED
  }

  public enum TransferCostKind {
    COMMISSION,
    FEE,
    KMV
  }

  /** Döviz bozumunun kaynağı: tahsilat ya da önceki bozum. */
  public enum TransferSourceKind {
    SETTLEMENT,
    TRANSFER
  }

  /** Şirketler arası virmanın nedeni (açıklama metnini belirler). */
  public enum IntercompanyReason {
    DEBT_PAID,
    LOAN_GIVEN
  }

  /** Fon hareketinin kaynak türünden türetilemeyen sınıfı ({@code fund_transaction.category}). */
  public enum FundCategory {
    EXPENSE,
    INCOME,
    OTHER,
    OPENING,
    COMMISSION,
    FEE,
    KMV
  }

  public enum IncomeExpenseDirection {
    INCOME,
    EXPENSE;

    public IncomeExpenseDirection opposite() {
      return this == INCOME ? EXPENSE : INCOME;
    }
  }

  public enum IncomeExpenseCategory {
    INTEREST,
    FX_DIFF,
    BANK_CHARGE
  }

  /** ZTO "MUHASEBE TİPİ"; sorguda taban satırdan türetilir (12.2_TASARIM §3.2.6). */
  public enum FundAccountingType {
    INTERCOMPANY,
    ACCOUNT_PAYMENT,
    ACCOUNT_COLLECTION,
    EXPENSE,
    VIREMENT,
    EFT,
    WIRE,
    FX_EXCHANGE,
    BANK_TO_CASH,
    CASH_TO_BANK,
    CASH_TO_CASH,
    TRANSFER_COST,
    LEGACY_TRANSFER,
    CHECK_COLLECTION,
    NOTE_COLLECTION,
    CHECK_PAYMENT,
    NOTE_PAYMENT,
    INCOME,
    OTHER,
    OPENING,
    /** 12.5'te veri üretir; 12.2'de süzgeç seçeneği olarak durur. */
    CREDIT_DRAWDOWN,
    /** 12.9'da veri üretir; 12.2'de süzgeç seçeneği olarak durur. */
    NET_SALARY
  }

  public enum SettlementWarningCode {
    COMPANY_ALLOCATION_EXCEEDED,
    INVOICE_MISSING
  }

  /**
   * Ödeme/tahsilat uyarısı (P6-B7): kayıt yapıldıktan sonra yanıtta döner; engel değildir. Tüm
   * ödeme yolları aynı {@code code}'ları kullanır.
   */
  public record PaymentWarning(SettlementWarningCode code, String message) {}

  /** {@link #CONFIRM}: kayıt için onay gerekir; {@link #INFO}: yalnız bilgi. */
  public enum WarningSeverity {
    CONFIRM,
    INFO
  }

  /** Eksik fatura hesabının tarafı: cari alacağı (PAYABLE) ya da cari borcu (RECEIVABLE). */
  public enum InvoiceSide {
    PAYABLE,
    RECEIVABLE
  }

  // --- Faz 12.2a (ödemeler/tahsilatlar; 12.2a_TASARIM §2.1)

  /**
   * Banka yöntemli ödeme/tahsilatın kanalı: {@link #TRANSFER} Banka Havalesi/Eft, {@link
   * #CREDIT_CARD} Kredi Kartı (herhangi bir aktif BANK fonu). Eski kayıtlarda NULL = havale.
   */
  public enum SettlementChannel {
    TRANSFER,
    CREDIT_CARD
  }

  /** Bilgi amaçlı fatura eşleştirmesinin hedef belgesi (V36 tür başına kolon). */
  public enum AllocationTargetType {
    PURCHASE_INVOICE,
    FREIGHT_INVOICE,
    WAREHOUSE_INVOICE,
    OPENING_INVOICE,
    ACCOUNT_DOCUMENT
  }

  /** Günlük ödeme/tahsilat raporunun saat sıralaması. */
  public enum DailyReportSort {
    TIME_ASC,
    TIME_DESC
  }

  /**
   * Kaydın neden iptal edilemediği/düzeltilemediği. {@link #TRANSFERRED}: cari satırı cari
   * taşımayla başka cariye taşınmış (Rev 1 F-2). {@link #CHECK}: kaydın çek/senedi işlem gördü
   * (12.3'ten beri çekli kayıt kendiliğinden kilitli değildir).
   */
  public enum SettlementLockReason {
    REVERSED,
    CHECK,
    PLAN,
    INTERCOMPANY,
    FX_SOURCE,
    VEHICLE_EXPENSE,
    TRANSFERRED,
    NO_ACCOUNT,
    /** Nakit/Banka genel masrafın ödemesi; yalnız Genel Masraf ekranından iptal edilir (12.7). */
    EXPENSE
  }

  /** Masrafın bağlamı (12.7_TASARIM §1.2 {@code expense_context_ck}). */
  public enum ExpenseContextType {
    GENERAL,
    VEHICLE,
    SHIPMENT,
    WAREHOUSE,
    DRIVER
  }

  /** Masrafın ödeme şekli: Cari (LedgerService) ya da Nakit/Banka (SettlementService). */
  public enum ExpensePaymentMethod {
    ACCOUNT,
    CASH,
    BANK
  }

  public enum ExpenseStatus {
    POSTED,
    REVERSED
  }

  /** Lojistik departmanları (OK-12.7-19; DB {@code expense_department_ck}). */
  public enum ExpenseDepartment {
    OPERATION,
    FLEET,
    WAREHOUSE,
    CUSTOMS,
    ADMIN,
    ACCOUNTING,
    SALES,
    IT,
    HR,
    OTHER
  }
}
