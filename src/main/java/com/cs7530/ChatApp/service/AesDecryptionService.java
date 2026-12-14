package com.cs7530.ChatApp.service;

import static com.cs7530.ChatApp.crypto.CryptoUtil.CIPHER_TRANSFORMATION;
import static com.cs7530.ChatApp.crypto.CryptoUtil.GCM_IV_LENGTH;
import static com.cs7530.ChatApp.crypto.CryptoUtil.GCM_TAG_LENGTH;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.cs7530.ChatApp.crypto.CryptoUtil;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

//The @Service annotation in Spring is used to mark a class as a service provider, indicating that it holds the business logic of the application. 
//It is a specialization of the @Component annotation, which means it is also a Spring-managed component and can be autodetected through classpath scanning.

@Service
public class AesDecryptionService implements DecryptionService {

	private Logger logger = LoggerFactory.getLogger(AesDecryptionService.class);

	// The AES key is made ONCE here (PBKDF2 is slow on purpose) and reused for every message.
	private final SecretKeySpec secretKeySpec = CryptoUtil.deriveAesKey();

	@Override
	public String decrypt(String strToDecrypt) {

		long start = System.currentTimeMillis();
		//The Logger class in Java is part of the java.util.logging package and is used to log messages for debugging or monitoring purposes in an application. 

		logger.info("start decrption");
		logger.info("strToDecrypt {}", strToDecrypt);

		try {
			// 1. Undo Base64 to get the bytes: [ IV (12 bytes) | encrypted text ].
			byte[] ivAndCipher = Base64.getDecoder().decode(strToDecrypt);

			// 2. Split them: the first 12 bytes are the IV, the rest is the encrypted text.
			GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, ivAndCipher, 0, GCM_IV_LENGTH);

			// 3. Decrypt with AES in GCM mode, using the IV from the message.
			// If the text was changed, GCM's tag check fails and doFinal throws an error.
			Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION, new BouncyCastleProvider());

			cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, gcmSpec);

			byte[] plainBytes = cipher.doFinal(ivAndCipher, GCM_IV_LENGTH, ivAndCipher.length - GCM_IV_LENGTH);

			long finish = System.currentTimeMillis();
			long timeElapsed = finish - start;

			logger.info("complete decrption, took : {} milliseconds ", timeElapsed);

			String out = new String(plainBytes, StandardCharsets.UTF_8);

			logger.info("Decrypted string {}", out);
			return out;
		} catch (Exception e) {
			System.out.println("Error while decrypting: " + e.toString());
		}
		return null;
	}
}
