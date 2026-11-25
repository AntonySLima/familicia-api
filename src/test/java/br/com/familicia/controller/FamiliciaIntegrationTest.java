package br.com.familicia.controller;

import br.com.familicia.domain.CommentSentiment;
import br.com.familicia.domain.ParticipantStatus;
import br.com.familicia.domain.SplitStatus;
import br.com.familicia.domain.VoteType;
import br.com.familicia.dto.AuthDtos.AuthTokenResponse;
import br.com.familicia.dto.AuthDtos.DevLoginRequest;
import br.com.familicia.dto.InviteDtos.InviteResponse;
import br.com.familicia.dto.MemberDtos.CreateMemberRequest;
import br.com.familicia.dto.MemberDtos.MemberResponse;
import br.com.familicia.dto.MemberDtos.PixConfigRequest;
import br.com.familicia.dto.MemberDtos.SteamApiKeyRequest;
import br.com.familicia.dto.SplitDtos.AddCommentResponse;
import br.com.familicia.dto.SplitDtos.CloseSplitRequest;
import br.com.familicia.dto.SplitDtos.CreateCommentRequest;
import br.com.familicia.dto.SplitDtos.CreateSplitRequest;
import br.com.familicia.dto.SplitDtos.ParticipantResponse;
import br.com.familicia.dto.SplitDtos.SplitResponse;
import br.com.familicia.dto.SplitDtos.UpdateOpenSplitRequest;
import br.com.familicia.dto.SplitDtos.UpdateParticipantStatusRequest;
import br.com.familicia.dto.SplitDtos.VoteSplitRequest;
import br.com.familicia.service.SteamApiService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FamiliciaIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockitoSpyBean
	private SteamApiService steamApiService;

	@BeforeEach
	void stubExternalSteamCalls() {
		doReturn(Optional.empty()).when(steamApiService).fetchPlayerSummary(anyString());
		doAnswer(inv -> {
			String existing = inv.getArgument(1);
			if (existing != null && !existing.isBlank()) {
				return existing;
			}
			Long appId = inv.getArgument(0);
			return appId != null
					? "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/" + appId + "/header.jpg"
					: null;
		}).when(steamApiService).resolveGameCoverUrl(any(), any());
	}

	@Test
	void shouldExecuteFullCollaborativeSplitLifecycleWithWhitelistAndPixGeneration() throws Exception {
		// 1. Primeiro login faz bootstrap automatico como ADMIN
		AuthTokenResponse adminAuth = performDevLogin("76561198000000001", "AdminSteam");
		String adminToken = adminAuth.token();
		assertThat(adminAuth.member().role().name()).isEqualTo("ADMIN");

		// 2. Um SteamID não cadastrado cria sua própria Família isolada e não tem acesso (403 Forbidden) à Família 1
		AuthTokenResponse otherFamilyAuth = performDevLogin("76561198999999999", "OutraFamilia");
		assertThat(otherFamilyAuth.member().familyId()).isNotNull().isNotEqualTo(adminAuth.member().familyId());
		mockMvc.perform(get("/api/members")
						.param("familyId", adminAuth.member().familyId().toString())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + otherFamilyAuth.token()))
				.andExpect(status().isForbidden());

		// 3. Admin configura sua chave da Steam API criptografada e adiciona amigos na Whitelist
		mockMvc.perform(put("/api/me/steam-api-key")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new SteamApiKeyRequest("11223344556677889900AABBCCDDEEFF")
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.steamApiKeyConfigured").value(true))
				.andExpect(jsonPath("$.maskedSteamApiKey").value("••••••••EEFF"));

		MemberResponse tempMember = addMember(adminToken, "76561198000000090", "Membro Temporario");
		mockMvc.perform(delete("/api/members/{id}", tempMember.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
				.andExpect(status().isNoContent());

		MemberResponse member2 = addMember(adminToken, "76561198000000002", "Lucas");

		// 3.1. Admin gera um link de convite de uso unico para Mariana entrar na familia
		String inviteJson = mockMvc.perform(post("/api/invites")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.used").value(false))
				.andReturn().getResponse().getContentAsString();
		InviteResponse invite = objectMapper.readValue(inviteJson, InviteResponse.class);

		// Mariana usa o link de convite unico (1a pessoa -> Sucesso!)
		String marianaJoinJson = mockMvc.perform(post("/api/public/invites/{token}/dev-accept", invite.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new DevLoginRequest("76561198000000003", "Mariana", null)
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.member.personaName").value("Mariana"))
				.andReturn().getResponse().getContentAsString();
		AuthTokenResponse marianaAuth = objectMapper.readValue(marianaJoinJson, AuthTokenResponse.class);
		MemberResponse member3 = marianaAuth.member();
		assertThat(member3.personaName()).isEqualTo("Mariana");

		// Outra pessoa tenta reutilizar o MESMO link de convite unico -> Deve ser bloqueada (422)!
		mockMvc.perform(post("/api/public/invites/{token}/dev-accept", invite.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new DevLoginRequest("76561198000000099", "Carona", null)
						)))
				.andExpect(status().isUnprocessableContent());

		// 4. Lucas tambem consegue logar via Steam
		AuthTokenResponse lucasAuth = performDevLogin("76561198000000002", "Lucas");

		// 5. Lucas (membro comum) cadastra sua chave Pix porque ele vai comprar o jogo desta vez
		mockMvc.perform(put("/api/me/pix-config")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + lucasAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new PixConfigRequest("lucas.pix@email.com", "Lucas Oliveira", "Curitiba")
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.pixConfigured").value(true))
				.andExpect(jsonPath("$.maskedPixKey").doesNotExist());

		// 6. ETAPA 1 (Sugestao OPEN): Mariana sugere Elden Ring por R$ 100,00
		String createSplitJson = mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + marianaAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(1245620L, "Elden Ring", "https://cover.jpg", new BigDecimal("100.00"), null)
						)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("OPEN"))
				.andExpect(jsonPath("$.participants.length()").value(1))
				.andExpect(jsonPath("$.participants[0].amountOwed").value(100.00))
				.andReturn().getResponse().getContentAsString();

		SplitResponse openSplit = objectMapper.readValue(createSplitJson, SplitResponse.class);

		// 7. Admin e Lucas clicam em "To dentro" (join) -> cota recalcula para 3 participantes
		mockMvc.perform(post("/api/splits/{id}/join", openSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.participants.length()").value(2))
				.andExpect(jsonPath("$.participants[0].amountOwed").value(50.00));

		mockMvc.perform(post("/api/splits/{id}/join", openSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + lucasAuth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.participants.length()").value(3));

		// 8. Tentativa de fechar rateio com comprador sem chave Pix (Mariana) deve falhar (422)
		mockMvc.perform(post("/api/splits/{id}/close", openSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + marianaAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CloseSplitRequest(member3.id(), new BigDecimal("100.00"), LocalDate.now())
						)))
				.andExpect(status().isUnprocessableContent());

		// 8.1. Outro membro que NAO sugeriu o jogo (Lucas) tenta fechar a sugestao -> Deve retornar 403 Forbidden!
		mockMvc.perform(post("/api/splits/{id}/close", openSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + lucasAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CloseSplitRequest(member2.id(), new BigDecimal("100.00"), LocalDate.now())
						)))
				.andExpect(status().isForbidden());

		// 9. ETAPA 2 (Fechamento): Mariana (quem sugeriu o jogo) fecha a sugestao definindo Lucas como comprador (buyerId = Lucas)
		String closedSplitJson = mockMvc.perform(post("/api/splits/{id}/close", openSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + marianaAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CloseSplitRequest(member2.id(), new BigDecimal("100.00"), LocalDate.now())
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AWAITING_PAYMENT"))
				.andExpect(jsonPath("$.buyer.id").value(member2.id().toString()))
				.andReturn().getResponse().getContentAsString();

		SplitResponse closedSplit = objectMapper.readValue(closedSplitJson, SplitResponse.class);

		// Verifica regra de arredondamento: R$ 100,00 / 3 => Comprador (Lucas) fica com 33.34 (PAID) e os outros 2 com 33.33 (PENDING + Pix)
		BigDecimal sumOfShares = closedSplit.participants().stream()
				.map(ParticipantResponse::amountOwed)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		assertThat(sumOfShares).isEqualByComparingTo("100.00");

		ParticipantResponse buyerParticipant = closedSplit.participants().stream()
				.filter(p -> p.member().id().equals(member2.id()))
				.findFirst().orElseThrow();
		assertThat(buyerParticipant.amountOwed()).isEqualByComparingTo("33.34");
		assertThat(buyerParticipant.status()).isEqualTo(ParticipantStatus.PAID);
		assertThat(buyerParticipant.pixPayload()).isNull();

		var pendingParticipants = closedSplit.participants().stream()
				.filter(p -> !p.member().id().equals(member2.id()))
				.toList();
		assertThat(pendingParticipants).hasSize(2);
		for (ParticipantResponse pending : pendingParticipants) {
			assertThat(pending.amountOwed()).isEqualByComparingTo("33.33");
			assertThat(pending.status()).isEqualTo(ParticipantStatus.PENDING);
			assertThat(pending.pixPayload()).contains("lucas.pix@email.com").contains("540533.33");
		}

		// 10. Rota publica (/api/public/splits/{shareToken}) funciona sem autenticacao
		mockMvc.perform(get("/api/public/splits/{shareToken}", closedSplit.shareToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.gameTitle").value("Elden Ring"))
				.andExpect(jsonPath("$.participants.length()").value(3));

		// 10.1. Regra de inadimplencia: Mariana esta com pagamento Pix PENDENTE, logo nao pode sugerir novo jogo nem entrar em rateios
		mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + marianaAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(550L, "Left 4 Dead 2", null, new BigDecimal("30.00"), null)
						)))
				.andExpect(status().isUnprocessableContent());

		// Lucas (comprador ja quitado = PAID) consegue sugerir um novo jogo, mas Mariana nao consegue entrar nele enquanto dever Pix
		String lucasSplitJson = mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + lucasAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(550L, "Left 4 Dead 2", null, new BigDecimal("30.00"), null)
						)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		SplitResponse lucasOpenSplit = objectMapper.readValue(lucasSplitJson, SplitResponse.class);

		mockMvc.perform(post("/api/splits/{id}/join", lucasOpenSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + marianaAuth.token()))
				.andExpect(status().isUnprocessableContent());

		// 11. Apenas quem sugeriu o jogo (Mariana) pode dar baixa nos pagamentos!
		// Tentativa de Lucas (comprador, mas nao quem sugeriu) dar baixa deve retornar 403 Forbidden:
		mockMvc.perform(patch("/api/splits/{splitId}/participants/{participantId}/status",
						closedSplit.id(), pendingParticipants.get(0).id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + lucasAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new UpdateParticipantStatusRequest(ParticipantStatus.PAID)
						)))
				.andExpect(status().isForbidden());

		// Mariana (quem sugeriu o jogo) da baixa nos 2 pagamentos pendentes -> status muda para COMPLETED
		for (ParticipantResponse pending : pendingParticipants) {
			mockMvc.perform(patch("/api/splits/{splitId}/participants/{participantId}/status",
							closedSplit.id(), pending.id())
							.header(HttpHeaders.AUTHORIZATION, "Bearer " + marianaAuth.token())
							.contentType(MediaType.APPLICATION_JSON)
							.content(objectMapper.writeValueAsString(
									new UpdateParticipantStatusRequest(ParticipantStatus.PAID)
							)))
					.andExpect(status().isOk());
		}

		mockMvc.perform(get("/api/splits/{id}", closedSplit.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + marianaAuth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(SplitStatus.COMPLETED.name()))
				.andExpect(jsonPath("$.totalPaid").value(100.00))
				.andExpect(jsonPath("$.totalPending").value(0.00));
	}

	@Test
	void shouldEnforceMaxSixActiveFamilyMembersAndAllowLeaveOnOpenSplit() throws Exception {
		AuthTokenResponse adminAuth = performDevLogin("76561198000000010", "Admin");
		String adminToken = adminAuth.token();

		// Adiciona mais 5 membros (total = 6 ativos)
		for (int i = 2; i <= 6; i++) {
			addMember(adminToken, "7656119800000001" + i, "Membro " + i);
		}

		// O 7o membro deve ser recusado com 422 Unprocessable Content
		mockMvc.perform(post("/api/members")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateMemberRequest("76561198000000099", "Setimo Membro", null)
						)))
				.andExpect(status().isUnprocessableContent());

		// Testa fluxo de join + leave em sugestao OPEN
		AuthTokenResponse m2Auth = performDevLogin("76561198000000012", "Membro 2");
		String splitJson = mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(1091500L, "Cyberpunk 2077", null, new BigDecimal("120.00"), null)
						)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		SplitResponse split = objectMapper.readValue(splitJson, SplitResponse.class);

		mockMvc.perform(post("/api/splits/{id}/join", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + m2Auth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.participants.length()").value(2))
				.andExpect(jsonPath("$.participants[0].amountOwed").value(60.00));

		mockMvc.perform(delete("/api/splits/{id}/leave", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + m2Auth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.participants.length()").value(1))
				.andExpect(jsonPath("$.participants[0].amountOwed").value(120.00));
	}

	@Test
	void adminShouldRenameFamilyAndMembersShouldNot() throws Exception {
		AuthTokenResponse adminAuth = performDevLogin("76561198000000001", "AdminSteam");
		addMember(adminAuth.token(), "76561198000000002", "Lucas");
		AuthTokenResponse lucasAuth = performDevLogin("76561198000000002", "Lucas");

		mockMvc.perform(put("/api/family/name")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"  Os   Gamers  \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.familyName").value("Os Gamers"));

		mockMvc.perform(get("/api/me")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + lucasAuth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.familyName").value("Os Gamers"));

		mockMvc.perform(put("/api/family/name")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + lucasAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Familia do Lucas\"}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/family/name")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"ab\"}"))
				.andExpect(status().is4xxClientError());
	}

	@Test
	void shouldHandleSuggestionVotingCommentsAndMajorityRemoval() throws Exception {
		// Familia com 4 membros ativos: Admin (criador) + 3 votantes elegiveis -> maioria simples = 2 votos para remover
		AuthTokenResponse adminAuth = performDevLogin("76561198000000101", "CriadorAdmin");
		addMember(adminAuth.token(), "76561198000000102", "Joao");
		addMember(adminAuth.token(), "76561198000000103", "Maria");
		addMember(adminAuth.token(), "76561198000000104", "Pedro");

		AuthTokenResponse joaoAuth = performDevLogin("76561198000000102", "Joao");
		AuthTokenResponse mariaAuth = performDevLogin("76561198000000103", "Maria");
		AuthTokenResponse pedroAuth = performDevLogin("76561198000000104", "Pedro");
		AuthTokenResponse outraFamiliaAuth = performDevLogin("76561198999999199", "Forasteiro");

		String splitJson = mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(730L, "Jogo Caro", null, new BigDecimal("299.90"), null)
						)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.voteSummary.eligibleVotersCount").value(3))
				.andExpect(jsonPath("$.voteSummary.rejectionsRequiredToCancel").value(2))
				.andReturn().getResponse().getContentAsString();
		SplitResponse split = objectMapper.readValue(splitJson, SplitResponse.class);

		// Criador nao pode votar nem comentar com APPROVE/REJECT, mas pode comentar NEUTRAL
		mockMvc.perform(put("/api/splits/{id}/vote", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new VoteSplitRequest(VoteType.APPROVE, null))))
				.andExpect(status().isUnprocessableContent());

		mockMvc.perform(post("/api/splits/{id}/comments", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateCommentRequest("Tentando aprovar meu jogo", CommentSentiment.APPROVE)
						)))
				.andExpect(status().isUnprocessableContent());

		String creatorCommentJson = mockMvc.perform(post("/api/splits/{id}/comments", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateCommentRequest("Pessoal, ta em promocao!", CommentSentiment.NEUTRAL)
						)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.comment.sentiment").value("NEUTRAL"))
				.andReturn().getResponse().getContentAsString();
		AddCommentResponse creatorComment = objectMapper.readValue(creatorCommentJson, AddCommentResponse.class);

		// Membro de outra familia nao pode votar nem comentar (403)
		mockMvc.perform(put("/api/splits/{id}/vote", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + outraFamiliaAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new VoteSplitRequest(VoteType.REJECT, null))))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/splits/{id}/comments", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + outraFamiliaAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new CreateCommentRequest("Intruso", CommentSentiment.NEUTRAL))))
				.andExpect(status().isForbidden());

		// Joao aprova e depois remove o voto
		mockMvc.perform(put("/api/splits/{id}/vote", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + joaoAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new VoteSplitRequest(VoteType.APPROVE, null))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.voteSummary.approveCount").value(1))
				.andExpect(jsonPath("$.voteSummary.myVote").value("APPROVE"));

		mockMvc.perform(delete("/api/splits/{id}/vote", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + joaoAuth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.voteSummary.approveCount").value(0))
				.andExpect(jsonPath("$.voteSummary.myVote").doesNotExist());

		// Joao comenta com REJECT -> 1 voto de rejeicao, sugestao continua OPEN
		String joaoRejectCommentJson = mockMvc.perform(post("/api/splits/{id}/comments", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + joaoAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateCommentRequest("Muito caro agora", CommentSentiment.REJECT)
						)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.comment.sentiment").value("REJECT"))
				.andExpect(jsonPath("$.split.status").value("OPEN"))
				.andExpect(jsonPath("$.split.voteSummary.rejectCount").value(1))
				.andReturn().getResponse().getContentAsString();
		AddCommentResponse joaoRejectComment = objectMapper.readValue(joaoRejectCommentJson, AddCommentResponse.class);

		// Maria nao pode excluir comentario do Joao (403); Joao exclui o proprio (204); Admin exclui o proprio (204)
		mockMvc.perform(delete("/api/splits/{splitId}/comments/{commentId}", split.id(), joaoRejectComment.comment().id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + mariaAuth.token()))
				.andExpect(status().isForbidden());

		mockMvc.perform(delete("/api/splits/{splitId}/comments/{commentId}", split.id(), joaoRejectComment.comment().id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + joaoAuth.token()))
				.andExpect(status().isNoContent());

		mockMvc.perform(delete("/api/splits/{splitId}/comments/{commentId}", split.id(), creatorComment.comment().id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token()))
				.andExpect(status().isNoContent());

		// Pedro vota REJECT com comentario -> atinge 2 votos (maioria simples de 3) -> status CANCELLED
		mockMvc.perform(put("/api/splits/{id}/vote", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + pedroAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new VoteSplitRequest(VoteType.REJECT, "Concordo, melhor esperar promocao")
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"))
				.andExpect(jsonPath("$.voteSummary.rejectCount").value(2))
				.andExpect(jsonPath("$.voteSummary.commentCount").value(1));

		// Apos CANCELLED, novos votos e comentarios sao bloqueados (422), mas leitura dos comentarios continua (200)
		mockMvc.perform(put("/api/splits/{id}/vote", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + mariaAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new VoteSplitRequest(VoteType.APPROVE, null))))
				.andExpect(status().isUnprocessableContent());

		mockMvc.perform(post("/api/splits/{id}/comments", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + mariaAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new CreateCommentRequest("Cheguei tarde", CommentSentiment.NEUTRAL))))
				.andExpect(status().isUnprocessableContent());

		mockMvc.perform(get("/api/splits/{id}/comments", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + mariaAuth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].content").value("Concordo, melhor esperar promocao"))
				.andExpect(jsonPath("$[0].sentiment").value("REJECT"));
	}

	@Test
	void shouldPersistOptionalDescriptionOnGameSuggestions() throws Exception {
		AuthTokenResponse adminAuth = performDevLogin("76561198000000001", "AdminSteam");

		// 1. Sugestao com descricao (deve fazer trim e persistir)
		String withDescJson = mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(
										null,
										"It Takes Two",
										null,
										new BigDecimal("79.90"),
										null,
										"  Promocao 60% ate sexta!  "
								)
						)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.description").value("Promocao 60% ate sexta!"))
				.andReturn().getResponse().getContentAsString();
		SplitResponse createdWithDesc = objectMapper.readValue(withDescJson, SplitResponse.class);

		mockMvc.perform(get("/api/splits/{id}", createdWithDesc.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.description").value("Promocao 60% ate sexta!"));

		// 2. Atualizar descricao via PATCH e limpar com string em branco
		mockMvc.perform(patch("/api/splits/{id}", createdWithDesc.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new UpdateOpenSplitRequest(null, null, null, "  Bora fechar ate sabado  ")
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.description").value("Bora fechar ate sabado"));

		mockMvc.perform(patch("/api/splits/{id}", createdWithDesc.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new UpdateOpenSplitRequest(null, null, null, "   ")
						)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.description").doesNotExist());

		// 3. Sugestao sem descricao
		mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(null, "Overcooked 2", null, new BigDecimal("49.90"), null)
						)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.description").doesNotExist());

		// 4. Descricao acima de 500 caracteres deve falhar na validacao (400)
		String tooLong = "a".repeat(501);
		mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(null, "Jogo Grande", null, new BigDecimal("99.90"), null, tooLong)
						)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void adminShouldUpdateFamilyAvatarAndMembersShouldNot() throws Exception {
		AuthTokenResponse adminAuth = performDevLogin("76561198000000001", "AdminSteam");
		addMember(adminAuth.token(), "76561198000000002", "Lucas");
		AuthTokenResponse lucasAuth = performDevLogin("76561198000000002", "Lucas");

		// 1. Admin define URL externa valida
		mockMvc.perform(put("/api/family/avatar")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"avatarUrl\":\"https://cdn.example.com/family.png\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.familyAvatarUrl").value("https://cdn.example.com/family.png"));

		// 2. Outro membro da familia enxerga a foto atualizada em /api/me
		mockMvc.perform(get("/api/me")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + lucasAuth.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.familyAvatarUrl").value("https://cdn.example.com/family.png"));

		// 3. Admin envia imagem em base64 (PNG/JPEG/WEBP/GIF)
		mockMvc.perform(put("/api/family/avatar")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"avatarUrl\":\"data:image/jpeg;base64,/9j/4AAQSkZJRg==\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.familyAvatarUrl").value("data:image/jpeg;base64,/9j/4AAQSkZJRg=="));

		// 4. Membro comum nao pode alterar a foto da familia (403)
		mockMvc.perform(put("/api/family/avatar")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + lucasAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"avatarUrl\":\"https://cdn.example.com/outro.png\"}"))
				.andExpect(status().isForbidden());

		// 5. URLs inseguras (javascript: ou SVG) sao bloqueadas (422)
		mockMvc.perform(put("/api/family/avatar")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"avatarUrl\":\"javascript:alert(1)\"}"))
				.andExpect(status().isUnprocessableContent());

		mockMvc.perform(put("/api/family/avatar")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"avatarUrl\":\"data:image/svg+xml;base64,PHN2Zz4=\"}"))
				.andExpect(status().isUnprocessableContent());

		// 6. Admin remove a foto enviando null
		mockMvc.perform(put("/api/family/avatar")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"avatarUrl\":null}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.familyAvatarUrl").doesNotExist());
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
