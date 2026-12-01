package org.ece.blackrose.tenant.hibernate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** D-28: istek kaynaklı kiracı sorgularına deyim süresi sınırı; dışa aktarım ve işler muaf. */
class StatementTimeoutPolicyTest {

  private static final List<String> EXEMPT = List.of("/**/export", "/**/export/**", "/**/pdf");

  @AfterEach
  void clear() {
    RequestContextHolder.resetRequestAttributes();
  }

  @Test
  void istekteSinirVarDisaAktarimdaVeIsteYok() {
    StatementTimeoutPolicy policy = new StatementTimeoutPolicy(Duration.ofSeconds(30), EXEMPT);

    assertThat(policy.currentMillis()).isZero();
    request("", "/api/v1/shipment/shipments");
    assertThat(policy.currentMillis()).isEqualTo(30_000);
    request("", "/api/v1/shipment/shipments/export");
    assertThat(policy.currentMillis()).isZero();
    request("/app", "/app/api/v1/reports/management/export");
    assertThat(policy.currentMillis()).isZero();
    request("", "/api/v1/shipment/invoices/42/pdf");
    assertThat(policy.currentMillis()).isZero();
    request("", "/api/v1/shipment/shipments/exporter");
    assertThat(policy.currentMillis()).isEqualTo(30_000);
  }

  @Test
  void sifirSuresiKapatir() {
    request("", "/api/v1/shipment/shipments");
    assertThat(new StatementTimeoutPolicy(Duration.ZERO, EXEMPT).currentMillis()).isZero();
    assertThat(new StatementTimeoutPolicy(null, null).currentMillis()).isZero();
  }

  @Test
  void baglantiyaUygularVeGeriAlir() throws SQLException {
    request("", "/api/v1/shipment/shipments");
    DataSource dataSource = mock(DataSource.class);
    Connection connection = mock(Connection.class);
    Statement statement = mock(Statement.class);
    when(dataSource.getConnection()).thenReturn(connection);
    when(connection.createStatement()).thenReturn(statement);
    SchemaConnectionProvider provider =
        new SchemaConnectionProvider(
            dataSource, new StatementTimeoutPolicy(Duration.ofMillis(1500), EXEMPT));

    assertThat(provider.getConnection("tenant_x")).isSameAs(connection);
    verify(connection).setSchema("tenant_x");
    verify(statement).execute("set statement_timeout = 1500");

    provider.releaseConnection("tenant_x", connection);
    verify(statement).execute("reset statement_timeout");
    verify(connection).setSchema(TenantIdentifierResolver.ADMIN_SCHEMA);
    verify(connection).close();
  }

  @Test
  void muafBaglantidaKomutYok() throws SQLException {
    DataSource dataSource = mock(DataSource.class);
    Connection connection = mock(Connection.class);
    when(dataSource.getConnection()).thenReturn(connection);
    SchemaConnectionProvider provider =
        new SchemaConnectionProvider(
            dataSource, new StatementTimeoutPolicy(Duration.ofSeconds(30), EXEMPT));

    provider.getConnection("tenant_x");
    provider.releaseConnection("tenant_x", connection);

    verify(connection, never()).createStatement();
    verify(connection).close();
  }

  @Test
  void uygulamaHatasindaBaglantiKapanir() throws SQLException {
    request("", "/api/v1/shipment/shipments");
    DataSource dataSource = mock(DataSource.class);
    Connection connection = mock(Connection.class);
    Statement statement = mock(Statement.class);
    when(dataSource.getConnection()).thenReturn(connection);
    when(connection.createStatement()).thenReturn(statement);
    when(statement.execute(anyString())).thenThrow(new SQLException("bozuk"));
    SchemaConnectionProvider provider =
        new SchemaConnectionProvider(
            dataSource, new StatementTimeoutPolicy(Duration.ofSeconds(30), EXEMPT));

    assertThatThrownBy(() -> provider.getConnection("tenant_x")).hasMessage("bozuk");
    verify(connection).close();
  }

  private static void request(String contextPath, String uri) {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
    request.setContextPath(contextPath);
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
  }
}
