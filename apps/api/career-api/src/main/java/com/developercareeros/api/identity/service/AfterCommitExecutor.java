package com.developercareeros.api.identity.service;

import com.developercareeros.api.identity.service.impl.ResendEmailSender.EmailDeliveryException;
import com.developercareeros.api.identity.service.impl.ResendEmailSender.FailureCategory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@Slf4j
public class AfterCommitExecutor {

    public void execute(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("After-commit action requires an active transaction.");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    action.run();
                } catch (RuntimeException exception) {
                    FailureCategory category = exception instanceof EmailDeliveryException delivery
                            ? delivery.category() : FailureCategory.UNKNOWN_FAILURE;
                    Integer status = exception instanceof EmailDeliveryException delivery
                            ? delivery.httpStatus() : null;
                    if (status == null) {
                        log.error("Identity email delivery failed after commit (category: {}, exception type: {}).",
                                category, exception.getClass().getName());
                    } else {
                        log.error("Identity email delivery failed after commit (category: {}, HTTP status: {}, exception type: {}).",
                                category, status, exception.getClass().getName());
                    }
                }
            }
        });
    }
}
