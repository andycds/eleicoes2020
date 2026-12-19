package br.pro.software.eleicoes2020.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.sendgrid.helpers.mail.Mail;

import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Pessoa;

class EmailHelperTest {

	@Test
	void construirMailDeveIncluirCustomArgsDePessoaEEleicao() {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(3L);
		eleicao.setNome("CONRE 3");
		eleicao.setDescritivoEmail("Votação online");

		Pessoa pessoa = new Pessoa("1001", "senha123");
		pessoa.setId(77L);
		pessoa.setNome("Ana");
		pessoa.setEleicao(eleicao);

		Mail mail = EmailHelper.construirMail(pessoa, "ana@teste.com");

		assertEquals("conre3@extremodev.com", mail.getFrom().getEmail());
		assertEquals("77", mail.getCustomArgs().get("pessoa_id"));
		assertEquals("3", mail.getCustomArgs().get("eleicao_id"));
	}

	@Test
	void extrairMessageIdDeveEncontrarHeaderSemSensibilidadeACaixa() {
		assertEquals("abc123", EmailHelper.extrairMessageId(Map.of("x-message-id", "abc123")));
		assertEquals("xyz789", EmailHelper.extrairMessageId(Map.of("X-Message-Id", "xyz789")));
		assertNull(EmailHelper.extrairMessageId(Map.of("Content-Type", "application/json")));
	}
}
