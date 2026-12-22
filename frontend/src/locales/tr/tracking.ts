// "translation" ad alanı: tracking.* anahtarları.
export default {
  title: "Sefer takibi",
  loading: "Yükleniyor",
  notFound:
    "Bu takip bağlantısı geçersiz veya süresi dolmuş. Güncel bağlantı için taşıma firmanıza başvurun.",
  unavailable: "Takip bilgisi şu an alınamıyor. Lütfen biraz sonra tekrar deneyin.",
  cancelled: "Bu sefer iptal edildi.",
  plannedPickup: "Planlanan yükleme",
  plannedDelivery: "Planlanan teslim",
  delivered: "{{at}} tarihinde teslim edildi.",
  recipient: "Teslim alan: {{name}}",
  location: {
    title: "Araç konumu",
    coordinates: "Koordinat",
    lastUpdated: "Son güncelleme",
    speed: "{{value}} km/sa",
    openMap: "Haritada aç",
    empty: "Araç koordinatı henüz bildirilmedi.",
  },
  link: {
    open: "Müşteri takibi",
    title: "Müşteri takip bağlantısı",
    intro:
      "Müşteri bu bağlantıyla giriş yapmadan sefer durumunu, şehirleri, planlanan tarihleri, araç koordinatını ve teslim bilgisini görür. Fiyat, sürücü, plaka ve iç notlar gösterilmez. Bağlantı 60 gün geçerlidir.",
    url: "Takip bağlantısı",
    copy: "Kopyala",
    copied: "Kopyalandı.",
    onlyOnce:
      "Bağlantı yalnız şimdi gösterilir. Kaybedilirse yeni bağlantı oluşturun; eskisi çalışmaz olur.",
    active: "Etkin bağlantı var. Geçerlilik: {{expires}} · Görüntülenme: {{views}}.",
    lastViewed: "Son açılış: {{at}}.",
    none: "Etkin bağlantı yok.",
    replaceHint:
      "Yeni bağlantı oluşturulur veya iptal edilirse müşteriye verilen ve teslim e-postasıyla gönderilen eski bağlantılar çalışmaz olur.",
    count: "Etkin bağlantı sayısı: {{count}} (teslim e-postasıyla gidenler dahil).",
    create: "Bağlantı oluştur",
    replace: "Yeni bağlantı oluştur",
    revoke: "Bağlantıyı iptal et",
    close: "Kapat",
  },
};
