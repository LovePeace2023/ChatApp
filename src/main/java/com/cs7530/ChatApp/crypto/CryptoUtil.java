package com.cs7530.ChatApp.crypto;

import java.security.GeneralSecurityException;
import java.security.NoSuchAlgorithmException;
import java.security.Provider;
import java.security.spec.KeySpec;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import org.bouncycastle.jce.provider.BouncyCastleProvider;

/**
 * AES settings and helpers.
 *
 * The secret password and salt are NOT in the code. They come from configuration
 * (environment variables in production) - see CryptoProperties and CryptoConfig.
 */
public class CryptoUtil {

	// AES in GCM mode: a strong, modern mode that also detects if the
	// encrypted text was changed (tampered with).
	public static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";

	// IV - Initialization Vector.
	// A NEW random IV is made for every message (see AesEncrptionService),
	// so the same message encrypts to different text each time.
	// 12 bytes is the recommended IV size for GCM.
	public static final int GCM_IV_LENGTH = 12;

	// Size of the GCM "tag" (a checksum that proves the message wasn't changed), in bits.
	public static final int GCM_TAG_LENGTH = 128;

	// PBKDF2 rounds. 600,000 is the OWASP recommendation for PBKDF2-HMAC-SHA256.
	// The key is made only once at startup, so this costs about half a second at startup and nothing per message.
	public static final int ITERATION_COUNT = 600_000;

	public static final int KEY_LENGTH = 256; // AES-256

	public static final String ALGORITHM_TYPE = "AES";

	public static final String ALGORITHM_NAME = "PBKDF2WithHmacSHA256";

	// One shared BouncyCastle provider (creating a new one for every message is slow).
	public static final Provider BOUNCY_CASTLE = new BouncyCastleProvider();

	/**
	 * Turn a password + salt into a 256-bit AES key with PBKDF2.
	 *
	 * PBKDF2 is slow ON PURPOSE to make password guessing hard.
	 * The result is always the same key for the same password and salt, so call this
	 * ONCE (when the app starts) and reuse the key, instead of making it for every message.
	 */
	public static SecretKeySpec deriveAesKey(char[] password, byte[] salt) {
		try {
			SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM_NAME);
			KeySpec spec = new PBEKeySpec(password, salt, ITERATION_COUNT, KEY_LENGTH);
			SecretKey secretKey = factory.generateSecret(spec);
			return new SecretKeySpec(secretKey.getEncoded(), ALGORITHM_TYPE);
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException("Could not create the AES key", e);
		}
	}

	public static SecretKey generateKey(int n) throws NoSuchAlgorithmException {
		KeyGenerator keyGenerator = KeyGenerator.getInstance("AES");
		keyGenerator.init(n);
		SecretKey key = keyGenerator.generateKey();
		return key;
	}
}
