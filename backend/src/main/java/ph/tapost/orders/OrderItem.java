package ph.tapost.orders;
import jakarta.persistence.*;
import java.util.UUID;
@Entity @Table(name="order_items")
public class OrderItem {
    @Id private UUID id = UUID.randomUUID();
    @Column(name="order_id", nullable=false) private UUID orderId;
    @Column(name="product_code", nullable=false, length=40) private String productCode;
    @Column(nullable=false) private int quantity;
    @Column(name="unit_price_centavos") private Long unitPriceCentavos;
    protected OrderItem() {}
    public OrderItem(UUID orderId, String productCode, int quantity) {
        this.orderId=orderId; this.productCode=productCode; this.quantity=quantity;
    }
}
