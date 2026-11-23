package ph.tapost.accounts;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AccountService service;
    public AuthController(AccountService service) { this.service=service; }

    @GetMapping("/csrf")
    public Map<String,String> csrf(HttpServletRequest request) {
        CsrfToken token=(CsrfToken)request.getAttribute(CsrfToken.class.getName());
        return Map.of("headerName",token.getHeaderName(),"token",token.getToken());
    }
    @PostMapping("/register")
    public ResponseEntity<AuthDtos.Message> register(@Valid @RequestBody AuthDtos.Register body,HttpServletRequest req) {
        service.register(body,req.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
            .body(new AuthDtos.Message("If eligible, check your email for a verification link."));
    }
    @PostMapping("/verification/resend")
    public AuthDtos.Message resend(@Valid @RequestBody AuthDtos.EmailRequest body,HttpServletRequest req) {
        service.resend(body.email(),req.getRemoteAddr());
        return new AuthDtos.Message("If eligible, check your email for instructions.");
    }
    @PostMapping("/verify-email")
    public AuthDtos.Message verify(@Valid @RequestBody AuthDtos.Token body) {
        service.verify(body.token());
        return new AuthDtos.Message("Email verified. You may now sign in.");
    }
    @PostMapping("/password/forgot")
    public AuthDtos.Message forgot(@Valid @RequestBody AuthDtos.EmailRequest body,HttpServletRequest req) {
        service.forgot(body.email(),req.getRemoteAddr());
        return new AuthDtos.Message("If eligible, check your email for instructions.");
    }
    @PostMapping("/password/reset")
    public AuthDtos.Message reset(@Valid @RequestBody AuthDtos.Reset body) {
        service.reset(body);
        return new AuthDtos.Message("Password changed. Please sign in again.");
    }
    @PostMapping("/login")
    public AuthDtos.Account login(@Valid @RequestBody AuthDtos.Login body,HttpServletRequest req,HttpServletResponse res) {
        return service.login(body,req,res);
    }
    @GetMapping("/me")
    public AuthDtos.Account me(Principal principal) {
        return service.current(principal.getName());
    }
    @PostMapping("/logout")
    public AuthDtos.Message logout(HttpServletRequest req) {
        if (req.getSession(false)!=null) req.getSession(false).invalidate();
        SecurityContextHolder.clearContext();
        return new AuthDtos.Message("Signed out.");
    }
}
