package com.aldxynnn.flowbackend.common

import com.aldxynnn.flowbackend.auth.DataSeeder
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.runner.ApplicationContextRunner

class ProductionConfigValidatorTest {

    private val runner = ApplicationContextRunner()
        .withUserConfiguration(ProductionConfigValidator::class.java, DataSeeder::class.java)

    private fun validProdProperties(): Array<String> = arrayOf(
        "spring.profiles.active=prod",
        "spring.datasource.url=jdbc:postgresql://db.internal:5432/flow",
        "spring.datasource.username=flow_app",
        "spring.datasource.password=Str0ng!Prod#Pass2026",
        "flow.jwt.secret=prod-super-secret-signing-key-with-at-least-32-bytes",
        "flow.cors.allowed-origins=https://ops.flow.example.com",
        "flow.websocket.allowed-origins=https://ops.flow.example.com"
    )

    @Test
    fun `prod profile succeeds with strong configuration and disables DataSeeder`() {
        runner.withPropertyValues(*validProdProperties())
            .run { ctx ->
                assertNull(ctx.startupFailure)
                assertNotNull(ctx.getBean(ProductionConfigValidator::class.java))
                assertEqualsZeroBeans(ctx.getBeansOfType(DataSeeder::class.java))
            }
    }

    @Test
    fun `prod profile fails fast when DB_PASSWORD is weak placeholder`() {
        val props = validProdProperties().map {
            if (it.startsWith("spring.datasource.password=")) "spring.datasource.password=change-me" else it
        }.toTypedArray()

        runner.withPropertyValues(*props)
            .run { ctx ->
                assertNotNull(ctx.startupFailure)
            }
    }

    @Test
    fun `prod profile fails fast when JWT_SECRET is short or placeholder`() {
        val props = validProdProperties().map {
            if (it.startsWith("flow.jwt.secret=")) "flow.jwt.secret=short" else it
        }.toTypedArray()

        runner.withPropertyValues(*props)
            .run { ctx ->
                assertNotNull(ctx.startupFailure)
            }
    }

    @Test
    fun `prod profile fails fast when wildcard origin is configured`() {
        val props = validProdProperties().map {
            if (it.startsWith("flow.cors.allowed-origins=")) "flow.cors.allowed-origins=*" else it
        }.toTypedArray()

        runner.withPropertyValues(*props)
            .run { ctx ->
                assertNotNull(ctx.startupFailure)
            }
    }

    @Test
    fun `prod profile fails fast when static bootstrap admin credentials are injected`() {
        runner.withPropertyValues(
            *validProdProperties(),
            "FLOW_BOOTSTRAP_ADMIN_USERNAME=admin",
            "FLOW_BOOTSTRAP_ADMIN_PASSWORD=SomeAdminPassword123!"
        ).run { ctx ->
            assertNotNull(ctx.startupFailure)
        }
    }

    private fun assertEqualsZeroBeans(beans: Map<String, DataSeeder>) {
        check(beans.isEmpty()) { "Expected DataSeeder to be disabled in prod profile, but found: $beans" }
    }
}
