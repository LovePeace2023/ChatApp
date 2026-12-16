package com.cs7530.ChatApp.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class RequiredSettingsCheckTest {

	private final MockEnvironment settings = new MockEnvironment()
			.withProperty("spring.datasource.url", "${CHAT_DB_URL}")
			.withProperty("spring.datasource.username", "${CHAT_DB_USERNAME}")
			.withProperty("spring.datasource.password", "${CHAT_DB_PASSWORD}");

	@Test
	void listsEveryMissingSetting() {
		settings.setProperty("CHAT_DB_USERNAME", "chatapp");

		assertThatThrownBy(() -> RequiredSettingsCheck.check(settings))
				.hasMessageContaining("CHAT_DB_URL, CHAT_DB_PASSWORD, CHAT_CRYPTO_PASSWORD, CHAT_CRYPTO_SALT.")
				.hasMessageNotContaining("CHAT_DB_USERNAME");
	}

	@Test
	void acceptsACompleteSetup() {
		for (String name : new String[] { "CHAT_DB_URL", "CHAT_DB_USERNAME", "CHAT_DB_PASSWORD" }) {
			settings.setProperty(name, "something");
		}
		settings.setProperty("chat.crypto.password", "something");
		settings.setProperty("chat.crypto.salt", "something");

		assertThatCode(() -> RequiredSettingsCheck.check(settings)).doesNotThrowAnyException();
	}
}
