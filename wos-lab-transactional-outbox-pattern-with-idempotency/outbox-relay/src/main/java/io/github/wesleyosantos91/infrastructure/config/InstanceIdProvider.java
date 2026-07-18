package io.github.wesleyosantos91.infrastructure.config;

public final class InstanceIdProvider {

    private InstanceIdProvider() {
    }

    public static String resolve() {
        String host = System.getenv().getOrDefault("HOSTNAME", "outbox-relay");
        return host + "-" + ProcessHandle.current().pid();
    }
}
