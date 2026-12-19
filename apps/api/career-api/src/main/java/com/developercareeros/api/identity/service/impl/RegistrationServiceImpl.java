package com.developercareeros.api.identity.service.impl;

import com.developercareeros.api.identity.dto.request.RegisterRequest;
import com.developercareeros.api.identity.dto.response.RegisterResponse;
import com.developercareeros.api.identity.IdentityEmailNormalizer;
import com.developercareeros.api.identity.service.RegistrationService;
import org.springframework.stereotype.Service;

@Service
public class RegistrationServiceImpl implements RegistrationService {

    static final String GENERIC_MESSAGE =
            "If the address is eligible, the registration request has been accepted.";

    private final RegistrationWriter registrationWriter;

    public RegistrationServiceImpl(RegistrationWriter registrationWriter) {
        this.registrationWriter = registrationWriter;
    }

    @Override
    public RegisterResponse register(RegisterRequest request) {
        String normalizedEmail = IdentityEmailNormalizer.normalize(request.email());
        try {
            registrationWriter.create(request, normalizedEmail);
        } catch (DuplicateNormalizedEmailException ignored) {
            // The database unique constraint handles registrations racing after the existence check.
        }
        return new RegisterResponse(GENERIC_MESSAGE);
    }

}
