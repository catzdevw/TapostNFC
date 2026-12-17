package ph.tapost.cards;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class CardResolverController {
    private final CardService cards;
    public CardResolverController(CardService cards){this.cards=cards;}
    @GetMapping(value="/t/{token}")
    public ResponseEntity<?> resolve(@PathVariable String token){
        String target=cards.resolve(token);
        if(target!=null)
            return ResponseEntity.status(HttpStatus.FOUND).location(java.net.URI.create(target))
                .header(HttpHeaders.CACHE_CONTROL,"no-store, no-cache, max-age=0")
                .header("X-Robots-Tag","noindex").build();
        String html="<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"+
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"+
            "<meta name=\"robots\" content=\"noindex\"><title>Card unavailable — StraightUp</title></head>"+
            "<body style=\"font-family:system-ui,sans-serif;margin:12vh auto;padding:24px;max-width:480px;text-align:center\">"+
            "<h1>This card is unavailable</h1><p>This StraightUp card cannot be opened right now. "+
            "Contact the card owner or StraightUp support.</p><a href=\"/\">StraightUp home</a></body></html>";
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .header(HttpHeaders.CACHE_CONTROL,"no-store, no-cache, max-age=0")
            .header("X-Robots-Tag","noindex").contentType(MediaType.TEXT_HTML).body(html);
    }
}
