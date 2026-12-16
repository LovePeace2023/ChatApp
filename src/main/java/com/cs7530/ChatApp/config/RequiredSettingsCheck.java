package com.cs7530.ChatApp.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;

/**
 * Runs first, when the app starts. If settings are missing, it stops the app with ONE clear
 * message that lists all of them. (Without it, Spring shows a long, confusing database error.)
 */
public class RequiredSettingsCheck implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

	// Spring property -> the environment variable that sets it
	private static final Map<String, String> REQUIRED = new LinkedHashMap<>();
	static {
		REQUIRED.put("spring.datasource.url", "CHAT_DB_URL");
		REQUIRED.put("spring.datasource.username", "CHAT_DB_USERNAME");
		REQUIRED.put("spring.datasource.password", "CHAT_DB_PASSWORD");
		REQUIRED.put("chat.crypto.password", "CHAT_CRYPTO_PASSWORD");
		REQUIRED.put("chat.crypto.salt", "CHAT_CRYPTO_SALT");
	}

	@Override
	public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
		check(event.getEnvironment());
	}

	static void check(Environment settings) {
		List<String> missing = REQUIRED.entrySet().stream()
				.filter(entry -> isMissing(settings, entry.getKey()))
				.map(Map.Entry::getValue)
				.toList();
		if (!missing.isEmpty()) {
			IllegalStateException error = new IllegalStateException("Missing settings. Set these environment variables: "
					+ String.join(", ", missing)
					+ ". On your own computer, use the \"local\" profile instead: --spring.profiles.active=local");
			error.setStackTrace(new StackTraceElement[0]); // show only the message, not 50 lines of code addresses
			throw error;
		}
	}

	private static boolean isMissing(Environment settings, String property) {
		try {
			return settings.getProperty(property) == null;
		} catch (IllegalArgumentException e) {
			return true; // Spring can't fill in a value like ${CHAT_DB_URL}, because the variable isn't set
		}
	}
}
