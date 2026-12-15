package com.cs7530.ChatApp.crypto;

import java.nio.charset.StandardCharsets;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Creates the AES key ONE time, when the app starts, and shares it with the
 * encryption and decryption services (they ask for it in their constructors).
 *
 * If the secret settings are missing or too short, the app refuses to start
 * with a clear message. That's safer than starting with a weak or default key.
 */
@Configuration
@EnableConfigurationProperties(CryptoProperties.class)
public class CryptoConfig {

	static final int MIN_PASSWORD_LENGTH = 32;
	static final int MIN_SALT_LENGTH = 16;

	@Bean
	public SecretKeySpec chatAesKey(CryptoProperties properties) {
		String password = properties.password();
		String salt = properties.salt();

		if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
			throw new IllegalStateException("Set chat.crypto.password (environment variable CHAT_CRYPTO_PASSWORD) "
					+ "to a random secret of at least " + MIN_PASSWORD_LENGTH + " characters.");
		}
		if (salt == null || salt.length() < MIN_SALT_LENGTH) {
			throw new IllegalStateException("Set chat.crypto.salt (environment variable CHAT_CRYPTO_SALT) "
					+ "to a random value of at least " + MIN_SALT_LENGTH + " characters.");
		}

		return CryptoUtil.deriveAesKey(password.toCharArray(), salt.getBytes(StandardCharsets.UTF_8));
	}
}
