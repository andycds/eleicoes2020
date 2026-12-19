package br.pro.software.eleicoes2020.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class SendGridWebhookSignatureVerifierTest {

	private final SendGridWebhookSignatureVerifier verifier = new SendGridWebhookSignatureVerifier();

	private KeyPair gerarChaveEC() throws Exception {
		KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
		gen.initialize(new ECGenParameterSpec("secp256r1"));
		return gen.generateKeyPair();
	}

	private String assinar(KeyPair keyPair, String timestamp, byte[] payload) throws Exception {
		Signature sig = Signature.getInstance("SHA256withECDSA");
		sig.initSign(keyPair.getPrivate());
		sig.update(timestamp.getBytes(StandardCharsets.UTF_8));
		sig.update(payload);
		return Base64.getEncoder().encodeToString(sig.sign());
	}

	@Test
	void deveAceitarAssinaturaECDSAValidaComChaveBase64EPem() throws Exception {
		KeyPair keyPair = gerarChaveEC();
		String pubBase64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
		String pubPem = "-----BEGIN PUBLIC KEY-----\n" + pubBase64 + "\n-----END PUBLIC KEY-----";
		String timestamp = "1734567890";
		byte[] payload = "[{\"email\":\"ana@teste.com\",\"event\":\"delivered\"}]".getBytes(StandardCharsets.UTF_8);
		String signature = assinar(keyPair, timestamp, payload);

		assertTrue(verifier.verificar(pubBase64, payload, signature, timestamp));
		assertTrue(verifier.verificar(pubPem, payload, signature, timestamp));
	}

	@Test
	void deveRejeitarPayloadOuTimestampAdulterado() throws Exception {
		KeyPair keyPair = gerarChaveEC();
		String pubBase64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
		String timestamp = "1734567890";
		byte[] payload = "[{\"email\":\"ana@teste.com\",\"event\":\"delivered\"}]".getBytes(StandardCharsets.UTF_8);
		String signature = assinar(keyPair, timestamp, payload);

		byte[] adulterado = "[{\"email\":\"ana@teste.com\",\"event\":\"bounce\"}]".getBytes(StandardCharsets.UTF_8);
		assertFalse(verifier.verificar(pubBase64, adulterado, signature, timestamp));
		assertFalse(verifier.verificar(pubBase64, payload, signature, "1734567891"));
		assertFalse(verifier.verificar(pubBase64, payload, "assinatura-invalida", timestamp));
		assertFalse(verifier.verificar("", payload, signature, timestamp));
		assertFalse(verifier.verificar(pubBase64, payload, null, timestamp));
	}
}
