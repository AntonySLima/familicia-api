package br.com.familicia.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SplitExpirationScheduler {

	private final SplitService splitService;

	@Scheduled(fixedDelayString = "${familicia.asaas.expiration-check-ms:30000}")
	public void checkExpiredSplits() {
		try {
			int expired = splitService.processExpiredSplits();
			if (expired > 0) {
				log.info("Scheduler: {} rateio(s) expirado(s) processado(s) com estorno/cancelamento", expired);
			}
		} catch (Exception ex) {
			log.warn("Erro ao verificar rateios expirados no scheduler: {}", ex.getMessage());
		}
	}
}
