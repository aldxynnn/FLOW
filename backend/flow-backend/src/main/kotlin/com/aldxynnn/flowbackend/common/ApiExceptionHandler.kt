package com.aldxynnn.flowbackend.common

import com.aldxynnn.flowbackend.common.ratelimit.RateLimitExceededException
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.ConstraintViolationException
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.multipart.MaxUploadSizeExceededException
import org.springframework.web.multipart.support.MissingServletRequestPartException
import org.springframework.web.servlet.NoHandlerFoundException
import org.springframework.web.servlet.resource.NoResourceFoundException
import java.time.Instant

data class FieldValidationError(
    val field: String,
    val message: String
)

data class ApiError(
    val timestamp: Instant = Instant.now(),
    val status: Int,
    val error: String,
    val code: String,
    val message: String,
    val path: String? = null,
    val fieldErrors: List<FieldValidationError>? = null
)

@RestControllerAdvice
class ApiExceptionHandler {

    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun validation(ex: MethodArgumentNotValidException, request: HttpServletRequest): ResponseEntity<ApiError> {
        val fields = ex.bindingResult.fieldErrors.map {
            FieldValidationError(
                field = it.field,
                message = it.defaultMessage ?: "Invalid value"
            )
        }
        val message = if (fields.isNotEmpty()) {
            fields.joinToString(", ") { "${it.field}: ${it.message}" }
        } else {
            "Validation failed"
        }
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, request, fields)
    }

    @ExceptionHandler(ConstraintViolationException::class)
    fun constraintViolation(ex: ConstraintViolationException, request: HttpServletRequest): ResponseEntity<ApiError> {
        val fields = ex.constraintViolations.map {
            FieldValidationError(
                field = it.propertyPath.toString().substringAfterLast('.'),
                message = it.message
            )
        }
        val message = if (fields.isNotEmpty()) {
            fields.joinToString(", ") { "${it.field}: ${it.message}" }
        } else {
            "Constraint violation"
        }
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, request, fields)
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun unreadableBody(ex: HttpMessageNotReadableException, request: HttpServletRequest): ResponseEntity<ApiError> {
        log.debug("Unreadable request body on {}: {}", request.requestURI, ex.message)
        return build(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Malformed or unreadable request payload", request)
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun typeMismatch(ex: MethodArgumentTypeMismatchException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Invalid value for parameter '${ex.name}'", request)

    @ExceptionHandler(MissingServletRequestParameterException::class)
    fun missingParam(ex: MissingServletRequestParameterException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Missing required parameter '${ex.parameterName}'", request)

    @ExceptionHandler(MissingServletRequestPartException::class)
    fun missingPart(ex: MissingServletRequestPartException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Missing required multipart part '${ex.requestPartName}'", request)

    @ExceptionHandler(IllegalArgumentException::class)
    fun badRequest(ex: IllegalArgumentException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", ex.message ?: "Request rejected", request)

    @ExceptionHandler(UnauthorizedException::class, AuthenticationException::class)
    fun unauthorized(ex: Exception, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", ex.message ?: "Unauthorized", request)

    @ExceptionHandler(AccessDeniedException::class)
    fun forbidden(ex: AccessDeniedException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.message ?: "Access denied", request)

    @ExceptionHandler(NoSuchElementException::class)
    fun notFound(ex: NoSuchElementException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.message ?: "Not found", request)

    @ExceptionHandler(NoResourceFoundException::class, NoHandlerFoundException::class)
    fun routeNotFound(ex: Exception, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.NOT_FOUND, "NOT_FOUND", "Endpoint not found", request)

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun methodNotAllowed(ex: HttpRequestMethodNotSupportedException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "HTTP method not allowed", request)

    @ExceptionHandler(HttpMediaTypeNotSupportedException::class)
    fun mediaTypeNotSupported(ex: HttpMediaTypeNotSupportedException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "Unsupported media type", request)

    @ExceptionHandler(GoneException::class)
    fun gone(ex: GoneException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.GONE, "TRACKING_LINK_EXPIRED", ex.message ?: "Resource has expired", request)

    @ExceptionHandler(ConflictException::class)
    fun conflict(ex: ConflictException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.CONFLICT, "CONFLICT", ex.message ?: "Request conflicts with current state", request)

    @ExceptionHandler(DataIntegrityViolationException::class)
    fun dataConflict(ex: DataIntegrityViolationException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.CONFLICT, "DATA_CONFLICT", "Request conflicts with existing data", request)

    @ExceptionHandler(MaxUploadSizeExceededException::class)
    fun payloadTooLarge(ex: MaxUploadSizeExceededException, request: HttpServletRequest): ResponseEntity<ApiError> =
        build(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE", "Uploaded file exceeds maximum allowed size", request)

    @ExceptionHandler(RateLimitExceededException::class)
    fun tooManyRequests(ex: RateLimitExceededException, request: HttpServletRequest): ResponseEntity<ApiError> {
        val response = build(
            HttpStatus.TOO_MANY_REQUESTS,
            "RATE_LIMITED",
            ex.message ?: "Too many requests",
            request
        )
        return ResponseEntity.status(response.statusCode)
            .header(HttpHeaders.RETRY_AFTER, ex.retryAfterSeconds.toString())
            .body(response.body)
    }

    @ExceptionHandler(Exception::class)
    fun internalError(ex: Exception, request: HttpServletRequest): ResponseEntity<ApiError> {
        log.error("Unhandled exception on {} {}", request.method, request.requestURI, ex)
        return build(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "INTERNAL_ERROR",
            "An unexpected internal error occurred",
            request
        )
    }

    private fun build(
        status: HttpStatus,
        code: String,
        message: String,
        request: HttpServletRequest,
        fieldErrors: List<FieldValidationError>? = null
    ): ResponseEntity<ApiError> = ResponseEntity.status(status).body(
        ApiError(
            timestamp = Instant.now(),
            status = status.value(),
            error = status.reasonPhrase,
            code = code,
            message = message,
            path = request.requestURI,
            fieldErrors = fieldErrors
        )
    )
}
