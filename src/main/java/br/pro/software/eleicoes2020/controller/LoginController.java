package br.pro.software.eleicoes2020.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.ModelAndView;

import br.pro.software.eleicoes2020.model.Login;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.service.EleicaoService;
import br.pro.software.eleicoes2020.service.LoginService;
import br.pro.software.eleicoes2020.service.VotoService;

@Controller
public class LoginController {
	@Autowired
	private LoginService loginService;
	
	@Autowired
	private VotoService votoService;
	
	@Autowired
	private EleicaoService eleicaoService;

	@GetMapping(value = {"/login", "/"})
	public ModelAndView login() {
		ModelAndView mv = new ModelAndView("login");
		mv.addObject("login", new Login());
		return mv;
	}

	@PostMapping("/fazerLogin")
	public String fazerLogin(HttpServletRequest request, Login login) {
		if (login.getLogin() != null && login.getLogin().startsWith("master") && loginService.logarMaster(login)) {
			request.getSession().setAttribute("login", login);
			return "redirect:/master/painelDeControleApto";
		}
		Pessoa pessoa = loginService.obterPessoaPorDados(Pessoa.of(login));
		if (pessoa != null) {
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
			invalidarSessao(request);
			return "redirect:/login?senha";
		}
	}
	

	@GetMapping(value = {"/logout", "/sair"})
	public String logout(HttpServletRequest request) {
		invalidarSessao(request);
		return "redirect:/login";
	}

	private void invalidarSessao(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
	}

}
