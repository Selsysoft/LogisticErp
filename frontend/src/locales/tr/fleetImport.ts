// fleet.bulkImport.* anahtarları (fleet.ts içine bağlanır) (DA-2 2.6).
export default {
  title: "Toplu içe aktarma",
  link: "İçe aktar",
  back: "Araç listesine dön",
  intro:
    "Araç, dorse ve sürücüleri Excel şablonuyla toplu açın. Şablonun “Araçlar” ve “Sürücüler” sayfalarını doldurun; belge bitiş tarihleri ve güncel km aynı satırda girilir. Önce önizleyin: hatalı satır varsa hiçbir kayıt yazılmaz.",
  template: "Şablonu indir",
  pick: "Dosya seç (.xlsx)",
  fileLabel: "Seçilen dosya: {{name}}",
  noFile: "Dosya seçilmedi",
  preview: "Önizle",
  apply: "Kaydet",
  onlyErrors: "Yalnız hatalı satırlar",
  rowsTitle: "Önizleme satırları",
  summary:
    "{{vehicles}} araç, {{drivers}} sürücü, {{documents}} belge, {{odometerReadings}} km kaydı, {{assignments}} eşleme.",
  ready: "Dosya hatasız; kaydetmeye hazır.",
  invalid: "{{count}} satırda hata var. Düzeltip dosyayı yeniden seçin; hatalı dosya kaydedilmez.",
  warnings:
    "{{count}} satırda uyarı var: kayıtlı sürücü ya da dorsenin mevcut eşlemesi kaydedince kapanır.",
  applied: "İçe aktarma tamamlandı.",
  sheet: { VEHICLE: "Araç", DRIVER: "Sürücü" },
  status: { READY: "Hazır", ERROR: "Hatalı", WARNING: "Hazır, uyarılı" },
  column: {
    sheet: "Sayfa",
    line: "Satır",
    key: "Plaka / kod",
    name: "Ad / marka",
    status: "Durum",
    error: "Hata / uyarı",
  },
};
