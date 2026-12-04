package org.ece.blackrose.integration.tracking;

import java.io.StringReader;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.ece.blackrose.fleet.domain.TrackingProvider.Kind;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Arvento raporlama web servisi (SOAP 1.1, belge: docs/devreye-alma/ARVENTO ... v1_5.pdf). {@code
 * GetVehicleStatusV2} araçların son konumunu, {@code GetLicensePlateNodeMappings} cihaz
 * numarası–plaka eşlemesini verir. Yanıt .NET DataSet biçimindedir; alanlar yerel adla (XML kodlu
 * {@code _x0020_} çözülerek) okunur, DTD kapalıdır.
 */
@Component
public class ArventoConnector implements TrackingConnector {

  public static final String DEFAULT_ENDPOINT = "http://ws.arvento.com/v1/report.asmx";
  private static final String SOAP_NS = "http://schemas.xmlsoap.org/soap/envelope/";
  private static final Pattern XML_ESCAPED_NAME = Pattern.compile("_x([0-9A-Fa-f]{4})_");
  private static final List<DateTimeFormatter> LOCAL_FORMATS =
      List.of(
          DateTimeFormatter.ISO_LOCAL_DATE_TIME,
          DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"),
          DateTimeFormatter.ofPattern("M/d/yyyy h:mm:ss a", Locale.US),
          DateTimeFormatter.ofPattern("M/d/yyyy H:mm:ss"),
          DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

  private final RestClient http;
  private final TrackingEndpointGuard guard;
  private final String namespace;

  public ArventoConnector(
      RestClient.Builder builder,
      TrackingEndpointGuard guard,
      @Value("${app.tracking.arvento-namespace:http://www.arvento.com/}") String namespace) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofSeconds(10));
    factory.setReadTimeout(Duration.ofSeconds(30));
    this.http = builder.clone().requestFactory(factory).build();
    this.guard = guard;
    this.namespace = namespace.endsWith("/") ? namespace : namespace + "/";
  }

  @Override
  public Kind kind() {
    return Kind.ARVENTO;
  }

  @Override
  public List<PolledPosition> fetchLatest(ConnectionSettings settings) {
    if (isBlank(settings.username()) || isBlank(settings.secret()) || isBlank(settings.secret2())) {
      throw new TrackingException("Arvento kullanıcı adı, PIN1 ve PIN2 girilmeli.");
    }
    URI endpoint =
        guard.check(isBlank(settings.endpointUrl()) ? DEFAULT_ENDPOINT : settings.endpointUrl());
    Map<String, String> plates = new HashMap<>();
    try {
      for (Map<String, String> row : call(endpoint, "GetLicensePlateNodeMappings", settings)) {
        String device = row.get("Device No");
        String plate = row.get("License Plate");
        if (!isBlank(device) && !isBlank(plate)) {
          plates.put(device.strip(), plate.strip());
        }
      }
    } catch (TrackingException ex) {
      // Eşleme alınamazsa konumlar yalnız cihaz numarasıyla eşlenir.
    }
    List<PolledPosition> result = new ArrayList<>();
    for (Map<String, String> row : call(endpoint, "GetVehicleStatusV2", settings)) {
      PolledPosition position = toPosition(row, plates);
      if (position != null) {
        result.add(position);
      }
    }
    return result;
  }

  static PolledPosition toPosition(Map<String, String> row, Map<String, String> plates) {
    String device = trimToNull(row.get("Device No"));
    BigDecimal lat = decimal(row.get("Latitude"));
    BigDecimal lng = decimal(row.get("Longitude"));
    Instant at = instant(row.get("GMT Date/Time"));
    if (device == null || lat == null || lng == null || at == null) {
      return null;
    }
    if (lat.signum() == 0 && lng.signum() == 0
        || lat.abs().compareTo(BigDecimal.valueOf(90)) > 0
        || lng.abs().compareTo(BigDecimal.valueOf(180)) > 0) {
      return null;
    }
    BigDecimal course = decimal(row.get("Course"));
    return new PolledPosition(
        device,
        plates.get(device),
        at,
        lat,
        lng,
        decimal(row.get("Speed")),
        course == null ? null : course.intValue(),
        decimal(row.get("Odometer")),
        trimToNull(row.get("Address")));
  }

  private List<Map<String, String>> call(URI endpoint, String method, ConnectionSettings s) {
    String body =
        "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
            + "<soap:Envelope xmlns:soap=\""
            + SOAP_NS
            + "\"><soap:Body><"
            + method
            + " xmlns=\""
            + escape(namespace)
            + "\"><Username>"
            + escape(s.username())
            + "</Username><PIN1>"
            + escape(s.secret())
            + "</PIN1><PIN2>"
            + escape(s.secret2())
            + "</PIN2><Language>0</Language></"
            + method
            + "></soap:Body></soap:Envelope>";
    String response;
    try {
      response =
          http.post()
              .uri(endpoint)
              .contentType(new MediaType("text", "xml", StandardCharsets.UTF_8))
              .header("SOAPAction", "\"" + namespace + method + "\"")
              .body(body)
              .retrieve()
              .body(String.class);
    } catch (RestClientResponseException ex) {
      String fault = faultOf(ex.getResponseBodyAsString());
      throw new TrackingException(
          fault != null
              ? "Arvento hata döndü: " + fault
              : "Arvento servisi " + ex.getStatusCode().value() + " döndü.",
          ex);
    } catch (RestClientException ex) {
      throw new TrackingException("Arvento servisine bağlanılamadı.", ex);
    }
    return rows(response == null ? "" : response);
  }

  /** SOAP yanıtındaki kayıtlar; enlem/boylam ya da cihaz alanı olan her öğe bir satırdır. */
  static List<Map<String, String>> rows(String xml) {
    Document doc = parse(xml);
    Element fault = first(doc.getDocumentElement(), "Fault");
    if (fault != null) {
      Element text = first(fault, "faultstring");
      throw new TrackingException(
          "Arvento hata döndü: "
              + shorten(text == null ? fault.getTextContent() : text.getTextContent()));
    }
    List<Map<String, String>> rows = new ArrayList<>();
    collect(doc.getDocumentElement(), rows);
    if (rows.isEmpty()) {
      // Bazı yöntemler XML'i metin olarak döner ({@code <...Result>&lt;NewDataSet&gt;...}).
      Element result = resultElement(doc.getDocumentElement());
      String text = result == null ? "" : result.getTextContent().strip();
      if (text.startsWith("<")) {
        collect(parse(text).getDocumentElement(), rows);
      } else if (!text.isEmpty()) {
        throw new TrackingException("Arvento yanıtı: " + shorten(text));
      }
    }
    return rows;
  }

  private static void collect(Element element, List<Map<String, String>> rows) {
    Map<String, String> fields = new HashMap<>();
    boolean nested = false;
    NodeList children = element.getChildNodes();
    for (int i = 0; i < children.getLength(); i++) {
      Node child = children.item(i);
      if (child instanceof Element el) {
        if (hasElementChild(el)) {
          nested = true;
          collect(el, rows);
        } else {
          fields.put(decodeName(localName(el)), el.getTextContent());
        }
      }
    }
    if (!nested && (fields.containsKey("Device No") || fields.containsKey("Latitude"))) {
      rows.add(fields);
    }
  }

  private static Element resultElement(Element root) {
    NodeList all = root.getElementsByTagNameNS("*", "*");
    for (int i = 0; i < all.getLength(); i++) {
      Element el = (Element) all.item(i);
      if (localName(el).endsWith("Result")) {
        return el;
      }
    }
    return null;
  }

  private static Element first(Element root, String local) {
    NodeList all = root.getElementsByTagNameNS("*", local);
    return all.getLength() == 0 ? null : (Element) all.item(0);
  }

  private static boolean hasElementChild(Element element) {
    for (Node n = element.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (n instanceof Element) {
        return true;
      }
    }
    return false;
  }

  private static String localName(Element element) {
    return element.getLocalName() != null ? element.getLocalName() : element.getTagName();
  }

  static String decodeName(String name) {
    Matcher m = XML_ESCAPED_NAME.matcher(name);
    StringBuilder out = new StringBuilder();
    while (m.find()) {
      m.appendReplacement(
          out, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
    }
    m.appendTail(out);
    return out.toString();
  }

  private static Document parse(String xml) {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setExpandEntityReferences(false);
      factory.setXIncludeAware(false);
      DocumentBuilder builder = factory.newDocumentBuilder();
      return builder.parse(new InputSource(new StringReader(xml)));
    } catch (Exception ex) {
      throw new TrackingException("Arvento yanıtı okunamadı.", ex);
    }
  }

  private static String faultOf(String body) {
    try {
      Element fault = first(parse(body).getDocumentElement(), "faultstring");
      return fault == null ? null : shorten(fault.getTextContent());
    } catch (TrackingException ex) {
      return null;
    }
  }

  static Instant instant(String value) {
    String v = trimToNull(value);
    if (v == null) {
      return null;
    }
    try {
      return OffsetDateTime.parse(v).toInstant();
    } catch (DateTimeParseException ignored) {
      // yerel biçimler denenir
    }
    for (DateTimeFormatter format : LOCAL_FORMATS) {
      try {
        // Alan adı "GMT Date/Time": saat dilimi yoksa UTC sayılır.
        return LocalDateTime.parse(v, format).toInstant(ZoneOffset.UTC);
      } catch (DateTimeParseException ignored) {
        // sıradaki biçim
      }
    }
    return null;
  }

  static BigDecimal decimal(String value) {
    String v = trimToNull(value);
    if (v == null) {
      return null;
    }
    try {
      return new BigDecimal(v.replace(',', '.'));
    } catch (NumberFormatException ex) {
      return null;
    }
  }

  private static String escape(String value) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;");
  }

  private static String shorten(String value) {
    String v = value == null ? "" : value.strip().replaceAll("\\s+", " ");
    return v.length() <= 200 ? v : v.substring(0, 200) + "…";
  }

  private static String trimToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
