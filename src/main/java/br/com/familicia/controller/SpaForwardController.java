package br.com.familicia.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaForwardController {

	@GetMapping(value = {"/login", "/resumo", "/orcamento", "/admin", "/familia", "/familia/{familyId}", "/cobranca/{shareToken}", "/convite/{token}"})
	public String forwardToIndex() {
		return "forward:/index.html";
	}
}
