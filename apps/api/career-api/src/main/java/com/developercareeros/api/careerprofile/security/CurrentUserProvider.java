package com.developercareeros.api.careerprofile.security;

import java.util.UUID;

public interface CurrentUserProvider {

    UUID getCurrentUserId();
}
