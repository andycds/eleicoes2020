package br.pro.software.eleicoes2020.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;

import br.pro.software.eleicoes2020.model.ConfirmacaoEmail;
import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.repository.ConfirmacaoEmailRepository;
import br.pro.software.eleicoes2020.repository.PessoaRepository;

@Service
public class ConfirmacaoEmailService {

	private static final Logger logger = LoggerFactory.getLogger(ConfirmacaoEmailService.class);
	private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
	private static final int TAMANHO_MAX_MOTIVO = 500;
	private static final long MARGEM_REENVIO_SEGUNDOS = 60L;

	private final ConfirmacaoEmailRepository confirmacaoEmailRepo;
	private final PessoaRepository pessoaRepo;

	@Autowired
	public ConfirmacaoEmailService(ConfirmacaoEmailRepository confirmacaoEmailRepo, PessoaRepository pessoaRepo) {
		this.confirmacaoEmailRepo = confirmacaoEmailRepo;
		this.pessoaRepo = pessoaRepo;
	}

	public void enviarEmail(Pessoa pessoa) {
		List<EmailHelper.ResultadoEnvio> resultados = EmailHelper.send(pessoa);
		for (EmailHelper.ResultadoEnvio resultado : resultados) {
			registrarEnvio(pessoa, resultado);
		}
	}

	public void registrarEnvio(Pessoa pessoa, EmailHelper.ResultadoEnvio resultado) {
		if (pessoa == null || resultado == null || resultado.email() == null || resultado.email().isBlank()) {
			return;
		}
		String emailNormalizado = ConfirmacaoEmail.normalizarEmail(resultado.email());
		String msgIdNormalizado = ConfirmacaoEmail.normalizarMessageId(resultado.sgMessageId());
		Long pessoaId = pessoa.getId();
		Long eleicaoId = pessoa.getEleicao() != null ? pessoa.getEleicao().getId() : null;

		Optional<ConfirmacaoEmail> existenteOpt = Optional.empty();
		if (pessoaId != null) {
			existenteOpt = confirmacaoEmailRepo.findFirstByPessoaIdAndEmailOrderByAtualizadoEmDesc(pessoaId, emailNormalizado);
		}

		if (existenteOpt.isPresent()) {
			ConfirmacaoEmail existente = existenteOpt.get();
			// Se o webhook chegou antes do retorno do mail/send para o mesmo sg_message_id, preserva o evento mais recente.
			if (msgIdNormalizado != null
					&& msgIdNormalizado.equals(existente.getSgMessageId())
					&& existente.getUltimoEventoEpoch() != null) {
				return;
			}
			existente.setEleicaoId(eleicaoId);
			existente.setSgMessageId(msgIdNormalizado);
			existente.setStatus(resultado.sucesso() ? "enviado" : "erro_envio");
			existente.setMotivo(resultado.sucesso() ? null : truncar(resultado.motivo()));
			existente.setUltimoEventoEpoch(null);
			existente.setAtualizadoEm(ZonedDateTime.now(FUSO_BRASIL));
			confirmacaoEmailRepo.save(existente);
			return;
		}

		ConfirmacaoEmail novo = new ConfirmacaoEmail(
				pessoaId,
				eleicaoId,
				emailNormalizado,
				msgIdNormalizado,
				resultado.sucesso() ? "enviado" : "erro_envio");
		novo.setMotivo(resultado.sucesso() ? null : truncar(resultado.motivo()));
		confirmacaoEmailRepo.save(novo);
	}

	public int processarEventosWebhook(JsonNode root) {
		if (root == null || !root.isArray()) {
			return 0;
		}
		int processados = 0;
		for (JsonNode evento : root) {
			try {
				if (processarEventoUnico(evento)) {
					processados++;
				}
			} catch (Exception ex) {
				logger.warn("Erro ao processar evento individual do webhook SendGrid: {}", ex.getMessage());
			}
		}
		return processados;
	}

