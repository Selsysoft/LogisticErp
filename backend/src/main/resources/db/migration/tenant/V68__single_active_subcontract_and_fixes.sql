-- P6-B6 (11.25, 11.26) · Finans tutarlılığı.

-- 1) Etap başına tek etkin taşeron gideri. Ters çevrilen/silinen satır deleted = TRUE olur
--    (TripCost.reverse), etkin satır = silinmemiş SUBCONTRACTOR satırı. Dolu kiracıda aynı etapta
--    birden çok etkin satır varsa göç durur ve etapları listeler: satırlar sefer ekranından
--    (ters kayıt/silme) ayıklanmadan dizin kurulmaz; veri sessizce değiştirilmez.
DO $$
DECLARE
    duplicates TEXT;
BEGIN
    SELECT string_agg(d.leg_id::text || ' (' || d.n || ' satır)', ', ' ORDER BY d.leg_id)
      INTO duplicates
      FROM (SELECT leg_id, count(*) AS n
              FROM trip_cost
             WHERE kind = 'SUBCONTRACTOR' AND deleted = FALSE AND leg_id IS NOT NULL
             GROUP BY leg_id
            HAVING count(*) > 1) d;
    IF duplicates IS NOT NULL THEN
        RAISE EXCEPTION 'V68: aynı etapta birden çok etkin taşeron gideri var; önce sefer ekranından düzeltin. Etaplar: %', duplicates;
    END IF;
END $$;

CREATE UNIQUE INDEX trip_cost_leg_subcontract_uq ON trip_cost (leg_id)
    WHERE kind = 'SUBCONTRACTOR' AND deleted = FALSE;

-- 2) Kur farkı / yaşlandırma FIFO dışlaması hareketin taşıma satırlarını (etkin olmayanlar dahil)
--    arar; V30'daki dizin yalnız etkin satırları kapsadığından her aday satırda tablo taranıyordu.
CREATE INDEX account_transfer_line_tx_idx ON account_transfer_line (account_transaction_id)
    WHERE deleted = FALSE;
