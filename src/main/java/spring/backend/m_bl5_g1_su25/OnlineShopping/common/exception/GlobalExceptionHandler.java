package spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception;

import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.ui.Model;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;
import java.util.Map;

@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AuthenticationException.class)
    public void handleAuthenticationException(AuthenticationException ex) {
        throw ex;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public Object handleAccessDenied(AccessDeniedException ex, HttpServletRequest request, Model model) {
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(errorBody(HttpStatus.FORBIDDEN, ex.getMessage(), request));
        }
        model.addAttribute("status", 403);
        model.addAttribute("errorMessage", ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : "Bạn không có quyền truy cập vào trang hoặc tài nguyên này.");
        return new ModelAndView("error/403", model.asMap(), HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler({ResourceNotFoundException.class, EntityNotFoundException.class, NoResourceFoundException.class})
    public Object handleNotFound(Exception ex, HttpServletRequest request, Model model) {
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(errorBody(HttpStatus.NOT_FOUND, ex.getMessage(), request));
        }
        model.addAttribute("status", 404);
        model.addAttribute("errorMessage", ex.getMessage());
        return new ModelAndView("error/404", model.asMap(), HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler({BusinessException.class, IllegalArgumentException.class})
    public Object handleBusinessException(RuntimeException ex, HttpServletRequest request, Model model) {
        log.warn("Business validation error at {}: {}", request.getRequestURI(), ex.getMessage());
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorBody(HttpStatus.BAD_REQUEST, ex.getMessage(), request));
        }
        model.addAttribute("status", 400);
        model.addAttribute("errorMessage", ex.getMessage());
        return new org.springframework.web.servlet.ModelAndView("error/500", model.asMap(), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Object handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex, HttpServletRequest request, Model model) {
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                    .body(errorBody(HttpStatus.METHOD_NOT_ALLOWED, ex.getMessage(), request));
        }
        model.addAttribute("status", 405);
        model.addAttribute("errorMessage", "Phương thức HTTP không được hỗ trợ cho đường dẫn này.");
        return new ModelAndView("error/403", model.asMap(), HttpStatus.METHOD_NOT_ALLOWED);
    }

    @ExceptionHandler(Exception.class)
    public Object handleGenericException(Exception ex, HttpServletRequest request, Model model) {
        log.error("Unhandled error at {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(errorBody(HttpStatus.INTERNAL_SERVER_ERROR, "Đã xảy ra lỗi hệ thống. Vui lòng thử lại sau.", request));
        }
        model.addAttribute("status", 500);
        model.addAttribute("errorMessage", "Đã xảy ra lỗi hệ thống. Vui lòng thử lại sau.");
        return new org.springframework.web.servlet.ModelAndView("error/500", model.asMap(), HttpStatus.INTERNAL_SERVER_ERROR);
    }

    protected boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String accept = request.getHeader("Accept");
        return (uri != null && (uri.startsWith("/api/") || uri.startsWith("/product/api/")))
                || (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE) && !accept.contains(MediaType.TEXT_HTML_VALUE));
    }

    protected Map<String, Object> errorBody(HttpStatus status, String message, HttpServletRequest request) {
        return Map.of(
                "timestamp", LocalDateTime.now().toString(),
                "status", status.value(),
                "error", status.getReasonPhrase(),
                "message", message != null ? message : "",
                "path", request.getRequestURI() != null ? request.getRequestURI() : ""
        );
    }
}
