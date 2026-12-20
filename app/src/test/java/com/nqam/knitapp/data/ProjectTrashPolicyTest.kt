package com.nqam.knitapp.data

import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.domain.model.TrashedProject
import com.nqam.knitapp.ui.screens.AppTab
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectTrashPolicyTest {

    @Test
    fun `purgeExpired retains projects under 30 days and removes 30-day expired entries`() {
        val now = 1_700_000_000_000L
        val day = ProjectTrashPolicy.DAY_MILLIS

        val fresh = TrashedProject(SweaterProject(id = "fresh", name = "Fresh"), deletedAtMillis = now)
        val day29 = TrashedProject(SweaterProject(id = "d29", name = "Day 29"), deletedAtMillis = now - 29 * day)
        val day30 = TrashedProject(SweaterProject(id = "d30", name = "Day 30"), deletedAtMillis = now - 30 * day)
        val day45 = TrashedProject(SweaterProject(id = "d45", name = "Day 45"), deletedAtMillis = now - 45 * day)

        val kept = ProjectTrashPolicy.purgeExpired(listOf(fresh, day29, day30, day45), nowMillis = now)
        assertEquals(listOf("fresh", "d29"), kept.map { it.project.id })
    }

    @Test
    fun `daysRemaining calculates remaining retention days accurately`() {
        val now = 1_700_000_000_000L
        val day = ProjectTrashPolicy.DAY_MILLIS

        assertEquals(30, ProjectTrashPolicy.daysRemaining(now, now))
        assertEquals(15, ProjectTrashPolicy.daysRemaining(now - 15 * day, now))
        assertEquals(1, ProjectTrashPolicy.daysRemaining(now - 29 * day, now))
        assertEquals(0, ProjectTrashPolicy.daysRemaining(now - 30 * day, now))
    }

    @Test
    fun `projects tab is first and designer tab is second`() {
        assertEquals(AppTab.PROJECTS, AppTab.entries.first())
        assertEquals(AppTab.DESIGNER, AppTab.entries[1])
    }
}
