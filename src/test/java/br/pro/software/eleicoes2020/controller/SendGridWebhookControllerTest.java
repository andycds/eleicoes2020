package br.pro.software.eleicoes2020.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import tools.jackson.databind.ObjectMapper;

import br.pro.software.eleicoes2020.service.ConfirmacaoEmailService;
import br.pro.software.eleicoes2020.service.SendGridWebhookSignatureVerifier;

class SendGridWebhookControllerTest {

	private final ObjectMapper objectMapper = new ObjectMapper();
	private final SendGridWebhookSignatureVerifier verifier = new SendGridWebhookSignatureVerifier();

	@Test
	void deveRejeitarCom401QuandoVerificacaoAtivaEChaveNaoConfigurada() {
		ConfirmacaoEmailService service = mock(ConfirmacaoEmailService.class);
		SendGridWebhookController controller = new SendGridWebhookController(service, verifier, objectMapper, "", true);

		ResponseEntity<String> response = controller.receberEventos("[]".getBytes(StandardCharsets.UTF_8), null, null);

		assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
		verify(service, never()).processarEventosWebhook(any());
	}

	@Test
	void deveAceitarCom200QuandoAssinaturaValida() throws Exception {
		KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
		gen.initialize(new ECGenParameterSpec("secp256r1"));
		KeyPair keyPair = gen.generateKeyPair();
		String pubBase64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());

		String timestamp = "1734567890";
		byte[] body = "[{\"email\":\"ana@teste.com\",\"event\":\"delivered\"}]".getBytes(StandardCharsets.UTF_8);
		Signature sig = Signature.getInstance("SHA256withECDSA");
		sig.initSign(keyPair.getPrivate());
		sig.update(timestamp.getBytes(StandardCharsets.UTF_8));
		sig.update(body);
		String signature = Base64.getEncoder().encodeToString(sig.sign());

		ConfirmacaoEmailService service = mock(ConfirmacaoEmailService.class);
		when(service.processarEventosWebhook(any())).thenReturn(1);

		SendGridWebhookController controller = new SendGridWebhookController(
				service, verifier, objectMapper, pubBase64, true);

		ResponseEntity<String> response = controller.receberEventos(body, signature, timestamp);

		assertEquals(HttpStatus.OK, response.getStatusCode());
		verify(service).processarEventosWebhook(any());
	}

	@Test
	void deveRejeitarCom401QuandoAssinaturaInvalida() throws Exception {
		KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
		gen.initialize(new ECGenParameterSpec("secp256r1"));
		KeyPair keyPair = gen.generateKeyPair();
		String pubBase64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());

		ConfirmacaoEmailService service = mock(ConfirmacaoEmailService.class);
		SendGridWebhookController controller = new SendGridWebhookController(
				service, verifier, objectMapper, pubBase64, true);

		byte[] body = "[{\"email\":\"ana@teste.com\",\"event\":\"delivered\"}]".getBytes(StandardCharsets.UTF_8);
		ResponseEntity<String> response = controller.receberEventos(body, "invalida", "1734567890");

		assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
		verify(service, never()).processarEventosWebhook(any());
	}

	@Test
	void deveRetornar400QuandoPayloadNaoForArrayJson() {
		ConfirmacaoEmailService service = mock(ConfirmacaoEmailService.class);
		SendGridWebhookController controller = new SendGridWebhookController(service, verifier, objectMapper, "", false);

		ResponseEntity<String> response = controller.receberEventos(
				"{\"event\":\"delivered\"}".getBytes(StandardCharsets.UTF_8), null, null);

		assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
		verify(service, never()).processarEventosWebhook(any());
	}

	@Test
	void deveRetornar400QuandoJsonForInvalido() {
		ConfirmacaoEmailService service = mock(ConfirmacaoEmailService.class);
		SendGridWebhookController controller = new SendGridWebhookController(service, verifier, objectMapper, "", false);

		ResponseEntity<String> response = controller.receberEventos(
				"{json-quebrado".getBytes(StandardCharsets.UTF_8), null, null);

		assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
		verify(service, never()).processarEventosWebhook(any());
	}
}