	boolean processarEventoUnico(JsonNode evento) {
		if (evento == null || !evento.isObject()) {
			return false;
		}
		String emailBruto = texto(evento, "email");
		String tipoEventoBruto = texto(evento, "event");
		if (emailBruto == null || emailBruto.isBlank() || tipoEventoBruto == null || tipoEventoBruto.isBlank()) {
			return false;
		}

		String email = ConfirmacaoEmail.normalizarEmail(emailBruto);
		String novoStatus = ConfirmacaoEmail.normalizarStatus(tipoEventoBruto);
		String sgMessageId = ConfirmacaoEmail.normalizarMessageId(texto(evento, "sg_message_id"));
		Long pessoaId = parseLong(evento, "pessoa_id");
		Long eleicaoId = parseLong(evento, "eleicao_id");
		Long eventEpoch = parseLong(evento, "timestamp");

		ConfirmacaoEmail registro = localizarRegistro(sgMessageId, pessoaId, email).orElse(null);

		if (registro != null) {
			if (deveIgnorarEvento(registro, sgMessageId, novoStatus, eventEpoch)) {
				return false;
			}
		} else {
			if (eleicaoId == null && pessoaId != null) {
				eleicaoId = pessoaRepo.findById(pessoaId)
						.map(Pessoa::getEleicao)
						.map(Eleicao::getId)
						.orElse(null);
			}
			registro = new ConfirmacaoEmail(pessoaId, eleicaoId, email, sgMessageId, novoStatus);
		}

		if (registro.getPessoaId() == null && pessoaId != null) {
			registro.setPessoaId(pessoaId);
		}
		if (registro.getEleicaoId() == null && eleicaoId != null) {
			registro.setEleicaoId(eleicaoId);
		}
		if (sgMessageId != null) {
			registro.setSgMessageId(sgMessageId);
		}

		registro.setStatus(novoStatus);
		atualizarMotivo(registro, novoStatus, evento);

		if (eventEpoch != null) {
			registro.setUltimoEventoEpoch(eventEpoch);
			registro.setAtualizadoEm(Instant.ofEpochSecond(eventEpoch).atZone(FUSO_BRASIL));
		} else {
			registro.setAtualizadoEm(ZonedDateTime.now(FUSO_BRASIL));
		}

		confirmacaoEmailRepo.save(registro);
		return true;
	}

	public Map<Long, List<ConfirmacaoEmail>> buscarPorEleicao(Eleicao eleicao) {
		if (eleicao == null || eleicao.getId() == null) {
			return Collections.emptyMap();
		}
		List<ConfirmacaoEmail> registros = confirmacaoEmailRepo.findAllByEleicaoIdOrderByAtualizadoEmDesc(eleicao.getId());
		if (registros == null || registros.isEmpty()) {
			return Collections.emptyMap();
		}

		// Mantém no máximo 1 entrada (a mais recente) por (pessoaId, email).
		Map<Long, Map<String, ConfirmacaoEmail>> porPessoaEEmail = new HashMap<>();
		for (ConfirmacaoEmail registro : registros) {
			if (registro.getPessoaId() == null) {
				continue;
			}
			porPessoaEEmail
					.computeIfAbsent(registro.getPessoaId(), k -> new LinkedHashMap<>())
					.putIfAbsent(ConfirmacaoEmail.normalizarEmail(registro.getEmail()), registro);
		}

		Map<Long, List<ConfirmacaoEmail>> resultado = new HashMap<>();
		for (Map.Entry<Long, Map<String, ConfirmacaoEmail>> entry : porPessoaEEmail.entrySet()) {
			resultado.put(entry.getKey(), new ArrayList<>(entry.getValue().values()));
		}
		return resultado;
	}

