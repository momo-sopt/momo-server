package com.momo.server.global.exception;

import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import com.momo.server.global.code.ErrorCode;
import com.momo.server.global.code.GlobalErrorCode;
import com.momo.server.global.dto.CommonResponse;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // 내가 만든 예외를 직접 처리
    // 페이지 읎다, 카테고리 이상하다 등
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<CommonResponse<?>> handleCustomException(BusinessException e) {
        ErrorCode errorCode = e.getErrorCode();

        return ResponseEntity
                .status(errorCode.getStatus())
                .body(CommonResponse.error(errorCode));
    }

    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class,
            TransientDataAccessResourceException.class, QueryTimeoutException.class})
    public ResponseEntity<CommonResponse<Void>> handleServiceUnavailable(Exception e) {
        log.error("Database unavailable: {}", failureTrace(e));
        return ResponseEntity.status(GlobalErrorCode.SERVICE_UNAVAILABLE.getStatus())
                .body(CommonResponse.error(GlobalErrorCode.SERVICE_UNAVAILABLE));
    }

    @ExceptionHandler(JpaSystemException.class)
    public ResponseEntity<CommonResponse<?>> handleJpaSystemException(JpaSystemException e) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = e; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (cause instanceof SQLException sql
                    && ("57P01".equals(sql.getSQLState()) || "57P02".equals(sql.getSQLState()) || "57P03".equals(sql.getSQLState()))) {
                return ResponseEntity.status(GlobalErrorCode.SERVICE_UNAVAILABLE.getStatus())
                        .body(logUnavailable(e));
            }
        }
        return handleException(e);
    }

    private CommonResponse<Void> logUnavailable(Exception e) {
        log.error("Database unavailable: {}", failureTrace(e));
        return CommonResponse.error(GlobalErrorCode.SERVICE_UNAVAILABLE);
    }
    // 500 예외에도 SQL이나 개인정보가 포함될 수 있어 원인 체인 전체에서 메시지를 제외한다.
    private static String failureTrace(Throwable failure) {
        StringBuilder trace = new StringBuilder();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (cause != failure) {
                trace.append("\nCaused by: ");
            }
            trace.append(cause.getClass().getName());
            String sqlState = cause instanceof SQLException sql ? sql.getSQLState() : null;
            if (sqlState != null && sqlState.matches("[A-Z0-9]{5}")) {
                trace.append(" SQLState=").append(sqlState);
            }
            for (StackTraceElement frame : cause.getStackTrace()) {
                trace.append("\n\tat ").append(frame);
            }
        }
        return trace.toString();
    }

    // 다른 구체적인 예외 처리기와 일치하지 않는 예상치 못한 예외 처리
    //최종적으로 HTTP 500 응답을 반환
    @ExceptionHandler(Exception.class)
    public ResponseEntity<CommonResponse<?>> handleException(Exception e) {
        log.error("Unhandled exception: {}", failureTrace(e));
        return ResponseEntity
                .status(GlobalErrorCode.INTERNAL_SERVER_ERROR.getStatus())
                .body(CommonResponse.error(e));
    }

    // 쿼리 파라미터나 객체 바인딩 과정에서 검증에 실패한 경우
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Object> handleBindException(BindException exception) {

        return handleValidationException(exception);
    }

    // @Valid 검증이 실패했을 때 처리
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        return handleValidationException(exception);
    }

    // 검증 예외에서 첫 번째 필드 오류 메시지를 꺼내 400 응답 생성
    private ResponseEntity<Object> handleValidationException(BindException exception) {
        HttpStatus status = HttpStatus.BAD_REQUEST;

        String message = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(FieldError::getDefaultMessage)
                .findFirst()
                .orElse("올바르지 않은 입력값입니다.");

        return ResponseEntity
                .status(status)
                .body(CommonResponse.validationError(message));
    }
}
