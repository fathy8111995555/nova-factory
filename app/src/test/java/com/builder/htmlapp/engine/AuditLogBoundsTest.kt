package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class AuditLogBoundsTest {
    private fun entry(step: Int) = AuditEntry(step, "tap", Risk.SAFE, true)

    @Test(expected = IllegalArgumentException::class)
    fun zeroCapacityIsRejectedAtConstruction() { AuditLog(0) }

    @Test(expected = IllegalArgumentException::class)
    fun negativeCapacityIsRejectedAtConstruction() { AuditLog(-1) }

    @Test fun capacityOneKeepsOnlyLatestEntry() {
        val log = AuditLog(1)
        for (i in 1..100) log.record(entry(i))
        assertEquals(listOf(entry(100)), log.all())
    }

    @Test fun evictionPreservesChronologicalOrder() {
        val log = AuditLog(3)
        for (i in 1..100) log.record(entry(i))
        assertEquals(listOf(entry(98), entry(99), entry(100)), log.all())
    }

    @Test fun snapshotDoesNotChangeAfterLaterWrites() {
        val log = AuditLog(2)
        log.record(entry(1))
        val snapshot = log.all()
        log.record(entry(2))
        log.record(entry(3))
        assertEquals(listOf(entry(1)), snapshot)
        assertEquals(listOf(entry(2), entry(3)), log.all())
    }

    @Test fun defaultCapacityStaysBounded() {
        val log = AuditLog()
        for (i in 1..1000) log.record(entry(i))
        assertEquals(200, log.all().size)
        assertEquals(801, log.all().first().step)
        assertEquals(1000, log.all().last().step)
    }
}
