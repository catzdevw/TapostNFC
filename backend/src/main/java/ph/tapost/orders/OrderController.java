package ph.tapost.orders;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/api/v1/orders")
public class OrderController {
    private final OrderService orders;
    public OrderController(OrderService orders) { this.orders=orders; }
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<OrderService.Receipt> submitJson(
        @Valid @RequestBody OrderRequest body,
        @RequestHeader("Idempotency-Key") String key,HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(orders.submit(body,key,request.getRemoteAddr(),null));
    }
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<OrderService.Receipt> submitMultipart(
        @Valid @RequestPart("order") OrderRequest body,
        @RequestPart(value="artwork",required=false) MultipartFile artwork,
        @RequestHeader("Idempotency-Key") String key,HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(orders.submit(body,key,request.getRemoteAddr(),artwork));
    }
}
