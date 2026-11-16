package br.com.familicia.domain;

public enum ParticipantStatus {
	/**
	 * Membro aderiu a sugestao enquanto o rateio esta OPEN.
	 */
	JOINED,

	/**
	 * Rateio foi fechado (AWAITING_PAYMENT) e o pagamento do Pix esta pendente.
	 */
	PENDING,

	/**
	 * Cota quitada (ou cota do proprio comprador).
	 */
	PAID
}
