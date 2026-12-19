package br.pro.software.eleicoes2020.controller;

import java.util.OptionalLong;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import br.pro.software.eleicoes2020.model.Login;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.service.EleicaoService;
import br.pro.software.eleicoes2020.service.LoginService;
import br.pro.software.eleicoes2020.service.LoginThrottleService;
import br.pro.software.eleicoes2020.service.VotoService;

@Controller
public class LoginController {
	@Autowired
	private LoginService loginService;
	
	@Autowired
	private VotoService votoService;
	
	@Autowired
	private EleicaoService eleicaoService;

	@Autowired
	private LoginThrottleService loginThrottleService;

	@GetMapping(value = {"/login", "/"})
	public ModelAndView login(@RequestParam(value = "bloqueado", required = false) String bloqueado) {
		ModelAndView mv = new ModelAndView("login");
		mv.addObject("login", new Login());
		mv.addObject("esperaSegundos", parseSegundosPositivos(bloqueado));
		return mv;
	}

	@PostMapping("/fazerLogin")
	public String fazerLogin(HttpServletRequest request, Login login) {
		String username = login != null ? login.getLogin() : null;
		if (loginThrottleService != null) {
			OptionalLong espera = loginThrottleService.verificarBloqueio(request.getRemoteAddr(), username);
			if (espera.isPresent()) {
				invalidarSessao(request);
				return "redirect:/login?bloqueado=" + espera.getAsLong();
			}
		}

		if (username != null && username.startsWith("master")) {
			if (loginService.logarMaster(login)) {
				registrarSucesso(username);
				request.getSession().setAttribute("login", login);
				return "redirect:/master/painelDeControleApto";
			}
			registrarFalha(username);
			invalidarSessao(request);
			return "redirect:/login?senha";
		}

		Pessoa pessoa = loginService.obterPessoaPorDados(Pessoa.of(login));
		if (pessoa != null) {
			registrarSucesso(username);
			if (votoService.jaVotou(pessoa)) {
				request.getSession().setAttribute("login", login);
				return "redirect:/comprovante";
			}
			if (eleicaoService.noPrazo(pessoa)) {
				if (Boolean.TRUE.equals(pessoa.getApto())) {
					request.getSession().setAttribute("login", login);
					return "redirect:/votar";
				} else {
					invalidarSessao(request);
					return "redirect:/login?naoApto";
				}
			} else {
				invalidarSessao(request);
				return "redirect:/login?prazo";
			}
		} else {
			registrarFalha(username);
			invalidarSessao(request);
			return "redirect:/login?senha";
		}
	}
	

	@GetMapping(value = {"/logout", "/sair"})
	public String logout(HttpServletRequest request) {
		invalidarSessao(request);
		return "redirect:/login";
	}

	private void registrarFalha(String username) {
		if (loginThrottleService != null) {
			loginThrottleService.registrarFalha(username);
		}
	}

	private void registrarSucesso(String username) {
		if (loginThrottleService != null) {
			loginThrottleService.registrarSucesso(username);
		}
	}

	private Long parseSegundosPositivos(String valor) {
		if (valor == null || valor.isBlank()) {
			return null;
		}
		try {
			long parsed = Long.parseLong(valor.trim());
			return parsed > 0 ? parsed : null;
		} catch (NumberFormatException ex) {
			return null;
		}
	}

	private void invalidarSessao(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
	}

}
