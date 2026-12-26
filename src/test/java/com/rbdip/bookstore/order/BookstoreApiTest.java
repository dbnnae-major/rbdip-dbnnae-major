package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

class BookstoreApiTest extends AbstractIntegrationTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void listsWholeOrdersWithRepeatedProductsInOneQuery() {
        long first = product("Clean Architecture");
        long second = product("Refactoring");
        var lines = List.of(new CreateOrderRequest.Item(first, 2),
                new CreateOrderRequest.Item(second, null), new CreateOrderRequest.Item(first, 1));
        for (String name : List.of("Prince", "Mary  Jane Watson", "Prince")) {
            var order = new CreateOrderRequest(name, "A", null, "vip", "SAVE10", lines);
            assertThat(restTemplate.postForEntity("/orders", order, JsonNode.class).getStatusCode())
                    .isEqualTo(HttpStatus.CREATED);
        }

        var stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        var result = restTemplate.getForEntity("/orders", JsonNode.class);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(stats.getPrepareStatementCount()).isOne();
        assertThat(result.getBody().findValuesAsText("customerFullName"))
                .containsExactlyInAnyOrder("Prince", "Mary  Jane Watson", "Prince");
        assertThat(result.getBody()).allSatisfy(order -> {
            assertThat(order.path("items").findValuesAsText("productName"))
                    .containsExactly("Clean Architecture", "Refactoring", "Clean Architecture");
            assertThat(order.path("items").findValuesAsText("quantity")).containsExactly("2", "1", "1");
        });
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM customers", Integer.class)).isEqualTo(2);
    }

    @Test
    void invalidSecondLineRejectsTheWholeOrder() {
        long id = product("Transactions");
        var lines = List.of(new CreateOrderRequest.Item(id, 1), new CreateOrderRequest.Item(id, 0));
        var order = new CreateOrderRequest("Ada", "B", null, null, null, lines);
        var result = restTemplate.postForEntity("/orders", order, JsonNode.class);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(result.getBody().path("error").asText()).isEqualTo("quantity must be positive");
        assertThat(restTemplate.getForObject("/orders", JsonNode.class).size()).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM customers", Integer.class)).isZero();
    }

    @Test
    void anonymousReviewIsVisibleOnlyForItsProductEvenWithoutOrders() {
        long book = product("Testing");
        long other = product("Design");
        String url = "/products/" + book + "/reviews";
        var result = restTemplate.postForEntity(url, Map.of("rating", 5), JsonNode.class);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode reviews = restTemplate.getForObject(url, JsonNode.class);
        assertThat(reviews.size()).isOne();
        assertThat(reviews.at("/0/authorName").asText()).isEqualTo("anonymous");
        assertThat(reviews.at("/0/comment").asText()).isEmpty();
        assertThat(reviews.at("/0/rating").asInt()).isEqualTo(5);
        assertThat(restTemplate.getForObject("/products/" + other + "/reviews", JsonNode.class).size()).isZero();
    }

    private long product(String name) {
        var response = restTemplate.postForEntity("/products", Map.of("name", name, "price", 25), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody().required("id").asLong();
    }
}
