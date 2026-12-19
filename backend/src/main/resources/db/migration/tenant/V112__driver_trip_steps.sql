-- Şoför portalı F03 (sofor.md SFR-010…013): sefer adımları ve geri alma (düzeltme olayı).
-- Yeni olay türleri: ARRIVED_PICKUP, ARRIVED_DELIVERY, FINISHED, CORRECTION (kind VARCHAR(20) yeter).
ALTER TABLE driver_event
    ADD COLUMN stop_id           UUID REFERENCES shipment_stop (id),
    ADD COLUMN corrects_event_id UUID REFERENCES driver_event (id);
CREATE INDEX driver_event_created_idx ON driver_event (shipment_id, created_at);
