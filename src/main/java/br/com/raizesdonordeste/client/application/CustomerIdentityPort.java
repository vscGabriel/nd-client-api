package br.com.raizesdonordeste.client.application;

import java.util.UUID;

import io.smallrye.mutiny.Uni;

public interface CustomerIdentityPort {
    Uni<UUID> create(String name, String document, String email, String password);

    Uni<Void> delete(UUID subject);

    Uni<Void> addRole(UUID subject, String role);
}
