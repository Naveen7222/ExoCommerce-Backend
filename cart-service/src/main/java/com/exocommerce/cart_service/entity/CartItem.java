package com.exocommerce.cart_service.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(
        name = "cart_item",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = {"cart_id", "product_id"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CartItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cart_id", nullable = false)
    private Cart cart;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false)
    private int quantity;

    // Snapshot fields — saved when item is first added to cart
    // Used as fallback when product-service is down
    @Column(name = "snapshot_price")
    private Double snapshotPrice;

    @Column(name = "snapshot_name")
    private String snapshotName;

    @Column(name = "snapshot_image", columnDefinition = "LONGTEXT")
    private String snapshotImage;
}
