package io.github.mejdi14.oddscroll.hangerrail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.mejdi14.oddscroll.internal.clamped
import io.github.mejdi14.oddscroll.internal.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/** Seconds for a coasting rail to lose all but a third of its speed. */
private const val COAST_SECONDS = 0.9f

/** The fastest the rail is driven, in hangers a second. */
private const val MAX_SPEED = 7f

/** Speed under which the rail counts as stopped, and under which it can settle. */
private const val STILL = 0.01f
private const val SETTLE_SPEED = 0.35f

/** How hard the rail is pulled to a hanger it is sent to, critically damped. */
private const val TRAVEL_RATE = 4.2f

/** The fastest it goes there, so a trip half way round is watched and not a blur. */
private const val TRAVEL_SPEED = 2.4f

/*
 * The swing. At a steady pace the reference's tickets hang back at a steady
 * angle — 13° at 0.8 hangers a second, 27° at 1.6 — and when the rail stops
 * they come back through upright once before they hang still: a loose spring
 * after a target that goes with the speed.
 */
private const val SWING_LIMIT = 0.5f
private const val SWING_SPEED = 1.4f
private const val SWING_RATE = 2f * PI.toFloat() * 0.85f
private const val SWING_DAMPING = 0.34f

/** How far, in radians, a hanger stirs while nothing else moves it. */
private const val STIR = 0.011f

/** Where the reference opens: a little to one side, the eye just under the rail. */
internal const val START_YAW = -0.2f
internal const val START_PITCH = 0.058f
private const val MIN_PITCH = -0.05f
private const val MAX_PITCH = 0.6f

/** Seconds for a thrown orbit to lose all but a third of its speed. */
private const val ORBIT_SECONDS = 0.3f

/** Drag samples kept to read a throw off the end of a gesture. */
private const val SAMPLES = 6

/** Longest a sample stays worth counting towards the throw, in seconds. */
private const val WINDOW = 0.1f

/**
 * Creates and remembers a [HangerRailScrollState].
 *
 * @param initialIndex the item that starts at the front of the rail.
 */
@Composable
fun rememberHangerRailScrollState(initialIndex: Int = 0): HangerRailScrollState =
    remember { HangerRailScrollState(initialIndex) }

/**
 * How far the rail has run, how each hanger on it is swinging, and where the
 * rail is looked at from.
 *
 * The rail is one number, [position], in hangers: hanger `i` stands
 * `i - position` places along from the front, the near end of the loop.
 */
class HangerRailScrollState internal constructor(initialIndex: Int = 0) {

    /** Hangers the rail has run. Unbounded; wrapped only when one is drawn. */
    internal var position = initialIndex.toFloat()
        private set

    /** How many items the host gave, and how many hangers carry them. */
    internal var itemCount = 1
    internal var slotCount = 1
        set(value) {
            if (field == value && angle.size == value) return
            field = value
            angle = FloatArray(value)
            rate = FloatArray(value)
        }

    /** Multiplies the swing; set by the style from its parameter. */
    internal var swing = 1f

    /** Whether a coasting rail stops with a hanger at the front. */
    internal var settle = false

    private var frontIndex by mutableIntStateOf(initialIndex)

    /** Index of the item at the front of the rail. It changes as hangers pass. */
    val currentIndex: Int get() = wrapHanger(frontIndex, itemCount)

    /** The hanger nearest the front, unwrapped. */
    internal val currentSlot: Int get() = position.roundToInt()

    internal var dragging by mutableStateOf(false)
        private set
    private var moving by mutableStateOf(false)

    /** True while the rail is dragged, coasting or running to a hanger. */
    val isScrollInProgress: Boolean get() = dragging || moving

    /** How far round the rail it is seen from, in radians; 0 looks down its length. */
    var yaw by mutableFloatStateOf(START_YAW)
        private set

    /** How far up it is seen from, in radians; 0 is level. */
    var pitch by mutableFloatStateOf(START_PITCH)
        private set

    /** Bumped once per frame, so the rail repaints while anything moves. */
    internal var tick by mutableIntStateOf(0)
        private set

