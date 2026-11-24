package ph.tapost.common.web;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** A bounded, non-PII correlation identifier; never logs query strings or credentials. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestCorrelationFilter extends OncePerRequestFilter {
    private static final Pattern SAFE=Pattern.compile("[A-Za-z0-9_-]{8,64}");
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,
        FilterChain chain)throws ServletException,IOException{
        String received=request.getHeader("X-Request-ID");
        String id=received!=null && SAFE.matcher(received).matches()?received:UUID.randomUUID().toString();
        response.setHeader("X-Request-ID",id);
        request.setAttribute("tapostRequestId",id);
        MDC.put("requestId",id);
        try{chain.doFilter(request,response);}
        finally{MDC.remove("requestId");}
    }
}
