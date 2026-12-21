package com.developercareeros.api.resume.storage;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("dev")
@SpringBootTest(properties = {
        "app.resume.storage.enabled=true",
        "app.resume.storage.provider=memory"
})
class DevelopmentStorageStartupTests {
    @Autowired private ResumeObjectStorage storage;

    @Test
    void applicationStartsWithLocalStorageWithoutAwsConfiguration() {
        assertThat(storage).isInstanceOf(InMemoryResumeObjectStorage.class);
    }
}
