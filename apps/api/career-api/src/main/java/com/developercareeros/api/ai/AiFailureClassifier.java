package com.developercareeros.api.ai;

import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.TimeoutException;

public final class AiFailureClassifier {

    private AiFailureClassifier() {
    }

    public static AiFailure classify(Throwable failure, String stageName) {
        Set<Throwable> causes = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = failure;
        while (current != null && causes.add(current)) {
            if (current instanceof AiFailureException typedFailure) {
                return new AiFailure(
                        typedFailure.category(),
                        stageName,
                        typedFailure.errorCode(),
                        safeDescription(typedFailure.category())
                );
            }
            current = current.getCause();
        }

        if (contains(failure, AiFailureClassifier::isTimeout)) {
            return AiFailure.create(AiFailureCategory.PROVIDER_TIMEOUT, stageName);
        }
        if (contains(failure, AiFailureClassifier::isConnectionFailure)
                || contains(failure, ResourceAccessException.class::isInstance)) {
            return AiFailure.create(AiFailureCategory.PROVIDER_UNAVAILABLE, stageName);
        }
        if (contains(failure, NonTransientAiException.class::isInstance)
                || contains(failure, TransientAiException.class::isInstance)
                || contains(failure, RestClientException.class::isInstance)) {
            return AiFailure.create(AiFailureCategory.PROVIDER_ERROR, stageName);
        }
        return AiFailure.create(AiFailureCategory.WORKFLOW_ERROR, stageName);
    }

    private static boolean contains(Throwable failure, java.util.function.Predicate<Throwable> predicate) {
        Set<Throwable> causes = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = failure;
        while (current != null && causes.add(current)) {
            if (predicate.test(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean isTimeout(Throwable failure) {
        return failure instanceof SocketTimeoutException
                || failure instanceof HttpTimeoutException
                || failure instanceof TimeoutException;
    }

    private static boolean isConnectionFailure(Throwable failure) {
        return failure instanceof ConnectException
                || failure instanceof UnknownHostException
                || failure instanceof NoRouteToHostException;
    }

    private static String safeDescription(AiFailureCategory category) {
        return AiFailure.create(category, "internal").safeDescription();
    }
}
