package br.com.raizesdonordeste.client.adapter.inbound.rest;

import java.net.URI;
import java.util.UUID;

import br.com.raizesdonordeste.client.application.CustomerService;
import br.com.raizesdonordeste.client.application.CustomerService.DuplicateDocumentException;
import br.com.raizesdonordeste.client.domain.Customer;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/v1/customers")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class CustomerResource {
    @Inject
    CustomerService service;
    @Inject
    io.quarkus.security.identity.SecurityIdentity securityIdentity;
    @Inject
    org.eclipse.microprofile.jwt.JsonWebToken jwt;

    @POST
    public Uni<Response> create(@Valid CustomerRequest request, @HeaderParam("X-Actor-Id") String actor) {
        return service.register(request.fullName(), request.documentNumber(), request.mobileNumber(), request.email().trim().toLowerCase(java.util.Locale.ROOT), request.password(), actor(actor)).map(c -> Response.created(URI.create("/v1/customers/" + c.clientCode())).entity(CustomerResponse.from(c)).build()).onFailure(DuplicateDocumentException.class).recoverWithItem(e -> Response.status(409).entity(problem("conflict", e.getMessage(), 409)).build());
    }

    @GET
    @Path("/{clientCode}")
    @jakarta.annotation.security.RolesAllowed({"ADMIN", "INTEGRACAO"})
    public Uni<Response> get(UUID clientCode) {
        return service.find(clientCode).map(c -> c == null ? Response.status(404).entity(problem("not-found", "Customer not found", 404)).build() : Response.ok(CustomerResponse.from(c)).build());
    }

    @GET
    @jakarta.annotation.security.RolesAllowed("ADMIN")
    public Uni<java.util.List<CustomerResponse>> list() {
        return service.list().map(customers -> customers.stream().map(CustomerResponse::from).toList());
    }

    @PUT
    @Path("/{clientCode}")
    @io.quarkus.security.Authenticated
    public Uni<Response> update(UUID clientCode, @Valid CustomerUpdateRequest request) {
        boolean admin = securityIdentity.hasRole("ADMIN");
        String actorId = jwt.getSubject();
        return service.identitySubject(clientCode).chain(subject -> {
            if (subject == null)
                return Uni.createFrom().item(Response.status(404).entity(problem("not-found", "Customer not found or identity not linked", 404)).build());
            if (!admin && !subject.toString().equals(actorId))
                return Uni.createFrom().item(Response.status(403).entity(problem("forbidden", "Customer cannot update another customer", 403)).build());
            if (request.role() != null && !admin && !securityIdentity.hasRole(request.role()))
                return service.update(clientCode, request.fullName(), request.mobileNumber(), actorId).map(c -> c == null ? Response.status(404).entity(problem("not-found", "Customer not found", 404)).build() : Response.status(403).entity(problem("forbidden", "Nome e celular atualizados; apenas administradores podem alterar roles", 403)).build());
            Uni<Customer> operation = request.role() == null || !admin ? service.update(clientCode, request.fullName(), request.mobileNumber(), actorId) : service.updateWithRole(clientCode, request.fullName(), request.mobileNumber(), actorId, request.role());
            return operation.map(c -> c == null ? Response.status(404).entity(problem("not-found", "Customer not found", 404)).build() : Response.ok(CustomerResponse.from(c)).build());
        });
    }

    @DELETE
    @Path("/{clientCode}")
    @jakarta.annotation.security.RolesAllowed("ADMIN")
    public Uni<Response> delete(UUID clientCode) {
        return service.deactivate(clientCode, jwt.getSubject()).map(deactivated -> deactivated ? Response.noContent().build() : Response.status(404).entity(problem("not-found", "Customer not found", 404)).build());
    }

    private String actor(String actor) {
        return actor == null || actor.isBlank() ? "system" : actor;
    }

    private ApiProblem problem(String type, String detail, int status) {
        return new ApiProblem("https://raizesdonordeste.com/problems/" + type, type, status, detail);
    }

    public record CustomerRequest(@NotBlank String fullName,
                                  @NotBlank @Pattern(regexp = "\\d{11}", message = "documentNumber must contain 11 CPF digits") String documentNumber,
                                  @NotBlank @Pattern(regexp = "\\+?[1-9]\\d{10,14}", message = "mobileNumber must be in international digits format") String mobileNumber,
                                  @NotBlank @jakarta.validation.constraints.Email String email,
                                  @NotBlank @jakarta.validation.constraints.Size(min = 8, max = 128) String password) {
        @Override
        public String toString() {
            return "CustomerRequest[redacted]";
        }
    }

    public record CustomerUpdateRequest(@NotBlank String fullName,
                                        @NotBlank @Pattern(regexp = "\\+?[1-9]\\d{10,14}") String mobileNumber,
                                        @Pattern(regexp = "CLIENTE|OPERADOR|ADMIN") String role) {
    }

    public record CustomerResponse(UUID clientCode, String fullName, String documentNumber, String mobileNumber,
                                   boolean active) {
        static CustomerResponse from(Customer c) {
            return new CustomerResponse(c.clientCode(), c.fullName(), c.documentNumber(), c.mobileNumber(), c.active());
        }
    }

    record ApiProblem(String type, String title, int status, String detail) {
    }
}
