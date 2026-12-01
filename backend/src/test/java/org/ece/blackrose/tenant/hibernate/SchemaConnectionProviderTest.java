package org.ece.blackrose.tenant.hibernate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

/**
 * D-28: süre sınırı konmuş bağlantı havuza sınırla dönmez. {@code reset statement_timeout}
 * başarısız olursa bağlantı havuzdan atılır ve şema yine admin'e alınmaya çalışılır.
 */
class SchemaConnectionProviderTest {

  private final StatementTimeoutPolicy policy = mock(StatementTimeoutPolicy.class);
  private final Connection connection = mock(Connection.class);
  private final Statement statement = mock(Statement.class);

  SchemaConnectionProviderTest() throws SQLException {
    when(connection.createStatement()).thenReturn(statement);
    when(policy.currentMillis()).thenReturn(30_000L);
  }

  @Test
  void normalReleaseResetsTimeoutAndSchemaThenReturnsToPool() throws SQLException {
    DataSource dataSource = mock(DataSource.class);
    when(dataSource.getConnection()).thenReturn(connection);
    SchemaConnectionProvider provider = new SchemaConnectionProvider(dataSource, policy);

    provider.releaseConnection("t1", provider.getConnection("t1"));

    verify(statement).execute("set statement_timeout = 30000");
    verify(statement).execute("reset statement_timeout");
    verify(connection).setSchema(TenantIdentifierResolver.ADMIN_SCHEMA);
    verify(connection).close();
    verify(connection, never()).abort(any());
  }

  @Test
  void failedResetEvictsHikariConnectionAndStillResetsSchema() throws SQLException {
    HikariDataSource dataSource = mock(HikariDataSource.class);
    when(dataSource.getConnection()).thenReturn(connection);
    SchemaConnectionProvider provider = new SchemaConnectionProvider(dataSource, policy);
    Connection borrowed = provider.getConnection("t1");
    SQLException resetFailure = new SQLException("reset failed", "XX000");
    when(statement.execute("reset statement_timeout")).thenThrow(resetFailure);

    assertThatThrownBy(() -> provider.releaseConnection("t1", borrowed)).isSameAs(resetFailure);

    verify(connection).setSchema(TenantIdentifierResolver.ADMIN_SCHEMA);
    verify(dataSource).evictConnection(connection);
    verify(connection, never()).close();
  }

  @Test
  void failedHikariEvictionFallsBackToAbort() throws SQLException {
    HikariDataSource dataSource = mock(HikariDataSource.class);
    when(dataSource.getConnection()).thenReturn(connection);
    doThrow(new ClassCastException("wrapped")).when(dataSource).evictConnection(connection);
    SchemaConnectionProvider provider = new SchemaConnectionProvider(dataSource, policy);
    Connection borrowed = provider.getConnection("t1");
    when(statement.execute("reset statement_timeout")).thenThrow(new SQLException("reset"));

    assertThatThrownBy(() -> provider.releaseConnection("t1", borrowed))
        .isInstanceOf(SQLException.class);

    verify(connection).abort(any());
    verify(connection).close();
  }

  @Test
  void failedResetAbortsConnectionOnOtherPools() throws SQLException {
    DataSource dataSource = mock(DataSource.class);
    when(dataSource.getConnection()).thenReturn(connection);
    SchemaConnectionProvider provider = new SchemaConnectionProvider(dataSource, policy);
    Connection borrowed = provider.getConnection("t1");
    SQLException resetFailure = new SQLException("reset failed", "XX000");
    when(statement.execute("reset statement_timeout")).thenThrow(resetFailure);
    SQLException schemaFailure = new SQLException("schema failed");
    doThrow(schemaFailure).when(connection).setSchema(TenantIdentifierResolver.ADMIN_SCHEMA);
    doThrow(new SQLException("already closed")).when(connection).close();
    doThrow(new SQLException("abort failed")).when(connection).abort(any());

    assertThatThrownBy(() -> provider.releaseConnection("t1", borrowed))
        .isSameAs(resetFailure)
        .satisfies(ex -> assertThat(ex.getSuppressed()).containsExactly(schemaFailure));

    verify(connection).abort(any());
    verify(connection).close();
  }

  @Test
  void untimedConnectionOnlyResetsSchema() throws SQLException {
    DataSource dataSource = mock(DataSource.class);
    when(dataSource.getConnection()).thenReturn(connection);
    when(policy.currentMillis()).thenReturn(0L);
    SchemaConnectionProvider provider = new SchemaConnectionProvider(dataSource, policy);

    provider.releaseConnection("t1", provider.getConnection("t1"));

    verify(connection, never()).createStatement();
    verify(connection).setSchema(TenantIdentifierResolver.ADMIN_SCHEMA);
    verify(connection).close();
  }

  @Test
  void failedSetupClosesConnection() throws SQLException {
    DataSource dataSource = mock(DataSource.class);
    when(dataSource.getConnection()).thenReturn(connection);
    SQLException setupFailure = new SQLException("set failed");
    when(statement.execute("set statement_timeout = 30000")).thenThrow(setupFailure);
    SchemaConnectionProvider provider = new SchemaConnectionProvider(dataSource, policy);

    assertThatThrownBy(() -> provider.getConnection("t1")).isSameAs(setupFailure);
    verify(connection).close();
  }
}
