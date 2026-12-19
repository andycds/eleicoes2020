package br.pro.software.eleicoes2020.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Proteção contra força bruta sem dependências externas:
 * - Rate limit por IP em janela deslizante (protege contra password spraying e rajadas)
 * - Backoff exponencial por login sem Thread.sleep e com teto curto (evita DoS eleitoral)
 */
@Service
public class LoginThrottleService {

	private static final Logger logger = LoggerFactory.getLogger(LoginThrottleService.class);
	private static final int LIMITE_ENTRADAS_MEMORIA = 50_000;
	private static final int INTERVALO_LIMPEZA = 256;

	private final int ipMaxTentativas;
	private final long ipJanelaSegundos;
	private final int loginTentativasLivres;
	private final long loginBackoffInicialSegundos;
	private final long loginBackoffMaximoSegundos;
	private final long loginResetInatividadeSegundos;
	private final Clock clock;

	private final ConcurrentHashMap<String, Deque<Long>> tentativasPorIp = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<String, EstadoLogin> estadoPorLogin = new ConcurrentHashMap<>();
	private final AtomicInteger contadorOperacoes = new AtomicInteger();

	@Autowired
	public LoginThrottleService(
			@Value("${login.throttle.ip.max-attempts:20}") int ipMaxTentativas,
			@Value("${login.throttle.ip.window-seconds:60}") long ipJanelaSegundos,
			@Value("${login.throttle.login.free-attempts:4}") int loginTentativasLivres,
			@Value("${login.throttle.login.base-backoff-seconds:30}") long loginBackoffInicialSegundos,
			@Value("${login.throttle.login.max-backoff-seconds:900}") long loginBackoffMaximoSegundos,
			@Value("${login.throttle.login.reset-after-seconds:1800}") long loginResetInatividadeSegundos) {
		this(ipMaxTentativas, ipJanelaSegundos, loginTentativasLivres,
				loginBackoffInicialSegundos, loginBackoffMaximoSegundos,
				loginResetInatividadeSegundos, Clock.systemUTC());
	}

	LoginThrottleService(
			int ipMaxTentativas,
			long ipJanelaSegundos,
			int loginTentativasLivres,
			long loginBackoffInicialSegundos,
			long loginBackoffMaximoSegundos,
			long loginResetInatividadeSegundos,
			Clock clock) {
		this.ipMaxTentativas = ipMaxTentativas;
		this.ipJanelaSegundos = ipJanelaSegundos;
		this.loginTentativasLivres = loginTentativasLivres;
		this.loginBackoffInicialSegundos = loginBackoffInicialSegundos;
		this.loginBackoffMaximoSegundos = loginBackoffMaximoSegundos;
		this.loginResetInatividadeSegundos = loginResetInatividadeSegundos;
		this.clock = clock;
	}

	/**
	 * Verifica se a tentativa deve ser bloqueada por limite de IP ou backoff do login.
	 * Também contabiliza a tentativa na janela do IP.
	 *
	 * @return segundos restantes de espera se bloqueado, ou vazio se permitido.
	 */
	public OptionalLong verificarBloqueio(String ip, String login) {
		Instant agora = clock.instant();
		long agoraEpoch = agora.getEpochSecond();
		limparSeNecessario(agoraEpoch);

		long esperaIp = verificarERegistrarIp(normalizarChave(ip), agoraEpoch);
		long esperaLogin = verificarBloqueioLogin(normalizarChave(login), agoraEpoch);

		long maiorEspera = Math.max(esperaIp, esperaLogin);
		if (maiorEspera > 0) {
			logger.warn("Tentativa de login bloqueada (ip={}, login={}, espera={}s)",
					normalizarChave(ip), normalizarChave(login), maiorEspera);
			return OptionalLong.of(maiorEspera);
		}
		return OptionalLong.empty();
	}

