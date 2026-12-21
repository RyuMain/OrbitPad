package com.example.orbitpad.ui.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldGuideTest {

    @Test
    fun `sections are logically ordered with Backups last`() {
        val ids = FieldGuideSections.map { it.id }
        assertEquals(
            listOf(
                "getting_started",
                "editors_tools",
                "appearance_profiles",
                "security_airlock",
                "backups_moving",
            ),
            ids,
        )
    }

    @Test
    fun `all faq entries have unique ids and non-blank content`() {
        val allEntries = FieldGuideSections.flatMap { it.items }
        assertTrue(allEntries.size >= 20)
        assertEquals(allEntries.size, allEntries.map { it.id }.distinct().size)
        allEntries.forEach { entry ->
            assertTrue("Question blank for ${entry.id}", entry.question.isNotBlank())
            assertTrue("Answer blank for ${entry.id}", entry.answer.isNotBlank())
            assertTrue("Missing question mark for ${entry.id}", entry.question.endsWith("?"))
        }
    }

    @Test
    fun `filtering by section narrows to only that section`() {
        val filtered = filterFieldGuideSections(selectedSectionId = "editors_tools", query = "")
        assertEquals(1, filtered.size)
        assertEquals("editors_tools", filtered.single().id)
    }

    @Test
    fun `searching matches keywords, questions, and answers across sections`() {
        val eraserMatches = filterFieldGuideSections(selectedSectionId = null, query = "hardness eraser")
        val eraserIds = eraserMatches.flatMap { it.items }.map { it.id }
        assertEquals(listOf("drawing-brushes-eraser"), eraserIds)

        val capsuleMatches = filterFieldGuideSections(selectedSectionId = null, query = ".orbit")
        assertTrue(capsuleMatches.flatMap { it.items }.any { it.id == "orbit-capsule-transfer" })

        val none = filterFieldGuideSections(selectedSectionId = null, query = "nonexistent-xyzzy-term")
        assertTrue(none.isEmpty())
        assertFalse(FieldGuideSections.isEmpty())
    }
}
