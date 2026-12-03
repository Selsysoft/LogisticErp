-- DA-20b P4 · Avans türü: maaşa mahsuben (SALARY), sefere özel (TRIP, ofisten verilende sefer
-- zorunlu; serviste 422 — eski sefersiz TRIP satırları güncellenebilsin diye CHECK yok) ve şirket adına
-- harcama (EXPENSE: sürücü şirket adına harcar; masrafın sorumluluğu masraf girişindeki paylaştırmayla
-- belirlenir: şirket → sefer gideri, müşteri → yansıtma, sürücü şahsi → hak edişten kesinti).
ALTER TABLE driver_advance_request DROP CONSTRAINT driver_advance_request_kind_ck;
ALTER TABLE driver_advance_request
    ADD CONSTRAINT driver_advance_request_kind_ck CHECK (kind IN ('TRIP', 'SALARY', 'EXPENSE'));
