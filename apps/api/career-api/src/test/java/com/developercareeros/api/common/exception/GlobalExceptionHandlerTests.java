package com.developercareeros.api.common.exception;

import com.developercareeros.api.TestCurrentUserConfiguration;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.common.response.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:exception-handling;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@ActiveProfiles({"test", "dev"})
@AutoConfigureMockMvc
@Import({GlobalExceptionHandlerTests.TestController.class, TestCurrentUserConfiguration.class, IdentityTestConfiguration.class})
@WithMockUser
class GlobalExceptionHandlerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void successResponseWithDataHasStandardFields() {
        var response = ApiResponse.success("User loaded.", List.of("user"));

        assertTrue(response.success());
        assertEquals("User loaded.", response.message());
        assertEquals(List.of("user"), response.data());
        assertNotNull(response.timestamp());
    }

    @Test
    void successResponseWithoutDataUsesVoidPayload() {
        ApiResponse<Void> response = ApiResponse.success("Completed.");

        assertTrue(response.success());
        assertEquals("Completed.", response.message());
        assertNull(response.data());
        assertNotNull(response.timestamp());
    }

    @Test
    void resourceNotFoundReturns404() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void businessExceptionReturns400AndPreservesCode() throws Exception {
        mockMvc.perform(get("/test/business-error"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PROFILE_ALREADY_EXISTS"));
    }

    @Test
    void invalidBodyReturnsStructuredFieldErrors() throws Exception {
        mockMvc.perform(post("/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","alias":"x"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.length()").value(4))
                .andExpect(jsonPath("$.errors[?(@.field == 'name')]").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field == 'email')]").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field == 'score')]").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field == 'alias')]").isNotEmpty());
    }

    @Test
    void malformedJsonReturnsGeneric400() throws Exception {
        mockMvc.perform(post("/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST_BODY"))
                .andExpect(jsonPath("$.message").value("Request body is missing or malformed."))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void unexpectedExceptionReturnsGeneric500WithoutLeakingDetails() throws Exception {
        mockMvc.perform(get("/test/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("sensitive"))
                ));
    }

    @Test
    void missingAndInvalidParametersReturn400() throws Exception {
        mockMvc.perform(get("/test/missing-parameter"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_REQUEST_PARAMETER"));

        mockMvc.perform(get("/test/type-mismatch").param("count", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER_TYPE"));
    }

    @RestController
    static class TestController {

        @GetMapping("/test/not-found")
        void notFound() {
            throw new ResourceNotFoundException("Requested resource was not found.");
        }

        @GetMapping("/test/business-error")
        void businessError() {
            throw new BusinessException("PROFILE_ALREADY_EXISTS", "Profile already exists.");
        }

        @PostMapping("/test/validation")
        void validate(@Valid @RequestBody ValidationRequest request) {
        }

        @GetMapping("/test/missing-parameter")
        void missingParameter(@RequestParam String required) {
        }

        @GetMapping("/test/type-mismatch")
        void typeMismatch(@RequestParam Integer count) {
        }

        @GetMapping("/test/unexpected")
        void unexpected() {
            throw new IllegalStateException("sensitive internal exception detail");
        }

        record ValidationRequest(
                @NotBlank String name,
                @NotNull @Email String email,
                @NotNull Integer score,
                @Size(min = 2, max = 20) String alias
        ) {
        }
    }
}
