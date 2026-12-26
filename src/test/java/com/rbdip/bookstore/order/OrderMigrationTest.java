package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.JsonNode;
import com.rbdip.bookstore.BookstoreApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

class OrderMigrationTest {

    private static final String BUYER = "Ada van Rossum";
    private static final int CLIENTS = 4;
    private static final int REQUESTS_PER_CLIENT = 5;
    private final TestRestTemplate http = new TestRestTemplate();

    @Test
    @Timeout(120)
    void servesOrdersWhileNamesAreBackfilled() throws Exception {
        try (var postgres = new PostgreSQLContainer<>("postgres:16-alpine")) {
            postgres.start();
            var source = new DriverManagerDataSource(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
            var jdbc = new JdbcTemplate(source);
            seedLegacyOrders(source, jdbc);
            try (var app = new SpringApplicationBuilder(BookstoreApplication.class).run(
                    "--server.port=0", "--spring.flyway.target=3",
                    "--spring.datasource.url=" + postgres.getJdbcUrl(),
                    "--spring.datasource.username=" + postgres.getUsername(),
                    "--spring.datasource.password=" + postgres.getPassword())) {
                int port = ((ServletWebServerApplicationContext) app).getWebServer().getPort();
                String url = "http://localhost:" + port + "/orders";
                jdbc.update("UPDATE customers SET full_name = full_name WHERE full_name = ?", BUYER);
                exerciseDuringBackfill(source, jdbc, url);
                checkCompatibility(jdbc);
                migrate(source, "5");
                roundTrip(url);
            }
        }
    }

    private void seedLegacyOrders(DataSource source, JdbcTemplate jdbc) {
        migrate(source, "1");
        jdbc.update("INSERT INTO products (name, price) VALUES ('Book', 25), ('Twin', 7), ('Twin', 7)");
        jdbc.update("INSERT INTO orders (customer_full_name) VALUES (?), (?)", BUYER, BUYER);
        jdbc.update("""
                INSERT INTO order_items (order_id, product_name, product_price)
                VALUES (1, 'Book', 25), (1, 'Twin', 7), (2, 'Book', 17), (2, 'Missing', 9)
                """);
        migrate(source, "2");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers", Integer.class)).isOne();
        assertThat(jdbc.queryForList("""
                SELECT p.name || ':' || p.price FROM order_items i JOIN products p ON p.id = i.product_id
                ORDER BY i.id
                """, String.class)).containsExactly("Book:25.00", "Twin:7.00", "Book:17.00", "Missing:9.00");
        assertThat(jdbc.queryForObject("SELECT product_id FROM order_items WHERE id = 1", Long.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT product_id FROM order_items WHERE id = 2", Long.class)).isGreaterThan(3);
        jdbc.update("INSERT INTO customers (full_name) SELECT 'Legacy ' || n FROM generate_series(1, 1000) n");
    }

    private void exerciseDuringBackfill(DataSource source, JdbcTemplate jdbc, String url) throws Exception {
        try (var pool = Executors.newFixedThreadPool(CLIENTS + 1);
             var blocker = source.getConnection()) {
            blocker.setAutoCommit(false);
            // Hold one historical row so the backfill stays active until HTTP traffic completes.
            try (var statement = blocker.createStatement()) {
                statement.executeQuery("SELECT id FROM customers WHERE full_name = 'Legacy 1' FOR UPDATE").close();
            }
            Future<?> migration = pool.submit(() -> migrate(source, "4"));
            await().atMost(Duration.ofSeconds(15)).until(() -> jdbc.queryForObject("""
                    SELECT EXISTS (SELECT FROM pg_stat_activity WHERE wait_event_type = 'Lock'
                    AND query LIKE '%UPDATE customers SET full_name%')
                    """, Boolean.class));
            List<Future<?>> requests = new ArrayList<>();
            for (int i = 0; i < CLIENTS; i++) {
                requests.add(pool.submit(() -> {
                    for (int j = 0; j < REQUESTS_PER_CLIENT; j++) {
                        roundTrip(url);
                    }
                }));
            }
            for (Future<?> request : requests) {
                request.get();
            }
            assertThat(migration.isDone()).isFalse();
            blocker.commit();
            migration.get();
        }
    }

    private void roundTrip(String url) {
        var request = new CreateOrderRequest("Grace Hopper", "Main St", null, null, null,
                List.of(new CreateOrderRequest.Item(1L, null)));
        var created = http.postForEntity(url, request, JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long id = created.getBody().required("id").asLong();
        var orders = http.getForEntity(url, JsonNode.class);
        assertThat(orders.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(orders.getBody()).anySatisfy(order -> {
            assertThat(order.path("id").asLong()).isEqualTo(id);
            assertThat(order.path("customerFullName").asText()).isEqualTo("Grace Hopper");
            assertThat(order.at("/items/0/productName").asText()).isEqualTo("Book");
            assertThat(order.at("/items/0/quantity").asInt()).isOne();
        });
        assertThat(orders.getBody().findValuesAsText("customerFullName")).contains(BUYER);
    }

    private void checkCompatibility(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders", Integer.class))
                .isEqualTo(2 + CLIENTS * REQUESTS_PER_CLIENT);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers WHERE full_name = 'Grace Hopper'",
                Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT last_name FROM customers WHERE full_name = ?", String.class, BUYER))
                .isEqualTo("van Rossum");
        jdbc.update("INSERT INTO customers (full_name) VALUES ('Cher')");
        assertThat(jdbc.queryForObject("SELECT last_name FROM customers WHERE first_name = 'Cher'", String.class))
                .isEmpty();
        jdbc.update("UPDATE customers SET last_name = 'Smith' WHERE first_name = 'Cher'");
        assertThat(jdbc.queryForObject("SELECT full_name FROM customers WHERE first_name = 'Cher'", String.class))
                .isEqualTo("Cher Smith");
    }

    private static void migrate(DataSource source, String target) {
        Flyway.configure().dataSource(source).target(target).load().migrate();
    }
}
