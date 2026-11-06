package kz.samat.smarthealth.apigateway.filter;

import java.util.List;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Passes the id of the authenticated user to downstream services in the X-User-Id header, and their roles,
 * such as DOCTOR,CLINIC_ADMIN, in X-User-Roles. Any such headers the client sent are dropped first, so
 * services can trust them.
 */
@Component
public class UserIdHeaderFilter implements GlobalFilter, Ordered {

    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLES_HEADER = "X-User-Roles";

    /** The access token claim sh-user-service lists the roles in. */
    private static final String ROLES_CLAIM = "roles";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerWebExchange withoutUser = exchange.mutate()
                .request(request -> request.headers(headers -> {
                    headers.remove(USER_ID_HEADER);
                    headers.remove(USER_ROLES_HEADER);
                }))
                .build();

        return exchange.getPrincipal()
                .ofType(JwtAuthenticationToken.class)
                .map(authentication -> withoutUser.mutate()
                        .request(request -> {
                            request.header(USER_ID_HEADER, authentication.getName());
                            List<String> roles = authentication.getToken().getClaimAsStringList(ROLES_CLAIM);
                            if (roles != null && !roles.isEmpty()) {
                                request.header(USER_ROLES_HEADER, String.join(",", roles));
                            }
                        })
                        .build())
                .defaultIfEmpty(withoutUser)
                .flatMap(chain::filter);
    }

    /** Runs before the request is sent to the service. */
    @Override
    public int getOrder() {
        return 0;
    }
}
