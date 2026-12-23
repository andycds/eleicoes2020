package br.pro.software.eleicoes2020.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import br.pro.software.eleicoes2020.model.Candidato;
import br.pro.software.eleicoes2020.model.ConfirmacaoEmail;
import br.pro.software.eleicoes2020.model.ConfirmacaoSMS;
import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.model.Voto;
import br.pro.software.eleicoes2020.repository.CandidatoRepository;
import br.pro.software.eleicoes2020.repository.ConfirmacaoEmailRepository;
import br.pro.software.eleicoes2020.repository.ConfirmacaoSMSRepository;
import br.pro.software.eleicoes2020.repository.EleicaoRepository;
import br.pro.software.eleicoes2020.repository.PessoaRepository;
import br.pro.software.eleicoes2020.repository.VotoRepository;

@ExtendWith(MockitoExtension.class)
class BackupServiceTest {

	@Mock
	private CandidatoRepository candidatoRepo;

	@Mock
	private EleicaoRepository eleicaoRepo;

	@Mock
	private PessoaRepository pessoaRepo;

	@Mock
	private VotoRepository votoRepo;

	@Mock
	private ConfirmacaoSMSRepository confirmacaoSMSRepo;

	@Mock
	private ConfirmacaoEmailRepository confirmacaoEmailRepo;

	@InjectMocks
	private BackupService backupService;

	@Test
	void gerarBackupZipDeveExportarTodasAsTabelasDeTodasAsEleicoesNoFormatoTsv() throws Exception {
		Eleicao e1 = new Eleicao();
		e1.setId(1L);
		e1.setNome("CONRE 2");
		e1.setCabecalho("Cab 1");
		e1.setDescritivoEmail("Desc 1");
		e1.setInicio(ZonedDateTime.parse("2026-12-10T10:00:00Z"));
		e1.setFim(ZonedDateTime.parse("2026-12-19T23:00:00Z"));
		e1.setRodape("Rodape 1");
		e1.setSenha("master1");
		e1.setShuffle(true);

		Eleicao e2 = new Eleicao();
		e2.setId(2L);
		e2.setNome("CONRE 3");
		e2.setInicio(ZonedDateTime.parse("2026-12-10T10:00:00Z"));
		e2.setFim(ZonedDateTime.parse("2026-12-19T23:00:00Z"));
		e2.setSenha("master2");
		e2.setShuffle(false);

		Candidato c1 = new Candidato();
		c1.setId(7L);
		c1.setCargo(1);
		c1.setNome("Ana");
		c1.setEleicao(e1);

		Candidato c2 = new Candidato();
		c2.setId(30L);
		c2.setCargo(1);
		c2.setNome("Voto em Branco");
		c2.setEleicao(e2);

		Pessoa p1 = new Pessoa("1001", "s1");
		p1.setId(10L);
		p1.setApto(true);
		p1.setCelular("11999990000");
		p1.setDocOrigem("DOC1");
		p1.setEmail("ana@teste.com");
		p1.setNome("Ana Silva");
		p1.setEleicao(e1);

		Pessoa p2 = new Pessoa("2001", "s2");
		p2.setId(20L);
		p2.setApto(false);
		p2.setDocOrigem("DOC2");
		p2.setNome("Bruno Lima");
		p2.setEleicao(e2);

		Voto v1 = new Voto(p1, new Long[] { 7L, 8L }, e1, "198.51.100.1");
		v1.setId(100L);
		v1.setCriado(ZonedDateTime.parse("2026-12-10T11:26:58.065662Z"));

		ConfirmacaoSMS sms = new ConfirmacaoSMS("sms-1", "11999990000");
		sms.setData(ZonedDateTime.parse("2026-12-17T14:07:08.252124Z"));

		ConfirmacaoEmail ce = new ConfirmacaoEmail(10L, 1L, "ana@teste.com", "msg-1", "delivered");
		ce.setId(50L);
		ce.setUltimoEventoEpoch(1734567890L);
		ce.setAtualizadoEm(ZonedDateTime.parse("2026-12-17T15:00:00Z"));

		when(eleicaoRepo.findAll()).thenReturn(List.of(e1, e2));
		when(candidatoRepo.findAll()).thenReturn(List.of(c1, c2));
		when(pessoaRepo.findAll()).thenReturn(List.of(p1, p2));
		when(votoRepo.findAll()).thenReturn(List.of(v1));
		when(confirmacaoSMSRepo.findAll()).thenReturn(List.of(sms));
		when(confirmacaoEmailRepo.findAll()).thenReturn(List.of(ce));

		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		backupService.gerarBackupZip(baos);

		Map<String, String> entradas = lerZip(baos.toByteArray());
		assertEquals(6, entradas.size());
		assertTrue(entradas.containsKey("FTcandidato.tsv"));
		assertTrue(entradas.containsKey("FTeleicao.tsv"));
		assertTrue(entradas.containsKey("FTpessoa.tsv"));
		assertTrue(entradas.containsKey("FTvoto.tsv"));
		assertTrue(entradas.containsKey("FTconfirmacaosms.tsv"));
		assertTrue(entradas.containsKey("FTconfirmacao_email.tsv"));

		assertEquals(
				"id\tcargo\tnome\teleicao_id\n"
						+ "7\t1\tAna\t1\n"
						+ "30\t1\tVoto em Branco\t2\n",
				entradas.get("FTcandidato.tsv"));

		assertEquals(
				"eleicao_id\tcabecalho\tdescritivo_email\tfim\tinicio\tnome\trodape\tsenha\tshuffle\n"
						+ "1\tCab 1\tDesc 1\t2026-12-19 23:00:00.000000+00\t2026-12-10 10:00:00.000000+00\tCONRE 2\tRodape 1\tmaster1\tt\n"
						+ "2\t\t\t2026-12-19 23:00:00.000000+00\t2026-12-10 10:00:00.000000+00\tCONRE 3\t\tmaster2\tf\n",
				entradas.get("FTeleicao.tsv"));

		assertEquals(
				"id\tapto\tcelular\tdoc_origem\temail\tlogin\tnome\tsenha\teleicao_id\n"
						+ "10\tt\t11999990000\tDOC1\tana@teste.com\t1001\tAna Silva\ts1\t1\n"
						+ "20\tf\t\tDOC2\t\t2001\tBruno Lima\ts2\t2\n",
				entradas.get("FTpessoa.tsv"));

		assertEquals(
				"id\tcandidatos_id\tcriado\tip\teleicao_id\tpessoa_id\n"
						+ "100\t{7,8}\t2026-12-10 11:26:58.065662+00\t198.51.100.1\t1\t10\n",
				entradas.get("FTvoto.tsv"));

		assertEquals(
				"id\tcelular\tdata\n"
						+ "sms-1\t11999990000\t2026-12-17 14:07:08.252124+00\n",
				entradas.get("FTconfirmacaosms.tsv"));

		assertEquals(
				"id\tpessoa_id\teleicao_id\temail\tsg_message_id\tstatus\tmotivo\tultimo_evento_epoch\tatualizado_em\n"
						+ "50\t10\t1\tana@teste.com\tmsg-1\tdelivered\t\t1734567890\t2026-12-17 15:00:00.000000+00\n",
				entradas.get("FTconfirmacao_email.tsv"));
	}

	private Map<String, String> lerZip(byte[] bytes) throws Exception {
		Map<String, String> conteudo = new LinkedHashMap<>();
		try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				conteudo.put(entry.getName(), new String(zis.readAllBytes(), StandardCharsets.UTF_8));
				zis.closeEntry();
			}
		}
		return conteudo;
	}
}
