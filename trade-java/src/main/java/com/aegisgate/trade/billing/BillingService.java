package com.aegisgate.trade.billing;

import com.aegisgate.trade.account.TenantMapper;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillingService {
  private final BillingMapper billing;
  private final TenantMapper tenants;
  private final Validator validator;

  public BillingService(BillingMapper billing, TenantMapper tenants, Validator validator) {
    this.billing = billing;
    this.tenants = tenants;
    this.validator = validator;
  }

  @Transactional
  public void record(BillingUsage usage) {
    var violations = validator.validate(usage);
    if (!violations.isEmpty()) throw new ConstraintViolationException(violations);
    long total = Math.addExact(usage.promptTokens(), usage.completionTokens());
    if (total != usage.consumeTokens()) throw new IllegalArgumentException("Invalid usage total");
    BigDecimal expected =
        BigDecimal.valueOf(usage.promptTokens())
            .multiply(usage.inputPrice())
            .add(BigDecimal.valueOf(usage.completionTokens()).multiply(usage.outputPrice()))
            .divide(BigDecimal.valueOf(1_000_000), 6, RoundingMode.HALF_UP);
    if (expected.compareTo(usage.costAmount()) != 0)
      throw new IllegalArgumentException("Invalid usage cost");
    if (!insert(usage)) return;
    if (tenants.debit(usage.tenantId(), total) != 1) {
      throw new IllegalStateException("Billing tenant does not exist");
    }
  }

  private boolean insert(BillingUsage usage) {
    try {
      billing.insert(usage);
      return true;
    } catch (DuplicateKeyException exception) {
      BillingUsage previous = billing.find(usage.requestId());
      if (previous == null || !sameUsage(previous, usage)) {
        throw new IllegalStateException("Conflicting billing request ID", exception);
      }
      return false;
    }
  }

  private boolean sameUsage(BillingUsage left, BillingUsage right) {
    return left.equals(right);
  }
}
