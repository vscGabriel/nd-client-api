package br.com.raizesdonordeste.client.application;

import java.util.List;
import java.util.UUID;

import br.com.raizesdonordeste.client.domain.Customer;
import io.smallrye.mutiny.Uni;

public interface CustomerRepository {
    Uni<Customer> findActiveByCode(UUID clientCode);

    Uni<Customer> findActiveByDocument(String documentNumber);

    Uni<UUID> findIdentitySubject(UUID clientCode);

    Uni<List<Customer>> listActive();

    Uni<Customer> save(Customer customer);

    Uni<Customer> saveWithIdentity(Customer customer, String email, UUID subject);

    Uni<Customer> update(Customer customer);

    Uni<Boolean> deactivate(UUID clientCode, String actorId);
}
