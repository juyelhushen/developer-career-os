package com.developercareeros.api.security;

import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import com.developercareeros.api.careerprofile.security.JwtCurrentUserProvider;
import com.developercareeros.api.security.jwt.JwtService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.regex.Pattern;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTests {

    private static final Instant NOW = Instant.parse("2026-04-05T06:07:08Z");
    private static final UUID USER_A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID USER_B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final byte[] INVALID_SIGNING_KEY =
            "a-different-test-signing-key-with-32-bytes!".getBytes(StandardCharsets.UTF_8);
    private static final Pattern RESOURCE_ID_PATTERN = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private CurrentUserProvider currentUserProvider;

    @Test
    void healthEndpointIsAccessibleWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void protectedEndpointRejectsRequestsWithoutBearerToken() throws Exception {
        mockMvc.perform(get("/api/v1/career-profile"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsMalformedJwt() throws Exception {
        getProfileWithToken("not-a-jwt")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsJwtWithInvalidSignature() throws Exception {
        var token = encodeToken(
                new NimbusJwtEncoder(new ImmutableSecret<>(
                        new SecretKeySpec(INVALID_SIGNING_KEY, "HmacSHA256")
                )),
                USER_A.toString(), "nextrole-api", NOW, NOW.plusSeconds(60)
        );

        getProfileWithToken(token)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsExpiredJwt() throws Exception {
        var token = encodeToken(
                jwtEncoder, USER_A.toString(), "nextrole-api", NOW.minusSeconds(120), NOW.minusSeconds(60)
        );

        getProfileWithToken(token)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsTokenWithIncorrectIssuer() throws Exception {
        var token = encodeToken(
                jwtEncoder, USER_A.toString(), "wrong-issuer", NOW, NOW.plusSeconds(60)
        );

        getProfileWithToken(token)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validJwtAuthenticatesWithJwtCurrentUserProviderAndSubjectUuid() throws Exception {
        assertThat(currentUserProvider).isInstanceOf(JwtCurrentUserProvider.class);

        getProfileWithToken(jwtService.generateAccessToken(USER_A))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        assertThat(currentUserProvider.getCurrentUserId()).isNotNull();
    }

    @Test
    @Transactional
    void careerProfileAndChildOperationsAreScopedToJwtSubjectNotClientInput() throws Exception {
        assertThat(currentUserProvider).isInstanceOf(JwtCurrentUserProvider.class);
        var tokenA = jwtService.generateAccessToken(USER_A);
        var tokenB = jwtService.generateAccessToken(USER_B);

        var profileA = mockMvc.perform(post("/api/v1/career-profile")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId":"bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb",
                                  "fullName":"User A",
                                  "email":"user-a@example.test"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fullName").value("User A"))
                .andExpect(jsonPath("$.data.userId").doesNotExist())
                .andReturn();
        var profileAId = jsonDataId(profileA.getResponse().getContentAsString());

        mockMvc.perform(get("/api/v1/career-profile").param("userId", USER_B.toString())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        var profileB = mockMvc.perform(post("/api/v1/career-profile")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"User B",
                                  "email":"user-b@example.test"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        var profileBId = jsonDataId(profileB.getResponse().getContentAsString());

        mockMvc.perform(get("/api/v1/career-profile").param("userId", USER_B.toString())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(profileAId))
                .andExpect(jsonPath("$.data.fullName").value("User A"));
        mockMvc.perform(get("/api/v1/career-profile")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(profileBId))
                .andExpect(jsonPath("$.data.fullName").value("User B"));

        var experience = mockMvc.perform(post("/api/v1/career-profile/experiences")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName":"User B employer",
                                  "jobTitle":"Engineer",
                                  "startDate":"2020-01-01",
                                  "currentlyWorking":true
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        var experienceId = jsonDataId(experience.getResponse().getContentAsString());

        mockMvc.perform(put("/api/v1/career-profile/experiences/" + experienceId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName":"Hijacked employer",
                                  "jobTitle":"Engineer",
                                  "startDate":"2020-01-01",
                                  "currentlyWorking":true
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    private ResultActions getProfileWithToken(String token) throws Exception {
        return mockMvc.perform(get("/api/v1/career-profile")
                .header("Authorization", "Bearer " + token));
    }

    private String encodeToken(
            JwtEncoder encoder,
            String subject,
            String issuer,
            Instant issuedAt,
            Instant expiresAt
    ) {
        var claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(subject)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String jsonDataId(String json) {
        var matcher = RESOURCE_ID_PATTERN.matcher(json);
        if (!matcher.find()) {
            throw new AssertionError("Could not read the generated resource id from the API response.");
        }
        return matcher.group(1);
    }
}
