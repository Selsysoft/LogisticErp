-- Kurulum yeniden denemesi (DA 0.9) oluşturmada seçilen planı ve deneme süresini kullanır.
ALTER TABLE tenant
    ADD COLUMN provisioning_plan_code  VARCHAR(32),
    ADD COLUMN provisioning_trial_days INTEGER;
