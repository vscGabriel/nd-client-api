package br.com.raizesdonordeste.client.adapter.outbound.persistence.repository;

import br.com.raizesdonordeste.client.adapter.outbound.persistence.entity.CustomerEntity;

import java.util.UUID;
import io.quarkus.hibernate.reactive.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class CustomerPanacheRepository implements PanacheRepositoryBase<CustomerEntity, UUID> {
}
