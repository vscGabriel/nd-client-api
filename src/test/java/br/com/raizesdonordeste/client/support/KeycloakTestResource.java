package br.com.raizesdonordeste.client.support;

import static io.restassured.RestAssured.given;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import io.restassured.http.ContentType;

public class KeycloakTestResource implements QuarkusTestResourceLifecycleManager {
    private GenericContainer<?> keycloak;

    public Map<String, String> start() {
        keycloak = new GenericContainer<>(DockerImageName.parse("quay.io/keycloak/keycloak:26.8.2"))
                .withExposedPorts(8080).withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin-test")
                .withCommand("start-dev", "--import-realm")
                .withCopyFileToContainer(MountableFile.forClasspathResource("keycloak/client-test-realm.json"),
                        "/opt/keycloak/data/import/client-test-realm.json")
                .waitingFor(Wait.forHttp("/realms/client-test/.well-known/openid-configuration").forPort(8080)
                        .forStatusCode(200).withStartupTimeout(Duration.ofMinutes(3)));
        keycloak.start();
        String base = "http://" + keycloak.getHost() + ":" + keycloak.getMappedPort(8080);
        String admin = given().contentType(ContentType.URLENC).formParam("grant_type", "password")
                .formParam("client_id", "admin-cli").formParam("username", "admin").formParam("password", "admin-test")
                .post(base + "/realms/master/protocol/openid-connect/token").then().statusCode(200).extract().path("access_token");
        String clients = base + "/admin/realms/client-test/clients";
        given().auth().oauth2(admin).contentType(ContentType.JSON).body(Map.of(
                "clientId", "client-provisioner", "enabled", true, "publicClient", false,
                "secret", "provisioner-test-secret", "serviceAccountsEnabled", true, "fullScopeAllowed", true,
                "protocolMappers", List.of(Map.of("name", "realm-management-audience", "protocol", "openid-connect",
                        "protocolMapper", "oidc-audience-mapper", "config", Map.of("included.client.audience", "realm-management",
                                "access.token.claim", "true", "id.token.claim", "false")))))
                .post(clients).then().statusCode(201);
        String clientId = given().auth().oauth2(admin).queryParam("clientId", "client-provisioner")
                .get(clients).then().statusCode(200).extract().path("[0].id");
        List<Map<String, Object>> scopes = given().auth().oauth2(admin)
                .get(base + "/admin/realms/client-test/client-scopes").then().statusCode(200).extract().jsonPath().getList("");
        String adminScopeId = scopes.stream().filter(scope -> "kc-admin-api".equals(scope.get("name")))
                .map(scope -> (String) scope.get("id")).findFirst().orElseThrow();
        given().auth().oauth2(admin).put(clients + "/" + clientId + "/default-client-scopes/" + adminScopeId)
                .then().statusCode(204);
        String serviceId = given().auth().oauth2(admin).get(clients + "/" + clientId + "/service-account-user")
                .then().statusCode(200).extract().path("id");
        String managementId = given().auth().oauth2(admin).queryParam("clientId", "realm-management")
                .get(clients).then().statusCode(200).extract().path("[0].id");
        Map<?, ?> role = given().auth().oauth2(admin).get(clients + "/" + managementId + "/roles/manage-users")
                .then().statusCode(200).extract().as(Map.class);
        Map<?, ?> viewRealm = given().auth().oauth2(admin).get(clients + "/" + managementId + "/roles/view-realm")
                .then().statusCode(200).extract().as(Map.class);
        given().auth().oauth2(admin).contentType(ContentType.JSON).body(List.of(role, viewRealm))
                .post(base + "/admin/realms/client-test/users/" + serviceId + "/role-mappings/clients/" + managementId)
                .then().statusCode(204);
        String realm = base + "/realms/client-test";
        String provisioner = given().contentType(ContentType.URLENC).formParam("grant_type", "client_credentials")
                .formParam("client_id", "client-provisioner").formParam("client_secret", "provisioner-test-secret")
                .post(realm + "/protocol/openid-connect/token").then().statusCode(200).extract().path("access_token");
        var check = given().auth().oauth2(provisioner).get(base + "/admin/realms/client-test/users?max=1");
        if (check.statusCode() != 200) throw new IllegalStateException("Service account access rejected: " + check.statusCode());
        return Map.of("quarkus.oidc.auth-server-url", realm, "quarkus.oidc.token.issuer", realm,
                "quarkus.oidc.client-id", "client-test-client", "client.test.keycloak-url", realm,
                "identity.keycloak.url", base, "identity.keycloak.realm", "client-test",
                "identity.keycloak.client-id", "client-provisioner", "identity.keycloak.client-secret", "provisioner-test-secret");
    }

    public void stop() { if (keycloak != null) keycloak.stop(); }
}
