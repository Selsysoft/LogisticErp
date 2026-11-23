package org.ece.blackrose.shipment.service;

import java.util.ArrayList;
import java.util.List;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer listesinin süzgeçli tüm satırları (P6-B7). Liste servisiyle aynı süzgeç, iş yeri kapsamı ve
 * {@code FINANCIAL_VIEW} maskesi (tutar hücreleri izinsiz kullanıcıda boş) uygulanır; sayfalama
 * yoktur, en çok {@value TableDownload#MAX_ROWS} satır (fazlası 422).
 */
@Service
public class ShipmentExportService {

  /** Kimlik listesi PostgreSQL parametre sınırına takılmasın diye dilimli okunur. */
  static final int BATCH = 1000;

  private final ShipmentListService list;
  private final ShipmentViews views;

  public ShipmentExportService(ShipmentListService list, ShipmentViews views) {
    this.list = list;
    this.views = views;
  }

  @Transactional(readOnly = true)
  public Table table(ShipmentListService.Filter filter) {
    Page<Shipment> first = list.list(filter, PageRequest.of(0, BATCH));
    TableDownload.requireWithinLimit((int) Math.min(first.getTotalElements(), Integer.MAX_VALUE));
    List<ShipmentSummary> all = new ArrayList<>(views.summaries(first.getContent()));
    for (int page = 1; page < first.getTotalPages(); page++) {
      all.addAll(views.summaries(list.list(filter, PageRequest.of(page, BATCH)).getContent()));
    }
    List<List<Object>> rows = new ArrayList<>();
    for (ShipmentSummary s : all) {
      List<Object> row = new ArrayList<>();
      row.add(s.number());
      row.add(s.accountName());
      row.add(s.status() == null ? null : s.status().name());
      row.add(s.origin());
      row.add(s.destination());
      row.add(s.plannedPickup() == null ? null : s.plannedPickup().toString());
      row.add(s.plannedDelivery() == null ? null : s.plannedDelivery().toString());
      row.add(s.net() == null ? null : s.net().amount());
      row.add(s.net() == null ? null : s.net().currency());
      row.add(s.total() == null ? null : s.total().amount());
      row.add(String.join(", ", s.vehiclePlates()));
      row.add(String.join(", ", s.trailerPlates()));
      row.add(String.join(", ", s.driverNames()));
      row.add(s.tonnage());
      rows.add(row);
    }
    return new Table(
        "Sefer listesi",
        "Süzgeçli tüm satırlar",
        List.of(
            "No",
            "Cari",
            "Durum",
            "Çıkış",
            "Varış",
            "Planlı yükleme",
            "Planlı teslim",
            "Net tutar",
            "Para birimi",
            "Toplam",
            "Araçlar",
            "Dorseler",
            "Sürücüler",
            "Tonaj"),
        rows);
  }
}
