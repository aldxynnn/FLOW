package com.aldxynnn.flowbackend.common

import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/**
 * Runs [action] only after the surrounding Spring transaction commits.
 * Executes immediately when invoked outside an active transaction (e.g., unit tests).
 */
fun runAfterCommit(action: () -> Unit) {
    if (TransactionSynchronizationManager.isSynchronizationActive() &&
        TransactionSynchronizationManager.isActualTransactionActive()
    ) {
        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCommit() {
                    action()
                }
            }
        )
    } else {
        action()
    }
}
