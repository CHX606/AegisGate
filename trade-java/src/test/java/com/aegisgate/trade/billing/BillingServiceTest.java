package com.aegisgate.trade.billing;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aegisgate.trade.account.TenantMapper;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

class BillingServiceTest {
  private BillingMapper billing;
  private TenantMapper tenants;
  private BillingService service;

  @BeforeEach
  void setup() {
    billing = mock(BillingMapper.class);
    tenants = mock(TenantMapper.class);
    service =
        new BillingService(
            billing, tenants, Validation.buildDefaultValidatorFactory().getValidator());
    when(tenants.debit(1, 30)).thenReturn(1);
  }

  @Test
  void exactPriceSnapshotDeterminesSpend() {
    BillingUsage usage = usage("0.000050", "2");
    service.record(usage);
    verify(billing).insert(usage);
    verify(tenants).debit(1, 30);
    assertThatThrownBy(() -> service.record(usage("0.000030", "2")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Invalid usage cost");
  }

  @Test
  void duplicateIdenticalEventDoesNotDebitAgain() {
    BillingUsage usage = usage("0.000050", "2");
    when(billing.insert(usage)).thenThrow(new DuplicateKeyException("duplicate"));
    when(billing.find("request-1")).thenReturn(usage("0.000050", "2.000000"));
    service.record(usage);
    verifyNoInteractions(tenants);
  }

  @Test
  void requestIdCannotBeReusedWithDifferentPriceSnapshot() {
    BillingUsage usage = usage("0.000050", "2");
    when(billing.insert(usage)).thenThrow(new DuplicateKeyException("duplicate"));
    when(billing.find("request-1")).thenReturn(usage("0.000070", "3"));
    assertThatThrownBy(() -> service.record(usage))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Conflicting billing request ID");
    verifyNoInteractions(tenants);
  }

  @Test
  void inconsistentUsageNeverReachesDatabase() {
    BillingUsage bad =
        new BillingUsage(
            "bad",
            1L,
            "alias",
            10L,
            20L,
            99L,
            new BigDecimal("0.000050"),
            "channel",
            false,
            "actual-model",
            BigDecimal.ONE,
            new BigDecimal("2"),
            "USD",
            "SUCCESS",
            200,
            20,
            5,
            "");
    assertThatThrownBy(() -> service.record(bad)).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(billing, tenants);
  }

  private BillingUsage usage(String cost, String outputPrice) {
    return new BillingUsage(
        "request-1",
        1L,
        "alias",
        10L,
        20L,
        30L,
        new BigDecimal(cost),
        "channel",
        false,
        "actual-model",
        BigDecimal.ONE,
        new BigDecimal(outputPrice),
        "USD",
        "SUCCESS",
        200,
        20,
        5,
        "");
  }
}
