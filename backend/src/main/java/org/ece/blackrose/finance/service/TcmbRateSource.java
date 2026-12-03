package org.ece.blackrose.finance.service;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * TCMB günlük kur dosyası. Kur olarak döviz alış (ForexBuying) kullanılır; döviz satış
 * (ForexSelling) ayrıca saklanır (DA 11.21) ve yalnız kiracı değerleme ayarı SELLING ise
 * kullanılır.
 */
@Component
public class TcmbRateSource implements RateSource {

  private static final DateTimeFormatter TCMB_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
  private static final int RATE_SCALE = 6;

  private static final DateTimeFormatter ARCHIVE_MONTH = DateTimeFormatter.ofPattern("yyyyMM");
  private static final DateTimeFormatter ARCHIVE_DAY = DateTimeFormatter.ofPattern("ddMMyyyy");
  private static final String TODAY_FILE = "today.xml";

  private final RestClient client;
  private final String url;

  public TcmbRateSource(@Value("${app.finance.tcmb.url}") String url) {
    this.url = url;
    // Kur, istek içinde eksik gün için de çekilebilir (arşiv); kaynak yavaşken istek uzun
    // beklemesin.
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofSeconds(3));
    factory.setReadTimeout(Duration.ofSeconds(5));
    this.client = RestClient.builder().requestFactory(factory).build();
  }

  @Override
  public List<FetchedRate> fetchLatest() {
    return parse(client.get().uri(url).retrieve().body(String.class));
  }

  /**
   * TCMB arşivi: {@code .../kurlar/YYYYMM/DDMMYYYY.xml}. Yayım olmayan günde 404 döner (boş liste).
   * Adres yalnız yapılandırılan adres {@code today.xml} ile bittiğinde türetilir.
   */
  @Override
  public List<FetchedRate> fetchOn(LocalDate date) {
    String archive = archiveUrl(url, date);
    if (archive == null) {
      return List.of();
    }
    try {
      List<FetchedRate> fetched = parse(client.get().uri(archive).retrieve().body(String.class));
      // TCMB tatil gününde önceki iş gününün dosyasını verebilir; yalnız istenen günün kuru alınır.
      return fetched.stream().filter(rate -> rate.date().equals(date)).toList();
    } catch (HttpClientErrorException.NotFound ex) {
      return List.of();
    }
  }

  static String archiveUrl(String todayUrl, LocalDate date) {
    if (todayUrl == null || !todayUrl.endsWith(TODAY_FILE)) {
      return null;
    }
    String base = todayUrl.substring(0, todayUrl.length() - TODAY_FILE.length());
    return base + ARCHIVE_MONTH.format(date) + "/" + ARCHIVE_DAY.format(date) + ".xml";
  }

  static List<FetchedRate> parse(String xml) {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      Element root =
          factory
              .newDocumentBuilder()
              .parse(new InputSource(new StringReader(xml)))
              .getDocumentElement();
      LocalDate date = LocalDate.parse(root.getAttribute("Tarih"), TCMB_DATE);
      List<FetchedRate> rates = new ArrayList<>();
      NodeList currencies = root.getElementsByTagName("Currency");
      for (int i = 0; i < currencies.getLength(); i++) {
        Element currency = (Element) currencies.item(i);
        String buying = text(currency, "ForexBuying");
        if (buying.isEmpty()) {
          continue;
        }
        BigDecimal unit = new BigDecimal(text(currency, "Unit"));
        BigDecimal rate = new BigDecimal(buying).divide(unit, RATE_SCALE, RoundingMode.HALF_UP);
        String selling = text(currency, "ForexSelling");
        BigDecimal sellingRate =
            selling.isEmpty()
                ? null
                : new BigDecimal(selling).divide(unit, RATE_SCALE, RoundingMode.HALF_UP);
        rates.add(new FetchedRate(currency.getAttribute("Kod"), date, rate, sellingRate));
      }
      return rates;
    } catch (ParserConfigurationException | SAXException | IOException ex) {
      throw new IllegalStateException("TCMB kur dosyası okunamadı", ex);
    }
  }

  private static String text(Element parent, String tag) {
    NodeList nodes = parent.getElementsByTagName(tag);
    return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent().trim();
  }
}
