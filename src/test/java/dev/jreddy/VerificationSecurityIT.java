package dev.jreddy;

import java.time.Instant;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability
class VerificationSecurityIT {
    @Autowired MockMvc mvc;
    @Value("${verification.security.jwt-secret}") String secret;
    private static final String BODY = "{\"reference\":\"DEMO-SECURITY01\",\"documentPresent\":true}";

    private String token(String role, String key, String audience, Instant expiry) {
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(
            key.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256")));
        var claims = JwtClaimsSet.builder().issuer("verification-lab").subject("test-user")
            .audience(List.of(audience)).issuedAt(Instant.now().minusSeconds(300))
            .expiresAt(expiry).claim("roles", List.of(role)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private String bearer(String role) {
        return "Bearer " + token(role, secret, "verification-api", Instant.now().plusSeconds(900));
    }

    @Test void anonymousRequestDenied() throws Exception {
        mvc.perform(get("/api/verifications/DEMO-SECURITY01")).andExpect(status().isUnauthorized());
    }
    @Test void readerCannotWrite() throws Exception {
        mvc.perform(post("/api/verifications").header("Authorization", bearer("READER"))
            .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
    }
    @Test void writerCreatesAndReaderRetrieves() throws Exception {
        mvc.perform(post("/api/verifications").header("Authorization", bearer("WRITER"))
            .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk());
        mvc.perform(get("/api/verifications/DEMO-SECURITY01").header("Authorization", bearer("READER")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DOCUMENT_PRESENT"));
    }
    @Test void expiredTokenDenied() throws Exception {
        mvc.perform(get("/api/verifications/DEMO-SECURITY01").header("Authorization",
            "Bearer " + token("READER", secret, "verification-api", Instant.now().minusSeconds(120))))
            .andExpect(status().isUnauthorized());
    }
    @Test void wrongAudienceDenied() throws Exception {
        mvc.perform(get("/api/verifications/DEMO-SECURITY01").header("Authorization",
            "Bearer " + token("READER", secret, "other-api", Instant.now().plusSeconds(900))))
            .andExpect(status().isUnauthorized());
    }
    @Test void wrongSignatureDenied() throws Exception {
        mvc.perform(get("/api/verifications/DEMO-SECURITY01").header("Authorization",
            "Bearer " + token("WRITER", "untrusted-test-key-abcdefghijklmnopqrstuvwxyz", "verification-api", Instant.now().plusSeconds(900))))
            .andExpect(status().isUnauthorized());
    }
    @Test void monitoringAccessSeparated() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/actuator/prometheus").header("Authorization", bearer("READER"))).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/prometheus").header("Authorization", bearer("MONITOR"))).andExpect(status().isOk());
        mvc.perform(get("/api/verifications/DEMO-SECURITY01").header("Authorization", bearer("MONITOR"))).andExpect(status().isForbidden());
    }
}
