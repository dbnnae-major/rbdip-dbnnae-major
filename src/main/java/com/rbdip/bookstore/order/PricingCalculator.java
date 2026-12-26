package com.rbdip.bookstore.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PricingCalculator {

    private static final int BULK_THRESHOLD = 10;
    private static final BigDecimal BULK_FACTOR = new BigDecimal("0.95");
    private static final BigDecimal VIP_FACTOR = new BigDecimal("0.9");
    private static final BigDecimal WHOLESALE_FACTOR = new BigDecimal("0.85");
    private static final BigDecimal COUPON_FACTOR = new BigDecimal("0.8");
    private static final BigDecimal LARGE_ORDER = new BigDecimal("1000");
    private static final BigDecimal LARGE_ORDER_FACTOR = new BigDecimal("0.98");

    public record LineItem(BigDecimal price, int quantity) {
    }

    public BigDecimal calculateOrderTotal(List<LineItem> items, String customerType, String couponCode) {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (LineItem item : items) {
            BigDecimal amount = item.price().multiply(BigDecimal.valueOf(item.quantity()));
            subtotal = subtotal.add(item.quantity() > BULK_THRESHOLD ? amount.multiply(BULK_FACTOR) : amount);
        }
        BigDecimal discounted = subtotal.multiply(customerFactor(customerType));
        BigDecimal total = applyCoupon(discounted, couponCode).max(BigDecimal.ZERO);
        if (total.compareTo(LARGE_ORDER) > 0) {
            total = total.multiply(LARGE_ORDER_FACTOR);
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal customerFactor(String type) {
        return switch (type == null ? "regular" : type) {
            case "vip" -> VIP_FACTOR;
            case "wholesale" -> WHOLESALE_FACTOR;
            default -> BigDecimal.ONE;
        };
    }

    private BigDecimal applyCoupon(BigDecimal total, String code) {
        return switch (code == null ? "" : code) {
            case "SAVE10" -> total.subtract(BigDecimal.TEN);
            case "SAVE20PERCENT" -> total.multiply(COUPON_FACTOR);
            default -> total;
        };
    }
}
