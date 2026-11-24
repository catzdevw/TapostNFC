package ph.tapost.common.web;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.DataIntegrityViolationException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private Map<String,Object> body(String code, String message, HttpServletRequest request) {
        Map<String,Object> map = new LinkedHashMap<>();
        map.put("code",code); map.put("message",message);
        map.put("fieldErrors", Map.of());
        Object tracked=request.getAttribute("tapostRequestId");
        map.put("requestId",tracked instanceof String ? tracked : request.getRequestId());
        return map;
    }
    @ExceptionHandler(ApiFailure.class)
    ResponseEntity<Map<String,Object>> failure(ApiFailure ex, HttpServletRequest req) {
        return ResponseEntity.status(ex.status()).body(body(ex.code(),ex.getMessage(),req));
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String,Object>> invalid(MethodArgumentNotValidException ex,HttpServletRequest req) {
        Map<String,Object> details=body("VALIDATION_ERROR","Please review your information.",req);
        details.put("fieldErrors",ex.getBindingResult().getFieldErrors().stream()
            .collect(Collectors.toMap(e->e.getField(),e->"Invalid value",(a,b)->a)));
        return ResponseEntity.badRequest().body(details);
    }
    @ExceptionHandler({HttpMessageNotReadableException.class, IllegalArgumentException.class})
    ResponseEntity<Map<String,Object>> malformed(Exception ex,HttpServletRequest req) {
        return ResponseEntity.badRequest().body(body("INVALID_REQUEST","Please review your information.",req));
    }
    @ExceptionHandler({org.springframework.orm.ObjectOptimisticLockingFailureException.class,
        jakarta.persistence.OptimisticLockException.class})
    ResponseEntity<Map<String,Object>> stale(Exception ex,HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(body("STALE_PROFILE","This record changed. Reload and try again.",req));
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String,Object>> conflict(DataIntegrityViolationException ex,HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(body("CONFLICT","The request conflicts with an existing record.",req));
    }
}
