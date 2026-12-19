package br.pro.software.eleicoes2020.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Valida a assinatura ECDSA (SHA256withECDSA) dos eventos enviados pelo
 * Signed Event Webhook do SendGrid usando apenas a JCA padrão do JDK.
 */
@Component
public class SendGridWebhookSignatureVerifier {

	private static final Logger logger = LoggerFactory.getLogger(SendGridWebhookSignatureVerifier.class);

	public boolean verificar(String publicKeyBase64, byte[] payload, String signatureBase64, String timestamp) {
		if (isBlank(publicKeyBase64) || payload == null || isBlank(signatureBase64) || isBlank(timestamp)) {
			return false;
		}
		try {
			PublicKey publicKey = decodificarChavePublica(publicKeyBase64);
			byte[] signatureBytes = Base64.getDecoder().decode(signatureBase64.trim());
			byte[] timestampBytes = timestamp.getBytes(StandardCharsets.UTF_8);

			Signature verifier = Signature.getInstance("SHA256withECDSA");
			verifier.initVerify(publicKey);
			verifier.update(timestampBytes);
			verifier.update(payload);
			return verifier.verify(signatureBytes);
		} catch (IllegalArgumentException | GeneralSecurityException ex) {
			logger.warn("Falha ao verificar assinatura do webhook do SendGrid: {}", ex.getMessage());
			return false;
		}
	}

	private PublicKey decodificarChavePublica(String publicKeyBase64) throws GeneralSecurityException {
		String limpa = publicKeyBase64
				.replace("-----BEGIN PUBLIC KEY-----", "")
				.replace("-----END PUBLIC KEY-----", "")
				.replaceAll("\\s+", "");
		byte[] keyBytes = Base64.getDecoder().decode(limpa);
		KeyFactory keyFactory = KeyFactory.getInstance("EC");
		return keyFactory.generatePublic(new X509EncodedKeySpec(keyBytes));
	}

	private boolean isBlank(String valor) {
		return valor == null || valor.isBlank();
	}
}
