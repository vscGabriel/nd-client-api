package br.com.raizesdonordeste.client.domain;

import java.time.Instant;
import java.util.UUID;

public record Customer(UUID clientCode, String fullName, String documentNumber, String mobileNumber, String createdUser,
                       Instant createdDate, String lastUpdatedUser, Instant lastUpdatedDate, boolean active) {
}
