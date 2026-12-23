package br.pro.software.eleicoes2020.controller;

import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import br.pro.software.eleicoes2020.service.*;
import jakarta.servlet.http.HttpServletRequest;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

import br.pro.software.eleicoes2020.model.ConfirmacaoEmail;
import br.pro.software.eleicoes2020.model.ConfirmacaoSMS;
import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Login;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.repository.ConfirmacaoSMSRepository;
import br.pro.software.eleicoes2020.repository.PessoaRepository;
import br.pro.software.eleicoes2020.repository.VotoRepository;

@Controller
@RequestMapping("/master")
public class MasterController {
	@Autowired
	LoginService loginService;
	
	@Autowired 
	PessoaRepository pessoaRepo;
	
	@Autowired
	VotoService votoService;
	
	@Autowired
	VotoRepository votoRepo;

	@Autowired
	ReportService reportService;

	@Autowired
	EleicaoService eleicaoService;

	@Autowired
	BackupService backupService;
	
	@Autowired
	private ConfirmacaoSMSRepository confirmacaoSMSRepo;

	@Autowired
	private ConfirmacaoEmailService confirmacaoEmailService;
	
	@ModelAttribute
	public void addAttributes(HttpServletRequest request, Model model) {
		Login login = (Login) request.getSession().getAttribute("login");
		if (loginService.logarMaster(login)) {
			model.addAttribute("login", login);
			model.addAttribute("eleicao", loginService.eleicaoDoMaster(login).orElse(null));
		}
	}

	@GetMapping("/painelDeControleLento")
	public ModelAndView painelDeControle(@ModelAttribute("pessoa") Login login,
			@ModelAttribute("eleicao") Eleicao eleicao) {
		ModelAndView mv = new ModelAndView("painelDeControle");
		mv.addObject("eleicao", eleicao);
		mv.addObject("pessoas", pessoaRepo.findAllByEleicaoOrderByIdAsc(eleicao));
		mv.addObject("votoService", votoService);
		mv.addObject("pesEdit", new Pessoa());
		return mv;
	}

	@GetMapping("/painelDeControleApto")
	public ModelAndView painelDeControleApto(@ModelAttribute("pessoa") Login login,
			@ModelAttribute("eleicao") Eleicao eleicao) {
		List<Pessoa> todas = pessoaRepo.findAllByEleicaoAndApto(eleicao, true);
		List<Pessoa> jaVotaram = votoRepo.findAll().stream().map(v -> v.getPessoa()).collect(Collectors.toList());
		List<Pessoa> pessoas = todas.stream().filter(p -> !jaVotaram.contains(p)).collect(Collectors.toList());
		ModelAndView mv = new ModelAndView("painelDeControle");
		pessoas.sort(Comparator.comparing(Pessoa::getNome));
		mv.addObject("eleicao", eleicao);
		mv.addObject("pessoas", pessoas);
		mv.addObject("votoService", votoService);
		mv.addObject("pesEdit", new Pessoa());
		mv.addObject("abaAtiva", "apto");
		return mv;
	}
	
	@GetMapping("/painelDeControleVotou")
	public ModelAndView painelDeControleVotou(@ModelAttribute("pessoa") Login login,
			@ModelAttribute("eleicao") Eleicao eleicao) {
		List<Pessoa> pessoas = votoRepo.findAll().stream().filter(v -> v.getEleicao() == eleicao)
				.map(v -> v.getPessoa()).collect(Collectors.toList());
		ModelAndView mv = new ModelAndView("painelDeControle");
		pessoas.sort(Comparator.comparing(Pessoa::getNome));
		mv.addObject("eleicao", eleicao);
		mv.addObject("pessoas", pessoas);
		mv.addObject("votoService", votoService);
		mv.addObject("pesEdit", new Pessoa());
		mv.addObject("abaAtiva", "votou");
		return mv;
	}

	@GetMapping("/downloadResultado")
	public void downloadResultado(@ModelAttribute("eleicao") Eleicao eleicao, HttpServletResponse response) throws IOException {
		response.setContentType("text/csv; charset=UTF-8");
		response.setHeader(
				HttpHeaders.CONTENT_DISPOSITION,
				"attachment; filename=\"resultado-" + eleicao.getId() +".csv\""
		);
		reportService.resultado(response.getWriter(), eleicao);
	}

