package catalog

import (
	"context"
	"database/sql"
	"fmt"
	"net/url"
	"strings"

	"aegisgate/gateway/internal/config"
	"github.com/shopspring/decimal"
)

func (c *Catalog) channels(ctx context.Context) (map[int64]config.Upstream, error) {
	rows, err := c.db.QueryContext(ctx, `SELECT id,name,base_url,api_key_ciphertext,weight
		FROM t_gateway_channel WHERE enabled=TRUE ORDER BY id`)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	channels := make(map[int64]config.Upstream)
	for rows.Next() {
		id, channel, err := c.channel(rows)
		if err != nil {
			return nil, err
		}
		channels[id] = channel
	}
	return channels, rows.Err()
}

func (c *Catalog) channel(rows *sql.Rows) (int64, config.Upstream, error) {
	var id int64
	var channel config.Upstream
	var encrypted sql.NullString
	if err := rows.Scan(&id, &channel.Name, &channel.URL, &encrypted, &channel.Weight); err != nil {
		return id, channel, err
	}
	u, err := url.Parse(channel.URL)
	if err != nil || u.Host == "" || (u.Scheme != "http" && u.Scheme != "https") || u.User != nil ||
		u.RawQuery != "" || u.Fragment != "" || channel.Weight < 1 || channel.Weight > 100 {
		return id, channel, fmt.Errorf("channel %d has invalid URL or weight", id)
	}
	if encrypted.Valid && encrypted.String != "" {
		channel.APIKey, err = decrypt(c.secret, encrypted.String)
		if err != nil {
			return id, channel, fmt.Errorf("channel %d secret cannot be decrypted", id)
		}
	}
	return id, channel, nil
}

func (c *Catalog) loadModels(ctx context.Context, channels map[int64]config.Upstream) (map[string]Model, error) {
	rows, err := c.db.QueryContext(ctx, `SELECT m.alias,m.display_name,m.input_price,m.output_price,
		r.channel_id,r.upstream_model FROM t_model_alias m
		LEFT JOIN t_model_route r ON r.model_id=m.id WHERE m.enabled=TRUE ORDER BY m.id,r.id`)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	models := make(map[string]Model)
	for rows.Next() {
		if err := readModel(rows, models, channels); err != nil {
			return nil, err
		}
	}
	return models, rows.Err()
}

func readModel(rows *sql.Rows, models map[string]Model, channels map[int64]config.Upstream) error {
	var model Model
	var channelID sql.NullInt64
	var target sql.NullString
	if err := rows.Scan(&model.Alias, &model.DisplayName, &model.InputPrice,
		&model.OutputPrice, &channelID, &target); err != nil {
		return err
	}
	if err := validPrices(model.InputPrice, model.OutputPrice); err != nil {
		return err
	}
	if existing, ok := models[model.Alias]; ok {
		model = existing
	} else {
		model.Routes = make(map[string]Route)
	}
	if channel, ok := channels[channelID.Int64]; channelID.Valid && ok {
		model.Routes[channel.Name] = Route{Channel: channel, Model: target.String}
	}
	models[model.Alias] = model
	return nil
}

func validPrices(values ...string) error {
	for _, value := range values {
		price, err := decimal.NewFromString(strings.TrimSpace(value))
		if err != nil || price.IsNegative() {
			return fmt.Errorf("invalid model price")
		}
	}
	return nil
}
