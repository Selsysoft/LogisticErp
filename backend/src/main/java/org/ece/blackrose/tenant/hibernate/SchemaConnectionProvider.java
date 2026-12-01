package org.ece.blackrose.tenant.hibernate;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import org.hibernate.engine.jdbc.connections.spi.MultiTenantConnectionProvider;
import org.springframework.stereotype.Component;

/**
 * Bağlantıyı istenen şemaya alır; havuza dönerken admin şemasına geri çeker. HTTP isteğinden gelen
 * bağlantıya deyim süre sınırı ({@link StatementTimeoutPolicy}) konur ve dönüşte kaldırılır.
 */
@Component
public class SchemaConnectionProvider implements MultiTenantConnectionProvider<String> {

  private final transient DataSource dataSource;
  private final transient StatementTimeoutPolicy timeoutPolicy;

  /** Süre sınırı konmuş bağlantılar (havuza dönüşte sıfırlanır). */
  private final transient Set<Connection> timed = ConcurrentHashMap.newKeySet();

  public SchemaConnectionProvider(DataSource dataSource, StatementTimeoutPolicy timeoutPolicy) {
    this.dataSource = dataSource;
    this.timeoutPolicy = timeoutPolicy;
  }

  @Override
  public Connection getAnyConnection() throws SQLException {
    return dataSource.getConnection();
  }

  @Override
  public void releaseAnyConnection(Connection connection) throws SQLException {
    connection.close();
  }

  @Override
  public Connection getConnection(String schema) throws SQLException {
    Connection connection = dataSource.getConnection();
    try {
      connection.setSchema(schema);
      long millis = timeoutPolicy.currentMillis();
      if (millis > 0) {
        execute(connection, "set statement_timeout = " + millis);
        timed.add(connection);
      }
      return connection;
    } catch (SQLException ex) {
      connection.close();
      throw ex;
    }
  }

  /**
   * Süre sınırını kaldırır, şemayı admin'e alır ve bağlantıyı havuza verir. {@code reset} başarısız
   * olursa bağlantı havuza sınırla dönmez, havuzdan atılır: havuzdan doğrudan bağlantı alan Flyway,
   * JdbcTemplate ve gece işleri muaf kalmalı. Şema her durumda geri alınmaya çalışılır.
   */
  @Override
  public void releaseConnection(String schema, Connection connection) throws SQLException {
    SQLException failure = null;
    boolean poisoned = false;
    if (timed.remove(connection)) {
      try {
        execute(connection, "reset statement_timeout");
      } catch (SQLException ex) {
        failure = ex;
        poisoned = true;
      }
    }
    try {
      connection.setSchema(TenantIdentifierResolver.ADMIN_SCHEMA);
    } catch (SQLException ex) {
      failure = merge(failure, ex);
    }
    if (poisoned) {
      discard(connection);
    } else {
      connection.close();
    }
    if (failure != null) {
      throw failure;
    }
  }

  /** Bağlantıyı havuza geri koymadan kapatır (Hikari: evict; başka havuz: abort). */
  private void discard(Connection connection) {
    if (dataSource instanceof HikariDataSource hikari) {
      try {
        hikari.evictConnection(connection);
        return;
      } catch (RuntimeException ignored) {
        // Hikari vekili değil (sarmalanmış); abort ile kapatılır.
      }
    }
    try {
      connection.abort(Runnable::run);
    } catch (SQLException | RuntimeException ignored) {
      // Kapatma denemesi aşağıda; asıl hata çağırana atılır.
    }
    try {
      connection.close();
    } catch (SQLException ignored) {
      // Bağlantı zaten kapalı/kopuk; havuz onu kullanılamaz sayar.
    }
  }

  private static SQLException merge(SQLException first, SQLException next) {
    if (first == null) {
      return next;
    }
    first.addSuppressed(next);
    return first;
  }

  private static void execute(Connection connection, String sql) throws SQLException {
    try (Statement statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  @Override
  public boolean supportsAggressiveRelease() {
    return false;
  }

  @Override
  public boolean isUnwrappableAs(Class<?> unwrapType) {
    return unwrapType.isInstance(this);
  }

  @Override
  public <T> T unwrap(Class<T> unwrapType) {
    return unwrapType.cast(this);
  }
}
