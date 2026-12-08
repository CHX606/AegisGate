package catalog

import (
	"crypto/aes"
	"crypto/cipher"
	"encoding/base64"
	"strings"
	"testing"
)

func TestEncryptedSecretUsesStandardNonceCiphertextAndAuthentication(t *testing.T) {
	key := []byte(strings.Repeat("k", 32))
	block, _ := aes.NewCipher(key)
	gcm, _ := cipher.NewGCM(block)
	nonce := []byte(strings.Repeat("n", 12))
	packed := gcm.Seal(append([]byte{}, nonce...), nonce, []byte("channel-secret"), nil)
	encoded := base64.StdEncoding.EncodeToString(packed)
	secret := base64.StdEncoding.EncodeToString(key)
	plain, err := decrypt(secret, encoded)
	if err != nil || plain != "channel-secret" {
		t.Fatalf("decrypt failed: %v", err)
	}
	packed[len(packed)-1] ^= 1
	if _, err := decrypt(secret, base64.StdEncoding.EncodeToString(packed)); err == nil {
		t.Fatal("accepted corrupt secret")
	}
	if _, err := decrypt("wrong", encoded); err == nil {
		t.Fatal("accepted invalid configuration key")
	}
}
