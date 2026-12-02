// ztoFinans ad alanı, "cashFlow" parçası: Nakit Akış (FE-3; 12.8_TASARIM §5.8, ZTO
// Views/RecipeFinance/CashFlow.cshtml).
export default {
  breadcrumbRoot: "Finans Raporları",
  breadcrumbLabel: "Kırılım",
  title: "Nakit Akış",
  heroKicker: "Finans",
  heroTitle: "Nakit Akış Projeksiyonu (8 Hafta)",
  // OK-12.8-9: ZTO "BRÜT vade projeksiyonudur…" cümlesi FIFO açık kalan kuralına göre düzeltildi.
  // K10 (11.4): çıkışa ödenmemiş maaş, poliçe yenilemesi ve haciz/icra eklendi.
  heroText:
    "Giriş = vadeli cari alacaklar + alınan çekler · Çıkış = kendi çeklerimiz + ödenmemiş maaş + poliçe yenilemesi + haciz/icra · Senetler nötr bilgi. Alacak vadeleri tahsilatlar düşüldükten sonra kalan açık tutardır.",
  tableLabel: "Nakit akış tablosu",
  filter: {
    label: "Nakit akış süzgeci",
    company: "Şirket",
    allCompanies: "Tüm Şirketler",
    currency: "Para birimi",
    tlEquivalent: "TL karşılığı",
    submit: "Filtrele",
  },
  col: {
    week: "Hafta",
    receivableDue: "Alacak Vadesi",
    receivedChecks: "Alınan Çek",
    issuedChecks: "Kendi Çekimiz",
    notes: "Senet (bilgi)",
    salaryOfficial: "Maaş (resmi)",
    salaryCash: "Maaş (elden)",
    policyRenewal: "Poliçe Yenileme",
    driverDeductions: "Haciz / İcra",
    net: "Net",
    cumulative: "Kümülatif",
  },
  empty: "Vadeli kalem bulunamadı.",
  loading: "Yükleniyor...",
  loadError: "Rapor yüklenemedi: {{message}}",
  note: "Vadesi geçmiş açık kalemler ilk haftaya dahil edilir. Tutarlar TL karşılığıdır (tutar × kur). İptal/tahsil edilmiş çekler hariçtir.",
  noteCurrency:
    "Vadesi geçmiş açık kalemler ilk haftaya dahil edilir. Tutarlar {{currency}} cinsindendir. İptal/tahsil edilmiş çekler hariçtir.",
  planExcluded: "Ödeme planları bu projeksiyona dahil değildir.",
  extendedNote:
    "Maaş: ödenmemiş tahakkuk, vade dönem sonu. Poliçe: yenilenmemiş poliçenin bitişinin ertesi günü, son tutarla. Haciz / İcra: ödemesiz sürücü kesintisi. Taksitli avans mahsuptur, nakde girmez.",
  missingRates: "Kur bulunamadı (TL toplamına dahil edilmedi): {{list}}",
} as const;
