package br.com.familicia.domain;

public enum SplitStatus {
	/**
	 * Etapa 1: Sugestao aberta na familia. Membros podem clicar em "To dentro" (join) ou sair (leave).
	 */
	OPEN,

	/**
	 * Etapa 2: Rateio fechado com comprador definido e codigos Pix gerados, aguardando pagamentos.
	 */
	AWAITING_PAYMENT,

	/**
	 * Todas as cotas foram marcadas como PAID.
	 */
	COMPLETED,

	/**
	 * Rateio ou sugestao cancelada.
	 */
	CANCELLED
}