	private Optional<ConfirmacaoEmail> localizarRegistro(String sgMessageId, Long pessoaId, String email) {
		if (sgMessageId != null) {
			Optional<ConfirmacaoEmail> porMsg = confirmacaoEmailRepo.findFirstBySgMessageIdOrderByAtualizadoEmDesc(sgMessageId);
			if (porMsg.isPresent()) {
				return porMsg;
			}
		}
		if (pessoaId != null) {
			Optional<ConfirmacaoEmail> porPessoa = confirmacaoEmailRepo
					.findFirstByPessoaIdAndEmailOrderByAtualizadoEmDesc(pessoaId, email);
			if (porPessoa.isPresent()) {
				return porPessoa;
			}
		}
		return confirmacaoEmailRepo.findFirstByEmailOrderByAtualizadoEmDesc(email);
	}

	private boolean deveIgnorarEvento(ConfirmacaoEmail atual, String novoMsgId, String novoStatus, Long eventEpoch) {
		boolean mesmaMensagem = novoMsgId != null && novoMsgId.equals(atual.getSgMessageId());

		// Evento atrasado de um envio anterior após um reenvio recente
		if (!mesmaMensagem && atual.getSgMessageId() != null && novoMsgId != null && eventEpoch != null) {
			if (atual.getUltimoEventoEpoch() != null && eventEpoch < atual.getUltimoEventoEpoch()) {
				return true;
			}
			if (atual.getUltimoEventoEpoch() == null && atual.getAtualizadoEm() != null
					&& eventEpoch < atual.getAtualizadoEm().toEpochSecond() - MARGEM_REENVIO_SEGUNDOS) {
				return true;
			}
		}

		if (atual.getUltimoEventoEpoch() != null && eventEpoch != null) {
			if (eventEpoch < atual.getUltimoEventoEpoch()) {
				return true;
			}
			if (eventEpoch.equals(atual.getUltimoEventoEpoch())
					&& prioridadeStatus(novoStatus) < prioridadeStatus(atual.getStatus())) {
				return true;
			}
		}
		return false;
	}

	private void atualizarMotivo(ConfirmacaoEmail registro, String novoStatus, JsonNode evento) {
		switch (novoStatus) {
			case "bounce", "dropped", "deferred", "spamreport" -> {
				String reason = texto(evento, "reason");
				String response = texto(evento, "response");
				String motivo = (reason != null && !reason.isBlank()) ? reason : response;
				registro.setMotivo(truncar(motivo));
			}
			case "delivered", "open", "click" -> registro.setMotivo(null);
			default -> {
				// mantém motivo anterior para eventos intermediários
			}
		}
	}

	static int prioridadeStatus(String status) {
		if (status == null) {
			return -1;
		}
		return switch (status) {
			case "enviado", "erro_envio" -> 0;
			case "processed" -> 1;
			case "deferred" -> 2;
			case "delivered", "bounce", "dropped" -> 3;
			case "open" -> 4;
			case "click" -> 5;
			case "spamreport", "unsubscribe", "group_unsubscribe", "group_resubscribe" -> 6;
			default -> 1;
		};
	}

	private String texto(JsonNode node, String campo) {
		JsonNode valor = node.get(campo);
		if (valor == null || valor.isNull()) {
			return null;
		}
		return valor.isString() ? valor.asString() : valor.toString();
	}

	private Long parseLong(JsonNode node, String campo) {
		JsonNode valor = node.get(campo);
		if (valor == null || valor.isNull()) {
			return null;
		}
		if (valor.isNumber()) {
			return valor.longValue();
		}
		String texto = valor.isString() ? valor.asString() : valor.toString();
		if (texto == null || texto.isBlank()) {
			return null;
		}
		try {
			return Long.parseLong(texto.trim());
		} catch (NumberFormatException ex) {
			return null;
		}
	}

	private String truncar(String valor) {
		if (valor == null || valor.isBlank()) {
			return null;
		}
		String trimmed = valor.trim();
		return trimmed.length() <= TAMANHO_MAX_MOTIVO ? trimmed : trimmed.substring(0, TAMANHO_MAX_MOTIVO);
	}
}
