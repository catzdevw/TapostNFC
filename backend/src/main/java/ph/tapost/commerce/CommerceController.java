package ph.tapost.commerce;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/api/v1")
public class CommerceController {
    private final OrderOperationsService operations;
    private final OrderClaimService claims;
    private final CommercialInventoryService inventory;
    public CommerceController(OrderOperationsService operations,OrderClaimService claims,
        CommercialInventoryService inventory){
        this.operations=operations;this.claims=claims;this.inventory=inventory;
    }
    @GetMapping("/admin/dashboard")
    public CommerceDtos.Metrics dashboard(Principal p){return operations.metrics(p.getName());}
    @GetMapping("/admin/inventory")
    public List<Map<String,Object>> inventory(Principal p){return operations.inventory(p.getName());}
    @PostMapping("/admin/inventory/commercial-batches")
    public Map<String,Object> batch(Principal p,@Valid @RequestBody CommerceDtos.Batch input){
        return inventory.batch(p.getName(),input);
    }
    @PostMapping("/admin/inventory/commercial-cards")
    public Map<String,Object> card(Principal p,@RequestBody Map<String,UUID> input){
        return inventory.register(p.getName(),Objects.requireNonNull(input.get("batchId")));
    }
    @GetMapping("/admin/orders/{id}")
    public CommerceDtos.OrderDetail detail(Principal p,@PathVariable UUID id){
        return operations.detail(p.getName(),id,true);
    }
    @PostMapping("/admin/orders/{id}/quotation")
    public CommerceDtos.OrderDetail quotation(Principal p,@PathVariable UUID id,
        @Valid @RequestBody CommerceDtos.Quote input){return operations.quote(p.getName(),id,input);}
    @PostMapping("/admin/orders/{id}/approve")
    public CommerceDtos.OrderDetail approve(Principal p,@PathVariable UUID id){
        return operations.approve(p.getName(),id);
    }
    @PostMapping("/admin/orders/{id}/verify-payment")
    public CommerceDtos.OrderDetail verify(Principal p,@PathVariable UUID id,
        @Valid @RequestBody CommerceDtos.Review input){
        return operations.reviewPayment(p.getName(),id,input,true);
    }
    @PostMapping("/admin/orders/{id}/reject-payment")
    public CommerceDtos.OrderDetail reject(Principal p,@PathVariable UUID id,
        @Valid @RequestBody CommerceDtos.Review input){
        return operations.reviewPayment(p.getName(),id,input,false);
    }
    @PostMapping("/admin/orders/{id}/reserve-cards")
    public CommerceDtos.OrderDetail reserve(Principal p,@PathVariable UUID id){
        return operations.reserve(p.getName(),id);
    }
    @PostMapping("/admin/orders/{id}/release-reservations")
    public CommerceDtos.OrderDetail release(Principal p,@PathVariable UUID id){
        return operations.releaseReserved(p.getName(),id);
    }
    @PostMapping("/admin/orders/{id}/qa-blocked")
    public CommerceDtos.OrderDetail blocked(Principal p,@PathVariable UUID id,
        @Valid @RequestBody CommerceDtos.Reason reason){
        return operations.qaBlocked(p.getName(),id,reason);
    }
    @PostMapping("/admin/orders/{id}/ready-to-ship")
    public CommerceDtos.OrderDetail ready(Principal p,@PathVariable UUID id){
        return operations.ready(p.getName(),id);
    }
    @PostMapping("/admin/orders/{id}/ship")
    public CommerceDtos.OrderDetail ship(Principal p,@PathVariable UUID id,
        @Valid @RequestBody CommerceDtos.Shipment input){return operations.ship(p.getName(),id,input);}
    @PostMapping("/admin/orders/{id}/deliver")
    public CommerceDtos.OrderDetail deliver(Principal p,@PathVariable UUID id,
        @Valid @RequestBody CommerceDtos.Reason input){return operations.deliver(p.getName(),id,input);}
    @PostMapping("/admin/orders/{id}/refund")
    public CommerceDtos.OrderDetail refund(Principal p,@PathVariable UUID id,
        @Valid @RequestBody CommerceDtos.Reason input){return operations.refund(p.getName(),id,input);}
    @PostMapping("/admin/orders/{id}/cancel")
    public CommerceDtos.OrderDetail cancel(Principal p,@PathVariable UUID id,
        @Valid @RequestBody CommerceDtos.Reason input){return operations.cancel(p.getName(),id,input);}

    @GetMapping("/me/orders")
    public List<CommerceDtos.CustomerOrder> mine(Principal p){
        return operations.myOrders(p.getName());
    }
    @GetMapping("/me/orders/{id}")
    public CommerceDtos.OrderDetail myDetail(Principal p,@PathVariable UUID id){
        return operations.myDetail(p.getName(),id);
    }
    @GetMapping("/me/orders/payment-config")
    public Map<String,Object> paymentConfig(Principal p){
        return Map.of("methods",operations.methods(p.getName()),
            "instructions",operations.instructions(p.getName()));
    }
    @PostMapping("/me/orders/claim-request")
    public CommerceDtos.Message requestClaim(Principal p,jakarta.servlet.http.HttpServletRequest http,
        @Valid @RequestBody CommerceDtos.ClaimRequest input){
        return claims.request(p.getName(),input.reference(),http.getRemoteAddr());
    }
    @PostMapping("/me/orders/claim")
    public CommerceDtos.Message claim(Principal p,@Valid @RequestBody CommerceDtos.ClaimRedeem input){
        return claims.redeem(p.getName(),input.token());
    }
    @PostMapping(value="/me/orders/{id}/payment",consumes=MediaType.APPLICATION_JSON_VALUE)
    public CommerceDtos.OrderDetail paymentJson(Principal p,@PathVariable UUID id,
        @Valid @RequestBody CommerceDtos.Payment input){
        return operations.submitPayment(p.getName(),id,input,null);
    }
    @PostMapping(value="/me/orders/{id}/payment",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public CommerceDtos.OrderDetail paymentForm(Principal p,@PathVariable UUID id,
        @Valid @RequestPart("payment") CommerceDtos.Payment input,
        @RequestPart(value="proof",required=false) MultipartFile proof){
        return operations.submitPayment(p.getName(),id,input,proof);
    }
    @GetMapping(value="/admin/orders/{id}/payments/{paymentId}/proof",produces=MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> adminProof(Principal p,@PathVariable UUID id,@PathVariable UUID paymentId){
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL,"no-store")
            .contentType(MediaType.IMAGE_PNG).body(operations.paymentProof(p.getName(),id,paymentId,true));
    }
    @GetMapping(value="/me/orders/{id}/payments/{paymentId}/proof",produces=MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> ownerProof(Principal p,@PathVariable UUID id,@PathVariable UUID paymentId){
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL,"no-store")
            .contentType(MediaType.IMAGE_PNG).body(operations.paymentProof(p.getName(),id,paymentId,false));
    }
}
