package com.cs7530.ChatApp.crypto;

import java.security.GeneralSecurityException;
import java.security.NoSuchAlgorithmException;
import java.security.spec.KeySpec;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

public class CryptoUtil {

	/**
	 * AES Configuration Block Size 128 Key 128, 192, 256
	 */

	public static final char[] SECRET_KEY = "CS7530_SEC_K".toCharArray();

	public static final byte[] SALT = "CS7530_SALT".getBytes();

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

	public static final Integer ITERATION_COUNT = 65536;

	public static final Integer KEY_LENGTH = 256; // 128, 192, 256

	public static final String ALGORITHM_TYPE = "AES";

	public static final String ALGORITHM_NAME = "PBKDF2WithHmacSHA256";

	/**
	 * Turn the password (SECRET_KEY) + SALT into a 256-bit AES key with PBKDF2.
	 *
	 * PBKDF2 is slow ON PURPOSE (65,536 rounds, about 60 ms) to make password guessing hard.
	 * The result is always the same key, so call this ONCE (when the app starts)
	 * and reuse the key, instead of making it again for every message.
	 */
	public static SecretKeySpec deriveAesKey() {
		try {
			SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM_NAME);
			KeySpec spec = new PBEKeySpec(SECRET_KEY, SALT, ITERATION_COUNT, KEY_LENGTH);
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
