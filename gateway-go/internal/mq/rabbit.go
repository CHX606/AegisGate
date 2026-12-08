package mq

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"time"

	amqp "github.com/rabbitmq/amqp091-go"
)

type rabbitSession struct {
	connection *amqp.Connection
	channel    *amqp.Channel
	socket     net.Conn
	returns    chan amqp.Return
}

func connect(url string) (*rabbitSession, error) {
	s := &rabbitSession{}
	config := amqp.Config{Heartbeat: 10 * time.Second, Dial: s.dial}
	var err error
	s.connection, err = amqp.DialConfig(url, config)
	if err != nil {
		return nil, err
	}
	if err := s.initialize(); err != nil {
		s.close()
		return nil, err
	}
	return s, nil
}

func (s *rabbitSession) dial(network, addr string) (net.Conn, error) {
	connection, err := net.DialTimeout(network, addr, 5*time.Second)
	if err != nil {
		return nil, err
	}
	s.socket = connection
	if err := connection.SetDeadline(time.Now().Add(10 * time.Second)); err != nil {
		connection.Close()
		return nil, err
	}
	return connection, nil
}

func (s *rabbitSession) initialize() error {
	var err error
	s.channel, err = s.connection.Channel()
	if err != nil {
		return err
	}
	if err := s.channel.ExchangeDeclare("billing.exchange", "direct", true, false, false, false, nil); err != nil {
		return err
	}
	if err := s.channel.Confirm(false); err != nil {
		return err
	}
	s.returns = s.channel.NotifyReturn(make(chan amqp.Return, 1))
	return s.socket.SetDeadline(time.Time{})
}

func (s *rabbitSession) publish(ctx context.Context, payload []byte) error {
	var event struct {
		RequestID string `json:"requestId"`
	}
	if err := json.Unmarshal(payload, &event); err != nil {
		return err
	}
	deadline, cancel := context.WithTimeout(ctx, 10*time.Second)
	defer cancel()
	if err := s.socket.SetWriteDeadline(time.Now().Add(10 * time.Second)); err != nil {
		return err
	}
	confirmation, err := s.channel.PublishWithDeferredConfirmWithContext(deadline,
		"billing.exchange", "billing.usage", true, false, amqp.Publishing{
			DeliveryMode: amqp.Persistent, ContentType: "application/json",
			MessageId: event.RequestID, Timestamp: time.Now(), Body: payload,
		})
	if err != nil {
		return err
	}
	if confirmation == nil {
		return errors.New("RabbitMQ publisher confirm is unavailable")
	}
	ack, err := confirmation.WaitContext(deadline)
	if err != nil || !ack {
		return fmt.Errorf("RabbitMQ did not confirm message: ack=%v, error=%v", ack, err)
	}
	select {
	case returned := <-s.returns:
		return fmt.Errorf("RabbitMQ returned billing message: %d %s", returned.ReplyCode, returned.ReplyText)
	default:
		return s.socket.SetWriteDeadline(time.Time{})
	}
}

func (s *rabbitSession) close() {
	if s.socket != nil {
		// Closing the socket also bounds shutdown when the peer stops responding.
		s.socket.Close()
	}
}
