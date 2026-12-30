package com.example.promo70.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionSetTest {

    @Test
    fun star_allowsAnything() {
        val permissions = PermissionSet(setOf("*"))
        assertTrue(permissions.allows("sales.quote.read"))
        assertTrue(permissions.allows("rbac.manage"))
    }

    @Test
    fun moduleWildcard_allowsOnlyThatModule() {
        val permissions = PermissionSet(setOf("catalog.*"))
        assertTrue(permissions.allows("catalog.product.read"))
        assertFalse(permissions.allows("sales.quote.read"))
    }

    @Test
    fun actionWildcard_matchesThirdSegment() {
        val permissions = PermissionSet(setOf("*.*.read"))
        assertTrue(permissions.allows("sales.quote.read"))
        assertFalse(permissions.allows("sales.quote.create"))
        assertFalse(permissions.allows("rbac.manage"))
    }

    @Test
    fun exactMatch() {
        val permissions = PermissionSet(setOf("sales.quote.create"))
        assertTrue(permissions.allows("sales.quote.create"))
        assertFalse(permissions.allows("sales.quote.read"))
    }

    @Test
    fun none_allowsNothing() {
        assertFalse(PermissionSet.NONE.allows("sales.quote.read"))
        assertFalse(PermissionSet.NONE.allows("*"))
    }
}
