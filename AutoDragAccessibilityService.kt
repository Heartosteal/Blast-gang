package com.blockblast.helper.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * AccessibilityService 기반 자동 드래그 실행기.
 * 하단 블록 위치에서 보드 목표 셀까지 부드럽게 이동한 뒤 짧게 정지(스냅 안정화) 후 터치를 뗀다.
 */
class AutoDragAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 제스처 디스패치 전용
    }

    override fun onInterrupt() {
        // 서비스 중단 시 호출
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
    }

    suspend fun performBlockDrag(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        moveDurationMs: Long = 280L,
        holdDurationMs: Long = 70L
    ): Boolean {
        val moved = dispatchStroke(
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            durationMs = moveDurationMs,
            willContinue = true,
            prevStroke = null
        ) ?: return false

        val completed = dispatchStroke(
            startX = endX,
            startY = endY,
            endX = endX,
            endY = endY,
            durationMs = holdDurationMs,
            willContinue = false,
            prevStroke = moved
        )
        return completed != null
    }

    private suspend fun dispatchStroke(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        willContinue: Boolean,
        prevStroke: GestureDescription.StrokeDescription?
    ): GestureDescription.StrokeDescription? = suspendCancellableCoroutine { cont ->
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = if (prevStroke == null) {
            GestureDescription.StrokeDescription(path, 0L, durationMs, willContinue)
        } else {
            prevStroke.continueStroke(path, 0L, durationMs, willContinue)
        }

        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(stroke)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(null)
                }
            },
            null
        )

        if (!dispatched && cont.isActive) {
            cont.resume(null)
        }
    }

    companion object {
        @Volatile
        var instance: AutoDragAccessibilityService? = null
            private set
    }
}