	public void registrarFalha(String login) {
		String chave = normalizarChave(login);
		if (chave.isEmpty()) {
			return;
		}
		long agoraEpoch = clock.instant().getEpochSecond();
		if (estadoPorLogin.size() >= LIMITE_ENTRADAS_MEMORIA && !estadoPorLogin.containsKey(chave)) {
			limparExpirados(agoraEpoch);
			if (estadoPorLogin.size() >= LIMITE_ENTRADAS_MEMORIA) {
				return;
			}
		}

		estadoPorLogin.compute(chave, (k, atual) -> {
			int falhasAnteriores = (atual == null || (agoraEpoch - atual.ultimaTentativaEpoch()) >= loginResetInatividadeSegundos)
					? 0
					: atual.falhasConsecutivas();
			int novasFalhas = falhasAnteriores + 1;
			long bloqueadoAte = 0L;
			if (novasFalhas > loginTentativasLivres) {
				int expoente = Math.min(novasFalhas - loginTentativasLivres - 1, 20);
				long espera = loginBackoffInicialSegundos * (1L << expoente);
				espera = Math.min(espera, loginBackoffMaximoSegundos);
				bloqueadoAte = agoraEpoch + espera;
			}
			return new EstadoLogin(novasFalhas, agoraEpoch, bloqueadoAte);
		});
	}

	public void registrarSucesso(String login) {
		String chave = normalizarChave(login);
		if (!chave.isEmpty()) {
			estadoPorLogin.remove(chave);
		}
	}

	private long verificarERegistrarIp(String ip, long agoraEpoch) {
		if (ip.isEmpty() || ipMaxTentativas <= 0) {
			return 0L;
		}
		if (tentativasPorIp.size() >= LIMITE_ENTRADAS_MEMORIA && !tentativasPorIp.containsKey(ip)) {
			limparExpirados(agoraEpoch);
			if (tentativasPorIp.size() >= LIMITE_ENTRADAS_MEMORIA) {
				return 0L;
			}
		}

		Deque<Long> janela = tentativasPorIp.computeIfAbsent(ip, k -> new ArrayDeque<>());
		synchronized (janela) {
			long limiteInferior = agoraEpoch - ipJanelaSegundos;
			while (!janela.isEmpty() && janela.peekFirst() <= limiteInferior) {
				janela.pollFirst();
			}
			if (janela.size() >= ipMaxTentativas) {
				long maisAntiga = janela.peekFirst();
				return Math.max(1L, (maisAntiga + ipJanelaSegundos) - agoraEpoch);
			}
			janela.addLast(agoraEpoch);
			return 0L;
		}
	}

	private long verificarBloqueioLogin(String chaveLogin, long agoraEpoch) {
		if (chaveLogin.isEmpty()) {
			return 0L;
		}
		EstadoLogin estado = estadoPorLogin.get(chaveLogin);
		if (estado == null) {
			return 0L;
		}
		if ((agoraEpoch - estado.ultimaTentativaEpoch()) >= loginResetInatividadeSegundos) {
			estadoPorLogin.remove(chaveLogin, estado);
			return 0L;
		}
		if (estado.bloqueadoAteEpoch() > agoraEpoch) {
			return estado.bloqueadoAteEpoch() - agoraEpoch;
		}
		return 0L;
	}

	private void limparSeNecessario(long agoraEpoch) {
		if (contadorOperacoes.incrementAndGet() % INTERVALO_LIMPEZA == 0) {
			limparExpirados(agoraEpoch);
		}
	}

	private void limparExpirados(long agoraEpoch) {
		long limiteIp = agoraEpoch - ipJanelaSegundos;
		tentativasPorIp.entrySet().removeIf(entry -> {
			Deque<Long> janela = entry.getValue();
			synchronized (janela) {
				while (!janela.isEmpty() && janela.peekFirst() <= limiteIp) {
					janela.pollFirst();
				}
				return janela.isEmpty();
			}
		});

		estadoPorLogin.entrySet().removeIf(entry -> {
			EstadoLogin estado = entry.getValue();
			return (agoraEpoch - estado.ultimaTentativaEpoch()) >= loginResetInatividadeSegundos
					&& estado.bloqueadoAteEpoch() <= agoraEpoch;
		});
	}

	private String normalizarChave(String valor) {
		return valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
	}

	private record EstadoLogin(int falhasConsecutivas, long ultimaTentativaEpoch, long bloqueadoAteEpoch) {
	}
}
