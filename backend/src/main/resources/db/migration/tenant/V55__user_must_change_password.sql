-- DA 3.14 · P4-B3. Yönetici şifre tanımlarken "ilk girişte değiştir" seçerse kullanıcı şifresini
-- değiştirene kadar kimlik ve şifre uçları dışındaki uçlar 403 PASSWORD_CHANGE_REQUIRED döner.
ALTER TABLE app_user
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
