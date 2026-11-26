package br.com.familicia.controller;

import br.com.familicia.dto.AuthDtos.AuthTokenResponse;
import br.com.familicia.dto.AuthDtos.DevLoginRequest;
import br.com.familicia.dto.MemberDtos.CreateMemberRequest;
import br.com.familicia.dto.MemberDtos.MemberResponse;
import br.com.familicia.dto.MemberDtos.PixConfigRequest;
import br.com.familicia.dto.SplitDtos.CloseSplitRequest;
import br.com.familicia.dto.SplitDtos.CreateSplitRequest;
import br.com.familicia.dto.SplitDtos.SplitResponse;
import br.com.familicia.dto.SplitDtos.UpdateOpenSplitRequest;
import br.com.familicia.security.JwtAuthenticationFilter;
import br.com.familicia.service.SteamApiService;
import jakarta.servlet.http.Cookie;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SecurityIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockitoSpyBean
	private SteamApiService steamApiService;

	@BeforeEach
	void stubExternalSteamLookup() {
		doReturn(Optional.empty()).when(steamApiService).fetchPlayerSummary(anyString());
	}

	@Test
	void shouldReturn401WhenUnauthenticated() throws Exception {
		mockMvc.perform(get("/api/me"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/splits"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/members"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void shouldReturn401WhenUsingTokenOfDeactivatedMember() throws Exception {
		AuthTokenResponse adminAuth = devLogin("76561198111111101", "AdminSecurity");

		String memberJson = mockMvc.perform(post("/api/members")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateMemberRequest("76561198111111102", "MembroAlvo", null)
						)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		MemberResponse target = objectMapper.readValue(memberJson, MemberResponse.class);

		AuthTokenResponse targetAuth = devLogin("76561198111111102", "MembroAlvo");

		// Antes de desativar, consegue acessar
		mockMvc.perform(get("/api/me")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + targetAuth.token()))
				.andExpect(status().isOk());

		// Admin desativa o membro
		mockMvc.perform(patch("/api/members/{id}/toggle", target.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token()))
				.andExpect(status().isOk());

		// Token previamente emitido deve ser rejeitado com 401
		mockMvc.perform(get("/api/me")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + targetAuth.token()))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void shouldPreventCrossFamilyIdorOnSplitOperations() throws Exception {
		AuthTokenResponse familyAAdmin = devLogin("76561198111111201", "FamiliaAAdmin");
		AuthTokenResponse familyBAdmin = devLogin("76561198111111202", "FamiliaBAdmin");

		assertThat(familyBAdmin.member().familyId()).isNotEqualTo(familyAAdmin.member().familyId());

		String splitJson = mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + familyAAdmin.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(
										null,
										"Elden Ring",
										"https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/header.jpg",
										new BigDecimal("200.00"),
										List.of()
								)
						)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		SplitResponse split = objectMapper.readValue(splitJson, SplitResponse.class);

		// Admin da Familia B nao pode editar, entrar, sair ou excluir rateio da Familia A
		mockMvc.perform(patch("/api/splits/{id}", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + familyBAdmin.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new UpdateOpenSplitRequest("Hackeado", null, new BigDecimal("1.00"), null)
						)))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/splits/{id}/join", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + familyBAdmin.token()))
				.andExpect(status().isForbidden());

		mockMvc.perform(delete("/api/splits/{id}/leave", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + familyBAdmin.token()))
				.andExpect(status().isForbidden());

		mockMvc.perform(delete("/api/splits/{id}", split.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + familyBAdmin.token()))
				.andExpect(status().isForbidden());
	}

	@Test
	void shouldEnforceCsrfWhenAuthenticatingViaCookie() throws Exception {
		AuthTokenResponse adminAuth = devLogin("76561198111111301", "CookieUser");
		Cookie authCookie = new Cookie(JwtAuthenticationFilter.JWT_COOKIE_NAME, adminAuth.token());

		String payload = objectMapper.writeValueAsString(
				new CreateSplitRequest(null, "Balatro", null, new BigDecimal("50.00"), List.of())
		);

		// Sem X-XSRF-TOKEN com autenticacao via cookie -> 403 Forbidden
		mockMvc.perform(post("/api/splits")
						.cookie(authCookie)
						.contentType(MediaType.APPLICATION_JSON)
						.content(payload))
				.andExpect(status().isForbidden());

		// Obtem cookie XSRF-TOKEN em um GET autenticado e envia no header X-XSRF-TOKEN
		MvcResult getResult = mockMvc.perform(get("/api/me")
						.cookie(authCookie))
				.andExpect(status().isOk())
				.andReturn();

		Cookie xsrfCookie = getResult.getResponse().getCookie("XSRF-TOKEN");
		assertThat(xsrfCookie).isNotNull();

		mockMvc.perform(post("/api/splits")
						.cookie(authCookie, xsrfCookie)
						.header("X-XSRF-TOKEN", xsrfCookie.getValue())
						.contentType(MediaType.APPLICATION_JSON)
						.content(payload))
				.andExpect(status().isCreated());
	}

	@Test
	void shouldReturn400OnConstraintViolationAndIncludeSecurityHeaders() throws Exception {
		AuthTokenResponse adminAuth = devLogin("76561198111111401", "HeaderUser");

		mockMvc.perform(get("/api/steam/games")
						.param("q", "")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token()))
				.andExpect(status().isBadRequest())
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("Content-Security-Policy", containsString("img-src 'self' data: blob: https:")))
				.andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
				.andExpect(header().exists("Permissions-Policy"));
	}

	@Test
	void shouldRestrictListInvitesToAdminOfSameFamily() throws Exception {
		AuthTokenResponse familyAAdmin = devLogin("76561198111111501", "FamiliaAAdminInvite");
		AuthTokenResponse familyBAdmin = devLogin("76561198111111502", "FamiliaBAdminInvite");

		// Admin A cria membro comum e um convite
		mockMvc.perform(post("/api/members")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + familyAAdmin.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateMemberRequest("76561198111111503", "MembroComumInvite", null)
						)))
				.andExpect(status().isCreated());
		AuthTokenResponse memberAAuth = devLogin("76561198111111503", "MembroComumInvite");

		mockMvc.perform(post("/api/invites")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + familyAAdmin.token()))
				.andExpect(status().isCreated());

		// Membro comum nao pode listar convites -> 403 Forbidden
		mockMvc.perform(get("/api/invites")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAAuth.token()))
				.andExpect(status().isForbidden());

		// Admin A enxerga o convite da propria familia
		mockMvc.perform(get("/api/invites")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + familyAAdmin.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));

		// Admin B nao enxerga convites da Familia A
		mockMvc.perform(get("/api/invites")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + familyBAdmin.token()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void shouldNotExposeSensitiveFieldsOnPublicSplitEndpoint() throws Exception {
		AuthTokenResponse adminAuth = devLogin("76561198111111601", "PublicSplitAdmin");

		mockMvc.perform(put("/api/me/pix-config")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new PixConfigRequest("public.test@pix.com"))))
				.andExpect(status().isOk());

		String splitJson = mockMvc.perform(post("/api/splits")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CreateSplitRequest(null, "Hades II", null, new BigDecimal("100.00"), List.of())
						)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		SplitResponse created = objectMapper.readValue(splitJson, SplitResponse.class);

		mockMvc.perform(post("/api/splits/{id}/close", created.id())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAuth.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(
								new CloseSplitRequest(adminAuth.member().id(), new BigDecimal("100.00"), null)
						)))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/public/splits/{shareToken}", created.shareToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.gameTitle").value("Hades II"))
				.andExpect(jsonPath("$.buyer.steamId").doesNotExist())
				.andExpect(jsonPath("$.participants[0].member.steamId").doesNotExist())
				.andExpect(jsonPath("$.participants[0].asaasQrCodeId").doesNotExist())
				.andExpect(jsonPath("$.payoutErrorMessage").doesNotExist())
				.andExpect(jsonPath("$.participants[0].refundErrorMessage").doesNotExist());
	}

	private AuthTokenResponse devLogin(String steamId, String personaName) throws Exception {
		String json = mockMvc.perform(post("/api/auth/dev-login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new DevLoginRequest(steamId, personaName, null))))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readValue(json, AuthTokenResponse.class);
	}
}
