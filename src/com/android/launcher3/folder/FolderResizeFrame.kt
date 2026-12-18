/*
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.launcher3.folder

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.graphics.ColorUtils
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.AppWidgetResizeFrameBase
import com.android.launcher3.CellLayout
import com.android.launcher3.DropTarget.DragObject
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherAnimUtils.LAYOUT_HEIGHT
import com.android.launcher3.LauncherAnimUtils.LAYOUT_WIDTH
import com.android.launcher3.R
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.dragndrop.DragController
import com.android.launcher3.dragndrop.DragLayer
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.util.Themes
import com.android.launcher3.views.BaseDragLayer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Interactive HyperOS 4-style drag-resize frame for home screen [FolderIcon]s.
 *
 * Lets the user drag any of the 4 edges or the bottom-right corner grip directly on the workspace
 * to expand or shrink a folder freely across grid cells (e.g. 1x1, 2x1, 1x2, 3x1, 2x2, 3x2, ...),
 * live-reflowing surrounding icons via [CellLayout.createAreaForResize] and updating the folder's
 * preview icons in real time.
 */
class FolderResizeFrame(
    context: Context,
    private val folderIcon: FolderIcon,
    private val cellLayout: CellLayout,
    private val dragLayer: DragLayer,
) : AppWidgetResizeFrameBase(context), DragController.DragSessionListener {

    private val launcher: Launcher = Launcher.getLauncher(context)
    private val density: Float = resources.displayMetrics.density

    private val framePaddingPx: Int = (10f * density).roundToInt()
    private val handleHitZonePx: Int = (28f * density).roundToInt()
    private val cornerHitZonePx: Int = (42f * density).roundToInt()
    private val strokeWidthPx: Float = 2.5f * density
    private val pillLongPx: Float = 22f * density
    private val pillShortPx: Float = 5f * density
    private val cornerGripStrokePx: Float = 4.5f * density

    private val accentColor: Int = Themes.getAttrColor(context, R.attr.workspaceAccentColor)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
        color = accentColor
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ColorUtils.setAlphaComponent(accentColor, 26)
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = accentColor
    }
    private val handleOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = ColorUtils.setAlphaComponent(Color.WHITE, 210)
    }
    private val cornerGripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = cornerGripStrokePx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = accentColor
    }
    private val cornerGripInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = ColorUtils.setAlphaComponent(Color.WHITE, 230)
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = accentColor
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 12f * density
        isFakeBoldText = true
        color = if (ColorUtils.calculateLuminance(accentColor) > 0.5) Color.BLACK else Color.WHITE
    }

    private val frameRect = RectF()
    private val handleRect = RectF()
    private val badgeRect = RectF()
    private val cornerArcRect = RectF()
    private val hitRect = Rect()
    private val tempRect = Rect()
    private val previewBounds = Rect()
    private val exclusionRects = listOf(Rect(), Rect())

    private val directionVector = IntArray(2)
    private val lastDirectionVector = IntArray(2)

    private var isLeftBorderActive = false
    private var isRightBorderActive = false
    private var isTopBorderActive = false
    private var isBottomBorderActive = false
    private var isDraggingHandle = false

    private var minHSpan = 1
    private var minVSpan = 1
    private var maxHSpan = min(cellLayout.countX, MAX_FOLDER_SPAN)
    private var maxVSpan = min(cellLayout.countY, MAX_FOLDER_SPAN)

    private var baselineLeft = 0
    private var baselineRight = 0
    private var baselineTop = 0
    private var baselineBottom = 0
    private var minDeltaX = 0
    private var maxDeltaX = 0
    private var minDeltaY = 0
    private var maxDeltaY = 0

    private var runningHInc = 0
    private var runningVInc = 0
    private var deltaX = 0
    private var deltaY = 0
    private var deltaXAddOn = 0
    private var deltaYAddOn = 0
    private var xDown = 0
    private var yDown = 0

    private var currentCornerRadiusPx: Float = 24f * density
    private var hasPendingChanges = false
    private var snapAnimator: AnimatorSet? = null

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        elevation = 4f * density
        launcher.dragController.addDragSessionListener(this)

        val info = folderIcon.tag as? FolderInfo
        if (info != null) {
            val presenterPos = launcher.cellPosMapper.mapModelToPresenter(info)
            (folderIcon.layoutParams as? CellLayoutLayoutParams)?.apply {
                cellX = presenterPos.cellX
                tmpCellX = presenterPos.cellX
                cellY = presenterPos.cellY
                tmpCellY = presenterPos.cellY
                cellHSpan = max(1, info.spanX)
                cellVSpan = max(1, info.spanY)
                isLockedToGrid = true
            }
        }
    }

    override fun getViewForAccessibility(): View = folderIcon

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        exclusionRects[0].set(0, 0, handleHitZonePx, height)
        exclusionRects[1].set(max(0, width - handleHitZonePx), 0, width, height)
        systemGestureExclusionRects = exclusionRects
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = framePaddingPx.toFloat()
        if (width <= inset * 2f || height <= inset * 2f) return

        frameRect.set(inset, inset, width - inset, height - inset)
        val radius = currentCornerRadiusPx.coerceIn(
            14f * density,
            min(frameRect.width(), frameRect.height()) * 0.45f
        )

        canvas.drawRoundRect(frameRect, radius, radius, fillPaint)
        canvas.drawRoundRect(frameRect, radius, radius, borderPaint)

        // Edge pill handles (left, top, right, bottom)
        drawEdgePill(canvas, frameRect.left, frameRect.centerY(), vertical = true)
        drawEdgePill(canvas, frameRect.right, frameRect.centerY(), vertical = true)
        drawEdgePill(canvas, frameRect.centerX(), frameRect.top, vertical = false)
        drawEdgePill(canvas, frameRect.centerX(), frameRect.bottom, vertical = false)

        // Signature HyperOS 4 bottom-right curved corner drag grip
        drawBottomRightCornerGrip(canvas, frameRect, radius)

        // Floating size pill while actively dragging
        if (isDraggingHandle) {
            val label = "${folderIcon.activeSpanX} × ${folderIcon.activeSpanY}"
            val textW = badgeTextPaint.measureText(label)
            val padH = 11f * density
            val badgeH = 24f * density
            val badgeW = textW + padH * 2f
            val cx = frameRect.centerX()
            val top = max(2f * density, frameRect.top - badgeH * 0.55f)
            badgeRect.set(cx - badgeW / 2f, top, cx + badgeW / 2f, top + badgeH)
            canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, badgeBgPaint)
            val fm = badgeTextPaint.fontMetrics
            val textY = badgeRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(label, cx, textY, badgeTextPaint)
        }
    }

    private fun drawEdgePill(canvas: Canvas, cx: Float, cy: Float, vertical: Boolean) {
        val hw = (if (vertical) pillShortPx else pillLongPx) / 2f
        val hh = (if (vertical) pillLongPx else pillShortPx) / 2f
        val r = pillShortPx / 2f
        handleRect.set(cx - hw, cy - hh, cx + hw, cy + hh)
        canvas.drawRoundRect(handleRect, r, r, handlePaint)
        canvas.drawRoundRect(handleRect, r, r, handleOutlinePaint)
    }

    private fun drawBottomRightCornerGrip(canvas: Canvas, rect: RectF, radius: Float) {
        // Exact concentric circular arc matching drawRoundRect(rect, radius, radius):
        // bottom-right corner circle is centered at (rect.right - radius, rect.bottom - radius)
        // with radius = radius, spanning 0 deg (right edge) to 90 deg (bottom edge).
        val cx = rect.right - radius
        val cy = rect.bottom - radius
        cornerArcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(cornerArcRect, 6f, 78f, false, cornerGripPaint)
        canvas.drawArc(cornerArcRect, 6f, 78f, false, cornerGripInnerPaint)
    }

    private fun handleTouchDown(ev: MotionEvent): Boolean {
        val x = ev.x.toInt()
        val y = ev.y.toInt()
        getHitRect(hitRect)
        // Allow a small outer tolerance around the frame padding while strictly rejecting
        // touches outside the folder so tapping anywhere outside exits resize mode.
        val slop = (6f * density).roundToInt()
        hitRect.inset(-slop, -slop)
        if (!hitRect.contains(x, y)) return false
        if (beginResizeIfPointInRegion(x - left, y - top)) {
            xDown = x
            yDown = y
            return true
        }
        return false
    }

    private fun beginResizeIfPointInRegion(x: Int, y: Int): Boolean {
        val inRightCorner =
            x >= width - cornerHitZonePx && y >= height - cornerHitZonePx
        if (inRightCorner) {
            isLeftBorderActive = false
            isTopBorderActive = false
            isRightBorderActive = true
            isBottomBorderActive = true
        } else {
            val nearLeft = x < handleHitZonePx
            val nearRight = x > width - handleHitZonePx
            val nearTop = y < handleHitZonePx
            val nearBottom = y > height - handleHitZonePx

            isLeftBorderActive = nearLeft && !nearRight
            isRightBorderActive = nearRight
            isTopBorderActive = nearTop && !nearBottom
            isBottomBorderActive = nearBottom
        }

        val active = isLeftBorderActive || isRightBorderActive || isTopBorderActive || isBottomBorderActive
        if (!active) return false

        snapAnimator?.cancel()
        val minBox = framePaddingPx * 2 + (36f * density).roundToInt()
        baselineLeft = left
        baselineRight = right
        baselineTop = top
        baselineBottom = bottom

        when {
            isLeftBorderActive -> {
                minDeltaX = -left
                maxDeltaX = width - minBox
            }
            isRightBorderActive -> {
                minDeltaX = minBox - width
                maxDeltaX = dragLayer.width - right
            }
            else -> {
                minDeltaX = 0
                maxDeltaX = 0
            }
        }
        when {
            isTopBorderActive -> {
                minDeltaY = -top
                maxDeltaY = height - minBox
            }
            isBottomBorderActive -> {
                minDeltaY = minBox - height
                maxDeltaY = dragLayer.height - bottom
            }
            else -> {
                minDeltaY = 0
                maxDeltaY = 0
            }
        }

        isDraggingHandle = true
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        invalidate()
        return true
    }

    private fun visualizeResizeForDelta(dx: Int, dy: Int) {
        deltaX = dx.coerceIn(minDeltaX, maxDeltaX)
        deltaY = dy.coerceIn(minDeltaY, maxDeltaY)

        val lp = layoutParams as BaseDragLayer.LayoutParams
        val newLeft = if (isLeftBorderActive) baselineLeft + deltaX else baselineLeft
        val newRight = if (isRightBorderActive) baselineRight + deltaX else baselineRight
        val newTop = if (isTopBorderActive) baselineTop + deltaY else baselineTop
        val newBottom = if (isBottomBorderActive) baselineBottom + deltaY else baselineBottom

        lp.x = newLeft
        lp.width = max(1, newRight - newLeft)
        lp.y = newTop
        lp.height = max(1, newBottom - newTop)

        resizeFolderIfNeeded(commit = false)
        requestLayout()
        invalidate()
    }

    private fun resizeFolderIfNeeded(commit: Boolean) {
        val wlp = folderIcon.layoutParams as? CellLayoutLayoutParams ?: return
        val info = folderIcon.tag as? FolderInfo ?: return

        val dp = launcher.deviceProfile
        val xThreshold = (cellLayout.cellWidth + dp.workspaceProfile.cellLayoutBorderSpacePx.x).toFloat()
        val yThreshold = (cellLayout.cellHeight + dp.workspaceProfile.cellLayoutBorderSpacePx.y).toFloat()
        if (xThreshold <= 0f || yThreshold <= 0f) return

        val hSpanInc = getSpanIncrement((deltaX + deltaXAddOn) / xThreshold - runningHInc)
        val vSpanInc = getSpanIncrement((deltaY + deltaYAddOn) / yThreshold - runningVInc)

        if (!commit && hSpanInc == 0 && vSpanInc == 0) return

        directionVector[0] = 0
        directionVector[1] = 0

        val origCellX = if (wlp.useTmpCoords) wlp.tmpCellX else wlp.cellX
        val origCellY = if (wlp.useTmpCoords) wlp.tmpCellY else wlp.cellY
        val origSpanX = wlp.cellHSpan
        val origSpanY = wlp.cellVSpan

        val (cellX, spanX, hSpanDelta) = applySpanDelta(
            start = origCellX,
            size = origSpanX,
            moveStart = isLeftBorderActive,
            moveEnd = isRightBorderActive,
            delta = hSpanInc,
            minSize = minHSpan,
            maxSize = maxHSpan,
            maxEnd = cellLayout.countX,
        )
        if (hSpanDelta != 0) {
            directionVector[0] = if (isLeftBorderActive) -1 else 1
        }

        val (cellY, spanY, vSpanDelta) = applySpanDelta(
            start = origCellY,
            size = origSpanY,
            moveStart = isTopBorderActive,
            moveEnd = isBottomBorderActive,
            delta = vSpanInc,
            minSize = minVSpan,
            maxSize = maxVSpan,
            maxEnd = cellLayout.countY,
        )
        if (vSpanDelta != 0) {
            directionVector[1] = if (isTopBorderActive) -1 else 1
        }

        if (!commit && hSpanDelta == 0 && vSpanDelta == 0) return

        if (commit) {
            directionVector[0] = lastDirectionVector[0]
            directionVector[1] = lastDirectionVector[1]
        } else {
            lastDirectionVector[0] = directionVector[0]
            lastDirectionVector[1] = directionVector[1]
        }

        val solved = cellLayout.createAreaForResize(
            cellX,
            cellY,
            spanX,
            spanY,
            folderIcon,
            directionVector,
            commit,
        )

        if (solved) {
            val sizeChanged = wlp.cellHSpan != spanX || wlp.cellVSpan != spanY
            val posChanged = origCellX != cellX || origCellY != cellY

            wlp.tmpCellX = cellX
            wlp.tmpCellY = cellY
            wlp.cellHSpan = spanX
            wlp.cellVSpan = spanY
            runningHInc += hSpanDelta
            runningVInc += vSpanDelta

            if (commit) {
                wlp.cellX = cellX
                wlp.cellY = cellY
                wlp.useTmpCoords = false
            }

            info.spanX = spanX
            info.spanY = spanY
            val modelPos = launcher.cellPosMapper.mapPresenterToModel(
                cellX,
                cellY,
                info.screenId,
                info.container,
            )
            info.cellX = modelPos.cellX
            info.cellY = modelPos.cellY

            if (sizeChanged || posChanged) {
                hasPendingChanges = true
                if (!commit && sizeChanged) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }

            folderIcon.invalidatePreviewDrawingParams()
            if (commit) {
                launcher.modelWriter.updateItemInDatabase(info)
                hasPendingChanges = false
            }
        }
    }

    private data class SpanResult(val start: Int, val size: Int, val deltaApplied: Int)

    private fun applySpanDelta(
        start: Int,
        size: Int,
        moveStart: Boolean,
        moveEnd: Boolean,
        delta: Int,
        minSize: Int,
        maxSize: Int,
        maxEnd: Int,
    ): SpanResult {
        var newStart = if (moveStart) start + delta else start
        var newEnd = if (moveEnd) start + size + delta else start + size
        newStart = newStart.coerceAtLeast(0)
        newEnd = newEnd.coerceAtMost(maxEnd)

        if (newEnd - newStart < minSize) {
            if (moveStart) newStart = newEnd - minSize
            else if (moveEnd) newEnd = newStart + minSize
        }
        if (newEnd - newStart > maxSize) {
            if (moveStart) newStart = newEnd - maxSize
            else if (moveEnd) newEnd = newStart + maxSize
        }

        val newSize = newEnd - newStart
        val applied = if (moveEnd) newSize - size else size - newSize
        return SpanResult(newStart, newSize, applied)
    }

    private fun getSnappedRectRelativeToDragLayer(out: Rect) {
        dragLayer.getDescendantRectRelativeToSelf(folderIcon, out)
        val bg = folderIcon.folderBackground
        bg.getBounds(previewBounds)
        if (!previewBounds.isEmpty) {
            val scaleX = if (folderIcon.width > 0) out.width().toFloat() / folderIcon.width else 1f
            val scaleY = if (folderIcon.height > 0) out.height().toFloat() / folderIcon.height else 1f
            val left = out.left + (previewBounds.left * scaleX).roundToInt()
            val top = out.top + (previewBounds.top * scaleY).roundToInt()
            val right = out.left + (previewBounds.right * scaleX).roundToInt()
            val bottom = out.top + (previewBounds.bottom * scaleY).roundToInt()
            out.set(left, top, right, bottom)
            currentCornerRadiusPx = bg.roundedCornerRadiusPx * min(scaleX, scaleY)
        }
        out.inset(-framePaddingPx, -framePaddingPx)
    }

    private fun snapToFolder(animate: Boolean) {
        getSnappedRectRelativeToDragLayer(tempRect)
        val newX = tempRect.left
        val newY = tempRect.top
        val newW = max(1, tempRect.width())
        val newH = max(1, tempRect.height())
        val lp = layoutParams as BaseDragLayer.LayoutParams

        if (!animate) {
            lp.x = newX
            lp.y = newY
            lp.width = newW
            lp.height = newH
            requestLayout()
            invalidate()
        } else {
            snapAnimator?.cancel()
            val lpAnim = ObjectAnimator.ofPropertyValuesHolder(
                lp,
                PropertyValuesHolder.ofInt(LAYOUT_WIDTH, lp.width, newW),
                PropertyValuesHolder.ofInt(LAYOUT_HEIGHT, lp.height, newH),
                PropertyValuesHolder.ofInt(BaseDragLayer.LAYOUT_X, lp.x, newX),
                PropertyValuesHolder.ofInt(BaseDragLayer.LAYOUT_Y, lp.y, newY),
            ).apply {
                addUpdateListener {
                    requestLayout()
                    invalidate()
                }
            }
            snapAnimator = AnimatorSet().apply {
                duration = SNAP_DURATION_MS
                interpolator = DecelerateInterpolator(1.6f)
                play(lpAnim)
                start()
            }
        }
    }

    private fun onTouchUp() {
        isDraggingHandle = false
        resizeFolderIfNeeded(commit = true)
        runningHInc = 0
        runningVInc = 0
        deltaXAddOn = 0
        deltaYAddOn = 0
        deltaX = 0
        deltaY = 0
        isLeftBorderActive = false
        isRightBorderActive = false
        isTopBorderActive = false
        isBottomBorderActive = false

        invalidate()
        post { snapToFolder(animate = true) }
    }

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (launcher.dragController.isDragging) return false
        if (ev.action == MotionEvent.ACTION_DOWN) {
            if (handleTouchDown(ev)) {
                return true
            }
            close(true)
            return true
        }
        return isDraggingHandle
    }

    override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
        if (launcher.dragController.isDragging) return false
        val action = ev.action
        val x = ev.x.toInt()
        val y = ev.y.toInt()

        when (action) {
            MotionEvent.ACTION_DOWN -> return handleTouchDown(ev)
            MotionEvent.ACTION_MOVE -> {
                if (isDraggingHandle) {
                    visualizeResizeForDelta(x - xDown, y - yDown)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDraggingHandle) {
                    visualizeResizeForDelta(x - xDown, y - yDown)
                    onTouchUp()
                    return true
                }
            }
        }
        return false
    }

    private fun markOpen() {
        mIsOpen = true
    }

    override fun handleClose(animate: Boolean) {
        if (!mIsOpen && parent == null) return
        mIsOpen = false
        snapAnimator?.cancel()
        launcher.dragController.removeDragSessionListener(this)
        if (hasPendingChanges || isDraggingHandle) {
            isDraggingHandle = false
            resizeFolderIfNeeded(commit = true)
        }
        dragLayer.removeView(this)
    }

    override fun onDragSessionStart(dragObject: DragObject, options: DragOptions) {
        close(false)
    }

    companion object {
        private const val MAX_FOLDER_SPAN = 4
        private const val SNAP_DURATION_MS = 160L
        private const val RESIZE_THRESHOLD = 0.52f

        private fun getSpanIncrement(deltaFrac: Float): Int {
            return if (abs(deltaFrac) > RESIZE_THRESHOLD) {
                deltaFrac.roundToInt()
            } else {
                0
            }
        }

        @JvmStatic
        fun showForFolder(folderIcon: FolderIcon?, cellLayout: CellLayout) {
            if (folderIcon == null || folderIcon.parent == null) return
            val launcher = Launcher.getLauncher(cellLayout.context)
            val dragLayer = launcher.dragLayer

            AbstractFloatingView.closeAllOpenViews(launcher)

            val frame = FolderResizeFrame(
                context = launcher,
                folderIcon = folderIcon,
                cellLayout = cellLayout,
                dragLayer = dragLayer,
            )
            val lp = BaseDragLayer.LayoutParams(0, 0).apply {
                customPosition = true
            }
            frame.layoutParams = lp
            frame.tag = folderIcon.tag
            dragLayer.addView(frame)
            frame.markOpen()
            frame.post { frame.snapToFolder(animate = false) }
        }
    }
}
