package org.ece.blackrose.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.orm.jpa.JpaSystemException;

/** P6-B6: eşzamanlı istekler 500 değil 409 alır; bilinen tekil dizin kendi kodunu taşır. */
class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

  @Test
  void optimisticAndPessimisticLockFailuresAre409() {
    for (Exception ex :
        new Exception[] {
          new ObjectOptimisticLockingFailureException("Account", "x"),
          new CannotAcquireLockException("deadlock"),
          new jakarta.persistence.OptimisticLockException("stale"),
          new jakarta.persistence.PessimisticLockException("locked")
        }) {
      ResponseEntity<ApiError> response = handler.handleConcurrency(ex);
      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
      assertThat(response.getBody().code()).isEqualTo("CONCURRENT_UPDATE");
    }
  }

  @Test
  void knownUniqueIndexKeepsItsCodeOthersAreGenericConflict() {
    DataIntegrityViolationException duplicate =
        new DataIntegrityViolationException(
            "x",
            new ConstraintViolationException(
                "dup", new SQLException("dup"), "trip_cost_leg_subcontract_uq"));
    ResponseEntity<ApiError> known = handler.handleConflict(duplicate);
    assertThat(known.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(known.getBody().code()).isEqualTo("COST_DUPLICATE");

    for (String name :
        new String[] {"vehicle_expense_fuel_line_uq", "vehicle_expense_fuel_receipt_uq"}) {
      ResponseEntity<ApiError> fuel =
          handler.handleConflict(
              new DataIntegrityViolationException(
                  "x", new ConstraintViolationException("dup", new SQLException("dup"), name)));
      assertThat(fuel.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
      assertThat(fuel.getBody().code()).isEqualTo("FUEL_STATEMENT_DUPLICATE_LINE");
    }

    ResponseEntity<ApiError> other =
        handler.handleConflict(new DataIntegrityViolationException("other"));
    assertThat(other.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(other.getBody().code()).isEqualTo("CONFLICT");
  }

  /**
   * D-28: deyim süre sınırı (PostgreSQL 57014) 500 değil 503 {@code QUERY_TIMEOUT}; Spring, JPA ve
   * Hibernate türleri ile başka sarmalayıcı içindeki 57014 nedeni aynı yanıtı alır.
   */
  @Test
  void queryTimeoutIs503WithItsOwnCode() {
    SQLException cancelled =
        new SQLException("canceling statement due to statement timeout", "57014");
    for (Exception ex :
        new Exception[] {
          new org.springframework.dao.QueryTimeoutException("timeout", cancelled),
          new jakarta.persistence.QueryTimeoutException("timeout"),
          new org.hibernate.QueryTimeoutException("timeout", cancelled, "select 1")
        }) {
      ResponseEntity<ApiError> response = handler.handleQueryTimeout(ex);
      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
      assertThat(response.getBody().code()).isEqualTo("QUERY_TIMEOUT");
    }

    ResponseEntity<ApiError> wrapped =
        handler.handleUnexpected(
            new JpaSystemException(new RuntimeException("wrapped", cancelled)));
    assertThat(wrapped.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(wrapped.getBody().code()).isEqualTo("QUERY_TIMEOUT");

    ResponseEntity<ApiError> other =
        handler.handleUnexpected(
            new InvalidDataAccessResourceUsageException(
                "bad", new SQLException("syntax", "42601")));
    assertThat(other.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    assertThat(other.getBody().code()).isEqualTo("INTERNAL_ERROR");
  }
}
