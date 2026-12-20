// "translation" ad alanı: login.* anahtarları.
export default {
  title: "Giriş yap",
  tenantCode: "Firma kodu",
  email: "E-posta ya da kullanıcı adı",
  password: "Şifre",
  totpCode: "Doğrulama kodu",
  totpHint: "Doğrulayıcı uygulamanızdaki 6 haneli kodu girin.",
  submit: "Giriş yap",
  forgot: "Şifremi unuttum",
  passwordChanged: "Şifreniz değişti. Yeni şifrenizle giriş yapın.",
  // P4-UI3 (DA 3.14): yönetici "ilk girişte değiştir" dediyse giriş sonrası zorunlu ekran.
  mustChange: {
    title: "Şifrenizi değiştirin",
    info: "Yöneticiniz ilk girişte şifrenizi değiştirmenizi istedi. Devam etmek için yeni bir şifre belirleyin; ardından yeni şifrenizle yeniden giriş yaparsınız.",
    currentPassword: "Size verilen şifre",
    submit: "Şifreyi değiştir",
    logout: "Çıkış yap",
  },
  showPassword: "Şifreyi göster",
  hidePassword: "Şifreyi gizle",
  tagline: "Nakliye ve Lojistik Yönetim Sistemi",
  chainIntro: "Taşımanın her halkası tek zincirde.",
  chain: {
    quote: { title: "Teklif", description: "Tarife ve sözleşmeden fiyat, kabulde sefer." },
    plan: {
      title: "Planlama",
      description: "Çakışma ve belge kontrolüyle araç ve sürücü atama.",
    },
    load: { title: "Yükleme", description: "CMR ve irsaliye tek tıkla hazır." },
    transit: {
      title: "Yolda",
      description: "Sefer durumu ve istisnalar zaman çizelgesinde.",
    },
    delivery: { title: "Teslim", description: "Teslim kanıtı sefere bağlı kalır." },
    invoice: { title: "Fatura", description: "Teslim edilen seferden navlun faturası." },
    collection: { title: "Tahsilat", description: "Cari, vade ve ödeme planı otomatik." },
    profit: { title: "Kârlılık", description: "Her seferin geliri, gideri ve kârı." },
  },
};
