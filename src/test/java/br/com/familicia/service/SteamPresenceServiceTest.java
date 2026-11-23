package br.com.familicia.service;

import br.com.familicia.dto.SteamDtos.SteamPresenceResponse;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class SteamPresenceServiceTest {

	private final SteamPresenceService service = new SteamPresenceService(null, null, null);

	@Test
	void shouldParseInGameCommunityXml() {
		String xml = """
				<profile>
					<steamID64>76561197960435530</steamID64>
					<onlineState>in-game</onlineState>
					<stateMessage><![CDATA[In-Game<br/>Counter-Strike 2]]></stateMessage>
					<inGameInfo>
						<gameName><![CDATA[Counter-Strike 2]]></gameName>
						<gameLink><![CDATA[https://steamcommunity.com/app/730]]></gameLink>
					</inGameInfo>
				</profile>
				""";

		Optional<SteamPresenceResponse> parsed = service.parseCommunityXml("76561197960435530", xml);

		assertThat(parsed).isPresent();
		assertThat(parsed.get().status()).isEqualTo("IN_GAME");
		assertThat(parsed.get().statusLabel()).isEqualTo("Jogando");
		assertThat(parsed.get().gameName()).isEqualTo("Counter-Strike 2");
		assertThat(parsed.get().gameAppId()).isEqualTo(730L);
		assertThat(parsed.get().gameStoreUrl()).isEqualTo("https://store.steampowered.com/app/730/");
	}

	@Test
	void shouldParseOnlineAwayAndOfflineCommunityXml() {
		assertThat(service.parseCommunityXml("1", "<profile><onlineState>online</onlineState><stateMessage>Online</stateMessage></profile>"))
				.get().extracting(SteamPresenceResponse::status).isEqualTo("ONLINE");
		assertThat(service.parseCommunityXml("1", "<profile><onlineState>online</onlineState><stateMessage>Away</stateMessage></profile>"))
				.get().extracting(SteamPresenceResponse::status).isEqualTo("AWAY");
		assertThat(service.parseCommunityXml("1", "<profile><onlineState>offline</onlineState></profile>"))
				.get().extracting(SteamPresenceResponse::status).isEqualTo("OFFLINE");
		assertThat(service.parseCommunityXml("1", "<response><error>not found</error></response>")).isEmpty();
	}

	@Test
	void shouldMapWebApiNodeToPresence() {
		SteamPresenceResponse inGame = service.mapWebApiNode(
				new SteamPresenceService.SummaryNode("76561197960435530", 1, "570", "Dota 2", 1700000000L));
		assertThat(inGame.status()).isEqualTo("IN_GAME");
		assertThat(inGame.gameName()).isEqualTo("Dota 2");
		assertThat(inGame.gameAppId()).isEqualTo(570L);

		SteamPresenceResponse away = service.mapWebApiNode(
				new SteamPresenceService.SummaryNode("76561197960435530", 3, null, null, null));
		assertThat(away.status()).isEqualTo("AWAY");

		SteamPresenceResponse offline = service.mapWebApiNode(
				new SteamPresenceService.SummaryNode("76561197960435530", 0, null, null, null));
		assertThat(offline.status()).isEqualTo("OFFLINE");
	}
}
