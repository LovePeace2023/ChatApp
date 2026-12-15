package com.cs7530.ChatApp.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The secret settings for message encryption, read from configuration.
 *
 * Spring fills these from properties named chat.crypto.password and chat.crypto.salt,
 * or from the environment variables CHAT_CRYPTO_PASSWORD and CHAT_CRYPTO_SALT
 * (Spring matches the two name styles automatically).
 *
 * In production (AWS) they come from a secret store such as AWS Secrets Manager,
 * never from the code or from Git.
 */
@ConfigurationProperties(prefix = "chat.crypto")
public record CryptoProperties(String password, String salt) {
}
