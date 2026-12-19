package com.developercareeros.api.identity.service;

import com.developercareeros.api.identity.dto.request.RegisterRequest;
import com.developercareeros.api.identity.dto.response.RegisterResponse;

public interface RegistrationService {

    RegisterResponse register(RegisterRequest request);
}