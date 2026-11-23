-- P6-B10 (4.3) · Araç operasyon durumu. Durum türetilir (etap/araç durumu/son teslim); bu tablo
-- yalnız yönetici/operasyonun elle üst yazımını ("Boş dönüşte", "Garajda") tutar. Araç başına
-- en fazla bir etkin satır; yeni etap atanınca satır silinmez, deleted = TRUE olur. Para yok.

CREATE TABLE vehicle_operation_status (
    id         UUID PRIMARY KEY,
    vehicle_id UUID         NOT NULL REFERENCES vehicle (id),
    status     VARCHAR(30)  NOT NULL,
    note       VARCHAR(200),
    set_at     TIMESTAMPTZ  NOT NULL,
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    deleted    BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT vehicle_operation_status_ck CHECK (status IN ('EMPTY_RETURN', 'AT_GARAGE'))
);
CREATE UNIQUE INDEX vehicle_operation_status_active_uq
    ON vehicle_operation_status (vehicle_id) WHERE NOT deleted;
