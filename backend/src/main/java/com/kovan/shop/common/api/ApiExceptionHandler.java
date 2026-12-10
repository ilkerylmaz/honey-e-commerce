package com.kovan.shop.common.api;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.common.domain.FieldValidationException;
import jakarta.validation.ConstraintViolation;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Renders every error as an RFC 9457 ProblemDetail with a machine readable {@code code}. Framework exceptions are
 * handled by the superclass, which keeps their status and headers.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static final String CODE = "code";
    private static final String ERRORS = "errors";

    /** A constraint that reports its own error code uses it as the message template, e.g. PASSWORD_TOO_SHORT. */
    private static final Pattern OWN_CODE = Pattern.compile("[A-Z][A-Z0-9]*(_[A-Z0-9]+)+");

    private static final AuthenticationTrustResolver TRUST_RESOLVER = new AuthenticationTrustResolverImpl();

    @ExceptionHandler(DomainException.class)
    ResponseEntity<Object> handleDomain(DomainException ex, WebRequest request) {
        ProblemDetail body = ProblemDetail.forStatus(ex.status());
        body.setProperty(CODE, ex.code());
        HttpHeaders headers = new HttpHeaders();
        headers.addAll(ex.headers());
        return handleExceptionInternal(ex, body, headers, ex.status(), request);
    }

    /** A field rule checked in a service: the same response as a Bean Validation failure of that field. */
    @ExceptionHandler(FieldValidationException.class)
    ResponseEntity<Object> handleFieldValidation(FieldValidationException ex, WebRequest request) {
        ProblemDetail body = validationProblem(ex.status(), List.of(new FieldViolation(ex.field(), ex.fieldCode())));
        return handleExceptionInternal(ex, body, new HttpHeaders(), ex.status(), request);
    }

    /**
     * Method security ({@code @PreAuthorize}) denials happen inside Spring MVC, after the security filters. They get the
     * same responses as the filter chain: 401 without an authenticated user, 403 otherwise.
     */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex, WebRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean authenticated = authentication != null && TRUST_RESOLVER.isAuthenticated(authentication);
        return handleDomain(
                authenticated
                        ? new DomainException(ErrorCodes.AUTH_ACCESS_DENIED, HttpStatus.FORBIDDEN)
                        : new DomainException(ErrorCodes.AUTH_UNAUTHENTICATED, HttpStatus.UNAUTHORIZED),
                request);
    }

    /**
     * Another request changed the row between this request's read and its write ({@code @Version}). Services compare
     * a client-sent version themselves; this catches the race that remains after that check.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Object> handleOptimisticLocking(OptimisticLockingFailureException ex, WebRequest request) {
        log.info("Optimistic locking conflict");
        return handleDomain(new DomainException(ErrorCodes.CONCURRENT_MODIFICATION, HttpStatus.CONFLICT), request);
    }

    /** The only multipart upload of the API is the product image, hence the image specific code. */
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = ProblemDetail.forStatus(status);
        body.setProperty(CODE, ErrorCodes.IMAGE_TOO_LARGE);
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        log.error("Unhandled exception", ex);
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        return handleExceptionInternal(ex, ProblemDetail.forStatus(status), new HttpHeaders(), status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> errors = Stream.concat(
                        ex.getBindingResult().getFieldErrors().stream().map(ApiExceptionHandler::toViolation),
                        ex.getBindingResult().getGlobalErrors().stream()
                                .map(error -> new FieldViolation(error.getObjectName(), error.getCode())))
                .toList();
        return handleExceptionInternal(ex, validationProblem(status, errors), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // An invalid return value is a server bug: no field details for the client.
        if (ex.isForReturnValue()) {
            log.error("Invalid controller return value", ex);
            return handleExceptionInternal(ex, ProblemDetail.forStatus(status), headers, status, request);
        }
        List<FieldViolation> errors = ex.getParameterValidationResults().stream()
                .flatMap(ApiExceptionHandler::toViolations)
                .toList();
        return handleExceptionInternal(ex, validationProblem(status, errors), headers, status, request);
    }

    /** Single exit point: normalizes every body so that framework messages never reach the client. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, status, request);
        if (response == null) {
            // The response is already committed.
            return null;
        }
        ProblemDetail problem =
                response.getBody() instanceof ProblemDetail detail ? detail : ProblemDetail.forStatus(status);
        problem.setType(URI.create("about:blank"));
        problem.setDetail(null);
        if (problem.getProperties() == null || !problem.getProperties().containsKey(CODE)) {
            problem.setProperty(CODE, defaultCode(status));
        }
        return new ResponseEntity<>(problem, response.getHeaders(), response.getStatusCode());
    }

    private static String defaultCode(HttpStatusCode status) {
        if (status.is5xxServerError()) {
            return ErrorCodes.INTERNAL_ERROR;
        }
        return switch (status.value()) {
            case 400 -> ErrorCodes.VALIDATION_FAILED;
            case 404 -> ErrorCodes.RESOURCE_NOT_FOUND;
            default -> ErrorCodes.REQUEST_NOT_SUPPORTED;
        };
    }

    private static ProblemDetail validationProblem(HttpStatusCode status, List<FieldViolation> errors) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setProperty(CODE, ErrorCodes.VALIDATION_FAILED);
        problem.setProperty(ERRORS, errors);
        return problem;
    }

    private static FieldViolation toViolation(FieldError error) {
        return new FieldViolation(error.getField(), ownCode(error).orElse(error.getCode()));
    }

    private static Optional<String> ownCode(FieldError error) {
        if (!error.contains(ConstraintViolation.class)) {
            return Optional.empty();
        }
        String template = error.unwrap(ConstraintViolation.class).getMessageTemplate();
        return template != null && OWN_CODE.matcher(template).matches() ? Optional.of(template) : Optional.empty();
    }

    private static Stream<FieldViolation> toViolations(ParameterValidationResult result) {
        if (result instanceof ParameterErrors parameterErrors && parameterErrors.hasFieldErrors()) {
            return parameterErrors.getFieldErrors().stream().map(ApiExceptionHandler::toViolation);
        }
        String parameter = result.getMethodParameter().getParameterName();
        return result.getResolvableErrors().stream().map(error -> new FieldViolation(parameter, constraintName(error)));
    }

    /** Codes are ordered from most to least specific, so the last one is the bare constraint name. */
    private static String constraintName(MessageSourceResolvable error) {
        String[] codes = error.getCodes();
        return codes == null || codes.length == 0 ? null : codes[codes.length - 1];
    }
}
