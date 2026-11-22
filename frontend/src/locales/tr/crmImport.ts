// "translation" ad alanı: crmImport.* anahtarları (P5 müşteri kartı ve tarife içe aktarma).
export default {
  title: "İçe aktarma",
  tabsLabel: "İçe aktarma türü",
  tabs: { customers: "Müşteri kartı", tariffs: "Tarife" },
  intro: {
    customers:
      "Müşteri kartlarını .csv dosyasından toplu ekleyin. Önce şablonu indirip doldurun, sonra önizleyin.",
    tariffs:
      "Tarife satırlarını .csv dosyasından toplu ekleyin. Önce şablonu indirip doldurun, sonra önizleyin.",
  },
  noPermission: "Bu ekranı kullanma yetkiniz yok.",
  template: "Şablonu indir (.csv)",
  pick: "Dosya seç (.csv)",
  preview: "Önizle",
  apply: "Yükle",
  updateExisting: "Eşleşirse güncelle",
  fileLabel: "Seçilen dosya: {{name}}",
  noFile: "Henüz dosya seçilmedi.",
  ready: "Önizleme hatasız; yükleyebilirsiniz.",
  invalid: "{{count}} satırda hata var; düzeltip yeniden önizleyin.",
  applied: "Yükleme tamamlandı.",
  summary:
    "Yeni: {{created}} · Güncellenen: {{updated}} · Atlanan: {{skipped}} · Hatalı: {{errors}}",
  noRows: "Dosyada satır bulunamadı.",
  column: { line: "Satır", key: "Anahtar", name: "Ad", action: "Durum", message: "Hata nedeni" },
  action: { CREATE: "Yeni", UPDATE: "Güncelle", SKIPPED: "Atlandı", ERROR: "Hatalı" },
};
