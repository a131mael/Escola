/*
 * JBoss, Home of Professional Open Source
 * Copyright 2013, Red Hat, Inc. and/or its affiliates, and individual
 * contributors by the @authors tag. See the copyright.txt in the
 * distribution for a full listing of individual contributors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.escola.controller;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.PostConstruct;
import javax.faces.application.FacesMessage;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

import org.escola.enums.PerioddoEnum;
import org.escola.enums.Serie;
import org.escola.enums.StatusBoletoEnum;
import org.escola.model.Aluno;
import org.escola.model.Boleto;
import org.escola.model.Configuracao;
import org.escola.model.ContratoAluno;
import org.escola.model.PixRecebido;
import org.escola.service.AlunoService;
import org.escola.service.ConfiguracaoService;
import org.escola.service.DevedorService;
import org.escola.service.EvolutionApiService;
import org.escola.service.FinanceiroEscolaService;
import org.escola.service.MensagemWhatsAppService;
import org.escola.service.RelatorioService;
import org.escola.service.SicoobBoletoService;
import org.escola.util.Util;
import org.escola.util.Verificador;
import org.primefaces.event.SelectEvent;
import org.primefaces.model.LazyDataModel;
import org.primefaces.model.SortOrder;

@Named
@ViewScoped
public class RelatorioController implements Serializable{

	/****/
	private static final long serialVersionUID = 1L;
		
	@Inject
    private RelatorioService relatorioService;
	
	@Inject
	private ConfiguracaoService configuracaoService;
	
	@Inject
	private AlunoService alunoService;

	@Inject
	private FinanceiroEscolaService financeiroService;

	@Inject
	private EvolutionApiService evolutionApiService;

	@Inject
	private MensagemWhatsAppService mensagemWhatsAppService;

	@Inject
	private DevedorService devedorService;

	@Inject
	private SicoobBoletoService sicoobBoletoService;

	@Inject
	private org.escola.service.NotaFiscalService notaFiscalService;

	@Inject
	private org.escola.service.NFSeHistoricoService nfseHistoricoService;

	@Inject
	private org.escola.service.NFSeNacionalService nfseNacionalService;

	private String resultadoVerificacaoCancelamentos;

	public String getResultadoVerificacaoCancelamentos() {
		return resultadoVerificacaoCancelamentos;
	}

	private LazyDataModel<Aluno> lazyListDataModelQuantidade;
	private LazyDataModel<Aluno> lazyListDataModelMes;
	
	private List<Aluno> devedores = new ArrayList<Aluno>();
	
	private Configuracao configuracao;
	
	private Integer anoSelecionado;
	private int quantidadeAtrasados;
	private int mesAtrasado;
	
	private Aluno aluno;
	
	private Integer mesSelecionadoRelatorio;
	
	@PostConstruct
	private void init() {
		configuracao = configuracaoService.getConfiguracao();
		
		Object obj = Util.getAtributoSessao("aluno");
		if (obj != null) {
		//	setAluno((Aluno) obj);
		}
		Object obj2 = Util.getAtributoSessao("anoSelecionado");
		if (obj2 != null) {
			anoSelecionado = (Integer) obj2;
		}else{
			anoSelecionado = configuracao.getAnoLetivo();
		}

		Object obj3 = Util.getAtributoSessao("mesSelecionadoRelatorio");
		if (obj3 != null) {
			mesSelecionadoRelatorio = (Integer) obj3;
		} else {
			Calendar c = Calendar.getInstance();
			
			mesSelecionadoRelatorio = c.get(Calendar.MONTH)+1;
		}
	}
	
	private Serie maternal;
	private Serie jardimI;
	private Serie jardimII;
	private Serie pre;
	private Serie primeiro;
	private Serie segundo;
	private Serie terceiro;
	private Serie quarto;
	private Serie quinto;
	
	private PerioddoEnum manha;
	private PerioddoEnum tarde;
	private PerioddoEnum integral;

	public void sincronizarBoletosComSicoobMes() {
		Map<String, Object> filtros = new HashMap<>();
		filtros.put("mesAtrasado", mesAtrasado);
		filtros.put("anoSelecionado", anoSelecionado);

		List<Aluno> todosAlunos = financeiroService.findAlunoMes(0, 9999, "id", "asc", filtros);
		System.out.println("[SICOOB] sincronizarBoletosComSicoobMes chamado, alunos encontrados="
				+ (todosAlunos != null ? todosAlunos.size() : 0));
		int sucesso = 0;
		int erro = 0;
		// mesmo intervalo de vencimento que a propria tela de devedores usa pra
		// decidir qual boleto "e esse atraso" -- sem isso, ia conferir TODOS os
		// boletos de TODOS os anos de cada aluno (lento, e nao e o que a tela mostra)
		Calendar inicioMes = Calendar.getInstance();
		inicioMes.set(anoSelecionado, mesAtrasado - 1, 1, 0, 0, 0);
		Calendar fimMes = Calendar.getInstance();
		fimMes.set(anoSelecionado, mesAtrasado - 1, 1, 23, 59, 59);
		fimMes.set(Calendar.DAY_OF_MONTH, fimMes.getActualMaximum(Calendar.DAY_OF_MONTH));

		if (todosAlunos != null) {
			for (Aluno al : todosAlunos) {
				for (ContratoAluno contrato : al.getContratos()) {
					for (org.escola.model.Boleto boleto : contrato.getBoletos()) {
						if (boleto.getCancelado() != null && boleto.getCancelado()) {
							continue;
						}
						if (boleto.getDataPagamento() != null) {
							continue;
						}
						if (boleto.getVencimento() == null || boleto.getVencimento().before(inicioMes.getTime())
								|| boleto.getVencimento().after(fimMes.getTime())) {
							continue;
						}
						try {
							String situacao = sicoobBoletoService.consultarSituacaoBoleto(configuracao,
									boleto.getNossoNumero());
							financeiroService.atualizarStatusSicoob(boleto.getId(), situacao, new Date());
							System.out.println("[SICOOB] " + al.getNomeAluno() + " boleto " + boleto.getId()
									+ " nossoNumero=" + boleto.getNossoNumero() + " -> " + situacao);
							sucesso++;
						} catch (Exception e) {
							System.out.println("[SICOOB] ERRO " + al.getNomeAluno() + " boleto " + boleto.getId()
									+ " nossoNumero=" + boleto.getNossoNumero() + ": " + e);
							e.printStackTrace();
							erro++;
						}
					}
				}
			}
		}
		FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_INFO,
				sucesso + " boleto(s) consultado(s) com sucesso, " + erro + " com erro", null));
	}

	public List<PixRecebido> getPixRecebidos() {
		int mes = mesSelecionadoRelatorio != null ? mesSelecionadoRelatorio : (Calendar.getInstance().get(Calendar.MONTH) + 1);
		int ano = anoSelecionado != null ? anoSelecionado : Calendar.getInstance().get(Calendar.YEAR);
		return sicoobBoletoService.consultarPixRecebidos(configuracao, mes, ano);
	}

	public static class ResumoMesNFSe {
		private final int mes;
		private final String nomeMes;
		private final long qtdNotas;
		private final double valorTotal;

		public ResumoMesNFSe(int mes, String nomeMes, long qtdNotas, double valorTotal) {
			this.mes = mes;
			this.nomeMes = nomeMes;
			this.qtdNotas = qtdNotas;
			this.valorTotal = valorTotal;
		}

		public int getMes() {
			return mes;
		}

		public String getNomeMes() {
			return nomeMes;
		}

		public long getQtdNotas() {
			return qtdNotas;
		}

		public double getValorTotal() {
			return valorTotal;
		}
	}

	private static final String[] NOMES_MESES = { "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho",
			"Agosto", "Setembro", "Outubro", "Novembro", "Dezembro" };

	private Integer mesDetalheNFSe;

	/** Total de NFS-e autorizadas por mes do ano selecionado -- fonte unica de verdade
	 * e a tabela NotaFiscal (nao mais o antigo boleto.nfsEnviada, que ficou obsoleto
	 * desde a migracao pro Sistema Nacional de NFS-e). */
	public List<ResumoMesNFSe> getResumoNFSePorMes() {
		List<ResumoMesNFSe> resumo = new ArrayList<>();
		for (int mes = 1; mes <= 12; mes++) {
			long qtd = notaFiscalService.contarAutorizadasMesAno(mes, anoSelecionado);
			double valor = notaFiscalService.somarValorAutorizadoMesAno(mes, anoSelecionado);
			resumo.add(new ResumoMesNFSe(mes, NOMES_MESES[mes - 1], qtd, valor));
		}
		return resumo;
	}

	public double getTotalNFSeAnoSelecionado() {
		double total = 0;
		for (ResumoMesNFSe r : getResumoNFSePorMes()) {
			total += r.getValorTotal();
		}
		return total;
	}

	public void selecionarMesDetalheNFSe(int mes) {
		this.mesDetalheNFSe = mes;
	}

	public Integer getMesDetalheNFSe() {
		return mesDetalheNFSe;
	}

	public String getNomeMesDetalheNFSe() {
		return mesDetalheNFSe == null ? "" : NOMES_MESES[mesDetalheNFSe - 1];
	}

	public List<org.escola.model.NotaFiscal> getNotasDetalheMes() {
		if (mesDetalheNFSe == null) {
			return new ArrayList<>();
		}
		return notaFiscalService.findAutorizadasMesAno(mesDetalheNFSe, anoSelecionado);
	}

	public String getNomeAlunoNota(org.escola.model.NotaFiscal nota) {
		if (nota.getBoleto() != null && nota.getBoleto().getContrato() != null
				&& nota.getBoleto().getContrato().getAluno() != null) {
			return nota.getBoleto().getContrato().getAluno().getNomeAluno();
		}
		return nota.getNomeTomador() != null ? nota.getNomeTomador() : "";
	}

	/** Consulta no Sistema Nacional a situacao real de cada nota AUTORIZADA do
	 * mes/ano em detalhe, e corrige o status local pra CANCELADA quando o
	 * governo ja cancelou a nota mas o nosso banco nao foi atualizado (o
	 * import de historico nunca revisita nota ja existente -- ver
	 * NFSeHistoricoService). */
	public void verificarCancelamentosMes() {
		if (mesDetalheNFSe == null) {
			return;
		}
		List<org.escola.model.NotaFiscal> notas = notaFiscalService.findAutorizadasMesAno(mesDetalheNFSe,
				anoSelecionado);
		int verificadas = 0, canceladasAgora = 0, erros = 0;
		for (org.escola.model.NotaFiscal nota : notas) {
			if (nota.getChaveAcesso() == null || nota.getChaveAcesso().isEmpty()) {
				continue;
			}
			try {
				org.escola.service.NFSeNacionalService.ResultadoSituacao resultado = nfseNacionalService
						.consultarSituacao(configuracao, nota.getChaveAcesso());
				verificadas++;
				if (!resultado.sucesso) {
					erros++;
					continue;
				}
				if (resultado.cancelada) {
					notaFiscalService.atualizarCancelada(nota, resultado.xmlRetorno);
					canceladasAgora++;
				}
			} catch (Exception e) {
				erros++;
				e.printStackTrace();
			}
		}
		resultadoVerificacaoCancelamentos = verificadas + " nota(s) verificada(s), " + canceladasAgora
				+ " cancelada(s) encontrada(s) e corrigida(s), " + erros + " erro(s) de consulta.";
		FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage(FacesMessage.SEVERITY_INFO, resultadoVerificacaoCancelamentos, null));
	}

	public void importarHistoricoNFSe() {
		org.escola.service.NFSeHistoricoService.ResultadoImportacao resultado = nfseHistoricoService
				.importarHistorico(configuracao);
		if (resultado.erro != null) {
			FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR,
					"Erro ao importar historico: " + resultado.erro, null));
		} else {
			FacesContext.getCurrentInstance().addMessage(null,
					new FacesMessage(FacesMessage.SEVERITY_INFO,
							resultado.novasImportadas + " nota(s) nova(s) importada(s), "
									+ resultado.jaExistiam + " ja existia(m), "
									+ resultado.canceladasDetectadas + " cancelamento(s) encontrado(s) e corrigido(s)",
							null));
		}
	}

	public String getTotalCriancasDevendo(int mesBusca) {
		return String.valueOf(financeiroService.getQuantidadeBoletosAtrasadosPorMes(mesBusca,anoSelecionado));
	}
	
	public String getQuantidadeAtrasadosPorQuantidade(int quantidade) {
		return String.valueOf(financeiroService.getQuantidadeBoletosAtrasadosPorQuantidade(quantidade,anoSelecionado));
	}
	
	public String getQuantidadeBoletosAtrasados() {
		return String.valueOf(financeiroService.getQuantidadeBoletosAtrasados(anoSelecionado));
	}
	
	public String getValorTotalBoletosAtrasados() {
		return String.valueOf(financeiroService.getValorTotalAtrasado(anoSelecionado));
	}
	
	public String getValorBoletosAtrasadosPorMes(int mes) {
		
		return String.valueOf(financeiroService.getValorBoletosAtrasadosPorMes(mes,anoSelecionado));
	}
	
	public String getNomeDevedor(int posicao){
		Map<String, Object> filtros = new HashMap<String, Object>();
		filtros.put("quantidadeDevedores", 30);
		filtros.put("anoSelecionado", anoSelecionado);
		if(devedores == null || devedores.isEmpty()){
			devedores = financeiroService.findMaioresDevedores(filtros);
		}
		if(devedores.size() <= posicao){
			return "";
		}
		
		return devedores.get(posicao).getNomeAluno();
	}
	
	public String verDevedor(int posicao) {
		if(devedores != null){
			setAluno(alunoService.findById(devedores.get(posicao).getId()));
			Util.addAtributoSessao("aluno", getAluno());
		}
		return "verdevedor";
	}
	
	public Long getIdDevedor(int posicao) {
		if (devedores.size() <= posicao) {
			return 0L;
		}
		devedores.get(posicao).getId();
		if (devedores != null) {
			return devedores.get(posicao).getId();
		}
		return 0L;
	}
	
	public String marcarLinha(Long id) {
		Aluno a = alunoService.findById(id);
		String cor = "";
		if (a != null) {
			if (a.getRemovido() != null && a.getRemovido()) {
				cor = "marcarLinhaVermelho";
				return cor;
			}
		}
		return cor;
	}
	
	public String getValorDevidoDevedor(int posicao){
		Map<String, Object> filtros = new HashMap<String, Object>();
		filtros.put("quantidadeDevedores", 30);
		filtros.put("anoSelecionado", anoSelecionado);
		if(devedores == null || devedores.isEmpty()){
			devedores = financeiroService.findMaioresDevedores(filtros);
		}
		if(devedores.size() <= posicao){
			return "";
		}
		return Util.formatarDouble2Decimais(devedores.get(posicao).getTotalABerto());
	}
	
	
	public long getTotalAlunos(){
		Map<String, Object> filtros = new HashMap<>();
		filtros.put("anoLetivo", configuracao.getAnoLetivo());
		return relatorioService.count(null);
	}

	public long getTotalAlunosManha(){
		Map<String, Object> filtros = new HashMap<>();
		filtros.put("periodo", PerioddoEnum.MANHA);
		filtros.put("anoLetivo", configuracao.getAnoLetivo());
		return relatorioService.count(filtros);
	}
	
	public long getTotalAlunosTarde(){
		Map<String, Object> filtros = new HashMap<>();
		filtros.put("periodo", PerioddoEnum.TARDE);
		filtros.put("anoLetivo", configuracao.getAnoLetivo());
		return relatorioService.count(filtros);
	}
	
	public long getTotalAlunosIntegral(){
		Map<String, Object> filtros = new HashMap<>();
		filtros.put("periodo", PerioddoEnum.INTEGRAL);
		filtros.put("anoLetivo", configuracao.getAnoLetivo());
		return relatorioService.count(filtros);
	}

	public long getTotalAlunos(Serie serie, PerioddoEnum periodo){
		Map<String, Object> filtros = new HashMap<>();
		filtros.put("serie", getSerie(serie));
		filtros.put("periodo", getPeriodo(periodo));
		filtros.put("anoLetivo", configuracao.getAnoLetivo());
		return relatorioService.count(filtros);
	}
	
	public long getTotalAlunos(Serie serie){
		Map<String, Object> filtros = new HashMap<>();
		filtros.put("serie", getSerie(serie));
		filtros.put("anoLetivo", configuracao.getAnoLetivo());
		return relatorioService.count(filtros);
	}
	
	public String rotaMes(int mes){
		setMesAtrasado(mes);
		Util.addAtributoSessao("mesAtrasado", getMesAtrasado());
		Util.addAtributoSessao("anoSelecionado", anoSelecionado);
		return "listagemAlunosAtrasadosMes";
	}
	
	public String rotaQuantidade(int quantidade){
		setQuantidadeAtrasados(quantidade);
		Util.addAtributoSessao("quantidadeAtrasados", getQuantidadeAtrasados());
		Util.addAtributoSessao("anoSelecionado", anoSelecionado);
		return "listagemAlunosAtrasadosQuantidade";
	}

	//TODO nao pergunte =) converter para o server funcionar
	private Serie getSerie(Serie serie){
		return serie;
	}
	//TODO nao pergunte =) converter para o server funcionar
	private PerioddoEnum getPeriodo(PerioddoEnum periodo){
		return periodo;
	}
	public Serie getMaternal() {
		return Serie.MATERNAL;
	}

	public void setMaternal(Serie maternal) {
		this.maternal = maternal;
	}

	public Serie getJardimI() {
		return Serie.JARDIM_I;
	}

	public void setJardimI(Serie jardimI) {
		this.jardimI = jardimI;
	}

	public Serie getJardimII() {
		return Serie.JARDIM_II;
	}

	public void setJardimII(Serie jardimII) {
		this.jardimII = jardimII;
	}

	public Serie getPre() {
		return Serie.PRE;
	}

	public void setPre(Serie pre) {
		this.pre = pre;
	}

	public Serie getPrimeiro() {
		return Serie.PRIMEIRO_ANO;
	}

	public void setPrimeiro(Serie primeiro) {
		this.primeiro = primeiro;
	}

	public Serie getSegundo() {
		return Serie.SEGUNDO_ANO;
	}

	public void setSegundo(Serie segundo) {
		this.segundo = segundo;
	}

	public Serie getTerceiro() {
		return Serie.TERCEIRO_ANO;
	}

	public void setTerceiro(Serie terceiro) {
		this.terceiro = terceiro;
	}

	public Serie getQuarto() {
		return Serie.QUARTO_ANO;
	}

	public void setQuarto(Serie quarto) {
		this.quarto = quarto;
	}

	public Serie getQuinto() {
		return Serie.QUINTO_ANO;
	}

	public void setQuinto(Serie quinto) {
		this.quinto = quinto;
	}

	public PerioddoEnum getManha() {
		return PerioddoEnum.MANHA;
	}

	public void setManha(PerioddoEnum manha) {
		this.manha = manha;
	}

	public PerioddoEnum getTarde() {
		return PerioddoEnum.TARDE;
	}

	public void setTarde(PerioddoEnum tarde) {
		this.tarde = tarde;
	}

	public PerioddoEnum getIntegral() {
		return PerioddoEnum.INTEGRAL;
	}

	public void setIntegral(PerioddoEnum integral) {
		this.integral = integral;
	}

	public Integer getAnoSelecionado() {
		return anoSelecionado;
	}

	public List<Integer> getAnosDisponiveis() {
		List<Integer> anos = new ArrayList<>();
		for (int ano = 2032; ano >= 2018; ano--) {
			anos.add(ano);
		}
		return anos;
	}

	public void setAnoSelecionado(Integer anoSelecionado) {
		this.anoSelecionado = anoSelecionado;
	}

	public int getQuantidadeAtrasados() {
		return quantidadeAtrasados;
	}

	public void setQuantidadeAtrasados(int quantidadeAtrasados) {
		this.quantidadeAtrasados = quantidadeAtrasados;
	}

	public int getMesAtrasado() {
		return mesAtrasado;
	}

	public void setMesAtrasado(int mesAtrasado) {
		this.mesAtrasado = mesAtrasado;
	}

	public Aluno getAluno() {
		return aluno;
	}

	public void setAluno(Aluno aluno) {
		this.aluno = aluno;
	}
	
	public LazyDataModel<Aluno> getLazyDataModelMes() {
		if (lazyListDataModelMes == null) {

			lazyListDataModelMes = new LazyDataModel<Aluno>() {

				@Override
				public Aluno getRowData(String rowKey) {
					return alunoService.findById(Long.valueOf(rowKey));
				}

				@Override
				public Object getRowKey(Aluno al) {
					return al.getId();
				}

				@Override
				public List<Aluno> load(int first, int pageSize, String order, SortOrder so,
						Map<String, Object> where) {

					Map<String, Object> filtros = new HashMap<String, Object>();

					filtros.putAll(where);
					if (filtros.containsKey("periodo")) {
						filtros.put("periodo", filtros.get("periodo").equals("MANHA") ? PerioddoEnum.MANHA
								: filtros.get("periodo").equals("TARDE") ? PerioddoEnum.TARDE : PerioddoEnum.INTEGRAL);
					}

					if (filtros.containsKey("serie")) {
						if (filtros.get("serie").equals(Serie.JARDIM_I.toString())) {
							filtros.put("serie", Serie.JARDIM_I);
						} else if (filtros.get("serie").equals(Serie.JARDIM_II.toString())) {
							filtros.put("serie", Serie.JARDIM_II);
						} else if (filtros.get("serie").equals(Serie.MATERNAL.toString())) {
							filtros.put("serie", Serie.MATERNAL);
						} else if (filtros.get("serie").equals(Serie.PRE.toString())) {
							filtros.put("serie", Serie.PRE);
						} else if (filtros.get("serie").equals(Serie.PRIMEIRO_ANO.toString())) {
							filtros.put("serie", Serie.PRIMEIRO_ANO);
						} else if (filtros.get("serie").equals(Serie.SEGUNDO_ANO.toString())) {
							filtros.put("serie", Serie.SEGUNDO_ANO);
						} else if (filtros.get("serie").equals(Serie.TERCEIRO_ANO.toString())) {
							filtros.put("serie", Serie.TERCEIRO_ANO);
						} else if (filtros.get("serie").equals(Serie.QUARTO_ANO.toString())) {
							filtros.put("serie", Serie.QUARTO_ANO);
						} else if (filtros.get("serie").equals(Serie.QUINTO_ANO.toString())) {
							filtros.put("serie", Serie.QUINTO_ANO);
						}
					}

					String orderByParam = (order != null) ? order : "id";
					String orderParam = ("ASCENDING".equals(so.name())) ? "asc" : "desc";
					
					Object obj = Util.getAtributoSessao("mesAtrasado");
					if (obj != null) {
						mesAtrasado = (int) obj;
					}
					filtros.put("mesAtrasado", mesAtrasado);
					filtros.put("anoSelecionado", anoSelecionado);

					List<Aluno> ol = financeiroService.findAlunoMes(first, pageSize, orderByParam, orderParam, filtros);
					if (ol != null && ol.size() > 0) {
						lazyListDataModelMes.setRowCount(Integer.parseInt(getTotalCriancasDevendo(mesAtrasado)));
						return ol;
					}

					this.setRowCount(Integer.parseInt(getTotalCriancasDevendo(mesAtrasado)));
					return null;
				}
			};
			lazyListDataModelMes.setRowCount(Integer.parseInt(getTotalCriancasDevendo(mesAtrasado)));
		}
		return lazyListDataModelMes;
	}
	
	public LazyDataModel<Aluno> getLazyDataModelQuantidade() {
		if (lazyListDataModelQuantidade == null) {

			lazyListDataModelQuantidade = new LazyDataModel<Aluno>() {

				@Override
				public Aluno getRowData(String rowKey) {
					return alunoService.findById(Long.valueOf(rowKey));
				}

				@Override
				public Object getRowKey(Aluno al) {
					return al.getId();
				}

				@Override
				public List<Aluno> load(int first, int pageSize, String order, SortOrder so, Map<String, Object> where) {

					Map<String, Object> filtros = new HashMap<String, Object>();

					filtros.putAll(where);
					if (filtros.containsKey("periodo")) {
						filtros.put("periodo", filtros.get("periodo").equals("MANHA") ? PerioddoEnum.MANHA
								: filtros.get("periodo").equals("TARDE") ? PerioddoEnum.TARDE : PerioddoEnum.INTEGRAL);
					}

					if (filtros.containsKey("serie")) {
						if (filtros.get("serie").equals(Serie.JARDIM_I.toString())) {
							filtros.put("serie", Serie.JARDIM_I);
						} else if (filtros.get("serie").equals(Serie.JARDIM_II.toString())) {
							filtros.put("serie", Serie.JARDIM_II);
						} else if (filtros.get("serie").equals(Serie.MATERNAL.toString())) {
							filtros.put("serie", Serie.MATERNAL);
						} else if (filtros.get("serie").equals(Serie.PRE.toString())) {
							filtros.put("serie", Serie.PRE);
						} else if (filtros.get("serie").equals(Serie.PRIMEIRO_ANO.toString())) {
							filtros.put("serie", Serie.PRIMEIRO_ANO);
						} else if (filtros.get("serie").equals(Serie.SEGUNDO_ANO.toString())) {
							filtros.put("serie", Serie.SEGUNDO_ANO);
						} else if (filtros.get("serie").equals(Serie.TERCEIRO_ANO.toString())) {
							filtros.put("serie", Serie.TERCEIRO_ANO);
						} else if (filtros.get("serie").equals(Serie.QUARTO_ANO.toString())) {
							filtros.put("serie", Serie.QUARTO_ANO);
						} else if (filtros.get("serie").equals(Serie.QUINTO_ANO.toString())) {
							filtros.put("serie", Serie.QUINTO_ANO);
						}
					}

					String orderByParam = (order != null) ? order : "id";
					String orderParam = ("ASCENDING".equals(so.name())) ? "asc" : "desc";
					
					Object obj = Util.getAtributoSessao("quantidadeAtrasados");
					if (obj != null) {
						quantidadeAtrasados = (int) obj;
					}
					filtros.put("quantidadeAtrasados", quantidadeAtrasados);
					filtros.put("anoSelecionado", anoSelecionado);

					List<Aluno> ol = financeiroService.findAlunoQuantidade(first, pageSize, orderByParam, orderParam, filtros);
					if (ol != null && ol.size() > 0) {
						lazyListDataModelQuantidade.setRowCount((Integer.valueOf(getQuantidadeAtrasadosPorQuantidade(quantidadeAtrasados))));
						return ol;
					}

					this.setRowCount(Integer.valueOf(getQuantidadeAtrasadosPorQuantidade(quantidadeAtrasados)));
					return null;
				}
			};
			lazyListDataModelQuantidade.setRowCount(Integer.valueOf(getQuantidadeAtrasadosPorQuantidade(quantidadeAtrasados)));
		}
		return lazyListDataModelQuantidade;
	}
	
	public String editar(Long idprof) {
		setAluno(alunoService.findById(idprof));
		Util.addAtributoSessao("aluno", getAluno());
		return "cadastrar";
	}
	
	public String editar() {
		return editar(getAluno().getId());
	}
	
	public boolean isAlunoSelecionado() {
		if (getAluno() == null) {
			return false;
		}
		return getAluno().getId() != null ? true : false;
	}
	
	public void onRowSelect(SelectEvent event) {
		Aluno al = (Aluno) event.getObject();
		FacesMessage msg = new FacesMessage("Car Selected");
		FacesContext.getCurrentInstance().addMessage(null, msg);
	}

	public Integer getMesSelecionadoRelatorio() {
		return mesSelecionadoRelatorio;
	}

	public void setMesSelecionadoRelatorio(Integer mesSelecionadoRelatorio) {
		Util.addAtributoSessao("mesSelecionadoRelatorio", mesSelecionadoRelatorio);
		this.mesSelecionadoRelatorio = mesSelecionadoRelatorio;
	}

	private String getMesNomeAtrasado() {
		String[] meses = {"Janeiro","Fevereiro","Março","Abril","Maio","Junho",
						  "Julho","Agosto","Setembro","Outubro","Novembro","Dezembro"};
		if (mesAtrasado >= 1 && mesAtrasado <= 12) return meses[mesAtrasado - 1];
		return String.valueOf(mesAtrasado);
	}

	private String getPrimeiroTelefoneValido(Aluno a) {
		String[] tels = {a.getContatoTelefone1(), a.getContatoTelefone2(),
						 a.getContatoTelefone3(), a.getContatoTelefone4()};
		for (String t : tels) {
			if (t != null && !t.trim().isEmpty() && !t.trim().toLowerCase().startsWith("x")) {
				return t;
			}
		}
		return null;
	}

	private String getNomeResponsavelAluno(Aluno a) {
		if (a.getContratos() != null) {
			for (ContratoAluno ca : a.getContratos()) {
				if (ca.getNomeResponsavel() != null && !ca.getNomeResponsavel().trim().isEmpty()) {
					return ca.getNomeResponsavel();
				}
			}
		}
		return a.getNomeAluno();
	}

	public void sincronizarWhatsAppMes() {
		try {
			Map<String, Object> filtros = new HashMap<String, Object>();
			Object obj = Util.getAtributoSessao("mesAtrasado");
			if (obj != null) mesAtrasado = (int) obj;
			filtros.put("mesAtrasado", mesAtrasado);
			filtros.put("anoSelecionado", anoSelecionado);
			List<Aluno> todos = financeiroService.findAlunoMes(0, 9999, "id", "asc", filtros);
			if (todos == null) todos = new ArrayList<Aluno>();
			for (Aluno a : todos) {
				List<String> tels = new ArrayList<String>();
				if (a.getContatoTelefone1() != null) tels.add(a.getContatoTelefone1());
				if (a.getContatoTelefone2() != null) tels.add(a.getContatoTelefone2());
				if (a.getContatoTelefone3() != null) tels.add(a.getContatoTelefone3());
				if (a.getContatoTelefone4() != null) tels.add(a.getContatoTelefone4());
				String status = evolutionApiService.analisarStatusCobranca(tels);
				a.setStatusWhatsAppSync(status);
				a.setDataUltimaSincWhatsApp(new Date());
				alunoService.saveStatusWhatsAppSync(a);
			}
			lazyListDataModelMes = null;
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage("Sincronização concluída!", todos.size() + " alunos sincronizados."));
		} catch (Exception e) {
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage(FacesMessage.SEVERITY_ERROR, "Erro na sincronização", e.getMessage()));
		}
	}

	public void sincronizarWhatsAppQuantidade() {
		try {
			Map<String, Object> filtros = new HashMap<String, Object>();
			Object obj = Util.getAtributoSessao("quantidadeAtrasados");
			if (obj != null) quantidadeAtrasados = (int) obj;
			filtros.put("quantidadeAtrasados", quantidadeAtrasados);
			filtros.put("anoSelecionado", anoSelecionado);

			List<Aluno> todos = financeiroService.findAlunoQuantidade(0, 9999, "id", "asc", filtros);
			if (todos == null) todos = new ArrayList<Aluno>();
			for (Aluno a : todos) {
				List<String> tels = new ArrayList<String>();
				if (a.getContatoTelefone1() != null) tels.add(a.getContatoTelefone1());
				if (a.getContatoTelefone2() != null) tels.add(a.getContatoTelefone2());
				if (a.getContatoTelefone3() != null) tels.add(a.getContatoTelefone3());
				if (a.getContatoTelefone4() != null) tels.add(a.getContatoTelefone4());
				String status = evolutionApiService.analisarStatusCobranca(tels);
				a.setStatusWhatsAppSync(status);
				a.setDataUltimaSincWhatsApp(new Date());
				alunoService.saveStatusWhatsAppSync(a);
			}
			lazyListDataModelQuantidade = null;
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage("Sincronização concluída!", todos.size() + " alunos sincronizados."));
		} catch (Exception e) {
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage(FacesMessage.SEVERITY_ERROR, "Erro na sincronização", e.getMessage()));
		}
	}

	public void enviarCobranca1(Long alunoId) {
		try {
			Aluno a = alunoService.findById(alunoId);
			if (a == null) return;
			String nome = getNomeResponsavelAluno(a);
			String mes = getMesNomeAtrasado();
			String msg = evolutionApiService.getMsgCobranca1(nome, mes);
			String tel = getPrimeiroTelefoneValido(a);
			if (tel != null) {
				boolean enviou = evolutionApiService.enviarMensagem(tel, msg);
				if (enviou) {
					mensagemWhatsAppService.salvarCobrancaEnviada(a, tel, msg);
				}
				FacesContext.getCurrentInstance().addMessage(null,
					new FacesMessage("Cobrança 1 enviada para " + nome));
			} else {
				FacesContext.getCurrentInstance().addMessage(null,
					new FacesMessage(FacesMessage.SEVERITY_WARN, "Sem telefone válido", nome));
			}
		} catch (Exception e) {
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage(FacesMessage.SEVERITY_ERROR, "Erro ao enviar", e.getMessage()));
		}
	}

	public void enviarCobranca2(Long alunoId) {
		try {
			Aluno a = alunoService.findById(alunoId);
			if (a == null) return;
			String nome = getNomeResponsavelAluno(a);
			String mes = getMesNomeAtrasado();
			String msg = evolutionApiService.getMsgCobranca2(nome, mes);
			String tel = getPrimeiroTelefoneValido(a);
			if (tel != null) {
				boolean enviou = evolutionApiService.enviarMensagem(tel, msg);
				if (enviou) {
					mensagemWhatsAppService.salvarCobrancaEnviada(a, tel, msg);
				}
				FacesContext.getCurrentInstance().addMessage(null,
					new FacesMessage("Cobrança 2 enviada para " + nome));
			} else {
				FacesContext.getCurrentInstance().addMessage(null,
					new FacesMessage(FacesMessage.SEVERITY_WARN, "Sem telefone válido", nome));
			}
		} catch (Exception e) {
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage(FacesMessage.SEVERITY_ERROR, "Erro ao enviar", e.getMessage()));
		}
	}

	private Long alunoCobrancaId;
	private String observacaoCobrancaTemp;
	private String statusCobrancaTemp;
	private Boolean criticoTemp;

	public Long getAlunoCobrancaId() { return alunoCobrancaId; }
	public void setAlunoCobrancaId(Long alunoCobrancaId) { this.alunoCobrancaId = alunoCobrancaId; }
	public String getObservacaoCobrancaTemp() { return observacaoCobrancaTemp; }
	public void setObservacaoCobrancaTemp(String o) { this.observacaoCobrancaTemp = o; }
	public String getStatusCobrancaTemp() { return statusCobrancaTemp; }
	public void setStatusCobrancaTemp(String s) { this.statusCobrancaTemp = s; }
	public Boolean getCriticoTemp() { return criticoTemp; }
	public void setCriticoTemp(Boolean criticoTemp) { this.criticoTemp = criticoTemp; }

	public void abrirModalCobranca(Long alunoId) {
		this.alunoCobrancaId = alunoId;
		this.observacaoCobrancaTemp = "";
		this.statusCobrancaTemp = "";
		Aluno a = alunoService.findById(alunoId);
		this.criticoTemp = (a != null) ? Boolean.TRUE.equals(a.getCritico()) : false;
	}

	public void marcarProtestar(Long alunoId) {
		try {
			Aluno a = alunoService.findById(alunoId);
			if (a == null) return;

			List<ContratoAluno> contratos = financeiroService.findContratoAtrasadoMes(alunoId, mesAtrasado, anoSelecionado);
			if (contratos == null || contratos.isEmpty()) {
				FacesContext.getCurrentInstance().addMessage(null,
					new FacesMessage(FacesMessage.SEVERITY_WARN, "Nada a marcar",
						"Não encontrei o boleto em atraso desse mês para " + a.getNomeAluno() + "."));
				return;
			}
			for (ContratoAluno ca : contratos) {
				devedorService.enviarParaProtesto(ca);
			}
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage("Contrato de " + a.getNomeAluno() + " (boleto deste mês) marcado para protestar."));
		} catch (Exception e) {
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage(FacesMessage.SEVERITY_ERROR, "Erro ao marcar protesto", e.getMessage()));
		}
	}

	public void salvarCobrancaFeita() {
		try {
			if (alunoCobrancaId == null) return;
			Aluno a = alunoService.findById(alunoCobrancaId);
			if (a == null) return;
			a.setDataUltimaCobranca(new java.util.Date());
			a.setObservacaoCobranca(observacaoCobrancaTemp);
			if (statusCobrancaTemp != null && !statusCobrancaTemp.isEmpty()) {
				a.setStatusWhatsAppSync(statusCobrancaTemp);
			}
			a.setCritico(Boolean.TRUE.equals(criticoTemp));
			alunoService.saveCobrancaFeita(a);
			criticosList = null;
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage("Cobrança registrada para " + a.getNomeAluno()));
		} catch (Exception e) {
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage(FacesMessage.SEVERITY_ERROR, "Erro ao salvar", e.getMessage()));
		}
	}

	private List<Aluno> criticosList;

	public List<Aluno> getCriticosList() {
		if (criticosList == null) {
			criticosList = alunoService.findAlunosCriticos();
			// maiores devedores primeiro
			criticosList.sort((a1, a2) -> Double.compare(calcularTotalDebitoAluno(a2.getId()), calcularTotalDebitoAluno(a1.getId())));
		}
		return criticosList;
	}

	public long getTotalCriticos() {
		return getCriticosList().size();
	}

	// Qtd de boletos em atraso + valor total (com juros/multa, mesma regra
	// usada na tela de boletos) -- "baixado por decurso de prazo" no banco
	// continua contando como em atraso aqui, so baixa manual/gerada tira.
	// Busca os boletos via query direta (financeiroService), nao pela colecao
	// lazy de ContratoAluno.boletos: o Aluno aqui vem de outro bean/sessao
	// Hibernate ja fechada, e acessar a colecao lazy daria LazyInitializationException.
	public String getResumoDebito(Aluno aluno) {
		int qtd = 0;
		if (aluno != null && aluno.getId() != null) {
			for (Boleto b : financeiroService.findBoletosByAlunoId(aluno.getId())) {
				if (Verificador.getStatusEnum(b).equals(StatusBoletoEnum.ATRASADO)) {
					qtd++;
				}
			}
		}
		double total = aluno != null && aluno.getId() != null ? calcularTotalDebitoAluno(aluno.getId()) : 0d;
		return qtd + " - R$ " + Util.formatarMoedaBR(total);
	}

	private double calcularTotalDebitoAluno(Long idAluno) {
		if (idAluno == null) {
			return 0d;
		}
		double total = 0d;
		for (Boleto b : financeiroService.findBoletosByAlunoId(idAluno)) {
			if (Verificador.getStatusEnum(b).equals(StatusBoletoEnum.ATRASADO)) {
				total += Verificador.getValorFinal(b);
			}
		}
		return total;
	}

	public String getTotalGeralDebitoCriticos() {
		double[] totais = calcularTotaisDebitoCriticos();
		return Util.formatarMoedaBR(totais[0] + totais[1]);
	}

	// "Cancelado" aqui = nao tem contrato ativo (nao cancelado) no ano letivo
	// atual, mesmo criterio do AlunoController.getRowClassDevedor, mas via
	// query (financeiroService) em vez de aluno.getContratos(), que e lazy e
	// causaria LazyInitializationException nesse Aluno (vindo de outra sessao).
	public boolean isAlunoCancelado(Aluno aluno) {
		if (aluno == null || aluno.getId() == null) {
			return false;
		}
		return !financeiroService.possuiContratoAtivoNoAno(aluno.getId(), configuracaoService.getConfiguracao().getAnoLetivo());
	}

	public String getRowClassCritico(Aluno aluno) {
		return isAlunoCancelado(aluno) ? "marcarLinhaVermelho" : "";
	}

	public String getTotalDebitoCriticosRegulares() {
		return Util.formatarMoedaBR(calcularTotaisDebitoCriticos()[0]);
	}

	public String getTotalDebitoCriticosCancelados() {
		return Util.formatarMoedaBR(calcularTotaisDebitoCriticos()[1]);
	}

	// [0] = total dos alunos ativos (regulares), [1] = total dos alunos com matricula cancelada
	private double[] calcularTotaisDebitoCriticos() {
		double totalRegulares = 0d;
		double totalCancelados = 0d;
		for (Aluno aluno : getCriticosList()) {
			if (aluno.getId() == null) {
				continue;
			}
			double totalAluno = calcularTotalDebitoAluno(aluno.getId());
			if (isAlunoCancelado(aluno)) {
				totalCancelados += totalAluno;
			} else {
				totalRegulares += totalAluno;
			}
		}
		return new double[] { totalRegulares, totalCancelados };
	}

	public String rotaCriticos() {
		return "listagemCriticos";
	}

	public void removerCritico(Long alunoId) {
		try {
			Aluno a = alunoService.findById(alunoId);
			alunoService.removerCritico(alunoId);
			criticosList = null;
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage((a != null ? a.getNomeAluno() : "Aluno") + " removido da lista de críticos."));
		} catch (Exception e) {
			FacesContext.getCurrentInstance().addMessage(null,
				new FacesMessage(FacesMessage.SEVERITY_ERROR, "Erro ao remover", e.getMessage()));
		}
	}

	public java.util.List<org.escola.model.PedidoCancelamento> getPedidosCancelamento() {
		return relatorioService.getPedidosCancelamentoPendentes();
	}

	public void descancelar(org.escola.model.PedidoCancelamento pedido) {
		relatorioService.descancelarPedido(pedido.getId());
	}
}
