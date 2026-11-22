-- P4b-B2b · sürücü izin talebi (asgari; kesinti 9.28 DA-9'da) ve DRIVER rolünün açılış yolu.
-- "İzinde" saklanmaz: bugünü kapsayan onaylı izin ya da driver.status=ON_LEAVE ile türetilir.
-- Şirket kapsamı bileşik FK (MX5); silme yerine durum (CANCELLED/REJECTED).

CREATE TABLE driver_leave_request (
    id                   UUID PRIMARY KEY,
    driver_id            UUID         NOT NULL REFERENCES driver (id),
    company_id           UUID         NOT NULL REFERENCES company (id),
    branch_id            UUID         NOT NULL,
    leave_type           VARCHAR(10)  NOT NULL,
    start_date           DATE         NOT NULL,
    end_date             DATE         NOT NULL,
    reason               VARCHAR(500),
    channel              VARCHAR(12)  NOT NULL,
    status               VARCHAR(12)  NOT NULL,
    reject_reason        VARCHAR(500),
    client_key           VARCHAR(100),
    requested_by_user_id UUID,
    requested_at         TIMESTAMPTZ  NOT NULL,
    decided_by_user_id   UUID,
    decided_at           TIMESTAMPTZ,
    version              BIGINT       NOT NULL DEFAULT 0,
    created_by           VARCHAR(254) NOT NULL,
    created_at           TIMESTAMPTZ  NOT NULL,
    updated_by           VARCHAR(254) NOT NULL,
    updated_at           TIMESTAMPTZ  NOT NULL,
    deleted              BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT driver_leave_request_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT driver_leave_request_type_ck CHECK (leave_type IN ('PAID', 'UNPAID')),
    CONSTRAINT driver_leave_request_dates_ck CHECK (end_date >= start_date),
    CONSTRAINT driver_leave_request_status_ck
        CHECK (status IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT driver_leave_request_channel_ck
        CHECK (channel IN ('DRIVER_WEB', 'DRIVER_PWA', 'OFFICE', 'PHONE')),
    CONSTRAINT driver_leave_request_reject_reason_ck
        CHECK (status <> 'REJECTED' OR reject_reason IS NOT NULL)
);
CREATE UNIQUE INDEX driver_leave_request_client_uq ON driver_leave_request (client_key)
    WHERE client_key IS NOT NULL;
CREATE INDEX driver_leave_request_driver_idx ON driver_leave_request (driver_id, start_date);
CREATE INDEX driver_leave_request_status_idx ON driver_leave_request (status, start_date);

-- Sürücü tarayıcıda "Hesabım"a açılır (kurulu PWA'da istemci /driver'a yönlendirir).
-- Elle değiştirilmiş açılış yolu korunur.
UPDATE role SET landing_path = '/hesabim' WHERE code = 'DRIVER' AND landing_path = '/driver';
