-- DA-20b P1 (2026-12-03, kullanıcı kararı 4): sabit giderin tek kaynağı aracın poliçe kaydıdır.
-- Poliçe (kasko, trafik, CMR, MTV, muayene) girilince araç kapsamlı bir sabit gider tanımı üretilir
-- (source = POLICY, vehicle_policy_id); fesihte tanımın bitişi fesih günü olur, iptalde tanım silinir.
-- Poliçeden gelen tanım sabit gider ekranında salt okunurdur. Muayene poliçe türü olur (belgesi
-- INSPECTION). Mevcut etkin poliçeler için tanımlar bu göçte üretilir (yıllık karşılık = tutar ×
-- 365 ÷ poliçe günü).

ALTER TABLE vehicle_policy DROP CONSTRAINT vehicle_policy_type_ck;
ALTER TABLE vehicle_policy
    ADD CONSTRAINT vehicle_policy_type_ck
        CHECK (policy_type IN ('TRAFFIC_INSURANCE', 'CASCO', 'CMR_INSURANCE', 'MTV', 'INSPECTION'));

ALTER TABLE fixed_cost_definition
    ADD COLUMN source            VARCHAR(10) NOT NULL DEFAULT 'MANUAL',
    ADD COLUMN vehicle_policy_id UUID REFERENCES vehicle_policy (id);

ALTER TABLE fixed_cost_definition
    ADD CONSTRAINT fixed_cost_definition_source_ck CHECK (source IN ('MANUAL', 'POLICY')),
    ADD CONSTRAINT fixed_cost_definition_policy_ck
        CHECK ((source = 'POLICY') = (vehicle_policy_id IS NOT NULL));

CREATE UNIQUE INDEX fixed_cost_definition_policy_uq ON fixed_cost_definition (vehicle_policy_id)
    WHERE deleted = FALSE;

INSERT INTO fixed_cost_definition (id, scope, vehicle_id, driver_id, company_id, kind, label, amount,
                                   currency, period, valid_from, valid_to, source,
                                   vehicle_policy_id, created_by, created_at, updated_by,
                                   updated_at, deleted)
SELECT gen_random_uuid(),
       'VEHICLE',
       p.vehicle_id,
       NULL,
       p.company_id,
       CASE WHEN p.policy_type IN ('MTV', 'INSPECTION') THEN 'TOLL_TAX_INSPECTION'
            ELSE 'INSURANCE_KASKO' END,
       CASE p.policy_type
           WHEN 'CASCO' THEN 'Kasko'
           WHEN 'TRAFFIC_INSURANCE' THEN 'Trafik sigortası'
           WHEN 'CMR_INSURANCE' THEN 'CMR sigortası'
           WHEN 'MTV' THEN 'MTV'
           ELSE 'Muayene' END
           || COALESCE(' · ' || p.policy_no, ''),
       ROUND(p.amount * 365 / (p.end_date - p.start_date + 1), 4),
       p.currency,
       'YEAR',
       p.start_date,
       COALESCE(p.terminated_on, p.end_date),
       'POLICY',
       p.id,
       'flyway',
       now(),
       'flyway',
       now(),
       FALSE
FROM vehicle_policy p
WHERE p.status = 'ACTIVE'
  AND p.deleted = FALSE;
