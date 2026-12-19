package br.pro.software.eleicoes2020.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.pro.software.eleicoes2020.model.ConfirmacaoEmail;

public interface ConfirmacaoEmailRepository extends JpaRepository<ConfirmacaoEmail, Long> {

	List<ConfirmacaoEmail> findAllByEleicaoIdOrderByAtualizadoEmDesc(Long eleicaoId);

	Optional<ConfirmacaoEmail> findFirstBySgMessageIdOrderByAtualizadoEmDesc(String sgMessageId);

	Optional<ConfirmacaoEmail> findFirstByPessoaIdAndEmailOrderByAtualizadoEmDesc(Long pessoaId, String email);

	Optional<ConfirmacaoEmail> findFirstByEmailOrderByAtualizadoEmDesc(String email);
}
