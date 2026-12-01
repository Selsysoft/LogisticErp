-- D-28 (2026-11-30) · Yük ölçümü (docs/devreye-alma/yurutme/YUK_OLCUMU.md) sonrası eksik
-- indeksler. Yalnız indeks; veri ve davranış değişmez. Sefer araması ve "fatura belgesi yok"
-- sorgusundaki asıl düzeltme sorgu biçimindedir (başlık/kalem bağı ayrı alt sorgu).
-- Metin araması (lower(translate(..)) like '%x%') için pg_trgm eklenmedi: şema-başına-kiracıda
-- uzantı tek şemaya kurulur ve diğer kiracılar işleç sınıfını göremez; düzeltilmiş sorgu 30 bin
-- seferde 85–150 ms'dir.

-- Toplu faturanın kalemleri, serbest bırakılanlar dahil (findBulkOfShipment silinmeyi süzmez;
-- freight_invoice_line_shipment_uq yalnız silinmemiş kalemi kapsar).
CREATE INDEX freight_invoice_line_shipment_idx ON freight_invoice_line (shipment_id)
    WHERE shipment_id IS NOT NULL;

-- Carinin faturaları (müşteri alacakları, ekstre, yaşlandırma).
CREATE INDEX freight_invoice_account_idx ON freight_invoice (account_id, invoice_date);

-- Taşeron okuması ve taşeron süzgeci (etap başına taşeron carisi).
CREATE INDEX shipment_leg_carrier_idx ON shipment_leg (carrier_account_id, planned_start)
    WHERE carrier_account_id IS NOT NULL AND deleted = FALSE;

-- Tedarikçi carisinin araç giderleri (yakıt istasyonu, ekstre eşleştirme).
CREATE INDEX vehicle_expense_supplier_idx ON vehicle_expense (supplier_account_id)
    WHERE supplier_account_id IS NOT NULL;

-- Sefer ayrıntısı ve kârlılıkta sefere bağlı sürücü harcaması, avans talebi ve arıza.
CREATE INDEX driver_expense_shipment_idx ON driver_expense (shipment_id)
    WHERE shipment_id IS NOT NULL;
CREATE INDEX driver_advance_request_shipment_idx ON driver_advance_request (shipment_id)
    WHERE shipment_id IS NOT NULL;
CREATE INDEX vehicle_breakdown_shipment_idx ON vehicle_breakdown (shipment_id)
    WHERE shipment_id IS NOT NULL;
