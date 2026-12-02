package com.aldxynnn.flowbackend.integration

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.postgresql.PostgreSQLContainer

@TestConfiguration(proxyBeanMethods = false)
class PostgresTestContainerConfig {

    @Bean
    @ServiceConnection
    fun postgresContainer(): PostgreSQLContainer = container

    companion object {
        private val container: PostgreSQLContainer = PostgreSQLContainer("postgres:18-alpine").apply {
            withDatabaseName("flow")
            withUsername("postgres")
            withPassword("test-postgres-password")
            start()
        }
    }
}
