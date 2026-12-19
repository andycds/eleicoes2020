package br.pro.software.eleicoes2020.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.servlet.ModelAndView;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Login;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.model.Voto;
import br.pro.software.eleicoes2020.repository.PessoaRepository;
import br.pro.software.eleicoes2020.repository.VotoRepository;
import br.pro.software.eleicoes2020.service.VotoService;

@ExtendWith(MockitoExtension.class)
class MasterControllerTest {

	@Mock
	private PessoaRepository pessoaRepo;

	@Mock
	private VotoRepository votoRepo;

	@Mock
	private VotoService votoService;

	@InjectMocks
	private MasterController masterController;

	private String renderizarPainel(ModelAndView mv) {
		ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
		resolver.setPrefix("templates/");
		resolver.setSuffix(".html");
		resolver.setCharacterEncoding("UTF-8");

		SpringTemplateEngine engine = new SpringTemplateEngine();
		engine.setTemplateResolver(resolver);

		MockServletContext servletContext = new MockServletContext();
		MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
		MockHttpServletResponse response = new MockHttpServletResponse();
		var exchange = JakartaServletWebApplication.buildApplication(servletContext)
				.buildExchange(request, response);

		WebContext context = new WebContext(exchange);
		context.setVariables(mv.getModel());
		return engine.process(mv.getViewName(), context);
	}

	private Pessoa criarPessoa(Long id, String nome, boolean apto, Eleicao eleicao) {
		Pessoa p = new Pessoa("login" + id, "123");
		p.setId(id);
		p.setNome(nome);
		p.setEmail("login" + id + "@teste.com");
		p.setApto(apto);
		p.setEleicao(eleicao);
		return p;
	}

	@Test
	void painelDeControleAptoDeveMostrarContagemNoBotaoAptoEMolduraSelecionada() {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(1L);
		eleicao.setNome("CONRE 3");

		Pessoa p1 = criarPessoa(1L, "Ana", true, eleicao);
		Pessoa p2 = criarPessoa(2L, "Bruno", true, eleicao);

		when(pessoaRepo.findAllByEleicaoAndApto(eleicao, true)).thenReturn(new ArrayList<>(List.of(p1, p2)));
		when(votoRepo.findAll()).thenReturn(List.of());

		ModelAndView mv = masterController.painelDeControleApto(new Login("master", "123"), eleicao);
		assertEquals("apto", mv.getModel().get("abaAtiva"));

		String html = renderizarPainel(mv);
		assertFalse(html.contains("Nesta lista:"));
		assertTrue(html.contains("class=\"btn btn-success\""));
		assertTrue(html.contains(">Apto (2)</button>"));
		assertTrue(html.contains(">Votou</button>"));
		assertTrue(html.contains(">Não Apto</button>"));
		assertTrue(html.contains("class=\"btn-moldura mr-2 btn-moldura-apto\""));
		assertFalse(html.contains("class=\"btn-moldura mr-2 btn-moldura-votou\""));
		assertFalse(html.contains("class=\"btn-moldura mr-2 btn-moldura-nao-apto\""));
	}

	@Test
	void painelDeControleVotouDeveMostrarContagemNoBotaoVotouVerdeEMolduraSelecionada() {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(1L);
		eleicao.setNome("CONRE 3");

		Pessoa p1 = criarPessoa(1L, "Ana", true, eleicao);
		Voto v1 = new Voto(p1, new Long[] { 10L }, eleicao, "127.0.0.1");

		when(votoRepo.findAll()).thenReturn(List.of(v1));

		ModelAndView mv = masterController.painelDeControleVotou(new Login("master", "123"), eleicao);
		assertEquals("votou", mv.getModel().get("abaAtiva"));

		String html = renderizarPainel(mv);
		assertFalse(html.contains("Nesta lista:"));
		assertTrue(html.contains("class=\"btn btn-success\""));
		assertTrue(html.contains(">Votou (1)</button>"));
		assertTrue(html.contains(">Apto</button>"));
		assertTrue(html.contains(">Não Apto</button>"));
		assertTrue(html.contains("class=\"btn-moldura mr-2 btn-moldura-votou\""));
		assertFalse(html.contains("class=\"btn-moldura mr-2 btn-moldura-apto\""));
		assertFalse(html.contains("class=\"btn-moldura mr-2 btn-moldura-nao-apto\""));
	}

	@Test
	void painelDeControleNaoAptoDeveMostrarContagemNoBotaoNaoAptoEMolduraSelecionada() {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(1L);
		eleicao.setNome("CONRE 3");

		Pessoa p1 = criarPessoa(1L, "Carlos", false, eleicao);
		Pessoa p2 = criarPessoa(2L, "Daniela", false, eleicao);
		Pessoa p3 = criarPessoa(3L, "Eduardo", false, eleicao);

		when(pessoaRepo.findAllByEleicaoAndApto(eleicao, false)).thenReturn(new ArrayList<>(List.of(p1, p2, p3)));

		ModelAndView mv = masterController.painelDeControleNaoApto(new Login("master", "123"), eleicao);
		assertEquals("naoApto", mv.getModel().get("abaAtiva"));

		String html = renderizarPainel(mv);
		assertFalse(html.contains("Nesta lista:"));
		assertTrue(html.contains("class=\"btn btn-success\""));
		assertTrue(html.contains(">Não Apto (3)</button>"));
		assertTrue(html.contains(">Votou</button>"));
		assertTrue(html.contains(">Apto</button>"));
		assertTrue(html.contains("class=\"btn-moldura mr-2 btn-moldura-nao-apto\""));
		assertFalse(html.contains("class=\"btn-moldura mr-2 btn-moldura-votou\""));
		assertFalse(html.contains("class=\"btn-moldura mr-2 btn-moldura-apto\""));
	}

	@Test
	void painelDeControleTotalDeveMostrarContagemNoBotaoAptoEMolduraSelecionada() {
		Eleicao eleicao = new Eleicao();
		eleicao.setId(1L);
		eleicao.setNome("CONRE 3");

		Pessoa p1 = criarPessoa(1L, "Ana", true, eleicao);
		Pessoa p2 = criarPessoa(2L, "Bruno", true, eleicao);

		when(pessoaRepo.findAllByEleicaoAndApto(eleicao, true)).thenReturn(new ArrayList<>(List.of(p1, p2)));
		when(votoRepo.findAll()).thenReturn(List.of());

		ModelAndView mv = masterController.painelDeControleVotouTotal(new Login("master", "123"), eleicao);
		assertEquals("apto", mv.getModel().get("abaAtiva"));

		String html = renderizarPainel(mv);
		assertFalse(html.contains("Nesta lista:"));
		assertTrue(html.contains("class=\"btn btn-success\""));
		assertTrue(html.contains(">Apto (2)</button>"));
		assertTrue(html.contains(">Votou</button>"));
		assertTrue(html.contains(">Não Apto</button>"));
		assertTrue(html.contains("class=\"btn-moldura mr-2 btn-moldura-apto\""));
		assertFalse(html.contains("class=\"btn-moldura mr-2 btn-moldura-votou\""));
		assertFalse(html.contains("class=\"btn-moldura mr-2 btn-moldura-nao-apto\""));
	}
}
