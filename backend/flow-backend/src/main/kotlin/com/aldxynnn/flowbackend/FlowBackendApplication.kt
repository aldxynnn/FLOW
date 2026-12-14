package com.aldxynnn.flowbackend

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableScheduling
class FlowBackendApplication

fun main(args: Array<String>) {
    runApplication<FlowBackendApplication>(*args)
}