	@GetMapping("/resultados")
	public ModelAndView resultados(@ModelAttribute("pessoa") Login login,
			@ModelAttribute("eleicao") Eleicao eleicao) {
		ModelAndView mv = new ModelAndView("resultados");
		mv.addObject("eleicao", eleicao);
		mv.addObject("resultados", reportService.obterResultado(eleicao));
		mv.addObject("totalVotantes", reportService.contarVotantes(eleicao));
		mv.addObject("eleicaoEncerrada", eleicaoService.encerrada(eleicao));
		return mv;
	}

	@GetMapping("/downloadVotantes")
	public void downloadVotantes(@ModelAttribute("eleicao") Eleicao eleicao, HttpServletResponse response) throws IOException {
		if (!eleicaoService.encerrada(eleicao)) {
			response.sendError(HttpServletResponse.SC_FORBIDDEN, "A eleição ainda não foi encerrada.");
			return;
		}
		response.setContentType("text/tab-separated-values; charset=UTF-8");
		response.setHeader(
				HttpHeaders.CONTENT_DISPOSITION,
				"attachment; filename=\"votantes-" + eleicao.getId() + ".tsv\""
		);
		reportService.votantes(response.getWriter(), eleicao);
	}

	@GetMapping("/downloadNaoVotantes")
	public void downloadNaoVotantes(@ModelAttribute("eleicao") Eleicao eleicao, HttpServletResponse response) throws IOException {
		if (!eleicaoService.encerrada(eleicao)) {
			response.sendError(HttpServletResponse.SC_FORBIDDEN, "A eleição ainda não foi encerrada.");
			return;
		}
		response.setContentType("text/tab-separated-values; charset=UTF-8");
		response.setHeader(
				HttpHeaders.CONTENT_DISPOSITION,
				"attachment; filename=\"NAOvotantes-" + eleicao.getId() + ".tsv\""
		);
		reportService.naoVotantes(response.getWriter(), eleicao);
	}

	@GetMapping("/backup")
	public void backup(HttpServletResponse response) throws IOException {
		String timestamp = ZonedDateTime.now(ZoneId.of("America/Sao_Paulo"))
				.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		response.setContentType("application/zip");
		response.setHeader(
				HttpHeaders.CONTENT_DISPOSITION,
				"attachment; filename=\"backup-eleicoes-" + timestamp + ".zip\""
		);
		backupService.gerarBackupZip(response.getOutputStream());
	}

	@GetMapping("/painelDeControleTotal")
	public ModelAndView painelDeControleVotouTotal(@ModelAttribute("pessoa") Login login,
			@ModelAttribute("eleicao") Eleicao eleicao) {
		List<Pessoa> todas = pessoaRepo.findAllByEleicaoAndApto(eleicao, true);
		List<Pessoa> jaVotaram = votoRepo.findAll().stream().map(v -> v.getPessoa()).collect(Collectors.toList());
		List<Pessoa> pessoas  = todas.stream().filter(p -> !jaVotaram.contains(p)).collect(Collectors.toList());
		ModelAndView mv = new ModelAndView("painelDeControleTotal");
		pessoas.sort(Comparator.comparing(Pessoa::getNome));
		mv.addObject("eleicao", eleicao);
		mv.addObject("pessoas", pessoas);
		mv.addObject("votoService", votoService);
		mv.addObject("pesEdit", new Pessoa());
		mv.addObject("abaAtiva", "apto");
		Map<Long, List<ConfirmacaoEmail>> statusEmailsPorPessoa = confirmacaoEmailService != null
				? confirmacaoEmailService.buscarPorEleicao(eleicao)
				: Collections.emptyMap();
		mv.addObject("statusEmailsPorPessoa", statusEmailsPorPessoa);
		return mv;
	}
	
	@GetMapping("/painelDeControleNaoApto")
	public ModelAndView painelDeControleNaoApto(@ModelAttribute("pessoa") Login login,
			@ModelAttribute("eleicao") Eleicao eleicao) {
		ModelAndView mv = new ModelAndView("painelDeControle");
		List<Pessoa> pessoas = pessoaRepo.findAllByEleicaoAndApto(eleicao, false);
		pessoas.sort(Comparator.comparing(Pessoa::getNome));
		mv.addObject("eleicao", eleicao);
		mv.addObject("pessoas", pessoas);
		mv.addObject("votoService", votoService);
		mv.addObject("pesEdit", new Pessoa());
		mv.addObject("abaAtiva", "naoApto");
		return mv;
	}
	
