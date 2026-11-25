package br.com.familicia.controller;

import br.com.familicia.dto.SplitDtos.PublicSplitResponse;
import br.com.familicia.service.SplitService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/public/splits")
@RequiredArgsConstructor
public class PublicSplitController {

	private final SplitService splitService;

	@GetMapping("/{shareToken}")
	public ResponseEntity<PublicSplitResponse> getPublicSplit(@PathVariable UUID shareToken) {
		return ResponseEntity.ok(splitService.getPublicSplitByShareToken(shareToken));
	}
}
