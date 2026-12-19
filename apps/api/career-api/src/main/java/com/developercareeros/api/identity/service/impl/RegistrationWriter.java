package com.developercareeros.api.identity.service.impl;

import com.developercareeros.api.identity.IdentityPasswordPolicy;
import com.developercareeros.api.identity.config.IdentityProperties;
import com.developercareeros.api.identity.entity.EmailVerificationToken;
import com.developercareeros.api.identity.entity.IdentityUser;
import com.developercareeros.api.identity.entity.IdentityUserRole;
import com.developercareeros.api.identity.entity.UserCredential;
import com.developercareeros.api.identity.dto.request.RegisterRequest;
import com.developercareeros.api.identity.repository.EmailVerificationTokenRepository;
import com.developercareeros.api.identity.repository.IdentityRoleRepository;
import com.developercareeros.api.identity.repository.IdentityUserRepository;
import com.developercareeros.api.identity.repository.IdentityUserRoleRepository;
import com.developercareeros.api.identity.repository.UserCredentialRepository;
import com.developercareeros.api.identity.service.AfterCommitExecutor;
import com.developercareeros.api.identity.service.EmailVerificationSender;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
public class RegistrationWriter {

    private static final String USER_ROLE = "USER";
    private static final String EMAIL_UNIQUE_CONSTRAINT = "uk_identity_users_normalized_email";

    private final IdentityUserRepository userRepository;
    private final UserCredentialRepository credentialRepository;
    private final IdentityRoleRepository roleRepository;
    private final IdentityUserRoleRepository userRoleRepository;
    private final EmailVerificationTokenRepository verificationTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationTokenGenerator tokenGenerator;
    private final IdentityProperties properties;
    private final EmailVerificationSender emailSender;
    private final AfterCommitExecutor afterCommitExecutor;
    private final Clock clock;

    public RegistrationWriter(
            IdentityUserRepository userRepository,
            UserCredentialRepository credentialRepository,
            IdentityRoleRepository roleRepository,
            IdentityUserRoleRepository userRoleRepository,
            EmailVerificationTokenRepository verificationTokenRepository,
            PasswordEncoder passwordEncoder,
            VerificationTokenGenerator tokenGenerator,
            IdentityProperties properties,
            EmailVerificationSender emailSender,
            AfterCommitExecutor afterCommitExecutor,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.credentialRepository = credentialRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenGenerator = tokenGenerator;
        this.properties = properties;
        this.emailSender = emailSender;
        this.afterCommitExecutor = afterCommitExecutor;
        this.clock = clock;
    }

    @Transactional
    public void create(RegisterRequest request, String normalizedEmail) {
        IdentityPasswordPolicy.validate(request.password());
        String passwordHash = passwordEncoder.encode(request.password());
        try {
            IdentityUser user = userRepository.saveAndFlush(new IdentityUser(normalizedEmail));
            credentialRepository.save(new UserCredential(user, passwordHash));

            var userRole = roleRepository.findByRoleCode(USER_ROLE)
                    .orElseThrow(() -> new IllegalStateException("Required USER role is missing."));
            userRoleRepository.save(new IdentityUserRole(user, userRole));

            String rawToken = tokenGenerator.generateToken();
            verificationTokenRepository.save(new EmailVerificationToken(
                    user,
                    tokenGenerator.hashToken(rawToken),
                    clock.instant().plus(properties.emailVerificationTtl())
            ));
            verificationTokenRepository.flush();
            afterCommitExecutor.execute(() -> emailSender.sendVerificationEmail(user.getEmail(), rawToken));
        } catch (DataIntegrityViolationException exception) {
            if (isNormalizedEmailConflict(exception)) {
                throw new DuplicateNormalizedEmailException();
            }
            throw exception;
        }
    }

    private boolean isNormalizedEmailConflict(DataIntegrityViolationException exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof ConstraintViolationException violation
                    && EMAIL_UNIQUE_CONSTRAINT.equalsIgnoreCase(violation.getConstraintName())) {
                return true;
            }
            cause = cause.getCause();
        }
        return exception.getMessage() != null
                && exception.getMessage().toLowerCase().contains(EMAIL_UNIQUE_CONSTRAINT);
    }

}
