package com.hmilyld.daytrail.data.repo

import com.hmilyld.daytrail.data.db.entity.LabelSource
import com.hmilyld.daytrail.data.db.entity.PlaceRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceRoleLabelsTest {
    private val labels = PlaceRoleLabels(home = "家", work = "公司")

    @Test
    fun `assigned roles have a name`() {
        assertEquals("家", labels.of(PlaceRole.HOME))
        assertEquals("公司", labels.of(PlaceRole.WORK))
    }

    @Test
    fun `no role has no name`() {
        assertNull(labels.of(PlaceRole.NONE))
    }

    @Test
    fun `auto names are replaced by the role name`() {
        // 「大世界(地铁站)」标成家之后，时间轴上该显示「家」
        assertTrue(labels.shouldRelabel(LabelSource.AUTO))
        assertTrue(labels.shouldRelabel(LabelSource.UNNAMED))
        assertTrue(labels.shouldRelabel(LabelSource.REUSED))
    }

    @Test
    fun `a name the user typed is never replaced`() {
        // 用户管家里叫「香樟公寓」，标成家之后仍然叫香樟公寓
        assertFalse(labels.shouldRelabel(LabelSource.MANUAL))
    }

    @Test
    fun `assignable roles are ordered for the segmented control`() {
        assertEquals(
            listOf(PlaceRole.NONE, PlaceRole.HOME, PlaceRole.WORK),
            PlaceRole.assignable,
        )
    }
}
