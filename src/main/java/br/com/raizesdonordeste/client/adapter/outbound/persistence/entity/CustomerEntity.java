package br.com.raizesdonordeste.client.adapter.outbound.persistence.entity;

import java.time.OffsetDateTime;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "customer")
public class CustomerEntity {
    @Id @Column(name = "client_code") public UUID clientCode;
    @Column(name = "full_name", nullable = false) public String fullName;
    @Column(name = "document_number", nullable = false) public String documentNumber;
    @Column(name = "mobile_number", nullable = false) public String mobileNumber;
    @Column(name = "created_user", nullable = false) public String createdUser;
    @Column(name = "created_date", nullable = false) public OffsetDateTime createdDate;
    @Column(name = "last_updated_user", nullable = false) public String lastUpdatedUser;
    @Column(name = "last_updated_date", nullable = false) public OffsetDateTime lastUpdatedDate;
    @Column(nullable = false) public boolean active;
    @Column(name = "identity_subject") public UUID identitySubject;
    @Column public String email;
}
