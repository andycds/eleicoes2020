package br.pro.software.eleicoes2020.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;

class LoginThrottleServiceTest {

	private static final class MutableClock extends Clock {
		private Instant current;

		MutableClock(Instant initial) {
			this.current = initial;
		}

		void avancarSegundos(long segundos) {
			this.current = this.current.plusSeconds(segundos);
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return current;
		}
	}

	@Test
	void deveAplicarBackoffExponencialComTetoPorLoginMesmoDeIpsDiferentes() {
		MutableClock clock = new MutableClock(Instant.parse("2026-12-19T00:00:00Z"));
		LoginThrottleService throttle = new LoginThrottleService(100, 60, 4, 30, 120, 1800, clock);

		// 4 falhas livres
		for (int i = 1; i <= 4; i++) {
			assertTrue(throttle.verificarBloqueio("10.0.0." + i, "eleitor1").isEmpty());
			throttle.registrarFalha("eleitor1");
		}
		assertTrue(throttle.verificarBloqueio("10.0.0.5", "eleitor1").isEmpty());

		// 5ª falha -> bloqueio de 30s (mesmo vindo de outro IP ou com maiúsculas)
		throttle.registrarFalha("ELEITOR1");
		assertEquals(OptionalLong.of(30L), throttle.verificarBloqueio("10.0.0.6", "eleitor1"));

		// Após 30s, libera; 6ª falha -> 60s
		clock.avancarSegundos(30);
		assertTrue(throttle.verificarBloqueio("10.0.0.7", "eleitor1").isEmpty());
		throttle.registrarFalha("eleitor1");
		assertEquals(OptionalLong.of(60L), throttle.verificarBloqueio("10.0.0.8", "eleitor1"));

		// Após 60s, libera; 7ª falha -> 120s (teto)
		clock.avancarSegundos(60);
		throttle.registrarFalha("eleitor1");
		assertEquals(OptionalLong.of(120L), throttle.verificarBloqueio("10.0.0.9", "eleitor1"));

		// Após 120s, 8ª falha continua no teto de 120s
		clock.avancarSegundos(120);
		throttle.registrarFalha("eleitor1");
		assertEquals(OptionalLong.of(120L), throttle.verificarBloqueio("10.0.0.10", "eleitor1"));
	}

	@Test
	void registrarSucessoDeveZerarHistoricoDeFalhasDoLogin() {
		MutableClock clock = new MutableClock(Instant.parse("2026-12-19T00:00:00Z"));
		LoginThrottleService throttle = new LoginThrottleService(100, 60, 2, 30, 900, 1800, clock);

		throttle.registrarFalha("eleitor1");
		throttle.registrarFalha("eleitor1");
		throttle.registrarFalha("eleitor1");
		assertEquals(OptionalLong.of(30L), throttle.verificarBloqueio("10.0.0.1", "eleitor1"));

		clock.avancarSegundos(30);
		throttle.registrarSucesso("eleitor1");

		// Volta a ter 2 tentativas livres
		throttle.registrarFalha("eleitor1");
		throttle.registrarFalha("eleitor1");
		assertTrue(throttle.verificarBloqueio("10.0.0.1", "eleitor1").isEmpty());
	}

	@Test
	void deveLimitarTentativasPorIpMesmoVariandoLogins() {
		MutableClock clock = new MutableClock(Instant.parse("2026-12-19T00:00:00Z"));
		LoginThrottleService throttle = new LoginThrottleService(3, 60, 4, 30, 900, 1800, clock);

		assertTrue(throttle.verificarBloqueio("203.0.113.10", "user1").isEmpty());
		assertTrue(throttle.verificarBloqueio("203.0.113.10", "user2").isEmpty());
		assertTrue(throttle.verificarBloqueio("203.0.113.10", "user3").isEmpty());

		// 4ª tentativa no mesmo minuto -> bloqueado por 60s
		assertEquals(OptionalLong.of(60L), throttle.verificarBloqueio("203.0.113.10", "user4"));

		// Outro IP continua livre
		assertTrue(throttle.verificarBloqueio("203.0.113.11", "user4").isEmpty());

		// Após passar a janela de 60s, o primeiro IP volta a ficar livre
		clock.avancarSegundos(60);
		assertTrue(throttle.verificarBloqueio("203.0.113.10", "user5").isEmpty());
	}

	@Test
	void deveResetarFalhasAposPeriodoDeInatividade() {
		MutableClock clock = new MutableClock(Instant.parse("2026-12-19T00:00:00Z"));
		LoginThrottleService throttle = new LoginThrottleService(100, 60, 2, 30, 900, 600, clock);

		throttle.registrarFalha("eleitor1");
		throttle.registrarFalha("eleitor1");

		clock.avancarSegundos(601);
		throttle.registrarFalha("eleitor1");
		assertTrue(throttle.verificarBloqueio("10.0.0.1", "eleitor1").isEmpty());
	}
}
