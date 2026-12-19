package br.pro.software.eleicoes2020.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.OptionalLong;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.servlet.ModelAndView;

import br.pro.software.eleicoes2020.interceptor.LoginInterceptor;
import br.pro.software.eleicoes2020.model.Login;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.service.EleicaoService;
import br.pro.software.eleicoes2020.service.LoginService;
import br.pro.software.eleicoes2020.service.LoginThrottleService;
import br.pro.software.eleicoes2020.service.VotoService;

@ExtendWith(MockitoExtension.class)
class LoginControllerTest {

	@Mock
	private LoginService loginService;

	@Mock
	private VotoService votoService;

	@Mock
	private EleicaoService eleicaoService;

	@Mock
	private LoginThrottleService loginThrottleService;

	@InjectMocks
	private LoginController loginController;

	@Test
	void naoAptoNaoDeveCriarSessaoDeLogin() {
		Login login = new Login("eleitor1", "123");
		Pessoa pessoa = new Pessoa("eleitor1", "123");
		pessoa.setId(1L);
		pessoa.setApto(false);

		when(loginService.obterPessoaPorDados(any(Pessoa.class))).thenReturn(pessoa);
		when(votoService.jaVotou(pessoa)).thenReturn(false);
		when(eleicaoService.noPrazo(pessoa)).thenReturn(true);

		MockHttpServletRequest request = new MockHttpServletRequest();
		String result = loginController.fazerLogin(request, login);

		assertEquals("redirect:/login?naoApto", result);
		assertNull(request.getSession(false));
	}

	@Test
	void foraDoPrazoNaoDeveCriarSessaoDeLogin() {
		Login login = new Login("eleitor1", "123");
		Pessoa pessoa = new Pessoa("eleitor1", "123");
		pessoa.setId(1L);
		pessoa.setApto(true);

		when(loginService.obterPessoaPorDados(any(Pessoa.class))).thenReturn(pessoa);
		when(votoService.jaVotou(pessoa)).thenReturn(false);
		when(eleicaoService.noPrazo(pessoa)).thenReturn(false);

		MockHttpServletRequest request = new MockHttpServletRequest();
		String result = loginController.fazerLogin(request, login);

		assertEquals("redirect:/login?prazo", result);
		assertNull(request.getSession(false));
	}

	@Test
	void eleitorAptoNoPrazoDeveLogarERedirecionarParaVotar() {
		Login login = new Login("eleitor1", "123");
		Pessoa pessoa = new Pessoa("eleitor1", "123");
		pessoa.setId(1L);
		pessoa.setApto(true);

		when(loginService.obterPessoaPorDados(any(Pessoa.class))).thenReturn(pessoa);
		when(votoService.jaVotou(pessoa)).thenReturn(false);
		when(eleicaoService.noPrazo(pessoa)).thenReturn(true);

		MockHttpServletRequest request = new MockHttpServletRequest();
		String result = loginController.fazerLogin(request, login);

		assertEquals("redirect:/votar", result);
		assertNotNull(request.getSession(false));
		assertEquals(login, request.getSession(false).getAttribute("login"));
	}

	@Test
	void eleitorQueJaVotouDeveLogarERedirecionarParaComprovante() {
		Login login = new Login("eleitor1", "123");
		Pessoa pessoa = new Pessoa("eleitor1", "123");
		pessoa.setId(1L);
		pessoa.setApto(true);

		when(loginService.obterPessoaPorDados(any(Pessoa.class))).thenReturn(pessoa);
		when(votoService.jaVotou(pessoa)).thenReturn(true);

		MockHttpServletRequest request = new MockHttpServletRequest();
		String result = loginController.fazerLogin(request, login);

		assertEquals("redirect:/comprovante", result);
		assertNotNull(request.getSession(false));
		assertEquals(login, request.getSession(false).getAttribute("login"));
	}

	@Test
	void logoutDeveInvalidarSessao() {
		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpSession session = (MockHttpSession) request.getSession(true);
		session.setAttribute("login", new Login("eleitor1", "123"));

		String result = loginController.logout(request);

		assertEquals("redirect:/login", result);
		assertTrue(session.isInvalid());
		assertNull(request.getSession(false));
	}

	@Test
	void interceptorDeveBloquearSemCriarSessaoQuandoNaoAutenticado() throws Exception {
		LoginInterceptor interceptor = new LoginInterceptor();
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/votar");
		MockHttpServletResponse response = new MockHttpServletResponse();

		boolean allowed = interceptor.preHandle(request, response, new Object());

		assertFalse(allowed);
		assertEquals("/login", response.getRedirectedUrl());
		assertNull(request.getSession(false));
	}

	@Test
	void fazerLoginBloqueadoDeveRedirecionarSemConsultarCredenciais() {
		Login login = new Login("eleitor1", "errada");
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr("198.51.100.5");

		when(loginThrottleService.verificarBloqueio("198.51.100.5", "eleitor1"))
				.thenReturn(OptionalLong.of(30L));

		String result = loginController.fazerLogin(request, login);

		assertEquals("redirect:/login?bloqueado=30", result);
		assertNull(request.getSession(false));
		verify(loginService, never()).obterPessoaPorDados(any());
		verify(loginService, never()).logarMaster(any());
	}

	@Test
	void fazerLoginMasterInvalidoDeveRegistrarFalha() {
		Login login = new Login("master3", "errada");
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr("198.51.100.5");

		when(loginThrottleService.verificarBloqueio("198.51.100.5", "master3"))
				.thenReturn(OptionalLong.empty());
		when(loginService.logarMaster(login)).thenReturn(false);

		String result = loginController.fazerLogin(request, login);

		assertEquals("redirect:/login?senha", result);
		verify(loginThrottleService).registrarFalha("master3");
		verify(loginService, never()).obterPessoaPorDados(any());
	}

	@Test
	void fazerLoginComSenhaInvalidaDeveRegistrarFalha() {
		Login login = new Login("eleitor1", "errada");
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr("198.51.100.5");

		when(loginThrottleService.verificarBloqueio("198.51.100.5", "eleitor1"))
				.thenReturn(OptionalLong.empty());
		when(loginService.obterPessoaPorDados(any(Pessoa.class))).thenReturn(null);

		String result = loginController.fazerLogin(request, login);

		assertEquals("redirect:/login?senha", result);
		verify(loginThrottleService).registrarFalha("eleitor1");
	}

	@Test
	void telaLoginDeveSanitizarParametroBloqueado() {
		ModelAndView mvValido = loginController.login("45");
		assertEquals(45L, mvValido.getModel().get("esperaSegundos"));

		ModelAndView mvInvalido = loginController.login("texto-arbitrario");
		assertNull(mvInvalido.getModel().get("esperaSegundos"));
	}
}
