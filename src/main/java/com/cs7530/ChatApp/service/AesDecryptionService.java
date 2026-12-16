package com.cs7530.ChatApp.service;

import static com.cs7530.ChatApp.crypto.CryptoUtil.BOUNCY_CASTLE;
import static com.cs7530.ChatApp.crypto.CryptoUtil.CIPHER_TRANSFORMATION;
import static com.cs7530.ChatApp.crypto.CryptoUtil.GCM_IV_LENGTH;
import static com.cs7530.ChatApp.crypto.CryptoUtil.GCM_TAG_LENGTH;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

//The @Service annotation in Spring is used to mark a class as a service provider, indicating that it holds the business logic of the application.
//It is a specialization of the @Component annotation, which means it is also a Spring-managed component and can be autodetected through classpath scanning.

@Service
public class AesDecryptionService implements DecryptionService {

	private static final Logger logger = LoggerFactory.getLogger(AesDecryptionService.class);

	// The AES key, made once at startup by CryptoConfig and given to us by Spring.
	private final SecretKeySpec secretKeySpec;

	public AesDecryptionService(SecretKeySpec chatAesKey) {
		this.secretKeySpec = chatAesKey;
	}

	/** Returns the original text, or null if the input is not valid or was changed (tampered with). */
	@Override
	public String decrypt(String strToDecrypt) {
		// Never log the message itself: logs are not encrypted.
		try {
			// 1. Undo Base64 to get the bytes: [ IV (12 bytes) | encrypted text ].
			byte[] ivAndCipher = Base64.getDecoder().decode(strToDecrypt);

			// 2. Split them: the first 12 bytes are the IV, the rest is the encrypted text.
			GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, ivAndCipher, 0, GCM_IV_LENGTH);

			// 3. Decrypt with AES in GCM mode, using the IV from the message.
			// If the text was changed, GCM's tag check fails and doFinal throws an error.
			Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION, BOUNCY_CASTLE);
			cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, gcmSpec);
			byte[] plainBytes = cipher.doFinal(ivAndCipher, GCM_IV_LENGTH, ivAndCipher.length - GCM_IV_LENGTH);

			return new String(plainBytes, StandardCharsets.UTF_8);
		} catch (Exception e) {
			logger.warn("Decryption failed: {}", e.getClass().getSimpleName());
			return null;
		}
	}
}
