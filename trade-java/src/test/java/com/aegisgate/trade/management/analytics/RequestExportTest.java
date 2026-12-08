package com.aegisgate.trade.management.analytics;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RequestExportTest {
  @Test
  void formulaLikeCellsAreNeutralized() {
    assertThat(RequestExportController.safe("=WEBSERVICE(1)")).startsWith("'");
    assertThat(RequestExportController.safe("\t +SUM(1)")).startsWith("'");
    assertThat(RequestExportController.safe("demo-model")).isEqualTo("demo-model");
  }

  @Test
  void filtersRejectUnboundedRangeAndUnknownState() {
    assertThatThrownBy(() -> RequestFilter.of(1000, null, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> RequestFilter.of(7, null, "RAW", null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(RequestFilter.of(7, "", "", null).model()).isNull();
  }
}
