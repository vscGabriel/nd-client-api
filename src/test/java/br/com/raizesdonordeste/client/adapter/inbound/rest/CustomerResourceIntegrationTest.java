package br.com.raizesdonordeste.client.adapter.inbound.rest;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import java.time.Duration;
import java.util.UUID;
import br.com.raizesdonordeste.client.support.KeycloakTestResource;
import br.com.raizesdonordeste.client.support.PostgresTestResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.vertx.mutiny.pgclient.PgPool;
import io.vertx.mutiny.sqlclient.Tuple;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(PostgresTestResource.class)
@QuarkusTestResource(KeycloakTestResource.class)
class CustomerResourceIntegrationTest {
    @Inject PgPool db;
    @ConfigProperty(name = "client.test.keycloak-url") String keycloak;

    @Test
    void createsCustomerAndIdentityThenUpdatesAndDeactivates() {
        String create = """
                {"fullName":"Maria da Silva","documentNumber":"12345678909",
                 "mobileNumber":"+5581999999999","email":"maria@example.test","password":"Client-test-2026"}
                """;
        var response = given().contentType(ContentType.JSON).header("X-Actor-Id", "test")
                .body(create).post("/v1/customers");
        assertThat(response.statusCode()).isEqualTo(201);
        UUID code = UUID.fromString(response.jsonPath().getString("clientCode"));
        assertThat(response.jsonPath().getString("documentNumber")).isEqualTo("12345678909");
        var inserted = db.preparedQuery("SELECT document_number, mobile_number, created_user, active, identity_subject FROM customer WHERE client_code=$1")
                .execute(Tuple.of(code)).await().atMost(Duration.ofSeconds(5)).iterator().next();
        assertThat(inserted.getUUID("identity_subject")).isNotNull();
        assertThat(inserted.getString("created_user")).isEqualTo("test");
        assertThat(inserted.getBoolean("active")).isTrue();
        String customer = token("12345678909", "Client-test-2026");
        assertThat(customer).isNotBlank();
        // The JWT subject must match the identity stored with the customer.
        var claims = new String(java.util.Base64.getUrlDecoder().decode(customer.split("\\.")[1]), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(claims).contains(inserted.getUUID("identity_subject").toString()).contains("CLIENTE");
        var denied = given().auth().oauth2(customer).contentType(ContentType.JSON)
                .body("{\"fullName\":\"Maria Atualizada\",\"mobileNumber\":\"+5581777777777\",\"role\":\"OPERADOR\"}")
                .put("/v1/customers/" + code);
        assertThat(denied.statusCode()).isEqualTo(403);
        var partial = db.preparedQuery("SELECT full_name, mobile_number FROM customer WHERE client_code=$1")
                .execute(Tuple.of(code)).await().atMost(Duration.ofSeconds(5)).iterator().next();
        assertThat(partial.getString("full_name")).isEqualTo("Maria Atualizada");
        assertThat(partial.getString("mobile_number")).isEqualTo("+5581777777777");
        String stillCustomer = token("12345678909", "Client-test-2026");
        assertThat(new String(java.util.Base64.getUrlDecoder().decode(stillCustomer.split("\\.")[1]), java.nio.charset.StandardCharsets.UTF_8)).doesNotContain("OPERADOR");
        String admin = token("admin-user", "Admin-test-2026");
        var updated = given().auth().oauth2(admin).contentType(ContentType.JSON)
                .body("{\"fullName\":\"Maria Souza\",\"mobileNumber\":\"+5581888888888\",\"role\":\"OPERADOR\"}")
                .put("/v1/customers/" + code);
        assertThat(updated.statusCode()).isEqualTo(200);
        assertThat(updated.jsonPath().getString("fullName")).isEqualTo("Maria Souza");
        var consulted = given().auth().oauth2(admin).get("/v1/customers/" + code);
        assertThat(consulted.statusCode()).isEqualTo(200);
        assertThat(consulted.jsonPath().getString("fullName")).isEqualTo("Maria Souza");
        String promoted = token("12345678909", "Client-test-2026");
        assertThat(new String(java.util.Base64.getUrlDecoder().decode(promoted.split("\\.")[1]), java.nio.charset.StandardCharsets.UTF_8)).contains("OPERADOR");
        assertThat(given().auth().oauth2(admin).delete("/v1/customers/" + code).statusCode()).isEqualTo(204);
        var deactivated = db.preparedQuery("SELECT active,last_updated_user FROM customer WHERE client_code=$1")
                .execute(Tuple.of(code)).await().atMost(Duration.ofSeconds(5)).iterator().next();
        assertThat(deactivated.getBoolean("active")).isFalse();
        assertThat(deactivated.getString("last_updated_user")).isEqualTo("00000000-0000-0000-0000-000000000001");
    }

    private String token(String user, String password) {
        return given().contentType(ContentType.URLENC).formParam("grant_type", "password")
                .formParam("client_id", "client-test-client").formParam("username", user).formParam("password", password)
                .post(keycloak + "/protocol/openid-connect/token").then().statusCode(200).extract().path("access_token");
    }
}
