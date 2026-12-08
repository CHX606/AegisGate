package config

import (
	"encoding/base64"
	"fmt"
	"os"
	"strconv"
	"time"
)

type Upstream struct {
	Name   string `json:"name"`
	URL    string `json:"url"`
	Weight int    `json:"weight"`
	APIKey string `json:"-"`
}

type Config struct {
	ListenAddr    string
	MySQLDSN      string
	RedisAddr     string
	RabbitURL     string
	AdminToken    string
	LuaDir        string
	TTFT          time.Duration
	Cooldown      time.Duration
	EncryptionKey string
}

func Load() (Config, error) {
	c := Config{
		ListenAddr:    value("LISTEN_ADDR", ":8080"),
		MySQLDSN:      value("MYSQL_DSN", "aegisgate:aegis-local-example-services@tcp(localhost:3306)/aegisgate?parseTime=true"),
		RedisAddr:     value("REDIS_ADDR", "localhost:6379"),
		RabbitURL:     value("RABBIT_URL", "amqp://aegisgate:aegis-local-example-services@localhost:5672/"),
		AdminToken:    value("ADMIN_TOKEN", "aegis-local-example-admin"),
		LuaDir:        value("LUA_DIR", "../scripts/lua"),
		EncryptionKey: os.Getenv("CONFIG_ENCRYPTION_KEY"),
	}
	var err error
	if c.TTFT, err = milliseconds("TTFT_TIMEOUT_MS", 3000); err != nil {
		return c, err
	}
	if c.Cooldown, err = milliseconds("COOLDOWN_MS", 30000); err != nil {
		return c, err
	}
	return c, c.validate()
}

func (c Config) validate() error {
	key, err := base64.StdEncoding.DecodeString(c.EncryptionKey)
	if err != nil || len(key) != 32 {
		return fmt.Errorf("CONFIG_ENCRYPTION_KEY must encode 32 bytes")
	}
	if len(c.AdminToken) < 8 || c.TTFT >= 2*time.Minute {
		return fmt.Errorf("admin token must have at least 8 characters; TTFT must be below 120s")
	}
	return nil
}

func value(key, fallback string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return fallback
}

func milliseconds(key string, fallback int) (time.Duration, error) {
	v, err := strconv.Atoi(value(key, strconv.Itoa(fallback)))
	if err != nil || v < 1 || v > 3600000 {
		return 0, fmt.Errorf("%s must be an integer in 1..3600000", key)
	}
	return time.Duration(v) * time.Millisecond, nil
}
