package br.com.raizesdonordeste.client.adapter.outbound.identity;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import br.com.raizesdonordeste.client.application.CustomerIdentityPort;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class KeycloakCustomerIdentityAdapter implements CustomerIdentityPort {
    @ConfigProperty(name = "identity.keycloak.url")
    String baseUrl;
    @ConfigProperty(name = "identity.keycloak.realm", defaultValue = "raizes")
    String realm;
    @ConfigProperty(name = "identity.keycloak.client-id")
    String clientId;
    @ConfigProperty(name = "identity.keycloak.client-secret")
    String clientSecret;
    @Inject
    ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public Uni<UUID> create(String name, String document, String email, String password) {
        return token().chain(token -> {
            try {
                String normalizedName = name.trim();
                int separator = normalizedName.lastIndexOf(' ');
                String firstName = separator > 0 ? normalizedName.substring(0, separator) : normalizedName;
                String lastName = separator > 0 ? normalizedName.substring(separator + 1) : normalizedName;
                String payload = mapper.writeValueAsString(Map.of(
                        "username", document, "email", email, "firstName", firstName, "lastName", lastName, "enabled", true,
                        "credentials", List.of(Map.of("type", "password", "value", password, "temporary", false))));
                HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/admin/realms/" + realm + "/users"))
                        .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + token)
                        .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(payload)).build();
                return send(request).map(response -> {
                    if (response.statusCode() != 201)
                        throw new IllegalStateException("Identity creation failed (HTTP " + response.statusCode() + ")");
                    String location = response.headers().firstValue("Location").orElseThrow();
                    return UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
                }).chain(subject -> assignCustomerRole(token, subject)
                        .replaceWith(subject)
                        .onFailure().call(error -> delete(subject)));
            } catch (Exception e) {
                return Uni.createFrom().failure(e);
            }
        });
    }

    private Uni<Void> assignCustomerRole(String token, UUID subject) {
        return assignRole(token, subject, "CLIENTE");
    }

    @Override
    public Uni<Void> addRole(UUID subject, String role) {
        return token().chain(token -> assignRole(token, subject, role));
    }

    private Uni<Void> assignRole(String token, UUID subject, String role) {
        String realmAdminUrl = baseUrl + "/admin/realms/" + realm;
        HttpRequest lookup = HttpRequest.newBuilder(URI.create(realmAdminUrl + "/roles/" + role))
                .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + token).GET().build();
        return send(lookup).chain(response -> {
            if (response.statusCode() != 200)
                return Uni.createFrom().failure(new IllegalStateException("Customer role lookup failed (HTTP " + response.statusCode() + ")"));
            HttpRequest assign = HttpRequest.newBuilder(URI.create(realmAdminUrl + "/users/" + subject + "/role-mappings/realm"))
                    .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("[" + response.body() + "]")).build();
            return send(assign).map(assigned -> {
                if (assigned.statusCode() != 204)
                    throw new IllegalStateException("Customer role assignment failed (HTTP " + assigned.statusCode() + ")");
                return (Void) null;
            });
        });
    }

    public Uni<Void> delete(UUID subject) {
        return token().chain(token -> {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/admin/realms/" + realm + "/users/" + subject))
                    .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + token).DELETE().build();
            return send(request).map(response -> {
                if (response.statusCode() != 204 && response.statusCode() != 404)
                    throw new IllegalStateException("Identity compensation failed (HTTP " + response.statusCode() + ")");
                return (Void) null;
            });
        });
    }

    private Uni<String> token() {
        String form = "grant_type=client_credentials&client_id=" + encode(clientId) + "&client_secret=" + encode(clientSecret);
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/realms/" + realm + "/protocol/openid-connect/token"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        return send(request).map(response -> {
            if (response.statusCode() != 200)
                throw new IllegalStateException("Identity provider authentication failed (HTTP " + response.statusCode() + ")");
            try {
                return mapper.readTree(response.body()).required("access_token").asText();
            } catch (Exception e) {
                throw new IllegalStateException("Invalid identity provider response", e);
            }
        });
    }

    private Uni<HttpResponse<String>> send(HttpRequest request) {
        io.vertx.core.Context context = io.vertx.core.Vertx.currentContext();
        if (context == null) {
            return Uni.createFrom().failure(new IllegalStateException("A Vert.x context is required"));
        }
        return Uni.createFrom().completionStage(() -> http.sendAsync(request, HttpResponse.BodyHandlers.ofString()))
                .emitOn(task -> context.runOnContext(ignored -> task.run()));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
