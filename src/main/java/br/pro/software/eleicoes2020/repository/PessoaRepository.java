package br.pro.software.eleicoes2020.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Pessoa;

public interface PessoaRepository extends JpaRepository<Pessoa, Long> {
	public Pessoa findOneByLoginAndSenha(String login, String senha);
	public Pessoa findOneByLogin(String login);
	public List<Pessoa> findAllByEleicao(Eleicao eleicao);
	public List<Pessoa> findAllByEleicaoOrderByIdAsc(Eleicao eleicao);
	public List<Pessoa> findAllByEleicaoAndApto(Eleicao eleicao, Boolean bool);
	public List<Pessoa> findAllByApto(Boolean apto);

	@Query("SELECT p FROM Voto v JOIN v.pessoa p WHERE v.eleicao.id = :eleicaoId ORDER BY p.login ASC")
	public List<Pessoa> findVotantesByEleicaoId(@Param("eleicaoId") Long eleicaoId);

	@Query("SELECT p FROM Pessoa p WHERE p.eleicao.id = :eleicaoId AND NOT EXISTS " +
			"(SELECT 1 FROM Voto v WHERE v.pessoa = p AND v.eleicao.id = :eleicaoId) " +
			"ORDER BY p.apto DESC, p.login ASC")
	public List<Pessoa> findNaoVotantesByEleicaoId(@Param("eleicaoId") Long eleicaoId);
}
