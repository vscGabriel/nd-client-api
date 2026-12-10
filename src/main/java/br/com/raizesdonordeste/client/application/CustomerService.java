package br.com.raizesdonordeste.client.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import br.com.raizesdonordeste.client.domain.Customer;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class CustomerService {
    @Inject
    CustomerRepository repository;
    @Inject
    CustomerIdentityPort identity;

    public Uni<Customer> register(String name, String document, String mobile, String email, String password, String actor) {
        return repository.findActiveByDocument(document).chain(found -> {
            if (found != null) return Uni.createFrom().failure(new DuplicateDocumentException(document));
            Instant now = Instant.now();
            Customer customer = new Customer(UUID.randomUUID(), name, document, mobile, actor, now, actor, now, true);
            return identity.create(name, document, email, password).chain(subject -> repository.saveWithIdentity(customer, email, subject)
                    .onFailure().call(error -> identity.delete(subject)));
        });
    }

    public Uni<Customer> create(String name, String document, String mobile, String actor) {
        return repository.findActiveByDocument(document).onItem().transformToUni(found -> {
            if (found != null) return Uni.createFrom().failure(new DuplicateDocumentException(document));
            Instant now = Instant.now();
            return repository.save(new Customer(UUID.randomUUID(), name, document, mobile, actor, now, actor, now, true));
        });
    }

    public Uni<Customer> find(UUID code) {
        return repository.findActiveByCode(code);
    }

    public Uni<List<Customer>> list() {
        return repository.listActive();
    }

    public Uni<Customer> update(UUID code, String name, String mobile, String actor) {
        return repository.findActiveByCode(code).onItem().transformToUni(found -> {
            if (found == null) return Uni.createFrom().nullItem();
            return repository.update(new Customer(found.clientCode(), name, found.documentNumber(), mobile, found.createdUser(), found.createdDate(), actor, Instant.now(), true));
        });
    }

    public Uni<UUID> identitySubject(UUID code) {
        return repository.findIdentitySubject(code);
    }

    public Uni<Customer> updateWithRole(UUID code, String name, String mobile, String actor, String role) {
        return repository.findIdentitySubject(code).chain(subject -> {
            if (subject == null) return Uni.createFrom().nullItem();
            return identity.addRole(subject, role).chain(() -> update(code, name, mobile, actor));
        });
    }

    public Uni<Boolean> deactivate(UUID code, String actor) {
        return repository.deactivate(code, actor);
    }

    public static class DuplicateDocumentException extends RuntimeException {
        public DuplicateDocumentException(String document) {
            super("Customer document already exists: " + document);
        }
    }
}
