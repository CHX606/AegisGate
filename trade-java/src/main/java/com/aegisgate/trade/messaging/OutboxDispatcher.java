package com.aegisgate.trade.messaging;

import com.aegisgate.trade.account.QuotaService;
import com.aegisgate.trade.batch.BatchMirror;
import com.aegisgate.trade.batch.BatchShardWriter;
import com.aegisgate.trade.http.JsonCodec;
import com.aegisgate.trade.order.OrderTransactions;
import com.aegisgate.trade.order.Reservation;
import com.aegisgate.trade.order.VoucherReservations;
import com.aegisgate.trade.voucher.VoucherCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxDispatcher {
  private static final Logger LOG = LoggerFactory.getLogger(OutboxDispatcher.class);
  private final OutboxMapper outbox;
  private final ConfirmedPublisher publisher;
  private final VoucherReservations reservations;
  private final VoucherCache vouchers;
  private final QuotaService quotas;
  private final BatchMirror batches;
  private final JsonCodec json;

  public OutboxDispatcher(
      OutboxMapper outbox,
      ConfirmedPublisher publisher,
      VoucherReservations reservations,
      VoucherCache vouchers,
      QuotaService quotas,
      BatchMirror batches,
      JsonCodec json) {
    this.outbox = outbox;
    this.publisher = publisher;
    this.reservations = reservations;
    this.vouchers = vouchers;
    this.quotas = quotas;
    this.batches = batches;
    this.json = json;
  }

  @Scheduled(fixedDelay = 1000, initialDelay = 1000)
  public void dispatch() {
    for (OutboxEvent event : outbox.pending()) {
      try {
        deliver(event);
        outbox.published(event.id());
      } catch (InterruptedException exception) {
        Thread.currentThread().interrupt();
        return;
      } catch (Exception exception) {
        LOG.error(
            "Outbox event {} delivery failed; retained for retry", event.eventKey(), exception);
      }
    }
  }

  private void deliver(OutboxEvent event) throws Exception {
    switch (event.eventType()) {
      case "ORDER_DELAY" -> publisher.delay(event);
      case "ORDER_REFUND" ->
          reservations.restore(json.read(event.payload(), Reservation.class), true);
      case "TENANT_INVALIDATE" ->
          quotas.invalidate(json.read(event.payload(), QuotaService.Invalidation.class).hash());
      case "VOUCHER_INVALIDATE" ->
          vouchers.invalidate(
              json.read(event.payload(), OrderTransactions.VoucherInvalidation.class).voucherId());
      case "BATCH_MIRROR" ->
          batches.mirror(json.read(event.payload(), BatchShardWriter.MirrorRequest.class));
      default ->
          throw new IllegalArgumentException("Unknown outbox event type: " + event.eventType());
    }
  }
}
