package br.com.familicia.controller;

import br.com.familicia.domain.ParticipantStatus;
import br.com.familicia.domain.PayoutStatus;
import br.com.familicia.domain.PixKeyType;
import br.com.familicia.domain.RefundStatus;
import br.com.familicia.domain.SplitStatus;
import br.com.familicia.repository.GameSplitRepository;
import br.com.familicia.dto.AuthDtos.AdminLoginRequest;
import br.com.familicia.dto.AuthDtos.AuthTokenResponse;
import br.com.familicia.dto.AuthDtos.DevLoginRequest;
import br.com.familicia.dto.MemberDtos.CreateMemberRequest;
import br.com.familicia.dto.MemberDtos.MemberResponse;
import br.com.familicia.dto.MemberDtos.PixConfigRequest;
import br.com.familicia.dto.SplitDtos.CloseSplitRequest;
import br.com.familicia.dto.SplitDtos.CreateSplitRequest;
import br.com.familicia.dto.SplitDtos.ParticipantResponse;
import br.com.familicia.dto.SplitDtos.SplitResponse;
import br.com.familicia.service.AsaasService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AsaasIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private GameSplitRepository gameSplitRepository;

	@MockitoBean
	private AsaasService asaasService;

	@Test
	void shouldDilutePixFeesConfirmViaWebhookAndSyncAndExecuteConsolidatedPayout() throws Exception {
		when(asaasService.isEnabled()).thenReturn(true);
		when(asaasService.getPixInFee()).thenReturn(new BigDecimal("0.99"));
		when(asaasService.getPixOutFee()).thenReturn(BigDecimal.ZERO);
		when(asaasService.isAutoPayoutEnabled()).thenReturn(true);
		when(asaasService.isSameAsAsaasPixKey(anyString())).thenReturn(false);
		when(asaasService.isWebhookTokenValid("segredo-webhook")).thenReturn(true);
		when(asaasService.isWebhookTokenValid("token-errado")).thenReturn(false);

		AtomicInteger qrSeq = new AtomicInteger(1);
		when(asaasService.createStaticSingleUseQrCode(any(), anyString(), anyString(), any()))
				.thenAnswer(inv -> {
					int n = qrSeq.getAndIncrement();
					return new AsaasService.AsaasQrCodeResult("qr_asaas_" + n, "00020101021226PIXASAAS" + n);
				});

		when(asaasService.createPixTransfer(any(), any(), anyString(), anyString()))
				.thenReturn(new AsaasService.AsaasTransferResult("tr_asaas_999", "PENDING"));

		// 1. Setup da familia com 3 membros usando DEV_DEMO_STEAM_IDS (sem chamadas externas Steam)
		AuthTokenResponse adminAuth = performDevLogin("76561198000000001", "Admin");
		MemberResponse buyerMember = addMember(adminAuth.token(), "76561198000000002", "Comprador");
		addMember(adminAuth.token(), "76561198000000003", "Pagador2");

		AuthTokenResponse buyerAuth = performDevLogin("76561198000000002", "Comprador");
		AuthTokenResponse payer2Auth = performDevLogin("76561198000000003", "Pagador2");

		// Comprador configura sua chave Pix normal
		mockMvc.perform(put("/api/me/pix-config")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + buyerAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new PixConfigRequest("comprador@email.com", "Comprador", "Curitiba")
						)))
				.andExpect(status().isOk());

		// 2. Cria sugestao de R$ 90,00 com os 3 participantes
		String splitJson = mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(
										null,
										"Baldur's Gate 3",
										null,
										new BigDecimal("90.00"),
										List.of(adminAuth.member().id(), buyerMember.id(), payer2Auth.member().id()),
										null
								)
						)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		SplitResponse openSplit = objectMapper.readValue(splitJson, SplitResponse.class);

		// 3. Fecha o rateio -> 2 pagadores * 0.99 = 1.98 de taxa total diluida em 3 => 0.66 por pessoa -> 30.66 cada
		String closedJson = mockMvc.perform(post("/api/splits/{id}/close", openSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CloseSplitRequest(buyerMember.id(), new BigDecimal("90.00"), LocalDate.now())
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.asaasManaged").value(true))
				.andExpect(jsonPath("$.pixFeeTotal").value(1.98))
				.andExpect(jsonPath("$.payoutAmount").value(59.34))
				.andExpect(jsonPath("$.payoutStatus").value(PayoutStatus.PENDING.name()))
				.andReturn().getResponse().getContentAsString();
		SplitResponse closedSplit = objectMapper.readValue(closedJson, SplitResponse.class);

		List<ParticipantResponse> payers = closedSplit.participants().stream()
				.filter(p -> !p.member().id().equals(buyerMember.id()))
				.toList();
		assertThat(payers).hasSize(2);
		assertThat(payers.get(0).amountOwed()).isEqualByComparingTo("30.66");
		assertThat(payers.get(0).pixFeeShare()).isEqualByComparingTo("0.66");
		assertThat(payers.get(0).asaasQrCodeId()).isNotBlank();

		// 4. Webhook com token invalido -> 401
		mockMvc.perform(post("/api/webhooks/asaas")
						.header("asaas-access-token", "token-errado")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"event\":\"PAYMENT_RECEIVED\",\"payment\":{\"id\":\"pay_1\",\"status\":\"RECEIVED\"}}"))
				.andExpect(status().isUnauthorized());

		// 5. Webhook PAYMENT_RECEIVED para Payer 1 -> marca PAID, ainda AWAITING_PAYMENT, nao transfere ainda
		ParticipantResponse payer1 = payers.get(0);
		ParticipantResponse payer2 = payers.get(1);

		mockMvc.perform(post("/api/webhooks/asaas")
						.header("asaas-access-token", "segredo-webhook")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "event": "PAYMENT_RECEIVED",
								  "payment": {
								    "id": "pay_asaas_1",
								    "status": "RECEIVED",
								    "value": 30.66,
								    "pixQrCodeId": "%s",
								    "externalReference": "%s"
								  }
								}
								""".formatted(payer1.asaasQrCodeId(), payer1.id())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.received").value(true));

		mockMvc.perform(get("/api/splits/{id}", closedSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(SplitStatus.AWAITING_PAYMENT.name()))
				.andExpect(jsonPath("$.payoutStatus").value(PayoutStatus.PENDING.name()));

		verify(asaasService, never()).createPixTransfer(any(), any(), anyString(), anyString());

		// 6. Payer 2 confirma via sync-payment -> rateio vira COMPLETED e dispara repasse consolidado de 59.34
		when(asaasService.findReceivedPaymentByQrCodeId(payer2.asaasQrCodeId()))
				.thenReturn(Optional.of(new AsaasService.AsaasPaymentResult(
						"pay_asaas_2",
						"RECEIVED",
						new BigDecimal("30.66"),
						payer2.asaasQrCodeId(),
						payer2.id().toString()
				)));

		mockMvc.perform(post("/api/splits/{splitId}/participants/{participantId}/sync-payment",
						closedSplit.id(), payer2.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + payer2Auth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(SplitStatus.COMPLETED.name()))
				.andExpect(jsonPath("$.payoutStatus").value(PayoutStatus.COMPLETED.name()))
				.andExpect(jsonPath("$.participants[?(@.id=='%s')].status", payer2.id()).value(ParticipantStatus.PAID.name()));

		verify(asaasService, times(1)).createPixTransfer(
				eq(new BigDecimal("59.34")),
				eq(PixKeyType.EMAIL),
				eq("comprador@email.com"),
				anyString()
		);
	}

	@Test
	void shouldExpireOverdueSplitDeletePendingQrCodesAndRefundPaidParticipants() throws Exception {
		when(asaasService.isEnabled()).thenReturn(true);
		when(asaasService.getPixInFee()).thenReturn(new BigDecimal("0.99"));
		when(asaasService.getPixOutFee()).thenReturn(BigDecimal.ZERO);
		when(asaasService.isAutoPayoutEnabled()).thenReturn(true);
		when(asaasService.isSameAsAsaasPixKey(anyString())).thenReturn(false);
		when(asaasService.isWebhookTokenValid("segredo-webhook")).thenReturn(true);

		AtomicInteger qrSeq = new AtomicInteger(10);
		when(asaasService.createStaticSingleUseQrCode(any(), anyString(), anyString(), any()))
				.thenAnswer(inv -> {
					int n = qrSeq.getAndIncrement();
					return new AsaasService.AsaasQrCodeResult("qr_exp_" + n, "000201PIXEXP" + n);
				});

		AuthTokenResponse adminAuth = performDevLogin("76561198000000001", "Admin");
		MemberResponse buyerMember = addMember(adminAuth.token(), "76561198000000002", "Comprador");
		MemberResponse payer2Member = addMember(adminAuth.token(), "76561198000000003", "Pagador2");

		AuthTokenResponse buyerAuth = performDevLogin("76561198000000002", "Comprador");
		mockMvc.perform(put("/api/me/pix-config")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + buyerAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new PixConfigRequest("comprador@email.com", "Comprador", "Curitiba")
						)))
				.andExpect(status().isOk());

		// 1. Sugestao com prazo customizado de 30 minutos
		String splitJson = mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(
										null,
										"Helldivers 2",
										null,
										new BigDecimal("90.00"),
										List.of(adminAuth.member().id(), buyerMember.id(), payer2Member.id()),
										null,
										30
								)
						)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.paymentDeadlineMinutes").value(30))
				.andReturn().getResponse().getContentAsString();
		SplitResponse openSplit = objectMapper.readValue(splitJson, SplitResponse.class);

		// 2. Fecha rateio -> inicia timer de 30 minutos
		String closedJson = mockMvc.perform(post("/api/splits/{id}/close", openSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CloseSplitRequest(buyerMember.id(), new BigDecimal("90.00"), LocalDate.now())
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paymentDeadlineMinutes").value(30))
				.andExpect(jsonPath("$.closedAt").isNotEmpty())
				.andExpect(jsonPath("$.paymentDeadlineAt").isNotEmpty())
				.andReturn().getResponse().getContentAsString();
		SplitResponse closedSplit = objectMapper.readValue(closedJson, SplitResponse.class);

		List<ParticipantResponse> payers = closedSplit.participants().stream()
				.filter(p -> !p.member().id().equals(buyerMember.id()))
				.toList();
		ParticipantResponse payer1 = payers.get(0);
		ParticipantResponse payer2 = payers.get(1);

		// 3. Apenas Payer 1 paga; Payer 2 nao paga
		mockMvc.perform(post("/api/webhooks/asaas")
						.header("asaas-access-token", "segredo-webhook")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "event": "PAYMENT_RECEIVED",
								  "payment": {
								    "id": "pay_refund_1",
								    "status": "RECEIVED",
								    "value": 30.66,
								    "pixQrCodeId": "%s",
								    "externalReference": "%s"
								  }
								}
								""".formatted(payer1.asaasQrCodeId(), payer1.id())))
				.andExpect(status().isOk());

		// 4. Simula prazo vencido no banco
		var entity = gameSplitRepository.findById(closedSplit.id()).orElseThrow();
		entity.setPaymentDeadlineAt(Instant.now().minusSeconds(10));
		gameSplitRepository.saveAndFlush(entity);

		// 5. Verifica expiracao -> cancela rateio, deleta QR pendente do Payer 2 e estorna Payer 1
		mockMvc.perform(post("/api/splits/{id}/check-expiration", closedSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(SplitStatus.CANCELLED.name()))
				.andExpect(jsonPath("$.expiredAt").isNotEmpty())
				.andExpect(jsonPath("$.payoutStatus").value(PayoutStatus.NOT_APPLICABLE.name()))
				.andExpect(jsonPath("$.participants[?(@.id=='%s')].refundStatus", payer1.id())
						.value(RefundStatus.COMPLETED.name()));

		verify(asaasService, times(1)).deleteStaticQrCode(payer2.asaasQrCodeId());
		verify(asaasService, times(1)).refundPayment(eq("pay_refund_1"), eq(new BigDecimal("30.66")), anyString());
		verify(asaasService, never()).createPixTransfer(any(), any(), anyString(), anyString());
	}

	@Test
	void shouldAllowAdminLoginWithConfiguredCredentialsAndRejectInvalidPassword() throws Exception {
		mockMvc.perform(post("/api/auth/admin-login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new AdminLoginRequest("admin", "senha-errada", null, null)
						)))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/auth/admin-login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new AdminLoginRequest("admin", "familicia", null, null)
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.token").isNotEmpty())
				.andExpect(jsonPath("$.member.role").value("ADMIN"));
	}

	private AuthTokenResponse performDevLogin(String steamId, String personaName) throws Exception {
		String response = mockMvc.perform(post("/api/auth/dev-login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new DevLoginRequest(steamId, personaName, null))))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readValue(response, AuthTokenResponse.class);
	}

	private MemberResponse addMember(String adminToken, String steamId, String name) throws Exception {
		String response = mockMvc.perform(post("/api/members")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new CreateMemberRequest(steamId, name, null))))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readValue(response, MemberResponse.class);
	}
}
