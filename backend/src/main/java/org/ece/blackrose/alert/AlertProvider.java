package org.ece.blackrose.alert;

import java.util.List;
import org.ece.blackrose.alert.AlertDtos.AlertItem;

/**
 * Uyarı kaynağı. Uygulama {@link AlertContext} içindeki konularla sınırlıdır ve konu sayısından
 * bağımsız, sabit sayıda sorgu atar.
 */
public interface AlertProvider {

  List<AlertItem> alerts(AlertContext context);
}
