package com.cs7530.ChatApp.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

/** The app must refuse to start without proper secrets, and the same secrets must give the same key. */
class CryptoConfigTest {

	private static final String GOOD_PASSWORD = "a-good-long-random-password-0123456789";
	private static final String GOOD_SALT = "a-good-salt-012345";

	private final CryptoConfig config = new CryptoConfig();

	@Test
	void missingPasswordStopsTheApp() {
		assertThatThrownBy(() -> config.chatAesKey(new CryptoProperties(null, GOOD_SALT)))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("CHAT_CRYPTO_PASSWORD");
	}

	@Test
	void shortPasswordStopsTheApp() {
		assertThatThrownBy(() -> config.chatAesKey(new CryptoProperties("too-short", GOOD_SALT)))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("at least 32");
	}

	@Test
	void missingSaltStopsTheApp() {
		assertThatThrownBy(() -> config.chatAesKey(new CryptoProperties(GOOD_PASSWORD, "")))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("CHAT_CRYPTO_SALT");
	}

	@Test
	void sameSecretsGiveTheSameAes256Key() {
		SecretKeySpec first = config.chatAesKey(new CryptoProperties(GOOD_PASSWORD, GOOD_SALT));
		SecretKeySpec second = config.chatAesKey(new CryptoProperties(GOOD_PASSWORD, GOOD_SALT));

		assertThat(first.getAlgorithm()).isEqualTo("AES");
		assertThat(first.getEncoded()).hasSize(32); // 32 bytes = 256 bits
		assertThat(first.getEncoded()).isEqualTo(second.getEncoded());
	}
}
