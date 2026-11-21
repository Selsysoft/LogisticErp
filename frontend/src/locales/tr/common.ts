// "translation" ad alanı: common.* anahtarları.
export default {
  save: "Kaydet",
  cancel: "Vazgeç",
  delete: "Sil",
  edit: "Düzenle",
  loading: "Yükleniyor…",
  actions: "İşlemler",
  required: "Bu alan zorunlu.",
  invalidEmail: "Geçerli bir e-posta girin.",
  invalidAmount: "Geçerli bir tutar girin. Örnek: 1250,50",
  activeCompany: "Aktif şirket",
  consolidated: "Tüm şirketler (konsolide)",
  // ZTO cari aramalarının istek hatası (alltransactions.js "Hata oluştu").
  searchError: "Hata oluştu",
  // DA-1 1.14: ortak dinamik süzgeç çubuğu (components/filters).
  filters: {
    active: "Etkin süzgeçler",
    clear: "Temizle",
    search: "Arama",
    searchIn: "{{name}} içinde ara",
    noValues: "Değer yok",
    truncated: "İlk 50 değer gösteriliyor; aramayla daraltın.",
    // P4-UI1a: istemci modu (≤ 200 kayıtlık listeler).
    partial:
      "Liste {{limit}} kaydı aşıyor; süzgeç ve adetler yüklenen ilk {{limit}} kayıtta çalışır. Aramayla daraltın.",
    partialServer:
      "Liste {{limit}} kaydı aşıyor: tablo tüm kayıtları sunucudan sayfalayarak gösterir, süzgeç adetleri ise yüklenen ilk {{limit}} kayda göredir. Kesin adetler için süzgeci daraltın.",
    partialServerDate:
      "Liste {{limit}} kaydı aşıyor: tablo tüm kayıtları sunucudan sayfalayarak gösterir, süzgeç adetleri ise yüklenen en yeni {{limit}} kayda göredir. Kesin adetler için süzgeci daraltın veya tarih aralığı seçin.",
    from: "Başlangıç",
    to: "Bitiş",
  },
  // Görünmeyen erişilebilirlik metinleri (12.1 §5.14, MWG; ZTO'da karşılığı yok).
  a11y: {
    notifications: "Bildirimler",
    close: "Kapat",
    clearSearch: "Aramayı temizle",
    copyIban: "IBAN'ı kopyala",
    copied: "Kopyalandı",
    copyFailed: "Kopyalanamadı",
    ibanLast4: "IBAN, son dört hane {{last4}}",
    opensInNewTab: "(yeni sekmede açılır)",
    rowActions: "{{name}} işlemleri",
    removeFilter: "{{filter}} süzgecini kaldır",
    dateRange: "Tarih aralığı",
    txTabs: "Cari hareket sekmeleri",
    limitChart: "Son {{days}} gün bakiye grafiği; kredi limiti {{credit}}, risk limiti {{risk}}",
    removeBankRow: "{{n}}. banka hesabını kaldır",
    statementCaption: "{{branch}} — {{currency}} ekstresi",
    // 12.2a (§5.15, Rev 1 F8): Döviz Bozum çubuğunun adı, devre dışı alan nedenleri (görünmez
    // small.sr-only / title), maskeli personel satırı.
    fxProgress: "Döviz bozum oranı",
    phase123: "Faz 12.3'te",
    phase124: "Faz 12.4'te",
    maskedEmployee: "Personel (gizli)",
  },
};
