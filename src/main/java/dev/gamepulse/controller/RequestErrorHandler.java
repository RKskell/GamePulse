package dev.gamepulse.controller;

import dev.gamepulse.service.GameNotFoundException;
import dev.gamepulse.service.EventCalendarService;
import dev.gamepulse.service.EventEditor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@ControllerAdvice
public class RequestErrorHandler {
    private static final Logger log = LoggerFactory.getLogger(RequestErrorHandler.class);

    @ExceptionHandler({DataAccessResourceFailureException.class, QueryTimeoutException.class,
            CannotCreateTransactionException.class})
    public Object unavailable(Exception exception, HttpServletRequest request) {
        log.warn("Database unavailable ({})", exception.getClass().getSimpleName());
        return error(request, HttpStatus.SERVICE_UNAVAILABLE, "데이터베이스를 사용할 수 없습니다. 잠시 후 다시 시도해 주세요.");
    }

    @ExceptionHandler(EventEditor.Missing.class)
    public Object eventMissing(HttpServletRequest request) {
        return error(request, HttpStatus.NOT_FOUND, "등록된 일정을 찾을 수 없습니다.");
    }

    @ExceptionHandler(EventEditor.Conflict.class)
    public Object eventConflict(HttpServletRequest request) {
        return error(request, HttpStatus.CONFLICT, "일정이 이미 변경됐습니다. 캘린더에서 최신 일정을 다시 열어 주세요.");
    }

    @ExceptionHandler(EventCalendarService.InvalidDate.class)
    public Object invalidDate(HttpServletRequest request) {
        return error(request, HttpStatus.BAD_REQUEST, "달력의 연월(YYYY-MM)과 날짜를 확인해 주세요.");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public Object notFound(HttpServletRequest request) {
        return error(request, HttpStatus.NOT_FOUND, "요청한 경로를 찾을 수 없습니다.");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Object wrongMethod(HttpRequestMethodNotSupportedException exception, HttpServletRequest request,
                              HttpServletResponse response) {
        if (exception.getSupportedMethods() != null) {
            response.setHeader(HttpHeaders.ALLOW, String.join(", ", exception.getSupportedMethods()));
        }
        return error(request, HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다.");
    }

    @ExceptionHandler({HandlerMethodValidationException.class, MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            GameNotFoundException.class})
    public Object handle(Exception exception, HttpServletRequest request) {
        boolean missing = exception instanceof GameNotFoundException;
        HttpStatus status = missing ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        String message = missing ? exception.getMessage() : "검색어, 게임 번호, 페이지 범위와 필터 조건을 확인해 주세요.";
        return error(request, status, message);
    }

    private Object error(HttpServletRequest request, HttpStatus status, String message) {
        if (request.getServletPath().startsWith("/api/") || request.getRequestURI().startsWith("/api/")) {
            return ResponseEntity.status(status).body(new ErrorBody(status.value(), message));
        }
        var view = new ModelAndView("error");
        view.setStatus(status);
        view.addObject("status", status.value());
        view.addObject("reason", message);
        return view;
    }

    public record ErrorBody(int status, String message) {}
}
