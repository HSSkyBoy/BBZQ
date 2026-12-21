package io.github.bbzq.feats.symbol

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRecommendFeedFieldGuardTest {
    private open class FakeHolderData
    private class FakeCardItem : FakeHolderData()
    private class FakeSupplementGroup

    private class FakeResponse {
        val items: List<FakeHolderData> = emptyList()
        val wildcardItems: List<FakeCardItem> = emptyList()
        @Suppress("unused")
        val rawItems: List<*> = emptyList<Any>()
    }

    private class FakeWrapper {
        val supplementGroups: List<FakeSupplementGroup> = emptyList()
    }

    @Test
    fun acceptsMatchingElementTypeAndRejectsSupplementGroup() {
        val itemsField = FakeResponse::class.java.getDeclaredField("items")
        val wildcardItemsField = FakeResponse::class.java.getDeclaredField("wildcardItems")
        val rawItemsField = FakeResponse::class.java.getDeclaredField("rawItems")
        val supplementField = FakeWrapper::class.java.getDeclaredField("supplementGroups")

        assertTrue(itemsField.listElementClassMatches(FakeHolderData::class.java))
        assertTrue(wildcardItemsField.listElementClassMatches(FakeHolderData::class.java))
        assertFalse(rawItemsField.listElementClassMatches(FakeHolderData::class.java))
        assertFalse(supplementField.listElementClassMatches(FakeHolderData::class.java))
    }
}
