package com.dsp.orderservice;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.Network;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** PostgreSQL configured as in compose.yaml, shared by all integration tests. */
public abstract class PostgresIntegrationTest {

    protected static final Network NETWORK = Network.newNetwork();
    protected static final String CDC_PASSWORD = "testcdc";

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18")
            .withUsername("postgres")
            .withPassword("testroot")
            .withDatabaseName("postgres")
            .withEnv("DB_PASSWORD", "testapp")
            .withEnv("DB_CDC_PASSWORD", CDC_PASSWORD)
            .withNetwork(NETWORK)
            .withNetworkAliases("order-postgres")
            .withCopyFileToContainer(MountableFile.forHostPath("docker/postgres/init.sh", 0755),
                    "/docker-entrypoint-initdb.d/init.sh")
            .withCommand("postgres", "-c", "wal_level=logical");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:postgresql://" + POSTGRES.getHost() + ":"
                + POSTGRES.getMappedPort(5432) + "/orderdb");
        registry.add("spring.datasource.username", () -> "order_app");
        registry.add("spring.datasource.password", () -> "testapp");
        registry.add("spring.flyway.placeholders.cdcUser", () -> "order_cdc");
    }
}
