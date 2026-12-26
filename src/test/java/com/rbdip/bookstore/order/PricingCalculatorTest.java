package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PricingCalculatorTest {

    private final PricingCalculator calculator = new PricingCalculator();

    @ParameterizedTest
    @CsvSource({
        "10, 10, regular, , 100.00",
        "10, 11, regular, , 104.50",
        "100, 1, vip, , 90.00",
        "100, 1, wholesale, , 85.00",
        "100, 1, regular, SAVE10, 90.00",
        "100, 1, regular, SAVE20PERCENT, 80.00",
        "5, 1, vip, SAVE10, 0.00",
        "-1, 2, regular, , 0.00",
        "5, -1, regular, , 0.00",
        "10, 0, , , 0.00",
        "10.005, 1, , , 10.01",
        "10.004, 1, VIP, unknown, 10.00",
        "1000, 1, regular, , 1000.00",
        "1000.01, 1, regular, , 980.01",
        "1010, 1, regular, SAVE10, 1000.00",
        "100, 12, vip, SAVE10, 995.68",
        "100, 11, wholesale, SAVE20PERCENT, 710.60"
    })
    void appliesDiscountsInOrder(BigDecimal price, int quantity, String type, String coupon, BigDecimal expected) {
        var items = List.of(new PricingCalculator.LineItem(price, quantity));
        assertThat(calculator.calculateOrderTotal(items, type, coupon)).isEqualTo(expected);
    }

    @Test
    void appliesVolumeDiscountPerLineAndRoundsOnlyTheFinalSum() {
        var items = List.of(
                new PricingCalculator.LineItem(new BigDecimal("1.01"), 11),
                new PricingCalculator.LineItem(new BigDecimal("0.004"), 1));
        assertThat(calculator.calculateOrderTotal(items, null, null)).isEqualTo(new BigDecimal("10.56"));
    }

    @Test
    void combinesLinesBeforeCheckingTheLargeOrderThreshold() {
        var items = List.of(
                new PricingCalculator.LineItem(new BigDecimal("600.00"), 1),
                new PricingCalculator.LineItem(new BigDecimal("401.00"), 1));
        assertThat(calculator.calculateOrderTotal(items, null, null)).isEqualTo(new BigDecimal("980.98"));
    }

    @Test
    void emptyOrderWithFixedCouponCostsZero() {
        assertThat(calculator.calculateOrderTotal(List.of(), null, "SAVE10")).isEqualTo(new BigDecimal("0.00"));
    }
}
