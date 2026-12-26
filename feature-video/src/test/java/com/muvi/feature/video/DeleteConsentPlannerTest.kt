package com.muvi.feature.video

import com.muvi.core.common.DeleteItemKind
import com.muvi.core.common.DeletePlanItem
import com.muvi.core.common.nextDeleteConsentGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeleteConsentPlannerTest {

    @Test
    fun `non-owned items need one consent batch before any delete on Android 11 plus`() {
        val items = listOf(
            DeletePlanItem("owned", DeleteItemKind.OWNED),
            DeletePlanItem("a", DeleteItemKind.NEEDS_CONSENT),
            DeletePlanItem("b", DeleteItemKind.NEEDS_CONSENT),
            DeletePlanItem("file", DeleteItemKind.DIRECT),
        )
        assertEquals(listOf("a", "b"), nextDeleteConsentGroup(items, sdkInt = 34))
    }

    @Test
    fun `consent batch never mixes volumes`() {
        val items = listOf(
            DeletePlanItem("a", DeleteItemKind.NEEDS_CONSENT, volume = "external"),
            DeletePlanItem("sd", DeleteItemKind.NEEDS_CONSENT, volume = "1234-5678"),
            DeletePlanItem("b", DeleteItemKind.NEEDS_CONSENT, volume = "external"),
        )
        assertEquals(listOf("a", "b"), nextDeleteConsentGroup(items, sdkInt = 34))
        // After the first volume is consented (rows gone), the next round asks for the SD card.
        val afterFirst = items.map {
            if (it.volume == "external") it.copy(kind = DeleteItemKind.ALREADY_GONE) else it
        }
        assertEquals(listOf("sd"), nextDeleteConsentGroup(afterFirst, sdkInt = 34))
    }

    @Test
    fun `owned gone and direct items proceed without consent`() {
        val items = listOf(
            DeletePlanItem("owned", DeleteItemKind.OWNED),
            DeletePlanItem("gone", DeleteItemKind.ALREADY_GONE),
            DeletePlanItem("file", DeleteItemKind.DIRECT),
        )
        assertNull(nextDeleteConsentGroup(items, sdkInt = 34))
    }

    @Test
    fun `pre Android 11 uses recoverable exception flow not batch consent`() {
        val items = listOf(DeletePlanItem("a", DeleteItemKind.NEEDS_CONSENT))
        assertNull(nextDeleteConsentGroup(items, sdkInt = 29))
        assertNull(nextDeleteConsentGroup(items, sdkInt = 26))
    }
}
