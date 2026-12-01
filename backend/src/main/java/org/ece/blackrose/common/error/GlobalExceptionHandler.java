package org.ece.blackrose.common.error;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(BusinessException.class)
  ResponseEntity<ApiError> handleBusiness(BusinessException ex) {
    return ResponseEntity.status(ex.getStatus())
        .body(ApiError.of(ex.getCode(), ex.getMessage(), ex.getDetails()));
  }

  /**
   * Kod taşıyan tekil dizinler (P6-B6): yarışta servis denetimini geçen ikinci kayıt dizine
   * takılır; kullanıcı genel "çakışma" yerine iş kuralının kodunu alır.
   */
  private static final ApiError FUEL_DUPLICATE_LINE =
      new ApiError(
          "FUEL_STATEMENT_DUPLICATE_LINE",
          "Bu yakıt satırı (aynı fiş ya da aynı araç/tarih/litre/tutar) zaten kayıtlı.",
          List.of(),
          null);

  private static final Map<String, ApiError> KNOWN_CONSTRAINTS =
      Map.of(
          "trip_cost_leg_subcontract_uq",
          new ApiError(
              "COST_DUPLICATE",
              "Bu etapta etkin bir taşeron gideri zaten var; sayfayı yenileyin.",
              List.of(),
              null),
          "vehicle_expense_fuel_line_uq",
          FUEL_DUPLICATE_LINE,
          "vehicle_expense_fuel_receipt_uq",
          FUEL_DUPLICATE_LINE);

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ApiError> handleConflict(DataIntegrityViolationException ex) {
    log.warn("Veri bütünlüğü ihlali", ex);
    String cause = String.valueOf(ex.getMostSpecificCause().getMessage());
    String constraint = constraintName(ex);
    for (Map.Entry<String, ApiError> known : KNOWN_CONSTRAINTS.entrySet()) {
      if (known.getKey().equals(constraint) || cause.contains(known.getKey())) {
        ApiError body = known.getValue();
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(ApiError.of(body.code(), body.message()));
      }
    }
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of("CONFLICT", "Kayıt mevcut verilerle çakışıyor."));
  }

  private static String constraintName(Throwable ex) {
    for (Throwable t = ex; t != null; t = t.getCause()) {
      if (t instanceof ConstraintViolationException violation) {
        return violation.getConstraintName();
      }
    }
    return null;
  }

  /**
   * Eşzamanlı güncelleme (P6-B6): iyimser kilit, kilit bekleme/kilitlenme (deadlock) ve satır
   * kilidi hataları 500 değil 409 {@code CONCURRENT_UPDATE}; istemci yeniden dener.
   */
  @ExceptionHandler({
    ConcurrencyFailureException.class,
    OptimisticLockException.class,
    PessimisticLockException.class,
    LockTimeoutException.class
  })
  ResponseEntity<ApiError> handleConcurrency(Exception ex) {
    log.warn("Eşzamanlı güncelleme çakışması", ex);
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                "CONCURRENT_UPDATE",
                "Kayıt aynı anda başka bir işlemle değişti; lütfen yeniden deneyin."));
  }

  /** PostgreSQL "deyim iptal edildi" (statement_timeout) SQL durumu. */
  private static final String QUERY_CANCELED = "57014";

  /**
   * Deyim süre sınırı (D-28, {@code statement_timeout}): uzun rapor sorgusu ya da 30 sn'yi aşan
   * kilit beklemesi 500 değil 503 {@code QUERY_TIMEOUT}; kullanıcı süzgeci daraltır ya da dışa
   * aktarımı (süre sınırı yok) kullanır.
   */
  @ExceptionHandler({
    org.springframework.dao.QueryTimeoutException.class,
    jakarta.persistence.QueryTimeoutException.class,
    org.hibernate.QueryTimeoutException.class
  })
  ResponseEntity<ApiError> handleQueryTimeout(Exception ex) {
    log.warn("Sorgu süre sınırını aştı: {}", ex.getMessage());
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(
            ApiError.of(
                "QUERY_TIMEOUT",
                "Sorgu çok uzun sürdü; süzgeci ya da tarih aralığını daraltın veya dışa aktarımı"
                    + " kullanın."));
  }

  private static boolean isQueryCanceled(Throwable ex) {
    for (Throwable t = ex; t != null; t = t.getCause()) {
      if (t instanceof SQLException sql && QUERY_CANCELED.equals(sql.getSQLState())) {
        return true;
      }
    }
    return false;
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> handleUnexpected(Exception ex) {
    if (isQueryCanceled(ex)) {
      return handleQueryTimeout(ex);
    }
    log.error("Beklenmeyen hata", ex);
    return ResponseEntity.internalServerError()
        .body(ApiError.of("INTERNAL_ERROR", "Beklenmeyen bir hata oluştu."));
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<String> details =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .sorted()
            .toList();
    ApiError body = ApiError.of("VALIDATION_ERROR", "Girilen veriler geçersiz.", details);
    return ResponseEntity.badRequest().headers(headers).body(body);
  }

  /** Spring MVC'nin kendi hatalarını da standart gövdeye çevirir. */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    HttpStatus resolved = HttpStatus.resolve(status.value());
    String code = resolved != null ? resolved.name() : "HTTP_" + status.value();
    return ResponseEntity.status(status)
        .headers(headers)
        .body(ApiError.of(code, "İstek işlenemedi."));
  }
}
