package com.cs7530.ChatApp.service;

import static com.cs7530.ChatApp.crypto.CryptoUtil.CIPHER_TRANSFORMATION;
import static com.cs7530.ChatApp.crypto.CryptoUtil.GCM_IV_LENGTH;
import static com.cs7530.ChatApp.crypto.CryptoUtil.GCM_TAG_LENGTH;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.cs7530.ChatApp.crypto.CryptoUtil;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AesEncrptionService implements EncryptionService {

	private Logger logger = LoggerFactory.getLogger(AesEncrptionService.class);

	// SecureRandom makes random numbers that are safe for cryptography.
	private final SecureRandom secureRandom = new SecureRandom();

	// The AES key is made ONCE here (PBKDF2 is slow on purpose) and reused for every message.
	private final SecretKeySpec secretKeySpec = CryptoUtil.deriveAesKey();

	@Override
	public String encrypt(String strToEncrypt) {

		long start = System.currentTimeMillis();

		logger.info("start encrption");
		logger.info("strToEncrypt {}", strToEncrypt);
		try {
			// 1. Make a brand-new random IV for this message.
			byte[] iv = new byte[GCM_IV_LENGTH];
			secureRandom.nextBytes(iv);
			GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);

			// 2. Encrypt with AES in GCM mode, using the random IV.
			Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION, new BouncyCastleProvider());

			cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec, gcmSpec);

			byte[] cipherBytes = cipher.doFinal(strToEncrypt.getBytes(StandardCharsets.UTF_8));//It is a character encoding standard used for electronic communication

			// 3. Put the IV in front of the encrypted bytes: [ IV (12 bytes) | encrypted text ].
			// The IV is not secret; the receiver needs it to decrypt.
			byte[] ivAndCipher = new byte[iv.length + cipherBytes.length];
			System.arraycopy(iv, 0, ivAndCipher, 0, iv.length);
			System.arraycopy(cipherBytes, 0, ivAndCipher, iv.length, cipherBytes.length);

			long finish = System.currentTimeMillis();
			long timeElapsed = finish - start;

			logger.info("complete encrption, took : {} milliseconds ", timeElapsed);

			// 4. Turn the bytes into normal text with Base64.
			String out = Base64.getEncoder().encodeToString(ivAndCipher);

			logger.info("Encrypted string {}", out);
			return out;
		} catch (Exception e) {
			System.out.println("Error while encrypting: " + e.toString());
		}
		return null;
	}
}
