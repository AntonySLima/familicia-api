package br.com.familicia.exception;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

	@ExceptionHandler(ResourceNotFoundException.class)
	public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
		pd.setTitle("Recurso nao encontrado");
		pd.setProperty("timestamp", Instant.now());
		return pd;
	}

	@ExceptionHandler(BusinessRuleException.class)
	public ProblemDetail handleBusinessRule(BusinessRuleException ex) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage());
		pd.setTitle("Violacao de regra de negocio");
		pd.setProperty("timestamp", Instant.now());
		return pd;
	}

	@ExceptionHandler(ForbiddenOperationException.class)
	public ProblemDetail handleForbidden(ForbiddenOperationException ex) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
		pd.setTitle("Operacao nao permitida");
		pd.setProperty("timestamp", Instant.now());
		return pd;
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(
				HttpStatus.BAD_REQUEST,
				"Dados de entrada invalidos"
		);
		pd.setTitle("Erro de validacao");
		Map<String, String> fieldErrors = new LinkedHashMap<>();
		for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
			fieldErrors.put(fieldError.getField(), fieldError.getDefaultMessage());
		}
		pd.setProperty("errors", fieldErrors);
		pd.setProperty("timestamp", Instant.now());
		return pd;
	}

	@ExceptionHandler(IllegalArgumentException.class)
	public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
		pd.setTitle("Requisicao invalida");
		pd.setProperty("timestamp", Instant.now());
		return pd;
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Parametros da requisicao invalidos");
		pd.setTitle("Erro de validacao");
		Map<String, String> violations = new LinkedHashMap<>();
		ex.getConstraintViolations().forEach(v ->
				violations.put(v.getPropertyPath().toString(), v.getMessage())
		);
		pd.setProperty("errors", violations);
		pd.setProperty("timestamp", Instant.now());
		return pd;
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(
				HttpStatus.FORBIDDEN,
				"Voce nao tem permissao para executar esta operacao"
		);
		pd.setTitle("Acesso negado");
		pd.setProperty("timestamp", Instant.now());
		return pd;
	}

	@ExceptionHandler(ErrorResponseException.class)
	public ResponseEntity<ProblemDetail> handleErrorResponseException(ErrorResponseException ex) {
		ProblemDetail pd = ex.getBody();
		pd.setProperty("timestamp", Instant.now());
		return ResponseEntity.status(ex.getStatusCode()).body(pd);
	}

	@ExceptionHandler(Exception.class)
	public ProblemDetail handleUnexpectedException(Exception ex) {
		log.error("Erro interno inesperado", ex);
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"Erro interno inesperado ao processar a requisicao"
		);
		pd.setTitle("Erro interno");
		pd.setProperty("timestamp", Instant.now());
		return pd;
	}
}
