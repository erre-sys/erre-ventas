package ec.com.erre.sales.infrastructure.security;

import static ec.com.erre.sales.infrastructure.security.Permissions.CUSTOMERS_EDIT;
import static ec.com.erre.sales.infrastructure.security.Permissions.ORDERS_CANCEL;
import static ec.com.erre.sales.infrastructure.security.Permissions.ORDERS_DELIVER;
import static ec.com.erre.sales.infrastructure.security.Permissions.ORDERS_TAKE;
import static ec.com.erre.sales.infrastructure.security.Permissions.PAYMENTS_REGISTER;
import static ec.com.erre.sales.infrastructure.security.Permissions.SALES_READ;
import static ec.com.erre.sales.infrastructure.security.Permissions.SALES_SUMMARY;
import static java.util.stream.Collectors.toSet;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakRealmRoleConverterTest {

    private final KeycloakRealmRoleConverter converter = new KeycloakRealmRoleConverter();

    private static Jwt token(Map<String, Object> claims) {
        var builder =
                Jwt.withTokenValue("token")
                        .header("alg", "none")
                        .subject("8f2c-user-id")
                        .claim("preferred_username", "eromero");
        claims.forEach(builder::claim);
        return builder.build();
    }

    private static Jwt tokenWithRoles(String... roles) {
        return token(Map.of("realm_access", Map.of("roles", List.of(roles))));
    }

    private Set<String> authorities(Jwt jwt) {
        return converter.convert(jwt).stream().map(GrantedAuthority::getAuthority).collect(toSet());
    }

    @Test
    void theAdminAndTheCashierHandleTheMoney() {
        for (var role : List.of("ADMIN", "CAJERO")) {
            assertThat(authorities(tokenWithRoles(role)))
                    .containsExactlyInAnyOrder(
                            "ROLE_" + role,
                            SALES_READ,
                            ORDERS_TAKE,
                            CUSTOMERS_EDIT,
                            PAYMENTS_REGISTER,
                            ORDERS_DELIVER,
                            ORDERS_CANCEL,
                            SALES_SUMMARY);
        }
    }

    @Test
    void theSellerTakesOrdersButDoesNotHandleTheMoney() {
        assertThat(authorities(tokenWithRoles("VENDEDOR")))
                .containsExactlyInAnyOrder(
                        "ROLE_VENDEDOR", SALES_READ, ORDERS_TAKE, CUSTOMERS_EDIT);
    }

    @Test
    void permissionsOfSeveralRolesAreCombined() {
        assertThat(authorities(tokenWithRoles("VENDEDOR", "CAJERO")))
                .contains("ROLE_VENDEDOR", "ROLE_CAJERO", PAYMENTS_REGISTER, ORDERS_TAKE);
    }

    @Test
    void keycloakDefaultRolesGrantNoPermission() {
        assertThat(authorities(tokenWithRoles("default-roles-erre", "offline_access")))
                .containsExactlyInAnyOrder("ROLE_default-roles-erre", "ROLE_offline_access");
    }

    @Test
    void roleNamesAreExact() {
        assertThat(authorities(tokenWithRoles("admin"))).containsExactly("ROLE_admin");
    }

    @Test
    void aTokenWithoutRealmRolesGrantsNothing() {
        assertThat(authorities(token(Map.of()))).isEmpty();
    }

    @Test
    void theUsernameIsThePrincipal() {
        var authentication =
                KeycloakRealmRoleConverter.authenticationConverter()
                        .convert(tokenWithRoles("CAJERO"));

        assertThat(authentication.getName()).isEqualTo("eromero");
    }
}
