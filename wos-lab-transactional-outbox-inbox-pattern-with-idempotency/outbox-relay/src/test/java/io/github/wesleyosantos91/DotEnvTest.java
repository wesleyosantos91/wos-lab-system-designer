package io.github.wesleyosantos91;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class DotEnvTest {

    @Test
    void returnsEmptyWhenKeyDoesNotExist() {
        Optional<String> value = DotEnv.get("A_KEY_THAT_DOES_NOT_EXIST_IN_ENV_FILE");

        assertThat(value).isEmpty();
    }

    @Test
    void returnsValueWhenKeyExistsInEnvFile() {
        Optional<String> value = DotEnv.get("POSTGRES_USER");

        assertThat(value).contains("payments");
    }
}
