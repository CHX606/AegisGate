package catalog

import (
	"crypto/aes"
	"crypto/cipher"
	"encoding/base64"
	"errors"
)

func decrypt(secret, encrypted string) (string, error) {
	key, err := base64.StdEncoding.DecodeString(secret)
	if err != nil || len(key) != 32 {
		return "", errors.New("invalid encryption key")
	}
	block, err := aes.NewCipher(key)
	if err != nil {
		return "", err
	}
	gcm, err := cipher.NewGCM(block)
	if err != nil {
		return "", err
	}
	payload, err := base64.StdEncoding.DecodeString(encrypted)
	if err != nil || len(payload) < gcm.NonceSize()+gcm.Overhead() {
		return "", errors.New("invalid encrypted channel secret")
	}
	plain, err := gcm.Open(nil, payload[:gcm.NonceSize()], payload[gcm.NonceSize():], nil)
	if err != nil {
		return "", errors.New("channel secret authentication failed")
	}
	return string(plain), nil
}
