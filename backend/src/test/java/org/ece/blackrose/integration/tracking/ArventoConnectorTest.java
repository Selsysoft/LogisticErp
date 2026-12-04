package org.ece.blackrose.integration.tracking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.integration.tracking.TrackingConnector.PolledPosition;
import org.ece.blackrose.integration.tracking.TrackingConnector.TrackingException;
import org.junit.jupiter.api.Test;

/** DA-21a: Arvento SOAP yanıtının ayrıştırılması. */
class ArventoConnectorTest {

  static final String DATASET =
      """
      <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>
      <GetVehicleStatusV2Response xmlns="http://www.arvento.com/"><GetVehicleStatusV2Result>
      <xs:schema id="NewDataSet" xmlns:xs="http://www.w3.org/2001/XMLSchema"><xs:element name="NewDataSet">
      <xs:complexType><xs:choice><xs:element name="Table1"><xs:complexType><xs:sequence>
      <xs:element name="Device_x0020_No" type="xs:string" minOccurs="0"/>
      </xs:sequence></xs:complexType></xs:element></xs:choice></xs:complexType></xs:element></xs:schema>
      <diffgr:diffgram xmlns:diffgr="urn:schemas-microsoft-com:xml-diffgram-v1"><NewDataSet xmlns="">
      <Table1 diffgr:id="Table11"><Device_x0020_No>D100</Device_x0020_No>
      <GMT_x0020_Date_x002F_Time>2026-12-04T08:00:00+00:00</GMT_x0020_Date_x002F_Time>
      <Latitude>41.0123</Latitude><Longitude>28.9784</Longitude><Speed>72.5</Speed>
      <Address>Esenyurt / İstanbul</Address><Course>370</Course><Odometer>123456.7</Odometer></Table1>
      <Table1 diffgr:id="Table12"><Device_x0020_No>D200</Device_x0020_No>
      <GMT_x0020_Date_x002F_Time>2026-12-04T08:05:00</GMT_x0020_Date_x002F_Time>
      <Latitude>0</Latitude><Longitude>0</Longitude><Address/></Table1>
      </NewDataSet></diffgr:diffgram></GetVehicleStatusV2Result></GetVehicleStatusV2Response>
      </soap:Body></soap:Envelope>
      """;

  @Test
  void dataSetSatirlariAlanAdlariCozulerekOkunur() {
    List<Map<String, String>> rows = ArventoConnector.rows(DATASET);

    assertThat(rows).hasSize(2);
    assertThat(rows.get(0))
        .containsEntry("Device No", "D100")
        .containsEntry("GMT Date/Time", "2026-12-04T08:00:00+00:00")
        .containsEntry("Address", "Esenyurt / İstanbul");

    PolledPosition first = ArventoConnector.toPosition(rows.get(0), Map.of("D100", "34 ABC 12"));
    assertThat(first.plate()).isEqualTo("34 ABC 12");
    assertThat(first.recordedAt()).isEqualTo(Instant.parse("2026-12-04T08:00:00Z"));
    assertThat(first.latitude()).isEqualByComparingTo("41.0123");
    assertThat(first.speedKmh()).isEqualByComparingTo("72.5");
    assertThat(first.course()).isEqualTo(370);
    assertThat(first.odometerKm()).isEqualByComparingTo("123456.7");
    // 0,0 konumu (cihaz konum bulamadı) atlanır.
    assertThat(ArventoConnector.toPosition(rows.get(1), Map.of())).isNull();
  }

  @Test
  void metinOlarakDonenXmlVeHataIletisi() {
    String escaped =
        """
        <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>
        <GetLicensePlateNodeMappingsResponse xmlns="http://www.arvento.com/">
        <GetLicensePlateNodeMappingsResult>&lt;NewDataSet&gt;&lt;Table&gt;&lt;Device_x0020_No&gt;D1&lt;/Device_x0020_No&gt;&lt;License_x0020_Plate&gt;06 XY 1&lt;/License_x0020_Plate&gt;&lt;/Table&gt;&lt;/NewDataSet&gt;</GetLicensePlateNodeMappingsResult>
        </GetLicensePlateNodeMappingsResponse></soap:Body></soap:Envelope>
        """;
    assertThat(ArventoConnector.rows(escaped))
        .singleElement()
        .satisfies(row -> assertThat(row).containsEntry("License Plate", "06 XY 1"));

    String invalid =
        """
        <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>
        <GetVehicleStatusV2Response xmlns="http://www.arvento.com/">
        <GetVehicleStatusV2Result>Invalid username or PIN</GetVehicleStatusV2Result>
        </GetVehicleStatusV2Response></soap:Body></soap:Envelope>
        """;
    assertThatThrownBy(() -> ArventoConnector.rows(invalid))
        .isInstanceOf(TrackingException.class)
        .hasMessageContaining("Invalid username or PIN");

    String fault =
        """
        <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>
        <soap:Fault><faultcode>soap:Client</faultcode><faultstring>Yetki yok</faultstring></soap:Fault>
        </soap:Body></soap:Envelope>
        """;
    assertThatThrownBy(() -> ArventoConnector.rows(fault)).hasMessageContaining("Yetki yok");
    assertThatThrownBy(() -> ArventoConnector.rows("<!DOCTYPE x [<!ENTITY e 'a'>]><x>&e;</x>"))
        .isInstanceOf(TrackingException.class);
  }

  @Test
  void tarihVeSayiBicimleri() {
    assertThat(ArventoConnector.instant("04.12.2026 08:00:00"))
        .isEqualTo(Instant.parse("2026-12-04T08:00:00Z"));
    assertThat(ArventoConnector.instant("12/4/2026 8:00:00 AM"))
        .isEqualTo(Instant.parse("2026-12-04T08:00:00Z"));
    assertThat(ArventoConnector.instant("2026-12-04T11:00:00+03:00"))
        .isEqualTo(Instant.parse("2026-12-04T08:00:00Z"));
    assertThat(ArventoConnector.instant("dün")).isNull();
    assertThat(ArventoConnector.decimal("41,5")).isEqualByComparingTo(new BigDecimal("41.5"));
    assertThat(ArventoConnector.decimal("x")).isNull();
    assertThat(ArventoConnector.decodeName("Vehicle_x0020_Model_x0020__x0028_Year_x0029_"))
        .isEqualTo("Vehicle Model (Year)");
  }

  @Test
  void icAgAdresiReddedilir() {
    TrackingEndpointGuard strict = new TrackingEndpointGuard(false);
    assertThatThrownBy(() -> strict.check("http://127.0.0.1:8080/x")).hasMessageContaining("iç ağ");
    assertThatThrownBy(() -> strict.check("ftp://ws.arvento.com/")).hasMessageContaining("http");
    assertThatThrownBy(() -> strict.check("http://u:p@10.0.0.1/"))
        .hasMessageContaining("kullanıcı");
    assertThat(new TrackingEndpointGuard(true).check("http://localhost:1/x").getPort())
        .isEqualTo(1);
  }
}
