package ph.tapost.cards;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CardController {
    private final CardService cards;
    private final CardQrService qr;
    public CardController(CardService cards,CardQrService qr){this.cards=cards;this.qr=qr;}
    @PostMapping("/admin/cards/batches")
    public ResponseEntity<CardDtos.Batch> batch(Principal principal,@Valid @RequestBody CardDtos.BatchCreate body){
        return ResponseEntity.status(HttpStatus.CREATED).body(cards.createBatch(principal.getName(),body));
    }
    @GetMapping("/admin/cards/batches")
    public List<CardDtos.Batch> batches(Principal principal){return cards.batches(principal.getName());}
    @PostMapping("/admin/cards")
    public ResponseEntity<CardDtos.Card> register(Principal principal,@Valid @RequestBody CardDtos.Register input){
        return ResponseEntity.status(HttpStatus.CREATED).body(cards.register(principal.getName(),input));
    }
    @GetMapping("/admin/cards")
    public Page<CardDtos.Card> list(Principal principal,@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size){return cards.adminCards(principal.getName(),page,size);}
    @GetMapping("/admin/cards/{id}")
    public CardDtos.CardDetail detail(Principal principal,@PathVariable UUID id){
        return cards.detail(principal.getName(),id);
    }
    @GetMapping(value="/admin/cards/{id}/qr",produces=MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> adminQr(Principal principal,@PathVariable UUID id){
        return png(cards.qrAdmin(principal.getName(),id,qr));
    }
    private ResponseEntity<byte[]> png(byte[] data){
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
            .header(HttpHeaders.CACHE_CONTROL,"private, no-store")
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"tapost-card-qr.png\"").body(data);
    }
    @PostMapping("/admin/cards/{id}/provisioning")
    public CardDtos.Card provision(Principal principal,@PathVariable UUID id,
        @Valid @RequestBody CardDtos.Provision input){
        return cards.provision(principal.getName(),id,input);
    }
    @PostMapping("/admin/cards/{id}/qa")
    public CardDtos.Card qa(Principal principal,@PathVariable UUID id,@Valid @RequestBody CardDtos.Qa input){
        return cards.qa(principal.getName(),id,input);
    }
    @PostMapping("/admin/cards/{id}/issue-activation")
    public CardDtos.Message issue(Principal principal,@PathVariable UUID id,@Valid @RequestBody CardDtos.Invite input){
        return cards.invite(principal.getName(),id,input);
    }
    @PostMapping("/admin/cards/{id}/revoke-activation")
    public CardDtos.Message revoke(Principal principal,@PathVariable UUID id){
        return cards.revoke(principal.getName(),id);
    }
    @PostMapping("/admin/cards/{id}/disable")
    public CardDtos.Card disable(Principal principal,@PathVariable UUID id,@Valid @RequestBody CardDtos.Disable input){
        return cards.disableAdmin(principal.getName(),id,input.status());
    }
    @PostMapping("/activations/preview")
    public CardDtos.InvitationPreview preview(Principal principal,HttpServletRequest req,
        @Valid @RequestBody CardDtos.Activate input){
        return cards.preview(principal.getName(),input.token(),req.getRemoteAddr());
    }
    @PostMapping("/activations/redeem")
    public CardDtos.Card redeem(Principal principal,HttpServletRequest req,
        @Valid @RequestBody CardDtos.Activate input){
        return cards.redeem(principal.getName(),input.token(),req.getRemoteAddr());
    }
    @GetMapping("/me/cards")
    public List<CardDtos.Card> mine(Principal principal){return cards.myCards(principal.getName());}
    @GetMapping(value="/me/cards/{id}/qr",produces=MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> myQr(Principal principal,@PathVariable UUID id){
        return png(cards.qrMine(principal.getName(),id,qr));
    }
    @PostMapping("/me/cards/{id}/disable")
    public CardDtos.Card myDisable(Principal principal,@PathVariable UUID id,
        @Valid @RequestBody CardDtos.Disable input){
        return cards.disableOwner(principal.getName(),id,input.status());
    }
}
