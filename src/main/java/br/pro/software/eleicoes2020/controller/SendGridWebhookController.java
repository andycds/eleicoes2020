package br.pro.software.eleicoes2020.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import br.pro.software.eleicoes2020.service.ConfirmacaoEmailService;
import br.pro.software.eleicoes2020.service.SendGridWebhookSignatureVerifier;

@RestController
@RequestMapping("/webhook/sendgrid")
public class SendGridWebhookController {

	private static final Logger logger = LoggerFactory.getLogger(SendGridWebhookController.class);

	public static final String HEADER_SIGNATURE = "X-Twilio-Email-Event-Webhook-Signature";
	public static final String HEADER_TIMESTAMP = "X-Twilio-Email-Event-Webhook-Timestamp";

	private final ConfirmacaoEmailService confirmacaoEmailService;
	private final SendGridWebhookSignatureVerifier signatureVerifier;
	private final ObjectMapper objectMapper;
	private final String webhookPublicKey;
	private final boolean verifySignature;

	@Autowired
	public SendGridWebhookController(
			ConfirmacaoEmailService confirmacaoEmailService,
			SendGridWebhookSignatureVerifier signatureVerifier,
			ObjectMapper objectMapper,
			@Value("${sendgrid.webhook.public-key:}") String webhookPublicKey,
			@Value("${sendgrid.webhook.verify-signature:true}") boolean verifySignature) {
		this.confirmacaoEmailService = confirmacaoEmailService;
		this.signatureVerifier = signatureVerifier;
		this.objectMapper = objectMapper;
		this.webhookPublicKey = webhookPublicKey;
		this.verifySignature = verifySignature;
	}

	@PostMapping
	public ResponseEntity<String> receberEventos(
			@RequestBody byte[] rawBody,
			@RequestHeader(value = HEADER_SIGNATURE, required = false) String signature,
			@RequestHeader(value = HEADER_TIMESTAMP, required = false) String timestamp) {

		if (verifySignature) {
			if (webhookPublicKey == null || webhookPublicKey.isBlank()) {
				logger.error("SENDGRID_WEBHOOK_PUBLIC_KEY não configurada; rejeitando requisição de webhook.");
				return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Webhook public key not configured");
			}
			if (!signatureVerifier.verificar(webhookPublicKey, rawBody, signature, timestamp)) {
				logger.warn("Assinatura inválida recebida no webhook do SendGrid.");
				return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid signature");
			}
		}

		try {
			JsonNode root = objectMapper.readTree(rawBody);
			if (root == null || !root.isArray()) {
				return ResponseEntity.badRequest().body("Expected JSON array");
			}
			int processados = confirmacaoEmailService.processarEventosWebhook(root);
			logger.info("Webhook SendGrid processado: {} evento(s)", processados);
			return ResponseEntity.ok("OK");
		} catch (JacksonException ex) {
			logger.warn("Payload JSON inválido recebido no webhook do SendGrid: {}", ex.getMessage());
			return ResponseEntity.badRequest().body("Invalid JSON payload");
		}
	}
}
