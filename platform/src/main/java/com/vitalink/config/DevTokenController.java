package com.vitalink.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Local-only token minting so the UIs and GraphiQL work without an IdP. Disabled when an OIDC issuer is configured. */
@RestController
@ConditionalOnExpression("'${vitalink.security.oidc-issuer:}'.isBlank()")
public class DevTokenController {
    private final JwtEncoder encoder;

    public DevTokenController(JwtEncoder encoder) { this.encoder = encoder; }

    @PostMapping("/dev/token")
    public Map<String, String> token(@RequestParam(defaultValue = "nurse.jane") String user,
                                     @RequestParam(defaultValue = "demo-health") String tenant,
                                     @RequestParam(defaultValue = "CLINICIAN,ADMIN") List<String> roles) {
        var claims = JwtClaimsSet.builder()
                .issuer("vitalink-dev").subject(user).claim("preferred_username", user)
                .claim("tenant", tenant).claim("roles", roles)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plus(Duration.ofHours(8)))
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return Map.of("access_token", token, "token_type", "Bearer");
    }
}
