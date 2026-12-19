package br.pro.software.eleicoes2020.repository;

import java.util.List;
import java.util.stream.Stream;

import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.repository.projection.ResultadoProjection;
import org.springframework.data.jpa.repository.JpaRepository;

import br.pro.software.eleicoes2020.model.Voto;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VotoRepository extends JpaRepository<Voto, Long> {
	boolean existsByPessoaId(Long pessoaId);
	List<Voto> findAllByPessoaId(Long pessoaId);
	long countByEleicaoId(Long eleicaoId);

	@Query(value = "SELECT c.nome, COUNT(*) AS votos " +
	"FROM voto v CROSS JOIN LATERAL unnest(v.candidatos_id) AS u(candidato_id) JOIN candidato c ON c.id = u.candidato_id " +
	"where v.eleicao_id = :eleicaoId GROUP BY c.nome ORDER BY votos DESC, c.nome;", nativeQuery = true
)
    Stream<ResultadoProjection> resultado(@Param("eleicaoId") long eleicaoId);

	@Query(value = "SELECT c.nome AS nome, COUNT(u.candidato_id) AS votos " +
			"FROM candidato c " +
			"LEFT JOIN (SELECT unnest(v.candidatos_id) AS candidato_id FROM voto v WHERE v.eleicao_id = :eleicaoId) u " +
			"ON u.candidato_id = c.id " +
			"WHERE c.eleicao_id = :eleicaoId " +
			"GROUP BY c.id, c.nome " +
			"ORDER BY CASE WHEN c.nome IN ('Voto em Branco', 'Voto Nulo') THEN 1 ELSE 0 END, votos DESC, c.nome",
			nativeQuery = true)
	List<ResultadoProjection> resultadoCompleto(@Param("eleicaoId") long eleicaoId);
}
