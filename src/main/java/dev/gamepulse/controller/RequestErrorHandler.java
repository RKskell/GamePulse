package dev.gamepulse.controller;

import dev.gamepulse.service.GameNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;

@ControllerAdvice
public class RequestErrorHandler {
    @ExceptionHandler({HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, GameNotFoundException.class})
    public Object handle(Exception exception, HttpServletRequest request) {
        boolean missing = exception instanceof GameNotFoundException;
        HttpStatus status = missing ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        String message = missing ? exception.getMessage() : "검색어 길이, 게임 번호와 페이지 범위를 확인해 주세요.";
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
