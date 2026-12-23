package br.pro.software.eleicoes2020.service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.pro.software.eleicoes2020.model.Candidato;
import br.pro.software.eleicoes2020.model.ConfirmacaoEmail;
import br.pro.software.eleicoes2020.model.ConfirmacaoSMS;
import br.pro.software.eleicoes2020.model.Eleicao;
import br.pro.software.eleicoes2020.model.Pessoa;
import br.pro.software.eleicoes2020.model.Voto;
import br.pro.software.eleicoes2020.repository.CandidatoRepository;
import br.pro.software.eleicoes2020.repository.ConfirmacaoEmailRepository;
import br.pro.software.eleicoes2020.repository.ConfirmacaoSMSRepository;
import br.pro.software.eleicoes2020.repository.EleicaoRepository;
import br.pro.software.eleicoes2020.repository.PessoaRepository;
import br.pro.software.eleicoes2020.repository.VotoRepository;

/**
 * Gera em memória (streaming direto para OutputStream, sem usar disco) um arquivo ZIP
 * contendo a cópia bruta completa de todas as tabelas do sistema no formato TSV
 * compatível com a seção "Cópia bruta total" do leiame.md.
 */
@Service
public class BackupService {

	private static final DateTimeFormatter FORMATO_TIMESTAMP_PG =
			DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSSx");

	private final CandidatoRepository candidatoRepo;
	private final EleicaoRepository eleicaoRepo;
	private final PessoaRepository pessoaRepo;
	private final VotoRepository votoRepo;
	private final ConfirmacaoSMSRepository confirmacaoSMSRepo;
	private final ConfirmacaoEmailRepository confirmacaoEmailRepo;

	@Autowired
	public BackupService(
			CandidatoRepository candidatoRepo,
			EleicaoRepository eleicaoRepo,
			PessoaRepository pessoaRepo,
			VotoRepository votoRepo,
			ConfirmacaoSMSRepository confirmacaoSMSRepo,
			ConfirmacaoEmailRepository confirmacaoEmailRepo) {
		this.candidatoRepo = candidatoRepo;
		this.eleicaoRepo = eleicaoRepo;
		this.pessoaRepo = pessoaRepo;
		this.votoRepo = votoRepo;
		this.confirmacaoSMSRepo = confirmacaoSMSRepo;
		this.confirmacaoEmailRepo = confirmacaoEmailRepo;
	}

	@Transactional(readOnly = true)
	public void gerarBackupZip(OutputStream outputStream) throws IOException {
		// Carrega primeiro Eleicao e Pessoa para pré-aquecer o cache L1 da transação e evitar N+1
		List<Eleicao> eleicoes = eleicaoRepo.findAll();
		List<Candidato> candidatos = candidatoRepo.findAll();
		List<Pessoa> pessoas = pessoaRepo.findAll();
		List<Voto> votos = votoRepo.findAll();
		List<ConfirmacaoSMS> confirmacoesSms = confirmacaoSMSRepo.findAll();
		List<ConfirmacaoEmail> confirmacoesEmail = confirmacaoEmailRepo.findAll();

		ZipOutputStream zos = new ZipOutputStream(outputStream, StandardCharsets.UTF_8);

		escreverEntradaTsv(zos, "FTcandidato.tsv",
				new String[] { "id", "cargo", "nome", "eleicao_id" },
				candidatos,
				c -> new Object[] {
						c.getId(),
						c.getCargo(),
						c.getNome(),
						c.getEleicao() != null ? c.getEleicao().getId() : null
				});

		escreverEntradaTsv(zos, "FTeleicao.tsv",
				new String[] { "eleicao_id", "cabecalho", "descritivo_email", "fim", "inicio", "nome", "rodape", "senha", "shuffle" },
				eleicoes,
				e -> new Object[] {
						e.getId(),
						e.getCabecalho(),
						e.getDescritivoEmail(),
						formatarDataHora(e.getFim()),
						formatarDataHora(e.getInicio()),
						e.getNome(),
						e.getRodape(),
						e.getSenha(),
						formatarBooleano(e.isShuffle())
				});

		escreverEntradaTsv(zos, "FTpessoa.tsv",
				new String[] { "id", "apto", "celular", "doc_origem", "email", "login", "nome", "senha", "eleicao_id" },
				pessoas,
				p -> new Object[] {
						p.getId(),
						formatarBooleano(p.getApto()),
						p.getCelular(),
						p.getDocOrigem(),
						p.getEmail(),
						p.getLogin(),
						p.getNome(),
						p.getSenha(),
						p.getEleicao() != null ? p.getEleicao().getId() : null
				});

		escreverEntradaTsv(zos, "FTvoto.tsv",
				new String[] { "id", "candidatos_id", "criado", "ip", "eleicao_id", "pessoa_id" },
				votos,
				v -> new Object[] {
						v.getId(),
						formatarArrayLong(v.getCandidatos_id()),
						formatarDataHora(v.getCriado()),
						v.getIp(),
						v.getEleicao() != null ? v.getEleicao().getId() : null,
						v.getPessoa() != null ? v.getPessoa().getId() : null
				});

		escreverEntradaTsv(zos, "FTconfirmacaosms.tsv",
				new String[] { "id", "celular", "data" },
				confirmacoesSms,
				s -> new Object[] {
						s.getId(),
						s.getCelular(),
						formatarDataHora(s.getData())
				});

		escreverEntradaTsv(zos, "FTconfirmacao_email.tsv",
				new String[] { "id", "pessoa_id", "eleicao_id", "email", "sg_message_id", "status", "motivo", "ultimo_evento_epoch", "atualizado_em" },
				confirmacoesEmail,
				ce -> new Object[] {
						ce.getId(),
						ce.getPessoaId(),
						ce.getEleicaoId(),
						ce.getEmail(),
						ce.getSgMessageId(),
						ce.getStatus(),
						ce.getMotivo(),
						ce.getUltimoEventoEpoch(),
						formatarDataHora(ce.getAtualizadoEm())
				});

		zos.finish();
		zos.flush();
	}

	private <T> void escreverEntradaTsv(
			ZipOutputStream zos,
			String nomeArquivo,
			String[] cabecalho,
			List<T> registros,
			java.util.function.Function<T, Object[]> extratorLinha) throws IOException {
		zos.putNextEntry(new ZipEntry(nomeArquivo));
		CSVFormat formatoTsv = CSVFormat.DEFAULT.builder()
				.setDelimiter('\t')
				.setRecordSeparator('\n')
				.setNullString("")
				.setHeader(cabecalho)
				.get();
		OutputStreamWriter writer = new OutputStreamWriter(zos, StandardCharsets.UTF_8);
		CSVPrinter printer = new CSVPrinter(writer, formatoTsv);
		if (registros != null) {
			for (T item : registros) {
				printer.printRecord(extratorLinha.apply(item));
			}
		}
		printer.flush();
		writer.flush();
		zos.closeEntry();
	}

	private String formatarBooleano(Boolean valor) {
		if (valor == null) {
			return null;
		}
		return valor ? "t" : "f";
	}

	private String formatarDataHora(ZonedDateTime dataHora) {
		if (dataHora == null) {
			return null;
		}
		return dataHora.withZoneSameInstant(ZoneOffset.UTC).format(FORMATO_TIMESTAMP_PG);
	}

	private String formatarArrayLong(Long[] valores) {
		if (valores == null) {
			return null;
		}
		return "{" + Arrays.stream(valores)
				.map(v -> v == null ? "NULL" : String.valueOf(v))
				.collect(Collectors.joining(",")) + "}";
	}
}
