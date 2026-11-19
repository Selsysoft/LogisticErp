-- Şifre/2FA sıfırlaması ve kurtarma, SaaS yöneticisinin açık oturumlarını (JWT) geçersiz kılar.
ALTER TABLE saas_admin
    ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;
