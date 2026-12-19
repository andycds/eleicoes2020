package br.pro.software.eleicoes2020.service;

import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.repository.PessoaRepository;
import br.pro.software.eleicoes2020.repository.VotoRepository;
import br.pro.software.eleicoes2020.repository.projection.ResultadoProjection;
import jakarta.transaction.Transactional;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.Writer;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

@Service
public class ReportService {

    @Autowired
    VotoRepository votoRepository;

    @Autowired
    PessoaRepository pessoaRepository;

    public List<ResultadoProjection> obterResultado(Eleicao eleicao) {
        if (eleicao == null || eleicao.getId() == null) {
            return Collections.emptyList();
        }
        return votoRepository.resultadoCompleto(eleicao.getId());
    }

    public long contarVotantes(Eleicao eleicao) {
        if (eleicao == null || eleicao.getId() == null) {
            return 0L;
        }
        return votoRepository.countByEleicaoId(eleicao.getId());
    }

    @Transactional()
    public void resultado(Writer writer, Eleicao eleicao) throws IOException {
        String[] cabecalho = { "Candidato", "Votos" };
        try (
            CSVPrinter csvPrinter = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(cabecalho).build());
            Stream<ResultadoProjection> resultados = votoRepository.resultado(eleicao.getId());
        ) {
            resultados.forEach(r -> {
                try {
                    csvPrinter.printRecord(
                            r.getNome(),
                            r.getVotos()
                    );
                } catch (IOException e) {
                    throw new RuntimeException("Erro ao escrever registro no CSV", e);
                }
            });
            csvPrinter.flush();
        }
    }

    public void votantes(Writer writer, Eleicao eleicao) throws IOException {
        String[] cabecalho = { "login", "doc_origem", "nome", "email", "celular" };
        CSVFormat formatoTsv = CSVFormat.DEFAULT.builder()
                .setDelimiter('\t')
                .setRecordSeparator('\n')
                .setNullString("")
                .setHeader(cabecalho)
                .build();
        List<Pessoa> votantes = pessoaRepository.findVotantesByEleicaoId(eleicao.getId());
        try (CSVPrinter csvPrinter = new CSVPrinter(writer, formatoTsv)) {
            for (Pessoa p : votantes) {
                csvPrinter.printRecord(
                        p.getLogin(),
                        p.getDocOrigem(),
                        p.getNome(),
                        p.getEmail(),
                        p.getCelular()
                );
            }
            csvPrinter.flush();
        }
    }

    public void naoVotantes(Writer writer, Eleicao eleicao) throws IOException {
        String[] cabecalho = { "login", "doc_origem", "apto", "nome", "email", "celular" };
        CSVFormat formatoTsv = CSVFormat.DEFAULT.builder()
                .setDelimiter('\t')
                .setRecordSeparator('\n')
                .setNullString("")
                .setHeader(cabecalho)
                .build();
        List<Pessoa> naoVotantes = pessoaRepository.findNaoVotantesByEleicaoId(eleicao.getId());
        try (CSVPrinter csvPrinter = new CSVPrinter(writer, formatoTsv)) {
            for (Pessoa p : naoVotantes) {
                csvPrinter.printRecord(
                        p.getLogin(),
                        p.getDocOrigem(),
                        Boolean.TRUE.equals(p.getApto()) ? "t" : "f",
                        p.getNome(),
                        p.getEmail(),
                        p.getCelular()
                );
            }
            csvPrinter.flush();
        }
    }
}
