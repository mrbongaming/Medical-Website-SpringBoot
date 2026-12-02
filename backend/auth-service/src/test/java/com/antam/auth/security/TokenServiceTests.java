package com.antam.auth.security;

import com.antam.auth.user.AuthUser;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TokenServiceTests {
    @Test
    void issuedTokenContainsIdentityRoleAndConfiguredExpiry() {
        var encoder = mock(JwtEncoder.class);
        var user = new AuthUser("user-1", "patient@example.com", "hash", "Patient A", "LOCAL", null, null);
        var signedJwt = Jwt.withTokenValue("signed-token").header("alg", "HS256")
                .subject("user-1").build();
        when(encoder.encode(any(JwtEncoderParameters.class))).thenReturn(signedJwt);
        var before = Instant.now();

        var issued = new TokenService(encoder, Duration.ofHours(2)).issue(user);

        assertThat(issued.value()).isEqualTo("signed-token");
        assertThat(issued.maxAge()).isEqualTo(Duration.ofHours(2));
        assertThat(issued.expiresAt()).isBetween(before.plus(Duration.ofHours(2)),
                Instant.now().plus(Duration.ofHours(2)));
        org.mockito.ArgumentCaptor<JwtEncoderParameters> parameters =
                org.mockito.ArgumentCaptor.forClass(JwtEncoderParameters.class);
        verify(encoder).encode(parameters.capture());
        var claims = parameters.getValue().getClaims().getClaims();
        assertThat(claims).containsEntry("sub", "user-1")
                .containsEntry("iss", "antam-auth")
                .containsEntry("email", "patient@example.com")
                .containsEntry("name", "Patient A")
                .containsEntry("role", "PATIENT");
        assertThat(parameters.getValue().getJwsHeader().getAlgorithm().getName()).isEqualTo("HS256");
    }
}
