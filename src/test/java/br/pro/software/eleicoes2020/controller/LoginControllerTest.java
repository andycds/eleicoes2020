package br.pro.software.eleicoes2020.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import br.pro.software.eleicoes2020.interceptor.LoginInterceptor;
import br.pro.software.eleicoes2020.model.Login;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.service.EleicaoService;
import br.pro.software.eleicoes2020.service.LoginService;
import br.pro.software.eleicoes2020.service.VotoService;

@ExtendWith(MockitoExtension.class)
class LoginControllerTest {

	@Mock
	private LoginService loginService;

	@Mock
	private VotoService votoService;

	@Mock
	private EleicaoService eleicaoService;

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
}