    private var velocity = 0f
    private var target = Float.NaN
    private var clock = 0f

    /** [position] as of the last frame. */
    private var drawnAt = position

    private var orbiting = false
    private var yawRate = 0f
    private var pitchRate = 0f
    private var viewTarget = false

    private var angle = FloatArray(1)
    private var rate = FloatArray(1)

    private val at = FloatArray(SAMPLES)
    private val of = FloatArray(SAMPLES)
    private val ofPitch = FloatArray(SAMPLES)
    private var taken = 0

    /** How far hanger [slot] leans along the rail, in radians. */
    internal fun lean(slot: Int): Float =
        angle[slot] + STIR * swing * sin(clock * (1f + 0.13f * (slot % 4)) + slot * 2.4f)

    /** How far hanger [slot] is turned about its hook, in radians. */
    internal fun twist(slot: Int): Float =
        angle[slot] * 0.12f * (if (slot % 2 == 0) 1f else -1f) +
            2.2f * STIR * swing * sin(clock * 0.7f + slot * 1.7f)

    // --- moving it -------------------------------------------------------------

    /** Runs the rail on by [by] hangers, or back when negative. */
    fun step(by: Int) {
        if (by == 0 || dragging) return
        travelTo((if (target.isNaN()) position else target).roundToInt() + by)
    }

    /** Runs the rail to item [index], the short way round. */
    fun animateScrollTo(index: Int) {
        if (dragging) return
        travelTo(nearest(index))
    }

    /** Puts item [index] at the front at once. */
    fun scrollTo(index: Int) {
        if (dragging) return
        position = nearest(index).toFloat()
        drawnAt = position
        frontIndex = position.roundToInt()
        velocity = 0f
        target = Float.NaN
        moving = false
    }

    /** Moves the eye round the rail by [yaw] and up by [pitch], in radians. */
    fun orbitBy(yaw: Float, pitch: Float = 0f) {
        viewTarget = false
        this.yaw += yaw
        this.pitch = (this.pitch + pitch).clamped(MIN_PITCH, MAX_PITCH)
    }

    /** Brings the eye back round to where it started. */
    fun resetView() {
        // The short way: a rail gone round twice should not be unwound twice.
        val turn = 2f * PI.toFloat()
        yaw -= ((yaw - START_YAW) / turn).roundToInt() * turn
        viewTarget = true
    }

    private fun nearest(index: Int): Int {
        val from = position.roundToInt()
        var by = wrapHanger(index - from, itemCount)
        if (by > itemCount / 2) by -= itemCount
        return from + by
    }

    /** Runs the rail the short way round until hanger [slot] is at the front. */
    internal fun bringRound(slot: Int) {
        val from = currentSlot
        var by = wrapHanger(slot - from, slotCount)
        if (by > slotCount / 2) by -= slotCount
        travelTo(from + by)
    }

    internal fun travelTo(slot: Int) {
        target = slot.toFloat()
        moving = true
    }

    /** A turn of the wheel: [by] is hangers the rail will have coasted. */
    internal fun push(by: Float) {
        if (dragging) return
        target = Float.NaN
        velocity = (velocity + by / COAST_SECONDS).clamped(-MAX_SPEED, MAX_SPEED)
        moving = true
    }

    internal fun onDragStart(seconds: Float) {
        dragging = true
        moving = false
        target = Float.NaN
        velocity = 0f
        taken = 0
        sample(seconds, position, 0f)
    }

    internal fun onDrag(by: Float, seconds: Float) {
        if (!dragging) return
        position += by
        sample(seconds, position, 0f)
    }

    internal fun onDragEnd(seconds: Float) {
        if (!dragging) return
        dragging = false
        velocity = parting(of, seconds).clamped(-MAX_SPEED, MAX_SPEED)
        moving = true
    }

    internal fun onOrbitStart(seconds: Float) {
        orbiting = true
        taken = 0
        yawRate = 0f
        pitchRate = 0f
        sample(seconds, yaw, pitch)
    }

    internal fun onOrbit(yaw: Float, pitch: Float, seconds: Float) {
        orbitBy(yaw, pitch)
        sample(seconds, this.yaw, this.pitch)
    }

