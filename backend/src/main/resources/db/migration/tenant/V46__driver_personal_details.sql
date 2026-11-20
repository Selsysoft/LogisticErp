-- DA-2 2.4, 2.10, 2.11 · Sürücü kartı: işe giriş, uyruk, T.C. kimlik no ve adres (KVKK).
-- Kimlik no ve adres yalnız PersonalDataProtector ile yazılır: *_enc (AES-GCM hex), *_hash (HmacSHA256,
-- tekillik/arama), *_masked (listede gösterilen). Düz metin kolon yok. Sürücü ücreti DA-9'da (burada yok).
-- driver.branch_id zorunlu: sürücünün şirketi iş yerinden türetilir (MX5 D15).

ALTER TABLE driver
    ADD COLUMN hire_date          DATE,
    ADD COLUMN nationality        CHAR(2),
    ADD COLUMN national_id_enc    TEXT,
    ADD COLUMN national_id_hash   CHAR(64),
    ADD COLUMN national_id_masked VARCHAR(20),
    ADD COLUMN address_enc        TEXT,
    ADD CONSTRAINT driver_nationality_ck CHECK (nationality IS NULL OR nationality ~ '^[A-Z]{2}$'),
    ADD CONSTRAINT driver_national_id_ck CHECK (
        (national_id_enc IS NULL) = (national_id_hash IS NULL)
        AND (national_id_enc IS NULL) = (national_id_masked IS NULL));
CREATE UNIQUE INDEX driver_national_id_uq ON driver (national_id_hash)
    WHERE national_id_hash IS NOT NULL AND deleted = FALSE;

-- Veri düzeltme: iş yerisiz sürücüler (silinmişler dahil; kısıt tüm satırlara uygulanır) en eski etkin iş
-- yerine; etkin yoksa en eski silinmemiş (pasif) iş yerine. Silinmemiş iş yeri hiç yoksa ve iş yerisiz sürücü
-- varsa varsayılan şirkette "Merkez" iş yeri açılır (kod BranchService ile aynı IY-#### dizisinden).
-- Sürücü yoksa iş yeri açılmaz.
DO $$
DECLARE
    v_branch  UUID;
    v_company UUID;
    v_next    BIGINT;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM driver WHERE branch_id IS NULL) THEN
        RETURN;
    END IF;

    SELECT id INTO v_branch
      FROM branch
     WHERE deleted = FALSE
     ORDER BY active DESC, created_at, id
     LIMIT 1;

    IF v_branch IS NULL THEN
        SELECT id INTO v_company
          FROM company
         ORDER BY deleted, is_default DESC, active DESC, created_at, id
         LIMIT 1;
        SELECT COALESCE(MAX(CAST(substring(code FROM 4) AS BIGINT)), 0) + 1 INTO v_next
          FROM branch
         WHERE code ~ '^IY-[0-9]{1,18}$';
        v_branch := gen_random_uuid();
        INSERT INTO branch (id, code, name, company_id, active, created_by, created_at, updated_by, updated_at)
        VALUES (v_branch,
                'IY-' || CASE WHEN v_next < 10000 THEN lpad(v_next::TEXT, 4, '0') ELSE v_next::TEXT END,
                'Merkez', v_company, TRUE, 'system', now(), 'system', now());
    END IF;

    UPDATE driver
       SET branch_id = v_branch, updated_by = 'system', updated_at = now()
     WHERE branch_id IS NULL;
END $$;

ALTER TABLE driver ALTER COLUMN branch_id SET NOT NULL;
CREATE INDEX driver_branch_idx ON driver (branch_id) WHERE deleted = FALSE;
