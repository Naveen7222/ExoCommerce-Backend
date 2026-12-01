package com.exocommerce.cart_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartItemResponse {

    private Long productId;

    // product details (live from product-service, or snapshot fallback)
    private String name;
    private Double price;
    private String imageBase64;

    // cart details
    private int quantity;

    // derived field
    private Double total;

    // true if live price differs from the price when item was added
    private boolean priceChanged;
}
