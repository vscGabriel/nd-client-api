package br.com.raizesdonordeste.client.adapter.outbound.persistence.adapter;

import br.com.raizesdonordeste.client.adapter.outbound.persistence.entity.CustomerEntity;
import br.com.raizesdonordeste.client.adapter.outbound.persistence.repository.CustomerPanacheRepository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import br.com.raizesdonordeste.client.application.CustomerRepository;
import br.com.raizesdonordeste.client.domain.Customer;
import io.quarkus.hibernate.reactive.panache.Panache;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;

@ApplicationScoped
public class HibernateReactiveCustomerPersistenceAdapter implements CustomerRepository {
    @Inject CustomerPanacheRepository repository;

    public Uni<Customer> findActiveByCode(UUID code) {
        return Panache.withSession(() -> repository.find("clientCode = ?1 and active = true", code)
                .firstResult().map(this::map));
    }

    public Uni<Customer> findActiveByDocument(String document) {
        return Panache.withSession(() -> repository.find("documentNumber = ?1 and active = true", document)
                .firstResult().map(this::map));
    }

    public Uni<UUID> findIdentitySubject(UUID code) {
        return Panache.withSession(() -> repository.find("clientCode = ?1 and active = true", code)
                .firstResult().map(entity -> entity == null ? null : entity.identitySubject));
    }

    public Uni<List<Customer>> listActive() {
        return Panache.withSession(() -> repository.list("active = true order by fullName")
                .map(entities -> entities.stream().map(this::map).toList()));
    }

    public Uni<Customer> save(Customer customer) {
        return persist(customer, null, null);
    }

    public Uni<Customer> saveWithIdentity(Customer customer, String email, UUID subject) {
        return persist(customer, email, subject);
    }

    private Uni<Customer> persist(Customer customer, String email, UUID subject) {
        CustomerEntity entity = new CustomerEntity();
        entity.clientCode = customer.clientCode();
        entity.fullName = customer.fullName();
        entity.documentNumber = customer.documentNumber();
        entity.mobileNumber = customer.mobileNumber();
        entity.createdUser = customer.createdUser();
        entity.createdDate = customer.createdDate().atOffset(ZoneOffset.UTC);
        entity.lastUpdatedUser = customer.lastUpdatedUser();
        entity.lastUpdatedDate = customer.lastUpdatedDate().atOffset(ZoneOffset.UTC);
        entity.active = customer.active();
        entity.email = email;
        entity.identitySubject = subject;
        return Panache.withTransaction(() -> repository.persist(entity).map(this::map));
    }

    public Uni<Customer> update(Customer customer) {
        return Panache.withTransaction(() -> repository.find("clientCode = ?1 and active = true", customer.clientCode())
                .withLock(LockModeType.PESSIMISTIC_WRITE).firstResult().map(entity -> {
                    if (entity == null) return null;
                    entity.fullName = customer.fullName();
                    entity.mobileNumber = customer.mobileNumber();
                    entity.lastUpdatedUser = customer.lastUpdatedUser();
                    entity.lastUpdatedDate = customer.lastUpdatedDate().atOffset(ZoneOffset.UTC);
                    return map(entity);
                }));
    }

    public Uni<Boolean> deactivate(UUID code, String actor) {
        return Panache.withTransaction(() -> repository.find("clientCode = ?1 and active = true", code)
                .withLock(LockModeType.PESSIMISTIC_WRITE).firstResult().map(entity -> {
                    if (entity == null) return false;
                    entity.active = false;
                    entity.lastUpdatedUser = actor;
                    entity.lastUpdatedDate = OffsetDateTime.now(ZoneOffset.UTC);
                    return true;
                }));
    }

    private Customer map(CustomerEntity e) {
        return e == null ? null : new Customer(e.clientCode, e.fullName, e.documentNumber, e.mobileNumber,
                e.createdUser, e.createdDate.toInstant(), e.lastUpdatedUser, e.lastUpdatedDate.toInstant(), e.active);
    }
}
