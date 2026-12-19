package br.pro.software.eleicoes2020.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.repository.PessoaRepository;
import br.pro.software.eleicoes2020.repository.VotoRepository;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

	@Mock
	private VotoRepository votoRepository;

	@Mock
	private PessoaRepository pessoaRepository;

	@InjectMocks
	private ReportService reportService;

	@Test
	void votantesDeveExportarTsvComColunasDoLeiame() throws Exception {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(7L);

		Pessoa p1 = new Pessoa("1001", "s");
		p1.setDocOrigem("REG-1");
		p1.setNome("Ana Silva");
		p1.setEmail("ana@teste.com");
		p1.setCelular("11999990001");

		Pessoa p2 = new Pessoa("1002", "s");
		p2.setDocOrigem("REG-2");
		p2.setNome("Bruno Lima");
		p2.setEmail(null);
		p2.setCelular(null);

		when(pessoaRepository.findVotantesByEleicaoId(7L)).thenReturn(List.of(p1, p2));

		StringWriter sw = new StringWriter();
		reportService.votantes(sw, eleicao);

		String esperado = "login\tdoc_origem\tnome\temail\tcelular\n"
				+ "1001\tREG-1\tAna Silva\tana@teste.com\t11999990001\n"
				+ "1002\tREG-2\tBruno Lima\t\t\n";
		assertEquals(esperado, sw.toString());
	}

	@Test
	void naoVotantesDeveExportarTsvComColunaAptoNoFormatoPostgres() throws Exception {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(7L);

		Pessoa p1 = new Pessoa("2001", "s");
		p1.setDocOrigem("REG-10");
		p1.setApto(true);
		p1.setNome("Carla Souza");
		p1.setEmail("carla@teste.com");
		p1.setCelular("11988880001");

		Pessoa p2 = new Pessoa("2002", "s");
		p2.setDocOrigem("REG-11");
		p2.setApto(false);
		p2.setNome("Diego Costa");
		p2.setEmail("diego@teste.com");
		p2.setCelular(null);

		when(pessoaRepository.findNaoVotantesByEleicaoId(7L)).thenReturn(List.of(p1, p2));

		StringWriter sw = new StringWriter();
		reportService.naoVotantes(sw, eleicao);

		String esperado = "login\tdoc_origem\tapto\tnome\temail\tcelular\n"
				+ "2001\tREG-10\tt\tCarla Souza\tcarla@teste.com\t11988880001\n"
				+ "2002\tREG-11\tf\tDiego Costa\tdiego@teste.com\t\n";
		assertEquals(esperado, sw.toString());
	}
}
