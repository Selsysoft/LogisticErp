package org.ece.blackrose.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.common.error.ApiError;
import org.ece.blackrose.common.error.GlobalExceptionHandler;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * D-28: HTTP isteğinden gelen kiracı bağlantısında {@code statement_timeout} sunucuda etkin; dışa
 * aktarımda ve istek dışı işte yok; havuza dönen bağlantıda kalmaz.
 */
class StatementTimeoutIT extends AbstractIntegrationTest {

  @Autowired TenantRepository tenants;
  @Autowired TransactionTemplate transactions;
  @Autowired JdbcTemplate jdbc;
  @PersistenceContext EntityManager entityManager;
  @Autowired GlobalExceptionHandler errors;

  @AfterEach
  void clear() {
    RequestContextHolder.resetRequestAttributes();
    TenantContext.clear();
  }

  @Test
  void istekteSinirDisaAktarimdaVeIsteYokHavuzaSizmaz() throws Exception {
    String code = "stmt-" + Long.toString(System.nanoTime(), 36);
    createTenant(code);
    TenantContext.set(code, tenants.findByCode(code).orElseThrow().getSchemaName());

    request("/api/v1/shipment/shipments");
    assertThat(timeout()).isEqualTo("30s");
    request("/api/v1/shipment/shipments/export");
    assertThat(timeout()).isEqualTo("0");
    RequestContextHolder.resetRequestAttributes();
    assertThat(timeout()).isEqualTo("0");

    request("/api/v1/shipment/shipments");
    assertThat(timeout()).isEqualTo("30s");
    // Havuzdaki her bağlantı sıfırlanmış döner (test havuzu 5 bağlantı).
    for (int i = 0; i < 12; i++) {
      assertThat(jdbc.queryForObject("show statement_timeout", String.class)).isEqualTo("0");
    }
  }

  /**
   * Süre sınırını aşan sorgu (PostgreSQL 57014) hem JPA hem JDBC yolunda kullanıcıya 500 değil 503
   * {@code QUERY_TIMEOUT} döner.
   */
  @Test
  void zamanAsimi503QueryTimeoutDoner() {
    Exception viaJpa =
        catchException(
            () ->
                transactions.executeWithoutResult(
                    status -> {
                      entityManager
                          .createNativeQuery("set local statement_timeout = 50")
                          .executeUpdate();
                      entityManager.createNativeQuery("select pg_sleep(2)").getSingleResult();
                    }));
    Exception viaJdbc =
        catchException(
            () ->
                jdbc.execute(
                    (ConnectionCallback<Void>)
                        connection -> {
                          try (var statement = connection.createStatement()) {
                            statement.execute("set statement_timeout = 50");
                            try {
                              statement.execute("select pg_sleep(2)");
                            } finally {
                              statement.execute("reset statement_timeout");
                            }
                          }
                          return null;
                        }));

    for (Exception ex : new Exception[] {viaJpa, viaJdbc}) {
      assertThat(ex).isNotNull();
      ResponseEntity<ApiError> response = respond(ex);
      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
      assertThat(response.getBody().code()).isEqualTo("QUERY_TIMEOUT");
    }
  }

  /** Spring MVC'nin yaptığı gibi en özel {@code @ExceptionHandler} yöntemini seçer. */
  @SuppressWarnings("unchecked")
  private ResponseEntity<ApiError> respond(Exception ex) {
    var resolver =
        new org.springframework.web.method.annotation.ExceptionHandlerMethodResolver(
            GlobalExceptionHandler.class);
    var method = resolver.resolveMethodByThrowable(ex);
    try {
      method.setAccessible(true);
      return (ResponseEntity<ApiError>) method.invoke(errors, ex);
    } catch (ReflectiveOperationException reflection) {
      throw new IllegalStateException(reflection);
    }
  }

  private String timeout() {
    return transactions.execute(
        status ->
            (String) entityManager.createNativeQuery("show statement_timeout").getSingleResult());
  }

  private static void request(String uri) {
    RequestContextHolder.setRequestAttributes(
        new ServletRequestAttributes(new MockHttpServletRequest("GET", uri)));
  }
}
