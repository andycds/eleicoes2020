package br.pro.software.eleicoes2020.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZonedDateTime;

import org.junit.jupiter.api.Test;

import br.pro.software.eleicoes2020.model.Eleicao;

class EleicaoServiceTest {

	private final EleicaoService service = new EleicaoService();

	@Test
	void encerradaDeveRetornarTrueApenasAposOuNoFimDaEleicao() {
		ZonedDateTime fim = ZonedDateTime.parse("2026-12-18T18:00:00-03:00");
		Eleicao eleicao = new Eleicao();
		eleicao.setFim(fim);

		assertFalse(service.encerrada(eleicao, fim.minusSeconds(1)));
		assertTrue(service.encerrada(eleicao, fim));
		assertTrue(service.encerrada(eleicao, fim.plusSeconds(1)));
	}

	@Test
	void encerradaDeveRetornarFalseQuandoEleicaoOuFimNulo() {
		assertFalse(service.encerrada(null, ZonedDateTime.now()));
		assertFalse(service.encerrada(new Eleicao(), ZonedDateTime.now()));
	}
}
