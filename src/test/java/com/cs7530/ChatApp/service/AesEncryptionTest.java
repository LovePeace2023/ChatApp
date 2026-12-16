package com.cs7530.ChatApp.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import com.cs7530.ChatApp.crypto.CryptoUtil;

/**
 * Unit tests for AES-GCM encryption and decryption (no Spring needed).
 */
class AesEncryptionTest {

	private static final SecretKeySpec KEY =
			CryptoUtil.deriveAesKey("test-password-0123456789abcdefghij".toCharArray(), "test-salt-0123456".getBytes(StandardCharsets.UTF_8));

	private final AesEncrptionService encryption = new AesEncrptionService(KEY);
	private final AesDecryptionService decryption = new AesDecryptionService(KEY);

	@Test
	void decryptGivesBackTheOriginalText() {
		String original = "Hello! café ✓ 😀 你好\nsecond line";
		String encrypted = encryption.encrypt(original);

		assertThat(encrypted).isNotEqualTo(original);
		assertThat(decryption.decrypt(encrypted)).isEqualTo(original);
	}

	@Test
	void sameTextEncryptsDifferentlyEachTime() {
		// A new random IV for every message means the same text never gives the same result.
		String first = encryption.encrypt("Hello");
		String second = encryption.encrypt("Hello");

		assertThat(first).isNotEqualTo(second);
		assertThat(decryption.decrypt(first)).isEqualTo("Hello");
		assertThat(decryption.decrypt(second)).isEqualTo("Hello");
	}

	@Test
	void changedMessageIsRejected() {
		// GCM detects tampering: change one byte and decryption must fail.
		byte[] bytes = Base64.getDecoder().decode(encryption.encrypt("Pay Bob $10"));
		bytes[bytes.length - 1] ^= 1;
		String tampered = Base64.getEncoder().encodeToString(bytes);

		assertThat(decryption.decrypt(tampered)).isNull();
	}

	@Test
	void wrongKeyCannotDecrypt() {
		SecretKeySpec otherKey = CryptoUtil.deriveAesKey("another-password-0123456789abcdefgh".toCharArray(),
				"another-salt-0123".getBytes(StandardCharsets.UTF_8));
		String encrypted = encryption.encrypt("secret");

		assertThat(new AesDecryptionService(otherKey).decrypt(encrypted)).isNull();
	}

	@Test
	void invalidInputReturnsNullInsteadOfCrashing() {
		assertThat(decryption.decrypt("not base64 !!!")).isNull();
		assertThat(decryption.decrypt("c2hvcnQ=")).isNull(); // valid Base64 but too short
	}
}
