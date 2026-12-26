package com.rbdip.bookstore.order;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
class OrderWriter {

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final CustomerRepository customers;

    OrderWriter(OrderRepository orders, OrderItemRepository items, CustomerRepository customers) {
        this.customers = customers;
        this.orders = orders;
        this.items = items;
    }

    Order save(CreateOrderRequest request, List<OrderLine> lines) {
        String name = request.customerFullName();
        int separator = name.indexOf(' ');
        boolean hasLastName = separator >= 0 && separator < name.length() - 1;
        String first = hasLastName ? name.substring(0, separator) : name;
        String last = hasLastName ? name.substring(separator + 1) : "";
        String address = request.customerAddress();
        String phone = request.customerPhone();
        customers.insertIfAbsent(first, last, address, phone);
        Customer customer = customers.findByFirstNameAndLastNameAndAddressAndPhone(first, last, address, phone);
        Order order = orders.save(new Order(customer, "new"));
        for (OrderLine line : lines) {
            items.save(new OrderItem(order.getId(), line.product(), line.quantity()));
        }
        return order;
    }
}
