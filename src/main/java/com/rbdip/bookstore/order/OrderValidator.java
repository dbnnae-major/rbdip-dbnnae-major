package com.rbdip.bookstore.order;

import com.rbdip.bookstore.product.Product;
import com.rbdip.bookstore.product.ProductRepository;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class OrderValidator {

    private final ProductRepository products;

    OrderValidator(ProductRepository products) {
        this.products = products;
    }

    List<OrderLine> validate(CreateOrderRequest request) {
        if (request.customerFullName() == null || request.customerFullName().isBlank()) {
            throw new IllegalArgumentException("customerFullName is required");
        }
        if (request.customerAddress() == null || request.customerAddress().isBlank()) {
            throw new IllegalArgumentException("customerAddress is required");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("order must contain at least one item");
        }
        return request.items().stream().map(this::resolve).toList();
    }

    private OrderLine resolve(CreateOrderRequest.Item item) {
        if (item == null || item.productId() == null) {
            throw new IllegalArgumentException("productId is required");
        }
        Product product = products.findById(item.productId())
                .orElseThrow(() -> new IllegalArgumentException("product " + item.productId() + " not found"));
        int quantity = item.quantity() == null ? 1 : item.quantity();
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        return new OrderLine(product, quantity);
    }
}
