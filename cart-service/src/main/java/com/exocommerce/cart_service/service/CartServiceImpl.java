package com.exocommerce.cart_service.service;

import com.exocommerce.cart_service.client.ProductServiceClient;
import com.exocommerce.cart_service.dto.CartItemResponse;
import com.exocommerce.cart_service.dto.ProductCartDto;
import com.exocommerce.cart_service.entity.Cart;
import com.exocommerce.cart_service.entity.CartItem;
import com.exocommerce.cart_service.exception.ResourceNotFoundException;
import com.exocommerce.cart_service.exception.ValidationException;
import com.exocommerce.cart_service.repository.CartItemRepository;
import com.exocommerce.cart_service.repository.CartRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductServiceClient productServiceClient;

    @Override
    public void addToCart(Long userId, Long productId, int quantity) {
        if (quantity <= 0) {
            throw new ValidationException("Quantity must be greater than zero");
        }

        ProductCartDto product;
        try {
            product = productServiceClient.getCartDetailsById(productId);
        } catch (Exception ex) {
            throw new ValidationException("Unable to fetch product details");
        }

        Integer stock = product.getStock();

        if (stock == null) {
            throw new ValidationException("Product stock not available");
        }

        if (stock < quantity) {
            throw new ValidationException("Product is not available in the required quantity");
        }

        Cart cart = cartRepository.findByUserId(userId)
                .orElseGet(() ->
                        cartRepository.save(
                                Cart.builder().userId(userId).build()
                        )
                );

        CartItem item = cartItemRepository
                .findByCartIdAndProductId(cart.getId(), productId)
                .orElseGet(() ->
                        CartItem.builder()
                                .cart(cart)
                                .productId(productId)
                                .quantity(0)
                                .build()
                );

        item.setQuantity(item.getQuantity() + quantity);

        // Always refresh snapshot when adding/re-adding to cart
        item.setSnapshotPrice(product.getPrice());
        item.setSnapshotName(product.getName());
        item.setSnapshotImage(product.getImageBase64());

        cartItemRepository.save(item);
    }

    @Override
    public List<CartItemResponse> getMyCart(Long userId) {

        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart not found"));

        return cartItemRepository.findByCartId(cart.getId())
                .stream()
                .map(item -> {

                    // Try to get live price from product-service
                    // Fall back to snapshot if product-service is down
                    String name = item.getSnapshotName();
                    Double price = item.getSnapshotPrice();
                    String image = item.getSnapshotImage();
                    boolean priceChanged = false;

                    try {
                        ProductCartDto liveProduct = productServiceClient.getCartDetailsById(item.getProductId());
                        name = liveProduct.getName();
                        image = liveProduct.getImageBase64();

                        // Check if price changed since item was added
                        if (item.getSnapshotPrice() != null
                                && liveProduct.getPrice() != null
                                && !item.getSnapshotPrice().equals(liveProduct.getPrice())) {
                            priceChanged = true;
                        }

                        // Always display live price when product-service is up
                        price = liveProduct.getPrice();

                    } catch (Exception ex) {
                        log.warn("Product service unavailable for productId: {}. Using snapshot data.", item.getProductId());
                        // snapshot values already set above — just continue
                    }

                    double total = (price != null ? price : 0.0) * item.getQuantity();

                    return CartItemResponse.builder()
                            .productId(item.getProductId())
                            .name(name)
                            .price(price)
                            .imageBase64(image)
                            .quantity(item.getQuantity())
                            .total(total)
                            .priceChanged(priceChanged)
                            .build();
                })
                .toList();
    }

    @Override
    public void removeItem(Long userId, Long productId) {

        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart not found"));

        CartItem item = cartItemRepository
                .findByCartIdAndProductId(cart.getId(), productId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Item not found in cart")
                );

        cartItemRepository.delete(item);
    }

    @Override
    public void updateQuantity(Long userId, Long productId, int quantity) {
        ProductCartDto product;
        try {
            product = productServiceClient.getCartDetailsById(productId);
        } catch (Exception ex) {
            throw new ValidationException("Unable to fetch product details");
        }

        Integer stock = product.getStock();

        if (stock == null) {
            throw new ValidationException("Product stock not available");
        }

        if (stock < quantity) {
            throw new ValidationException("Product is not available in the required quantity");
        }

        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart not found"));

        if (quantity <= 0) {

            CartItem item = cartItemRepository
                    .findByCartIdAndProductId(cart.getId(), productId)
                    .orElseThrow(() ->
                            new ResourceNotFoundException("Item not found in cart")
                    );

            cartItemRepository.delete(item);
            return;
        }

        CartItem item = cartItemRepository
                .findByCartIdAndProductId(cart.getId(), productId)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found"));

        item.setQuantity(quantity);

        // Refresh snapshot price on quantity update too
        item.setSnapshotPrice(product.getPrice());
        item.setSnapshotName(product.getName());
        item.setSnapshotImage(product.getImageBase64());

        cartItemRepository.save(item);
    }
}