	@GetMapping("/apto/{id}")
	public String updateUser(@PathVariable("id") long id, @ModelAttribute("login") Login login 
	  /*,BindingResult result, Model model*/) {
		if (login == null) {
			return "/sair";
		}
		Pessoa pessoa = pessoaRepo.getReferenceById(id);
	    pessoa.setApto(!pessoa.getApto().booleanValue());
		pessoaRepo.save(pessoa);
	    return "redirect:/master/painelDeControleApto";
	}
	
	@PostMapping("/email/{id}")
	public String updateEmail(@PathVariable("id") long id, @ModelAttribute("login") Login login,
			Pessoa pessoa) {
		Pessoa p = pessoaRepo.findById(id).get();
		p.setEmail(pessoa.getEmail());
		pessoaRepo.save(p);
		enviarEmail(p);
		return "redirect:/master/painelDeControleApto";
	}
	
	@PostMapping("/celular/{id}")
	public String updateCelular(@PathVariable("id") long id, @ModelAttribute("login") Login login,
			Pessoa pessoa) {
		Pessoa p = pessoaRepo.findById(id).get();
		p.setCelular(pessoa.getCelular());
		pessoaRepo.save(p);
		return "redirect:/master/painelDeControleTotal";
	}

	@GetMapping("/sendEmail/{id}")
	public String sendEmail(@PathVariable("id") long id, @ModelAttribute("login") Login login,
			Pessoa pessoa) {
		Pessoa p = pessoaRepo.findById(id).get();
		enviarEmail(p);
		return "redirect:/master/painelDeControleApto";
	}

	@GetMapping("/sendEmail/eleicao/{id}")
	public String sendEmailEleicao(@PathVariable("id") long id, @ModelAttribute("login") Login login, Pessoa pessoa) {
		List<Pessoa> todas = pessoaRepo.findAllByApto(true);
		List<Pessoa> jaVotaram = votoRepo.findAll().stream().map(v -> v.getPessoa()).collect(Collectors.toList());
		List<Pessoa> pessoas  = todas.stream()
				.filter(p -> !jaVotaram.contains(p))
				.filter(p -> p.getEleicao().getId().equals(id))
				.toList();
		pessoas.forEach(this::enviarEmail);
		return "redirect:/master/painelDeControleApto";
	}

	@GetMapping("/sendAllEmail")
	public String sendAllEmail(@ModelAttribute("login") Login login, Pessoa pessoa) {
		List<Pessoa> todas = pessoaRepo.findAllByApto(true);
		List<Pessoa> jaVotaram = votoRepo.findAll().stream().map(v -> v.getPessoa()).collect(Collectors.toList());
		List<Pessoa> pessoas  = todas.stream().filter(p -> !jaVotaram.contains(p)).collect(Collectors.toList());
		pessoas.forEach(this::enviarEmail);
		return "redirect:/master/painelDeControleApto";
	}

	@GetMapping("/teste")
	public String teste() {
		return "OK";
	}

	@GetMapping("/sendAllSMS")
	public String sendAllSMS(@ModelAttribute("login") Login login, Pessoa pessoa) {
		List<Pessoa> todas = pessoaRepo.findAllByApto(true);
		List<Pessoa> jaVotaram = votoRepo.findAll().stream().map(v -> v.getPessoa()).collect(Collectors.toList());
		List<Pessoa> pessoas  = todas.stream().filter(p -> !jaVotaram.contains(p)).collect(Collectors.toList());
		pessoas.forEach(p -> {
			sendSMS(p);
		});
		return "redirect:/master/painelDeControleApto";
	}
	@GetMapping("/sendSMS/{id}")
	public String sendSMS(@PathVariable("id") long id, @ModelAttribute("login") Login login,
			Pessoa pessoa) {
		Pessoa p = pessoaRepo.findById(id).get();
		sendSMS(p);
		return "redirect:/master/painelDeControleTotal";
	}
	
	private void sendSMS(Pessoa p) {
		String idSms = SMSHelper.send(p);
		ConfirmacaoSMS confirmacaoSMS = new ConfirmacaoSMS(idSms, p.getCelular());
		confirmacaoSMSRepo.save(confirmacaoSMS);
	}

	private void enviarEmail(Pessoa p) {
		if (confirmacaoEmailService != null) {
			confirmacaoEmailService.enviarEmail(p);
		} else {
			EmailHelper.send(p);
		}
	}
}
