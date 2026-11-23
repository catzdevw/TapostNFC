package ph.tapost.orders;

import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import ph.tapost.media.PrivateAssetRepository;
import ph.tapost.media.PrivateArtworkStorage;
import ph.tapost.common.web.ApiFailure;

@RestController @RequestMapping("/api/v1/admin/orders")
public class AdminOrdersController {
    private final OrderService orders;
    private final PrivateAssetRepository assets;
    private final ObjectProvider<PrivateArtworkStorage> storage;
    public AdminOrdersController(OrderService orders,PrivateAssetRepository assets,ObjectProvider<PrivateArtworkStorage> storage) {
        this.orders=orders;this.assets=assets;this.storage=storage;
    }
    @GetMapping public Page<OrderService.AdminRow> list(
        @RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size) {
        return orders.list(page,size);
    }
    @GetMapping("/{orderId}/artwork")
    public ResponseEntity<byte[]> artwork(@PathVariable UUID orderId) {
        var record=assets.findByOrderId(orderId).orElseThrow(() ->
            new ApiFailure(HttpStatus.NOT_FOUND,"NOT_FOUND","Artwork not found."));
        PrivateArtworkStorage store=storage.getIfAvailable();
        if (store==null) throw new ApiFailure(HttpStatus.SERVICE_UNAVAILABLE,"ARTWORK_UNAVAILABLE","Artwork storage unavailable.");
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
            .header(HttpHeaders.CACHE_CONTROL,"no-store")
            .body(store.read(record));
    }
}
