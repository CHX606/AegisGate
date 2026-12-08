package mq

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"strings"
	"sync/atomic"
	"time"

	"aegisgate/gateway/internal/quota"
	"github.com/google/uuid"
	"github.com/redis/go-redis/v9"
)

const group = "ag-billing-publishers"

type Publisher struct {
	client   *redis.Client
	url      string
	consumer string
	ready    atomic.Bool
}

func New(client *redis.Client, url string) *Publisher {
	return &Publisher{client: client, url: url, consumer: uuid.NewString()}
}

func (p *Publisher) Ready() bool { return p.ready.Load() }

func (p *Publisher) Run(ctx context.Context) {
	defer p.ready.Store(false)
	for ctx.Err() == nil {
		err := p.runSession(ctx)
		p.ready.Store(false)
		if ctx.Err() != nil {
			return
		}
		slog.Error("billing publisher disconnected; outbox retained", "error", err)
		select {
		case <-ctx.Done():
			return
		case <-time.After(2 * time.Second):
		}
	}
}

func (p *Publisher) runSession(ctx context.Context) error {
	err := p.client.XGroupCreateMkStream(ctx, quota.StreamKey, group, "0").Err()
	if err != nil && !strings.HasPrefix(err.Error(), "BUSYGROUP") {
		return err
	}
	session, err := connect(p.url)
	if err != nil {
		return err
	}
	defer session.close()
	p.ready.Store(true)
	cursor := "0-0"
	for ctx.Err() == nil {
		if session.connection.IsClosed() {
			return errors.New("RabbitMQ connection closed")
		}
		messages, next, err := p.next(ctx, cursor)
		if err != nil {
			return err
		}
		cursor = next
		if err := p.deliver(ctx, session, messages); err != nil {
			return err
		}
	}
	return ctx.Err()
}

func (p *Publisher) next(ctx context.Context, cursor string) ([]redis.XMessage, string, error) {
	messages, next, err := p.client.XAutoClaim(ctx, &redis.XAutoClaimArgs{
		Stream: quota.StreamKey, Group: group, Consumer: p.consumer,
		MinIdle: 30 * time.Second, Start: cursor, Count: 20,
	}).Result()
	if err != nil || len(messages) > 0 {
		return messages, next, err
	}
	streams, err := p.client.XReadGroup(ctx, &redis.XReadGroupArgs{
		Group: group, Consumer: p.consumer, Streams: []string{quota.StreamKey, ">"},
		Count: 20, Block: time.Second,
	}).Result()
	if errors.Is(err, redis.Nil) {
		return nil, next, nil
	}
	if err != nil {
		return nil, next, err
	}
	if len(streams) == 0 {
		return nil, next, nil
	}
	return streams[0].Messages, next, nil
}

func (p *Publisher) deliver(ctx context.Context, session *rabbitSession, messages []redis.XMessage) error {
	for _, message := range messages {
		payload, ok := message.Values["payload"].(string)
		if !ok {
			return fmt.Errorf("outbox entry %s has no payload", message.ID)
		}
		if err := session.publish(ctx, []byte(payload)); err != nil {
			return err
		}
		pipeline := p.client.TxPipeline()
		pipeline.XAck(ctx, quota.StreamKey, group, message.ID)
		pipeline.XDel(ctx, quota.StreamKey, message.ID)
		if _, err := pipeline.Exec(ctx); err != nil {
			return err
		}
	}
	return nil
}
