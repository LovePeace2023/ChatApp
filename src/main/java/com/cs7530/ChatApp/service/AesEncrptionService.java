package com.cs7530.ChatApp.service;

import static com.cs7530.ChatApp.crypto.CryptoUtil.BOUNCY_CASTLE;
import static com.cs7530.ChatApp.crypto.CryptoUtil.CIPHER_TRANSFORMATION;
import static com.cs7530.ChatApp.crypto.CryptoUtil.GCM_IV_LENGTH;
import static com.cs7530.ChatApp.crypto.CryptoUtil.GCM_TAG_LENGTH;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AesEncrptionService implements EncryptionService {

	private static final Logger logger = LoggerFactory.getLogger(AesEncrptionService.class);

	// SecureRandom makes random numbers that are safe for cryptography.
	private final SecureRandom secureRandom = new SecureRandom();

	// The AES key, made once at startup by CryptoConfig and given to us by Spring.
	private final SecretKeySpec secretKeySpec;

	public AesEncrptionService(SecretKeySpec chatAesKey) {
		this.secretKeySpec = chatAesKey;
	}

	@Override
	public String encrypt(String strToEncrypt) {
		// Never log the message itself: logs are not encrypted.
		try {
			// 1. Make a brand-new random IV for this message.
			byte[] iv = new byte[GCM_IV_LENGTH];
			secureRandom.nextBytes(iv);
			GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);

			// 2. Encrypt with AES in GCM mode, using the random IV.
			Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION, BOUNCY_CASTLE);
			cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec, gcmSpec);
			byte[] cipherBytes = cipher.doFinal(strToEncrypt.getBytes(StandardCharsets.UTF_8));

			// 3. Put the IV in front of the encrypted bytes: [ IV (12 bytes) | encrypted text ].
			// The IV is not secret; the receiver needs it to decrypt.
			byte[] ivAndCipher = new byte[iv.length + cipherBytes.length];
			System.arraycopy(iv, 0, ivAndCipher, 0, iv.length);
			System.arraycopy(cipherBytes, 0, ivAndCipher, iv.length, cipherBytes.length);

			// 4. Turn the bytes into normal text with Base64.
			return Base64.getEncoder().encodeToString(ivAndCipher);
		} catch (Exception e) {
			logger.warn("Encryption failed: {}", e.getClass().getSimpleName());
			return null;
		}
	}
}
