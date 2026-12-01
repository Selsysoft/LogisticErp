package org.ece.blackrose.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

/**
 * ops/iis/web.config geçerli XML olmalı, /api'yi backend'e iletmeli, SPA geri dönüşü içermeli ve
 * güvenlik başlıkları nginx'tekiyle (frontend/nginx/security-headers.conf) birebir aynı olmalı.
 */
class IisWebConfigTest {

  private static final Path WEB_CONFIG = Path.of("..", "ops", "iis", "web.config");
  private static final Path NGINX = Path.of("..", "frontend", "nginx", "security-headers.conf");

  private static Document doc;
  private static XPath xp;

  @BeforeAll
  static void load() throws Exception {
    assumeTrue(Files.exists(WEB_CONFIG), "ops/iis/web.config bu çalışma kopyasında yok");
    DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
    f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    doc = f.newDocumentBuilder().parse(WEB_CONFIG.toFile());
    xp = XPathFactory.newInstance().newXPath();
  }

  private static String str(String expr) throws Exception {
    return (String) xp.evaluate(expr, doc, XPathConstants.STRING);
  }

  @Test
  void apiRuleProxiesToLocalBackendAndSetsForwardedProto() throws Exception {
    String base = "//rule[@name='API ters vekil']";
    assertThat(str(base + "/match/@url")).isEqualTo("^api/(.*)");
    assertThat(str(base + "/action/@type")).isEqualTo("Rewrite");
    assertThat(str(base + "/action/@url")).isEqualTo("http://127.0.0.1:8080/api/{R:1}");
    assertThat(str(base + "/serverVariables/set[@name='HTTP_X_FORWARDED_PROTO']/@value"))
        .isEqualTo("https");
    assertThat(str(base + "/@stopProcessing")).isEqualTo("true");
  }

  @Test
  void apiRuleComesBeforeSpaFallbackAndFallbackServesIndexHtml() throws Exception {
    NodeList rules = (NodeList) xp.evaluate("//rewrite/rules/rule", doc, XPathConstants.NODESET);
    assertThat(rules.getLength()).isGreaterThanOrEqualTo(2);
    assertThat(str("//rewrite/rules/rule[1]/@name")).isEqualTo("API ters vekil");
    assertThat(str("//rule[@name='SPA']/action/@url")).isEqualTo("/index.html");
    assertThat(str("//rule[@name='SPA']/conditions/add[@matchType='IsFile']/@negate"))
        .isEqualTo("true");
  }

  @Test
  void uploadLimitMatchesBackendTwentyOneMegabytes() throws Exception {
    assertThat(str("//requestLimits/@maxAllowedContentLength"))
        .isEqualTo(String.valueOf(21 * 1024 * 1024));
  }

  @Test
  void proxyTimeoutCoversLongExports() throws Exception {
    assertThat(str("//system.webServer/proxy/@timeout")).isEqualTo("00:05:00");
    assertThat(str("//system.webServer/proxy/@preserveHostHeader")).isEqualTo("true");
  }

  @Test
  void staticFileCacheHeaders() throws Exception {
    assertThat(str("//location[@path='assets']//clientCache/@cacheControlMaxAge"))
        .isEqualTo("365.00:00:00");
    assertThat(str("//location[@path='index.html']//clientCache/@cacheControlMode"))
        .isEqualTo("DisableCache");
    assertThat(str("//location[@path='sw.js']//clientCache/@cacheControlMode"))
        .isEqualTo("DisableCache");
  }

  @Test
  void securityHeadersEqualNginxHeaders() throws Exception {
    assumeTrue(Files.exists(NGINX), "nginx başlık dosyası bu çalışma kopyasında yok");
    Map<String, String> nginx = new LinkedHashMap<>();
    Matcher m =
        Pattern.compile("(?m)^add_header (\\S+) \"(.*)\" always;\\s*$")
            .matcher(Files.readString(NGINX));
    while (m.find()) {
      nginx.put(m.group(1), m.group(2));
    }
    assertThat(nginx).containsKeys("Content-Security-Policy", "Strict-Transport-Security");

    for (Map.Entry<String, String> e : nginx.entrySet()) {
      assertThat(str("//customHeaders/add[@name='" + e.getKey() + "']/@value"))
          .as("IIS başlığı %s", e.getKey())
          .isEqualTo(e.getValue());
    }
    assertThat(str("//customHeaders/remove[@name='X-Powered-By']/@name")).isEqualTo("X-Powered-By");
  }

  /**
   * 0.13/0.18: iki küme de aynı başlık adlarını taşır (fazladan/eksik yok) ve zorunlu altısı
   * vardır.
   */
  @Test
  void securityHeaderSetsAreIdenticalAndComplete() throws Exception {
    assumeTrue(Files.exists(NGINX), "nginx başlık dosyası bu çalışma kopyasında yok");
    Set<String> nginx = new TreeSet<>();
    Matcher m = Pattern.compile("(?m)^add_header (\\S+) ").matcher(Files.readString(NGINX));
    while (m.find()) {
      nginx.add(m.group(1));
    }
    Set<String> iis = new TreeSet<>();
    NodeList adds = (NodeList) xp.evaluate("//customHeaders/add", doc, XPathConstants.NODESET);
    for (int i = 0; i < adds.getLength(); i++) {
      iis.add(adds.item(i).getAttributes().getNamedItem("name").getNodeValue());
    }
    assertThat(iis).isEqualTo(nginx);
    assertThat(nginx)
        .contains(
            "Content-Security-Policy",
            "Strict-Transport-Security",
            "X-Content-Type-Options",
            "Referrer-Policy",
            "Permissions-Policy",
            "X-Frame-Options");
    assertThat(str("//customHeaders/add[@name='Content-Security-Policy']/@value"))
        .contains("frame-ancestors 'none'");
  }

  @Test
  void containsNoSecretValues() throws Exception {
    String text = Files.readString(WEB_CONFIG).toLowerCase();
    assertThat(text).doesNotContain("password").doesNotContain("secret").doesNotContain("apikey");
  }
}
