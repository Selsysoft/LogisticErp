package org.ece.blackrose.finance.instruction;

import java.util.ArrayList;
import java.util.List;
import org.ece.blackrose.finance.instruction.PaymentInstructionService.InstructionBatch;
import org.ece.blackrose.finance.instruction.PaymentInstructionService.InstructionLine;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.springframework.stereotype.Component;

/** Bankadan bağımsız talimat listesi: IBAN, alıcı, tutar, para birimi, açıklama, vade. */
@Component
public class NeutralPaymentInstructionFormat implements PaymentInstructionFormat {

  public static final String ID = "NEUTRAL";

  static final List<String> HEADERS =
      List.of(
          "Sıra",
          "Alıcı IBAN",
          "Alıcı adı",
          "Tutar",
          "Para birimi",
          "Açıklama",
          "Vade",
          "Talep tarihi",
          "Kaynak",
          "Belge no",
          "Durum");

  @Override
  public String id() {
    return ID;
  }

  @Override
  public Table table(InstructionBatch batch) {
    List<List<Object>> rows = new ArrayList<>();
    long order = 1;
    for (InstructionLine line : batch.lines()) {
      List<Object> row = new ArrayList<>();
      row.add(order++);
      row.add(line.iban() == null ? (line.self() ? "Ödeyen girecek" : "IBAN YOK") : line.iban());
      row.add(line.holder());
      row.add(line.amount());
      row.add(line.currency());
      row.add(line.description());
      row.add(line.dueDate() == null ? "" : line.dueDate().toString());
      row.add(line.requestedOn() == null ? "" : line.requestedOn().toString());
      row.add(source(line));
      row.add(line.referenceNo());
      row.add(line.status().name().equals("INSTRUCTED") ? "Talimat verildi" : "Onaylandı");
      rows.add(row);
    }
    List<Object> totals = new ArrayList<>();
    totals.add("Toplam");
    totals.add("");
    totals.add(batch.lines().size() + " ödeme");
    totals.add(batch.total());
    totals.add(batch.currency());
    for (int i = totals.size(); i < HEADERS.size(); i++) {
      totals.add("");
    }
    String subtitle =
        "Ödeyen hesap: "
            + batch.bankAccountName()
            + (batch.bankName() == null ? "" : " · " + batch.bankName())
            + (batch.debitIban() == null ? "" : " · " + batch.debitIban())
            + " · "
            + batch.currency();
    return new Table("Ödeme Talimat Listesi", subtitle, HEADERS, rows).withTotals(totals);
  }

  private static String source(InstructionLine line) {
    return switch (line.sourceType()) {
      case ADVANCE_REQUEST -> "Avans talebi";
      case DRIVER_EXPENSE -> "Sürücü masrafı";
      case PAYMENT_REQUEST -> "Ödeme talebi";
      case RISK_LIMIT -> "Risk limiti";
    };
  }
}
