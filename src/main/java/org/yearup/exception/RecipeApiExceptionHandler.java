package org.yearup.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.controllers.ChefController;
import org.yearup.controllers.CountriesController;
import org.yearup.controllers.RecipeCartController;
import org.yearup.controllers.RecipesController;
import org.yearup.controllers.RecommendationsController;
import org.yearup.models.dto.ApiErrorDto;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Turns failures into safe, readable JSON errors.
 * Scoped to the listed controllers so that the error behavior of the
 * existing endpoints does not change.
 */
@RestControllerAdvice(assignableTypes = {
        CountriesController.class,
        RecipesController.class,
        RecipeCartController.class,
        RecommendationsController.class,
        ChefController.class
})
public class RecipeApiExceptionHandler
{
    private static final Logger LOG =
            LoggerFactory.getLogger(RecipeApiExceptionHandler.class);

    // The services write these reasons for the client, so they are safe to return.
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorDto> handleResponseStatus(
            ResponseStatusException exception)
    {
        return respond(exception.getStatusCode(), exception.getReason());
    }

    // Invalid fields in a request body or in grouped query parameters
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorDto> handleInvalidFields(
            MethodArgumentNotValidException exception)
    {
        return respond(HttpStatus.BAD_REQUEST, joinMessages(
                exception.getBindingResult().getAllErrors().stream()
                        .map(this::describe)));
    }

    // Spring's conversion messages contain Java type names, so replace them.
    private String describe(ObjectError error)
    {
        return error instanceof FieldError field && field.isBindingFailure()
                ? invalidParameter(field.getField())
                : error.getDefaultMessage();
    }

    // Names the parameter without echoing the value or the Java type
    private String invalidParameter(String name)
    {
        return "Invalid value for parameter '" + name + "'";
    }

    // Invalid path variables and query parameters
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiErrorDto> handleInvalidParameter(
            HandlerMethodValidationException exception)
    {
        return respond(HttpStatus.BAD_REQUEST, joinMessages(
                exception.getAllErrors().stream()
                        .map(error -> error.getDefaultMessage())));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorDto> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception)
    {
        return respond(HttpStatus.BAD_REQUEST,
                invalidParameter(exception.getName()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorDto> handleUnreadableBody()
    {
        return respond(HttpStatus.BAD_REQUEST,
                "The request body is not valid JSON for this operation");
    }

    // Deadlock or lock timeout. The transaction was rolled back.
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorDto> handleLockFailure(
            PessimisticLockingFailureException exception)
    {
        LOG.warn("Request rolled back after a lock failure", exception);

        return respond(HttpStatus.CONFLICT,
                "Another update is in progress. Nothing was changed. "
                        + "Please try again");
    }

    // For example, a product deleted between validation and insertion
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorDto> handleIntegrityViolation(
            DataIntegrityViolationException exception)
    {
        LOG.warn("Request rolled back after a constraint violation", exception);

        return respond(HttpStatus.CONFLICT,
                "The data changed during this request. Nothing was changed. "
                        + "Please try again");
    }

    // Rethrown so that Spring Security keeps producing the 401 and 403 responses.
    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    public void rethrowSecurityException(RuntimeException exception)
    {
        throw exception;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorDto> handleUnexpected(Exception exception)
    {
        // Spring's own request errors (415, 406...) already carry a status.
        if (exception instanceof ErrorResponse errorResponse
                && errorResponse.getStatusCode().is4xxClientError())
        {
            return respond(errorResponse.getStatusCode(), null);
        }

        // Full details go to the log only, never to the client.
        LOG.error("Unexpected error", exception);

        return respond(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred");
    }

    private ResponseEntity<ApiErrorDto> respond(
            HttpStatusCode statusCode, String message)
    {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        String error = status == null
                ? "Error"
                : status.getReasonPhrase();

        return ResponseEntity.status(statusCode).body(new ApiErrorDto(
                statusCode.value(),
                error,
                message == null ? error : message
        ));
    }

    // Sorted so that the same mistakes always produce the same message
    private String joinMessages(Stream<String> messages)
    {
        return messages.filter(Objects::nonNull)
                .distinct()
                .sorted()
                .collect(Collectors.joining("; "));
    }
}
