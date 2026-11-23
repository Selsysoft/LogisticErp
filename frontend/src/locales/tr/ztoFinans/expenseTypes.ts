// ztoFinans ad alanı, "expenseTypes" parçası: Masraf Türleri (P6-Z3; ZTO Views/ExpenseTypes/
// {Index, Add}.cshtml). Sunucu yalnız listeleme ve ekleme sunar; düzenleme/pasife alma/silme yok.
export default {
  list: {
    title: "Masraf Türleri Listesi",
    newRecord: "Yeni Kayıt",
    name: "Ad",
    key: "Anahtar",
    empty: "Henüz masraf türü yok.",
    emptyAdd: "İlk masraf türünü ekleyin.",
  },
  form: {
    breadcrumbRoot: "Masraf Türleri",
    breadcrumbNew: "Ekleme",
    title: "Yeni Masraf Türü",
    name: "Ad",
    namePlaceholder: "Masraf türü adını yazın...",
    nameRequired: "Lütfen bir masraf türü adı girin!",
    duplicate: "Bu masraf türü adı zaten mevcut! Lütfen farklı bir ad girin.",
    available: "Bu masraf türü adı kullanılabilir.",
    submit: "Yeni Masraf Türü Oluştur",
    submitting: "Yeni Masraf Türü Oluşturuluyor",
    created: "Masraf türü başarıyla oluşturuldu.",
    error: "Hata oluştu: {{message}}",
  },
} as const;
