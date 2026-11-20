package org.ece.blackrose.crm.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.crm.domain.CrmTypes.QuoteDeliveryStatus;
import org.hibernate.annotations.SQLRestriction;

/** Teklifin bir alıcıya e-postayla gönderimi; gönderen ve zaman denetim alanlarındadır. */
@Entity
@Table(name = "quote_delivery")
@SQLRestriction("deleted = false")
public class QuoteDelivery extends AuditableEntity {

  @Id private UUID id;
  private UUID quoteId;
  private String recipient;
  private String subject;
  private String fileName;

  @Enumerated(EnumType.STRING)
  private QuoteDeliveryStatus status;

  protected QuoteDelivery() {}

  public QuoteDelivery(
      UUID quoteId, String recipient, String subject, String fileName, QuoteDeliveryStatus status) {
    this.id = UUID.randomUUID();
    this.quoteId = quoteId;
    this.recipient = recipient;
    this.subject = subject;
    this.fileName = fileName;
    this.status = status;
  }

  public UUID getId() {
    return id;
  }

  public UUID getQuoteId() {
    return quoteId;
  }

  public String getRecipient() {
    return recipient;
  }

  public String getSubject() {
    return subject;
  }

  public String getFileName() {
    return fileName;
  }

  public QuoteDeliveryStatus getStatus() {
    return status;
  }
}
