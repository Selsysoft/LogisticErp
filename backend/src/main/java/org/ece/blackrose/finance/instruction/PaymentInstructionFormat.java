package org.ece.blackrose.finance.instruction;

import org.ece.blackrose.finance.instruction.PaymentInstructionService.InstructionBatch;
import org.ece.blackrose.reporting.service.TableExporter.Table;

/**
 * Talimat dosyası üreticisi (DA 13.4). Bugün yalnız nötr liste ({@link
 * NeutralPaymentInstructionFormat}, {@code NEUTRAL}) vardır; bankanın toplu talimat dosya biçimi
 * gelince (13.3 ile aynı bankalar) yeni bir {@code @Component} gerçekleme eklenir ve uçta {@code
 * layout} adıyla seçilir.
 */
public interface PaymentInstructionFormat {

  /** Uçtaki {@code layout} değeri (büyük harf). */
  String id();

  /** Talimatların tablo hâli; hücre kaçışı (formül) dışa aktarımda {@code TableExporter}'dadır. */
  Table table(InstructionBatch batch);
}
