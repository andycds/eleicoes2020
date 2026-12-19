package br.pro.software.eleicoes2020.model;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "confirmacao_email", indexes = {
		@Index(name = "idx_confirmacao_email_eleicao", columnList = "eleicao_id"),
		@Index(name = "idx_confirmacao_email_pessoa_email", columnList = "pessoa_id, email"),
		@Index(name = "idx_confirmacao_email_sg_msg", columnList = "sg_message_id"),
		@Index(name = "idx_confirmacao_email_email", columnList = "email")
})
@Data
@NoArgsConstructor
public class ConfirmacaoEmail {

	private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
	private static final DateTimeFormatter FORMATO_CURTO = DateTimeFormatter.ofPattern("dd/MM HH:mm");
	private static final DateTimeFormatter FORMATO_COMPLETO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "pessoa_id")
	private Long pessoaId;

	@Column(name = "eleicao_id")
	private Long eleicaoId;

	@Column(nullable = false)
	private String email;

	@Column(name = "sg_message_id")
	private String sgMessageId;

	@Column(nullable = false, length = 32)
	private String status;

	@Column(length = 500)
	private String motivo;

	@Column(name = "ultimo_evento_epoch")
	private Long ultimoEventoEpoch;

	@Column(name = "atualizado_em")
	private ZonedDateTime atualizadoEm;

	public ConfirmacaoEmail(Long pessoaId, Long eleicaoId, String email, String sgMessageId, String status) {
		this.pessoaId = pessoaId;
		this.eleicaoId = eleicaoId;
		this.email = normalizarEmail(email);
		this.sgMessageId = normalizarMessageId(sgMessageId);
		this.status = normalizarStatus(status);
		this.atualizadoEm = ZonedDateTime.now(FUSO_BRASIL);
	}

	public static String normalizarEmail(String email) {
		return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
	}

	public static String normalizarMessageId(String messageId) {
		if (messageId == null || messageId.isBlank()) {
			return null;
		}
		String trimmed = messageId.trim();
		int filterIdx = trimmed.indexOf(".filter");
		if (filterIdx > 0) {
			return trimmed.substring(0, filterIdx);
		}
		return trimmed;
	}

	public static String normalizarStatus(String status) {
		return status == null ? "desconhecido" : status.trim().toLowerCase(Locale.ROOT);
	}

	public String getStatusDescricao() {
		if (status == null) {
			return "—";
		}
		return switch (status) {
			case "enviado" -> "Enviado";
			case "processed" -> "Processado";
			case "delivered" -> "Entregue";
			case "open" -> "Aberto";
			case "click" -> "Clicado";
			case "deferred" -> "Adiado";
			case "bounce" -> "Rejeitado";
			case "dropped" -> "Descartado";
			case "spamreport" -> "Spam";
			case "unsubscribe", "group_unsubscribe" -> "Descadastrado";
			case "group_resubscribe" -> "Reinscrito";
			case "erro_envio" -> "Erro envio";
			default -> status;
		};
	}

	public String getBadgeClass() {
		if (status == null) {
			return "badge-light";
		}
		return switch (status) {
			case "delivered" -> "badge-success";
			case "open", "click" -> "badge-primary";
			case "processed", "group_resubscribe" -> "badge-info";
			case "enviado" -> "badge-secondary";
			case "deferred" -> "badge-warning";
			case "bounce", "dropped", "spamreport", "erro_envio" -> "badge-danger";
			case "unsubscribe", "group_unsubscribe" -> "badge-dark";
			default -> "badge-secondary";
		};
	}

	public String getDataFormatada() {
		if (atualizadoEm == null) {
			return "";
		}
		return atualizadoEm.withZoneSameInstant(FUSO_BRASIL).format(FORMATO_CURTO);
	}

	public String getTooltip() {
		StringBuilder sb = new StringBuilder();
		if (email != null && !email.isBlank()) {
			sb.append(email).append(" — ");
		}
		sb.append(getStatusDescricao());
		if (atualizadoEm != null) {
			sb.append(" em ").append(atualizadoEm.withZoneSameInstant(FUSO_BRASIL).format(FORMATO_COMPLETO));
		}
		if (motivo != null && !motivo.isBlank()) {
			sb.append(" | Motivo: ").append(motivo);
		}
		return sb.toString();
	}
}
