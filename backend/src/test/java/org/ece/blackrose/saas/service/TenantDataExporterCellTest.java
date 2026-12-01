package org.ece.blackrose.saas.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TenantDataExporterCellTest {

  @Test
  void metinSutunuFormulKacisiAlirSayiAlmaz() {
    assertThat(TenantDataExporter.cell("=HYPERLINK(\"x\")", true)).isEqualTo("'=HYPERLINK(\"x\")");
    assertThat(TenantDataExporter.cell("-12.50", false)).isEqualTo("-12.50");
    assertThat(TenantDataExporter.cell(null, true)).isEmpty();
    assertThat(TenantDataExporter.cell(null, false)).isNull();
  }
}
