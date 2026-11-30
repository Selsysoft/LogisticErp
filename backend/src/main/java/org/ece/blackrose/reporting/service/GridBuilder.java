package org.ece.blackrose.reporting.service;

import java.util.ArrayList;
import java.util.List;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.reporting.web.ManagementReportDtos.GridColumn;
import org.ece.blackrose.reporting.web.ManagementReportDtos.ManagementReportKind;
import org.ece.blackrose.reporting.web.ManagementReportDtos.ReportGrid;

/**
 * Yönetim raporu tablosu kurucusu (P11-B56). Mali sütunlar {@code financial} işaretlenir; oturumda
 * {@code FINANCIAL_VIEW} yoksa sütun, satır hücreleri ve toplamdan çıkarılır.
 */
final class GridBuilder {

  private record Col(String id, String label, String type, boolean financial) {}

  private final List<Col> columns = new ArrayList<>();
  private final List<Object[]> rows = new ArrayList<>();
  private final List<String> notes = new ArrayList<>();
  private Object[] totals;

  GridBuilder text(String id, String label) {
    columns.add(new Col(id, label, "text", false));
    return this;
  }

  GridBuilder date(String id, String label) {
    columns.add(new Col(id, label, "date", false));
    return this;
  }

  GridBuilder number(String id, String label) {
    columns.add(new Col(id, label, "number", false));
    return this;
  }

  GridBuilder percent(String id, String label) {
    columns.add(new Col(id, label, "percent", false));
    return this;
  }

  GridBuilder money(String id, String label) {
    columns.add(new Col(id, label, "money", true));
    return this;
  }

  /** Mali izne bağlı ama tutar olmayan sütun (pay %, değişim %, sınıf vb.). */
  GridBuilder financialPercent(String id, String label) {
    columns.add(new Col(id, label, "percent", true));
    return this;
  }

  GridBuilder financialText(String id, String label) {
    columns.add(new Col(id, label, "text", true));
    return this;
  }

  GridBuilder row(Object... cells) {
    if (cells.length != columns.size()) {
      throw new IllegalStateException(
          "Satır hücre sayısı sütun sayısına eşit olmalı: " + cells.length);
    }
    rows.add(cells);
    return this;
  }

  GridBuilder totals(Object... cells) {
    this.totals = cells;
    return this;
  }

  GridBuilder note(String text) {
    notes.add(text);
    return this;
  }

  int columnCount() {
    return columns.size();
  }

  int size() {
    return rows.size();
  }

  ReportGrid build(ManagementReportKind kind, String title, String period) {
    boolean money = FinancialMask.visible();
    List<Integer> keep = new ArrayList<>();
    List<GridColumn> shown = new ArrayList<>();
    for (int i = 0; i < columns.size(); i++) {
      Col c = columns.get(i);
      if (money || !c.financial()) {
        keep.add(i);
        shown.add(new GridColumn(c.id(), c.label(), c.type()));
      }
    }
    List<List<Object>> out = new ArrayList<>();
    for (Object[] r : rows) {
      out.add(pick(r, keep));
    }
    List<Object> total = totals == null ? null : pick(totals, keep);
    List<String> shownNotes = new ArrayList<>(notes);
    if (!money) {
      shownNotes.add("Mali sütunlar yetkiniz olmadığı için gösterilmiyor.");
    }
    return new ReportGrid(kind, title, period, shown, out, total, shownNotes);
  }

  private static List<Object> pick(Object[] cells, List<Integer> keep) {
    List<Object> out = new ArrayList<>();
    for (int i : keep) {
      out.add(cells[i]);
    }
    return out;
  }
}
