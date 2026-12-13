package com.hmilyld.daytrail.location

import com.hmilyld.daytrail.data.prefs.RecordingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 停放状态与「定位异常」的关系。
 *
 * 这两条是本次改动最容易留下矛盾提示的地方：
 * - 停放不需要定位，权限问题必须留到恢复采样时再报（AGENTS 4.61）；
 * - 非记录状态一律清停放，避免「已暂停 + parked=true」。
 */
class RecordingStateHolderTest {
    private val holder = RecordingStateHolder()

    @Test
    fun `parking clears a stale location issue`() {
        holder.setLocationIssue(LocationFailureReason.PERMISSION_DENIED)

        holder.setParked(true)

        assertTrue(holder.parked.value)
        assertNull("停放不需要定位，不能与「定位失败」并存", holder.locationIssue.value)
    }

    @Test
    fun `unparking keeps the issue for the resume check`() {
        holder.setParked(true)
        holder.setLocationIssue(LocationFailureReason.LOCATION_DISABLED)

        holder.setParked(false)

        // 恢复采样时 exitParking 还要靠这条 issue 决定要不要重新请求权限
        assertEquals(LocationFailureReason.LOCATION_DISABLED, holder.locationIssue.value)
    }

    @Test
    fun `leaving the recording state clears parking`() {
        holder.update(RecordingState.RECORDING)
        holder.setParked(true)

        holder.update(RecordingState.PAUSED)

        assertFalse(holder.parked.value)
    }

    @Test
    fun `update to recording does not decide the parked flag`() {
        holder.setParked(true)

        holder.update(RecordingState.RECORDING)

        // startRecording 会显式 setParked(false)；update 不该替它做决定
        assertTrue(holder.parked.value)
    }
}
