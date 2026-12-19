// "translation" ad alanı: driver.* anahtarları.
export default {
  offline:
    "Sunucuya ulaşılamıyor. Son alınan bilgiler gösteriliyor; işlemleriniz cihazda saklanır.",
  newTrip: "Size yeni bir sefer atandı.",
  pending: "{{count}} işlem gönderilmeyi bekliyor.",
  noTrips: "Atanmış seferiniz yok.",
  noExpenses: "Masraf kaydınız yok.",
  tripGone: "Bu sefer artık listenizde yok.",
  nav: {
    trips: "Seferlerim",
    expenses: "Masraflarım",
    account: "Hesabım",
    notifications: "Bildirimler",
    notificationsCount: "Bildirimler ({{count}})",
    back: "Seferlere dön",
  },
  notifications: {
    title: "Bildirimler",
    readAll: "Tümünü okundu say",
    empty: "Henüz bildiriminiz yok.",
  },
  push: {
    enable: "Bildirimleri aç",
    disable: "Bildirimleri kapat",
    status: {
      unsupported:
        "Bu tarayıcı anlık bildirimi desteklemiyor. iPhone'da uygulamayı ana ekrana ekleyip oradan açın.",
      denied: "Bildirim izni kapalı. Telefonun ayarlarından bu uygulamaya bildirim izni verin.",
      off: "Anlık bildirimler kapalı. Mesaj, onay ve ret bildirimlerini telefonunuza almak için açın.",
      on: "Anlık bildirimler açık.",
    },
  },
  action: {
    deliver: "Teslim et",
    confirmDelivery: "Teslimi kaydet",
    addExpense: "Masraf ekle",
    addCollection: "Alıcıdan tahsilat bildir",
    sendNow: "Şimdi gönder",
    retry: "Tekrar dene",
    discard: "Kaldır",
  },
  event: {
    LOADED: "Yüklendi",
    IN_TRANSIT: "Yola çıktım",
    BREAK: "Moladayım",
    UNLOADED: "Boşaltıldı",
  },
  trip: {
    pickup: "Yükleme",
    delivery: "Teslim",
    shipper: "Gönderici",
    consignee: "Alıcı",
    leg: "Etap {{number}}",
  },
  pod: {
    recipient: "Teslim alan kişi",
    signature: "Teslim alanın imzası",
    clearSignature: "İmzayı temizle",
    photo: "Teslim fotoğrafı",
    note: "Not",
    recipientRequired: "Teslim alan kişinin adı zorunludur.",
    signatureRequired: "İmza zorunludur.",
  },
  expense: {
    kind: "Tür",
    amount: "Tutar",
    currency: "Para birimi",
    date: "Tarih",
    receipt: "Fiş fotoğrafı",
    description: "Açıklama",
    amountInvalid: "Geçerli bir tutar girin.",
    note: "Masraf ofis onayına gider. Onaylanana kadar cariye yazılmaz.",
  },
  collection: {
    note: "Müşteri carisine alacak, hesabınıza borç yazılır; dekont fotoğrafı sefere eklenir.",
  },
  expenseKind: { FUEL: "Yakıt", TOLL: "Geçiş", PER_DIEM: "Harcırah", OTHER: "Diğer" },
  expenseStatus: {
    PENDING: "Onay bekliyor",
    APPROVED: "Onaylandı",
    REJECTED: "Reddedildi",
  },
  location: {
    toggle: "Konumumu paylaş",
    note: "Açıksa sefer işlemlerinize konum eklenir ve yükte veya yoldayken uygulama açıkken 5 dakikada bir konum gönderilir. Uygulama kapalıyken konum alınmaz.",
  },
  review: {
    driver: "Sürücü",
    receipt: "Fiş",
    approve: "Onayla",
    reject: "Reddet",
    rejectNote: "Red nedeni",
  },
  link: {
    label: "Sürücü uygulaması hesabı",
    none: "Bağlı değil",
    email: "Kullanıcı e-postası",
    help: "Kullanıcının Sürücü rolü olmalıdır. Boş bırakılırsa bağlantı kaldırılır.",
  },
  pwa: {
    updateReady: "Uygulamanın yeni sürümü hazır.",
    updateApply: "Yenile",
    unsupported:
      "Bu cihazın sürümü desteklenmiyor (en az iOS 16.4 veya Android 10). Bildirimler ve bazı özellikler çalışmayabilir.",
    installTitle: "Bildirim almak için uygulamayı ana ekrana ekleyin",
    installSteps:
      'Safari\'de alttaki Paylaş düğmesine dokunun, "Ana Ekrana Ekle"yi seçin, sonra uygulamayı ana ekrandaki simgeden açın.',
    installDismiss: "Anladım",
  },
  account: {
    open: "Hesap aç",
    openTitle: "Şoför hesabı aç",
    openSubmit: "Davet gönder",
    openHelp: "Yalnız sürücü rolüyle açılır; şoföre şifre belirleme bağlantısı gider.",
    close: "Hesabı kapat",
    closeTitle: "Şoför hesabını kapat",
    closeBody:
      "{{email}} hesabı kapatılır, açık oturumları sonlanır ve kayıtla bağı kaldırılır. Geçmiş kayıtlar silinmez.",
  },
};
