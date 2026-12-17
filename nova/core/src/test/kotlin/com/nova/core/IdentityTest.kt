package com.nova.core

import org.junit.Assert.*
import org.junit.Test

class IdentityTest {

    @Test fun theBlockSaysWhoNovaIs() {
        val block = Identity.block()
        assertTrue(block.contains("نوفا"))
        assertTrue(block.contains("مصري"))
        assertTrue(block.length > 80)
    }

    /** The whole point: the identity does not carry the name of whoever is answering. */
    @Test fun theBlockNamesNoProviderAndNoModel() {
        assertEquals(emptyList<String>(), Identity.leaks())
    }

    /** Same input, same text - so two providers cannot drift apart. */
    @Test fun theBlockIsTheSameEveryTime() {
        assertEquals(Identity.block(), Identity.block())
    }
}
