package org.ece.blackrose.common.changelog;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.ece.blackrose.common.changelog.EntityChangeLogDtos.EntityChangeLogResponse;
import org.ece.blackrose.common.security.FinancialMask;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç, sürücü ve tarife alan düzeyi değişiklik günlüğü (P9-B1, 05 §1.11); sefer günlüğüyle aynı
 * yapı: alan, eski, yeni, kim, ne zaman. Yazım çağıranın işleminde yapılır; değişmeyen alan
 * yazılmaz. Kişisel alanda değer saklanmaz. Okuma yetkisi ve kapsam denetimi çağıranın işidir.
 */
@Service
public class EntityChangeLogService {

  private final EntityChangeLogRepository logs;

  public EntityChangeLogService(EntityChangeLogRepository logs) {
    this.logs = logs;
  }

  /** Önceki ve sonraki görüntüyü karşılaştırır; değişen her alana satır yazar, sayısını döner. */
  @Transactional(propagation = Propagation.MANDATORY)
  public int record(
      ChangeSubject subject, UUID entityId, FieldSnapshot before, FieldSnapshot after) {
    int written = 0;
    for (var entry : after.entries().entrySet()) {
      FieldSnapshot.Entry previous = before.entries().get(entry.getKey());
      String oldText = previous == null ? null : previous.text();
      if (write(
          subject,
          entityId,
          entry.getKey(),
          oldText,
          entry.getValue().text(),
          entry.getValue().sensitivity())) {
        written++;
      }
    }
    return written;
  }

  /** Tek olay (satır ekleme/silme gibi): alan adı ve eski/yeni değer. */
  @Transactional(propagation = Propagation.MANDATORY)
  public boolean record(
      ChangeSubject subject, UUID entityId, String field, Object oldValue, Object newValue) {
    return write(
        subject,
        entityId,
        field,
        FieldSnapshot.format(oldValue),
        FieldSnapshot.format(newValue),
        Sensitivity.NORMAL);
  }

  /** Kartın günlüğü, eskiden yeniye. Mali alanlar mali izni olmayana gösterilmez. */
  @Transactional(readOnly = true)
  public List<EntityChangeLogResponse> list(ChangeSubject subject, UUID entityId) {
    boolean financial = FinancialMask.visible();
    return logs.findByEntityTypeAndEntityIdOrderByCreatedAtAscIdAsc(subject, entityId).stream()
        .map(
            row -> {
              boolean hidden =
                  row.getSensitivity() == Sensitivity.PERSONAL
                      || (row.getSensitivity() == Sensitivity.FINANCIAL && !financial);
              return new EntityChangeLogResponse(
                  row.getId(),
                  row.getField(),
                  hidden ? null : row.getOldValue(),
                  hidden ? null : row.getNewValue(),
                  hidden,
                  row.getCreatedBy(),
                  row.getCreatedAt());
            })
        .toList();
  }

  private boolean write(
      ChangeSubject subject,
      UUID entityId,
      String field,
      String oldText,
      String newText,
      Sensitivity sensitivity) {
    if (Objects.equals(oldText, newText)) {
      return false;
    }
    boolean personal = sensitivity == Sensitivity.PERSONAL;
    logs.save(
        new EntityChangeLog(
            subject,
            entityId,
            field,
            personal ? null : oldText,
            personal ? null : newText,
            sensitivity));
    return true;
  }
}
