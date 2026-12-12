package com.lite.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.sign

/**
 * Two cards back to back. Swipe sideways and the card turns around its vertical axis like a real card:
 * it follows the finger, and past halfway (or on a flick) it finishes the turn and shows the other face.
 * Taps still reach the visible face.
 */
class FlipCard(c: Context, private val front: View, private val back: View, private val onFlip: (Int) -> Unit) : FrameLayout(c) {
    var face = 0
        private set
    private val slop = ViewConfiguration.get(c).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var startX = 0f
    private var dragging = false
    private var blocked = false
    private var vt: VelocityTracker? = null
    private var anim: ValueAnimator? = null

    // flip this to -1f if the card turns the opposite way to your finger
    private val dirSign = 1f

    init {
        addView(front, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(back, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        cameraDistance = 8000f * c.resources.displayMetrics.density
        setFace(0)
    }

    fun setFace(f: Int) {
        anim?.cancel()
        face = f.coerceIn(0, 1)
        show(0f)
    }

    /** a = degrees turned from the current face, -180..180. Past 90 the other face shows, turned back so it is not mirrored. */
    private fun show(a: Float) {
        val past = abs(a) > 90f
        val shown = if (past) 1 - face else face
        front.visibility = if (shown == 0) VISIBLE else INVISIBLE
        back.visibility = if (shown == 1) VISIBLE else INVISIBLE
        rotationY = dirSign * (if (past) a - 180f * sign(a) else a)
    }

    /** Turns the card once on its own (used by the first-run tour). Call again to turn it back. */
    fun demoFlip() { if (dragging || anim?.isRunning == true) return; settle(0f, 180f) }

    private fun maybeStartDrag(e: MotionEvent): Boolean {
        if (dragging || blocked) return dragging
        val dx = e.rawX - downX; val dy = e.rawY - downY
        if (abs(dx) > slop && abs(dx) > abs(dy) * 1.2f) {
            dragging = true; startX = e.rawX
            vt?.recycle(); vt = VelocityTracker.obtain()
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
        return false
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; dragging = false
                blocked = anim?.isRunning == true
                if (blocked) return true // mid-turn: swallow the touch
            }
            MotionEvent.ACTION_MOVE -> if (maybeStartDrag(e)) return true
        }
        return false
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (blocked) { if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) blocked = false; return true }
        if (!dragging) {
            // no child took this touch (a face without a tap action): we get the events ourselves
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; dragging = false; blocked = anim?.isRunning == true; return true }
                MotionEvent.ACTION_MOVE -> if (!maybeStartDrag(e)) return true
                else -> return true
            }
        }
        vt?.addMovement(e)
        val w = width.coerceAtLeast(1).toFloat()
        val a = ((e.rawX - startX) / w * 180f).coerceIn(-180f, 180f)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> show(a)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                var vx = 0f
                vt?.let { it.computeCurrentVelocity(1000); vx = it.xVelocity; it.recycle() }; vt = null
                val dir = if (abs(a) > 20f) sign(a) else sign(vx)
                val flick = abs(vx) > 1100f && sign(vx) == dir && abs(a) > 8f
                val finish = e.actionMasked == MotionEvent.ACTION_UP && dir != 0f && (abs(a) > 75f || flick)
                settle(a, if (finish) dir * 180f else 0f)
            }
        }
        return true
    }

    private fun settle(from: Float, to: Float) {
        anim?.cancel()
        anim = ValueAnimator.ofFloat(from, to).apply {
            duration = (140 + 260 * abs(to - from) / 180f).toLong()
            interpolator = DecelerateInterpolator(1.3f)
            addUpdateListener { show(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(a: Animator) { cancelled = true }
                override fun onAnimationEnd(a: Animator) {
                    if (cancelled) return
                    if (abs(to) > 90f) {
                        face = 1 - face
                        show(0f)
                        onFlip(face)
                    } else show(0f)
                }
            })
            start()
        }
    }
}
