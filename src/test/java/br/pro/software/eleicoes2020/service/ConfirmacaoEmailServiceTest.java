package br.pro.software.eleicoes2020.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.pro.software.eleicoes2020.model.ConfirmacaoEmail;
import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.repository.ConfirmacaoEmailRepository;
import br.pro.software.eleicoes2020.repository.PessoaRepository;

@ExtendWith(MockitoExtension.class)
class ConfirmacaoEmailServiceTest {

	@Mock
	private ConfirmacaoEmailRepository confirmacaoEmailRepo;

	@Mock
	private PessoaRepository pessoaRepo;

	@InjectMocks
	private ConfirmacaoEmailService service;

	private final ObjectMapper objectMapper = new ObjectMapper();

	@Test
	void registrarEnvioDeveSalvarNovoRegistroNormalizado() {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(3L);
		Pessoa pessoa = new Pessoa("1001", "abc");
		pessoa.setId(42L);
		pessoa.setEleicao(eleicao);

		when(confirmacaoEmailRepo.findFirstByPessoaIdAndEmailOrderByAtualizadoEmDesc(42L, "ana@teste.com"))
				.thenReturn(Optional.empty());

		service.registrarEnvio(pessoa, new EmailHelper.ResultadoEnvio("ANA@Teste.com ", "abc123.xyz", true, null));

		ArgumentCaptor<ConfirmacaoEmail> captor = ArgumentCaptor.forClass(ConfirmacaoEmail.class);
		verify(confirmacaoEmailRepo).save(captor.capture());
		ConfirmacaoEmail salvo = captor.getValue();
		assertEquals(42L, salvo.getPessoaId());
		assertEquals(3L, salvo.getEleicaoId());
		assertEquals("ana@teste.com", salvo.getEmail());
		assertEquals("abc123.xyz", salvo.getSgMessageId());
		assertEquals("enviado", salvo.getStatus());
		assertNull(salvo.getMotivo());
	}

	@Test
	void registrarEnvioNaoDeveSobrescreverSeWebhookJaChegouParaMesmaMensagem() {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(3L);
		Pessoa pessoa = new Pessoa("1001", "abc");
		pessoa.setId(42L);
		pessoa.setEleicao(eleicao);

		ConfirmacaoEmail existente = new ConfirmacaoEmail(42L, 3L, "ana@teste.com", "abc123", "delivered");
		existente.setUltimoEventoEpoch(1734567890L);

		when(confirmacaoEmailRepo.findFirstByPessoaIdAndEmailOrderByAtualizadoEmDesc(42L, "ana@teste.com"))
				.thenReturn(Optional.of(existente));

		service.registrarEnvio(pessoa, new EmailHelper.ResultadoEnvio("ana@teste.com", "abc123", true, null));

		verify(confirmacaoEmailRepo, never()).save(any());
	}

	@Test
	void processarEventosWebhookDeveAtualizarStatusPorSgMessageIdNormalizado() throws Exception {
		ConfirmacaoEmail existente = new ConfirmacaoEmail(42L, 3L, "ana@teste.com", "14c5d75ce93.dfd.64b469", "enviado");

		when(confirmacaoEmailRepo.findFirstBySgMessageIdOrderByAtualizadoEmDesc("14c5d75ce93.dfd.64b469"))
				.thenReturn(Optional.of(existente));

		JsonNode payload = objectMapper.readTree("""
				[
				  {
				    "email": "ana@teste.com",
				    "timestamp": 1734567890,
				    "event": "bounce",
				    "sg_message_id": "14c5d75ce93.dfd.64b469.filter0001.16648.5515E0B88.0",
				    "pessoa_id": "42",
				    "eleicao_id": "3",
				    "reason": "550 5.1.1 User unknown"
				  }
				]
				""");

		int processados = service.processarEventosWebhook(payload);

		assertEquals(1, processados);
		assertEquals("bounce", existente.getStatus());
		assertEquals("550 5.1.1 User unknown", existente.getMotivo());
		assertEquals(1734567890L, existente.getUltimoEventoEpoch());
		verify(confirmacaoEmailRepo).save(existente);
	}

	@Test
	void processarEventosWebhookDeveIgnorarEventoForaDeOrdemOuMenorPrioridadeNoMesmoSegundo() throws Exception {
		ConfirmacaoEmail existente = new ConfirmacaoEmail(42L, 3L, "ana@teste.com", "msg1", "delivered");
		existente.setUltimoEventoEpoch(1734567890L);

		when(confirmacaoEmailRepo.findFirstBySgMessageIdOrderByAtualizadoEmDesc("msg1"))
				.thenReturn(Optional.of(existente));

		JsonNode payload = objectMapper.readTree("""
				[
				  {
				    "email": "ana@teste.com",
				    "timestamp": 1734567880,
				    "event": "processed",
				    "sg_message_id": "msg1.filter001"
				  },
				  {
				    "email": "ana@teste.com",
				    "timestamp": 1734567890,
				    "event": "processed",
				    "sg_message_id": "msg1.filter001"
				  }
				]
				""");

		int processados = service.processarEventosWebhook(payload);

		assertEquals(0, processados);
		assertEquals("delivered", existente.getStatus());
		verify(confirmacaoEmailRepo, never()).save(any());
	}

	@Test
	void processarEventosWebhookDeveAceitarDeliveredNoMesmoSegundoDeProcessed() throws Exception {
		ConfirmacaoEmail existente = new ConfirmacaoEmail(42L, 3L, "ana@teste.com", "msg1", "processed");
		existente.setUltimoEventoEpoch(1734567890L);

		when(confirmacaoEmailRepo.findFirstBySgMessageIdOrderByAtualizadoEmDesc("msg1"))
				.thenReturn(Optional.of(existente));

		JsonNode payload = objectMapper.readTree("""
				[
				  {
				    "email": "ana@teste.com",
				    "timestamp": 1734567890,
				    "event": "delivered",
				    "sg_message_id": "msg1.filter001"
				  }
				]
				""");

		int processados = service.processarEventosWebhook(payload);

		assertEquals(1, processados);
		assertEquals("delivered", existente.getStatus());
		verify(confirmacaoEmailRepo).save(existente);
	}

	@Test
	void buscarPorEleicaoDeveAgruparPorPessoaEManterMaisRecentePorEmail() {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(3L);

		ConfirmacaoEmail recente = new ConfirmacaoEmail(1L, 3L, "ana@teste.com", "m2", "delivered");
		recente.setAtualizadoEm(ZonedDateTime.now(ZoneId.of("America/Sao_Paulo")));

		ConfirmacaoEmail antigoMesmoEmail = new ConfirmacaoEmail(1L, 3L, "ana@teste.com", "m1", "processed");
		antigoMesmoEmail.setAtualizadoEm(recente.getAtualizadoEm().minusMinutes(5));

		ConfirmacaoEmail segundoEmail = new ConfirmacaoEmail(1L, 3L, "ana2@teste.com", "m3", "bounce");
		segundoEmail.setAtualizadoEm(recente.getAtualizadoEm().minusMinutes(1));

		when(confirmacaoEmailRepo.findAllByEleicaoIdOrderByAtualizadoEmDesc(3L))
				.thenReturn(List.of(recente, segundoEmail, antigoMesmoEmail));

		Map<Long, List<ConfirmacaoEmail>> mapa = service.buscarPorEleicao(eleicao);

		assertTrue(mapa.containsKey(1L));
		assertEquals(2, mapa.get(1L).size());
		assertEquals("delivered", mapa.get(1L).get(0).getStatus());
		assertEquals("bounce", mapa.get(1L).get(1).getStatus());
	}
}
