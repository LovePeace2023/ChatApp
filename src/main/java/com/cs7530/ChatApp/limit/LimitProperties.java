package com.cs7530.ChatApp.limit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The limits from application.properties (chat.limits.login-per-user and so on). */
@ConfigurationProperties(prefix = "chat.limits")
public record LimitProperties(int loginPerUser, int loginPerAddress, int registerPerAddress, int roomsPerUser,
		int messagesPerUser) {
}