    internal fun onOrbitEnd(seconds: Float) {
        orbiting = false
        yawRate = parting(of, seconds).clamped(-5f, 5f)
        pitchRate = parting(ofPitch, seconds).clamped(-3f, 3f)
    }

    // --- frame -----------------------------------------------------------------

    internal fun advance(deltaMs: Float) {
        val dt = deltaMs / 1000f
        clock += dt

        val speed = when {
            // Read off the rail itself, so a finger held still stills it.
            dragging -> lerp(velocity, (position - drawnAt) / dt, 0.35f).clamped(-MAX_SPEED, MAX_SPEED)
            !target.isNaN() -> {
                // Critically damped, so it arrives without running past.
                val pull = TRAVEL_RATE * TRAVEL_RATE * (target - position) - 2f * TRAVEL_RATE * velocity
                (velocity + pull * dt).clamped(-TRAVEL_SPEED, TRAVEL_SPEED)
            }
            else -> velocity * exp(-dt / COAST_SECONDS)
        }
        velocity = speed
        if (!dragging) {
            position += velocity * dt
            if (!target.isNaN()) {
                if (abs(target - position) < 0.0005f && abs(velocity) < STILL) {
                    position = target
                    target = Float.NaN
                    velocity = 0f
                    moving = false
                }
            } else if (moving) {
                if (settle && abs(velocity) < SETTLE_SPEED) {
                    travelTo((position + velocity * COAST_SECONDS * 0.6f).roundToInt())
                } else if (abs(velocity) < STILL) {
                    velocity = 0f
                    moving = false
                }
            }
        }
        drawnAt = position
        val front = position.roundToInt()
        if (front != frontIndex) frontIndex = front

        // Running on takes the hangers back along the rail, so the tickets
        // trail the other way.
        val hang = SWING_LIMIT * tanh(velocity / SWING_SPEED) * swing
        for (i in angle.indices) {
            // No two hangers are quite the same weight.
            val w = SWING_RATE * (1f + 0.07f * sin(i * 2.1f))
            rate[i] += (w * w * (hang - angle[i]) - 2f * SWING_DAMPING * w * rate[i]) * dt
            angle[i] += rate[i] * dt
        }

        if (viewTarget) {
            val k = 1f - exp(-dt * 5f)
            yaw += (START_YAW - yaw) * k
            pitch += (START_PITCH - pitch) * k
            if (abs(START_YAW - yaw) + abs(START_PITCH - pitch) < 0.0005f) viewTarget = false
        } else if (!orbiting && (yawRate != 0f || pitchRate != 0f)) {
            orbitBy(yawRate * dt, pitchRate * dt)
            val k = exp(-dt / ORBIT_SECONDS)
            yawRate *= k
            pitchRate *= k
            if (abs(yawRate) + abs(pitchRate) < 0.002f) {
                yawRate = 0f
                pitchRate = 0f
            }
        }
        tick++
    }

    // --- throw -----------------------------------------------------------------

    private fun sample(seconds: Float, value: Float, other: Float) {
        at[taken % SAMPLES] = seconds
        of[taken % SAMPLES] = value
        ofPitch[taken % SAMPLES] = other
        taken++
    }

    /**
     * Units a second over the tail of the drag. A finger that has rested
     * before [letGo] throws nothing.
     */
    private fun parting(values: FloatArray, letGo: Float): Float {
        if (taken < 2) return 0f
        val newest = (taken - 1) % SAMPLES
        if (letGo - at[newest] > WINDOW) return 0f
        var oldest = newest
        for (i in 1 until minOf(taken, SAMPLES)) {
            val index = (taken - 1 - i) % SAMPLES
            if (at[newest] - at[index] > WINDOW) break
            oldest = index
        }
        val span = at[newest] - at[oldest]
        return if (span <= 1e-4f) 0f else (values[newest] - values[oldest]) / span
    }
}

/** Index of hanger [index] of the endless rail, wrapped into [count]. */
internal fun wrapHanger(index: Int, count: Int): Int = ((index % count) + count) % count
