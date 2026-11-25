package br.com.familicia.service;

import br.com.familicia.dto.SteamDtos.SteamFriendResponse;
import br.com.familicia.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SteamApiServiceTest {

	private final SteamApiService steamApiService = new SteamApiService(null, null, null);

	@Test
	void shouldNormalizeSteamProfileUrlsAndIdsCorrectly() {
		assertThat(steamApiService.normalizeToCommunityProfileUrl("https://steamcommunity.com/profiles/76561197960435530/"))
				.isEqualTo("https://steamcommunity.com/profiles/76561197960435530");

		assertThat(steamApiService.normalizeToCommunityProfileUrl("https://steamcommunity.com/id/gaben/friends"))
				.isEqualTo("https://steamcommunity.com/id/gaben");

		assertThat(steamApiService.normalizeToCommunityProfileUrl("76561197960435530"))
				.isEqualTo("https://steamcommunity.com/profiles/76561197960435530");

		assertThat(steamApiService.normalizeToCommunityProfileUrl("meu_custom_id"))
				.isEqualTo("https://steamcommunity.com/id/meu_custom_id");
	}

	@Test
	void shouldParsePublicAndPrivateSteamCommunityProfileXml() {
		String sampleXml = """
				<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
				<profile>
					<steamID64>76561197960435530</steamID64>
					<steamID><![CDATA[Robin & Friends]]></steamID>
					<privacyState>private</privacyState>
					<avatarMedium><![CDATA[https://avatars.akamai.steamstatic.com/hash_medium.jpg]]></avatarMedium>
					<avatarFull><![CDATA[https://avatars.akamai.steamstatic.com/hash_full.jpg]]></avatarFull>
					<customURL><![CDATA[robinwalker]]></customURL>
				</profile>
				""";

		Optional<SteamApiService.SteamPlayerSummary> parsed = steamApiService.parseProfileXml(sampleXml);
		assertThat(parsed).isPresent();
		assertThat(parsed.get().steamId()).isEqualTo("76561197960435530");
		assertThat(parsed.get().personaName()).isEqualTo("Robin & Friends");
		assertThat(parsed.get().avatarUrl()).isEqualTo("https://avatars.akamai.steamstatic.com/hash_full.jpg");
		assertThat(parsed.get().profileUrl()).isEqualTo("https://steamcommunity.com/id/robinwalker/");
	}

	@Test
	void shouldParseFriendsListFromPublicCommunityAjaxHtml() {
		String sampleAjaxHtml = """
				<div id="friends_list" class="friends_list_ctn pagecontent no_header">
					<div class="selectable friend_block_v2 persona offline"
						id="fr_10279617"
						data-steamid="76561197970545345"
						data-miniprofile="10279617">
						<a class="selectable_overlay" href="https://steamcommunity.com/profiles/76561197970545345"></a>
						<div class="player_avatar friend_block_link_overlay offline">
							<img src="https://avatars.akamai.steamstatic.com/avatar1_medium.jpg">
						</div>
						<div class="friend_block_content">CarlosGamer<br>
							<span class="friend_small_text"></span>
						</div>
					</div>
					<div class="selectable friend_block_v2 persona in-game"
						id="fr_5840584"
						data-steamid="76561197966106312"
						data-miniprofile="5840584">
						<a class="selectable_overlay" href="https://steamcommunity.com/id/ana_steam"></a>
						<div class="player_avatar friend_block_link_overlay in-game">
							<img src="https://avatars.akamai.steamstatic.com/avatar2_medium.jpg">
						</div>
						<div class="friend_block_content">Ana &amp; Bia<br>
							<span class="friend_small_text">In-Game</span>
						</div>
					</div>
				</div>
				""";

		List<SteamFriendResponse> friends = steamApiService.parseFriendsAjaxHtml(
				sampleAjaxHtml,
				Set.of("76561197970545345")
		);

		assertThat(friends).hasSize(2);
		// Ordenado alfabeticamente por personaName: "Ana & Bia", depois "CarlosGamer"
		assertThat(friends.get(0).steamId()).isEqualTo("76561197966106312");
		assertThat(friends.get(0).personaName()).isEqualTo("Ana & Bia");
		assertThat(friends.get(0).avatarUrl()).isEqualTo("https://avatars.akamai.steamstatic.com/avatar2_full.jpg");
		assertThat(friends.get(0).alreadyInFamily()).isFalse();

		assertThat(friends.get(1).steamId()).isEqualTo("76561197970545345");
		assertThat(friends.get(1).personaName()).isEqualTo("CarlosGamer");
		assertThat(friends.get(1).avatarUrl()).isEqualTo("https://avatars.akamai.steamstatic.com/avatar1_full.jpg");
		assertThat(friends.get(1).alreadyInFamily()).isTrue();
	}

	@Test
	void shouldRejectNonSteamHostsInImageProxy() {
		assertThatThrownBy(() -> steamApiService.fetchSteamImageBytes("https://evil.example.com/image.jpg"))
				.isInstanceOf(BusinessRuleException.class)
				.hasMessageContaining("Apenas imagens oficiais do CDN da Steam sao permitidas");

		assertThatThrownBy(() -> steamApiService.fetchSteamImageBytes("http://shared.akamai.steamstatic.com/image.jpg"))
				.isInstanceOf(BusinessRuleException.class)
				.hasMessageContaining("Apenas imagens oficiais do CDN da Steam sao permitidas");
	}

	@Test
	void shouldRejectInvalidVanitySlugsInCommunityUrls() {
		assertThatThrownBy(() -> steamApiService.normalizeToCommunityProfileUrl("https://steamcommunity.com/id/.."))
				.isInstanceOf(BusinessRuleException.class);

		assertThatThrownBy(() -> steamApiService.normalizeToCommunityProfileUrl("https://steamcommunity.com/id/abc%2Fdef"))
				.isInstanceOf(BusinessRuleException.class);
	}
}
