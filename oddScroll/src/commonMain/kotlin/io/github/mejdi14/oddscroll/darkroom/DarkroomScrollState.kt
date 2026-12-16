package io.github.mejdi14.oddscroll.darkroom

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.mejdi14.oddscroll.internal.clamped
import io.github.mejdi14.oddscroll.internal.lerp
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/** Seconds for a coasting wheel to lose all but a third of its speed. */
private const val COAST_SECONDS = 1.15f

/** The fastest the wheel is driven, in prints a second. */
private const val MAX_SPEED = 8f

/** Speed under which the wheel counts as stopped, and under which it can settle. */
private const val STILL = 0.01f
private const val SETTLE_SPEED = 0.5f

/** How hard the wheel is pulled to a print it is sent to, critically damped. */
private const val TRAVEL_RATE = 3.8f

/** The fastest it goes there, so a trip half way round is watched and not a blur. */
private const val TRAVEL_SPEED = 2.8f

/*
 * A print hangs from two pegs, so it swings like a page and not a pendulum:
 * the turning wheel throws its foot outwards, the way a chair ride's seats fly
 * out, and only drags it back along the line a little.
 */
private const val FLARE_LIMIT = 0.62f
private const val FLARE_SPEED = 2.6f
private const val FLARE_RATE = 2f * PI.toFloat() * 0.95f
private const val FLARE_DAMPING = 0.2f
private const val LEAN_LIMIT = 0.15f
private const val LEAN_SPEED = 1.8f
private const val LEAN_RATE = 2f * PI.toFloat() * 1.5f
private const val LEAN_DAMPING = 0.24f

/** The line the pegs hold, which dips and springs as the wheel is started and stopped. */
private const val BOB_RATE = 2f * PI.toFloat() * 2.3f
private const val BOB_DAMPING = 0.13f
private const val BOB_KICK = 0.14f

/** How far, in radians, a print stirs while nothing else moves it. */
private const val STIR = 0.012f

/** Where the wheel is first seen from. */
internal const val START_YAW = 0f
internal const val START_PITCH = 0.16f
private const val MIN_PITCH = 0.05f
private const val MAX_PITCH = 0.62f

/** Seconds for a thrown orbit to lose all but a third of its speed. */
private const val ORBIT_SECONDS = 0.35f

/** Prints a second at which a passing sheet develops at half the pace. */
private const val DEVELOP_SPEED = 0.7f

/** Seconds a sheet takes to fog once the light is on, and to be replaced after it is off. */
private const val FOG_SECONDS = 1.5f
private const val FRESH_SECONDS = 0.5f

/** Drag samples kept to read a throw off the end of a gesture. */
private const val SAMPLES = 6

/** Longest a sample stays worth counting towards the throw, in seconds. */
private const val WINDOW = 0.1f

/**
 * Creates and remembers a [DarkroomScrollState].
 *
 * @param initialIndex the print that starts at the front of the wheel.
 */
@Composable
fun rememberDarkroomScrollState(initialIndex: Int = 0): DarkroomScrollState =
    remember { DarkroomScrollState(initialIndex) }

/** Starts the archive under the chosen light without animating a switch on first composition. */
@Composable
fun rememberDarkroomScrollState(initialLightOn: Boolean, initialIndex: Int = 0): DarkroomScrollState =
    remember { DarkroomScrollState(initialIndex, initialLightOn) }

/**
 * How far the wheel has turned, how each print on it swings and how far it has
 * developed, which light is on, and where it is all seen from.
 *
 * The wheel is one number, [position], in prints. Print `i` stands
 * `i - position` places round from the near side of the room; the one at the
 * front is whichever faces the eye, wherever round the wheel that is.
 */
class DarkroomScrollState internal constructor(initialIndex: Int = 0, initialLightOn: Boolean = false) {

    /** Prints the wheel has turned. Unbounded; wrapped only when one is drawn. */
    internal var position = initialIndex.toFloat()
        private set

    /** How many items the host gave, and how many sheets the wheel carries. */
    internal var itemCount = 1
    internal var slotCount = 1
        private set
    private var studio = false
    private var wheelTimeout = 0f
    private var wheelStart = 0f
    internal var atRest by mutableStateOf(false)
        private set

    internal fun hang(count: Int, initial: List<Float>, fixedCamera: Boolean) {
        if (slotCount == count && studio == fixedCamera) return
        val facing = front
        studio = fixedCamera
        if (studio) {
            yaw = START_YAW
            pitch = START_PITCH
            yawRate = 0f
            pitchRate = 0f
            viewTarget = false
            orbiting = false
        }
        atRest = false
        slotCount = count
        position = facing - round
        drawnAt = position
        flare = FloatArray(count)
        flareRate = FloatArray(count)
        lean = FloatArray(count)
        leanRate = FloatArray(count)
        bob = FloatArray(count)
        bobRate = FloatArray(count)
        developed = FloatArray(count) { initial.getOrNull(it % itemCount)?.coerceIn(0f, 1f) ?: 0f }
        fog = FloatArray(count)
    }

    /** Multiplies the swing; set by the style from its parameter. */
    internal var swing = 1f

    /** Whether a coasting wheel stops with a print at the front. */
    internal var settle = true

    /** Seconds a sheet at the front takes to come up; 0 hangs them finished. */
    internal var developSeconds = 2.6f

    private var frontIndex by mutableIntStateOf(initialIndex)

    /** Index of the print at the front of the wheel. It changes as prints pass. */
    val currentIndex: Int get() = wrapPrint(frontIndex, itemCount)

    /** The sheet nearest the eye, unwrapped. */
    internal val currentSlot: Int get() = front.roundToInt()

    internal var dragging by mutableStateOf(false)
        private set
    private var moving by mutableStateOf(false)

    /** True while the wheel is dragged, coasting or turning to a print. */
    val isScrollInProgress: Boolean get() = dragging || moving

    /** Whether the white light is on. The archive keeps its prints under both lights. */
    var isLightOn by mutableStateOf(initialLightOn)
        private set

    /** How far round the room the wheel is seen from, in radians. */
    var yaw by mutableFloatStateOf(START_YAW)
        private set

    /** How far up it is seen from, in radians; 0 is level. */
    var pitch by mutableFloatStateOf(START_PITCH)
        private set

    /** Bumped once per frame, so the wheel repaints while anything moves. */
    internal var tick by mutableIntStateOf(0)
        private set

    /** Seconds it has run. */
    internal var clock = 0f
        private set

    /** How far the room has gone from the safelight (0) to the white light (1). */
    internal var whiteness = if (initialLightOn) 1f else 0f
        private set
    private var sinceSwitch = 10f

    /** How far down the cord is pulled, from 0 to 1, and how far it swings aside, in radians. */
    internal var cordPull = 0f
        private set
    internal var cordSway = 0f
        private set
    private var cordPullRate = 0f
    private var cordSwayRate = 0f
    private var cordHeld = false

    private var velocity = 0f
    private var target = Float.NaN

    /** Where the wheel was, and how fast it went, as of the last frame. */
    private var drawnAt = position
    private var drawnVelocity = 0f

    private var orbiting = false
    private var yawRate = 0f
    private var pitchRate = 0f
    private var viewTarget = false

    private var flare = FloatArray(1)
    private var flareRate = FloatArray(1)
    private var lean = FloatArray(1)
    private var leanRate = FloatArray(1)
    private var bob = FloatArray(1)
    private var bobRate = FloatArray(1)
    private var developed = FloatArray(1)
    private var fog = FloatArray(1)

    private val at = FloatArray(SAMPLES)
    private val of = FloatArray(SAMPLES)
    private val ofPitch = FloatArray(SAMPLES)
    private var taken = 0

    /** How many prints round from the near side of the room the eye stands. */
    private val round: Float get() = yaw * slotCount / (2f * PI.toFloat())

    /** The print facing the eye, and how far past it. */
    private val front: Float get() = position + round

    /** How far the foot of sheet [slot] is thrown out from the wheel, in radians. */
    internal fun flare(slot: Int): Float =
        if (studio) flare[slot] else flare[slot] + 1.6f * STIR * swing * sin(clock * (0.9f + 0.11f * (slot % 5)) + slot * 2.4f)

    /** How far sheet [slot] leans along the line, in radians. */
    internal fun lean(slot: Int): Float =
        if (studio) lean[slot] else lean[slot] + 0.5f * STIR * swing * sin(clock * (1.1f + 0.13f * (slot % 4)) + slot * 1.7f)

    /** How far the line has sprung from where it hangs at sheet [slot], in print widths. */
    internal fun bob(slot: Int): Float = bob[slot]

    /** How far sheet [slot] has come up, from 0 to 1. */
    internal fun developedAt(slot: Int): Float = if (developSeconds <= 0f) 1f else developed[slot]

    /** How far sheet [slot] has been spoilt by the light, from 0 to 1. */
    internal fun fogAt(slot: Int): Float = fog[slot]

    /** How far item [index] has developed, from 0, a blank sheet, to 1. */
    fun developed(index: Int): Float {
        tick // read, so whoever shows it follows along
        if (index !in 0 until itemCount) return 0f
        var most = 0f
        var slot = index
        while (slot < developed.size) {
            most = max(most, developedAt(slot))
            slot += itemCount
        }
        return most
    }

    // --- the light ---------------------------------------------------------------

    /**
     * Pulls the cord. The archive changes light only. On a developing wheel,
     * turning the white light on shows every finished print in
     * its colours and blackens the sheets that were not; turning it off again
     * hangs fresh ones all round.
     */
    fun toggleLight() {
        atRest = false
        isLightOn = !isLightOn
        sinceSwitch = 0f
        // Switched without a pull, the cord still gives a tug.
        if (!cordHeld && cordPull < 0.3f) cordPullRate = 14f
        cordSwayRate += 0.9f
    }

    internal fun onCordHold() {
        atRest = false
        cordHeld = true
        cordPullRate = 0f
        cordSwayRate = 0f
    }

    /** The cord follows a finger [down] shares of its travel lower, and [aside] radians over. */
    internal fun onCord(down: Float, aside: Float) {
        cordPull = down.clamped(0f, 1.25f)
        cordSway = aside.clamped(-0.5f, 0.5f)
    }

    internal fun onCordRelease() {
        cordHeld = false
    }

    // --- moving it -------------------------------------------------------------

    /** Turns the wheel on by [by] prints, or back when negative. */
    fun step(by: Int) {
        if (by == 0 || dragging) return
        travelTo((if (target.isNaN()) front else target).roundToInt() + by)
    }

    /** Turns the wheel to item [index], the short way round. */
    fun animateScrollTo(index: Int) {
        if (dragging) return
        travelTo(nearest(index))
    }

    /** Puts item [index] at the front at once. */
    fun scrollTo(index: Int) {
        if (dragging) return
        atRest = false
        wheelTimeout = 0f
        position = nearest(index) - round
        drawnAt = position
        frontIndex = front.roundToInt()
        velocity = 0f
        drawnVelocity = 0f
        target = Float.NaN
        moving = false
    }

    /** Moves the eye round the wheel by [yaw] and up by [pitch], in radians. */
    fun orbitBy(yaw: Float, pitch: Float = 0f) {
        if (studio) return
        viewTarget = false
        this.yaw += yaw
        this.pitch = (this.pitch + pitch).clamped(MIN_PITCH, MAX_PITCH)
    }

    /** Brings the eye back round to where it started. */
    fun resetView() {
        if (studio) return
        // The short way: a room gone round twice should not be unwound twice.
        val turn = 2f * PI.toFloat()
        val by = ((yaw - START_YAW) / turn).roundToInt()
        yaw -= by * turn
        position += by * slotCount
        drawnAt = position
        target = Float.NaN
        viewTarget = true
    }

    private fun nearest(index: Int): Int {
        val from = currentSlot
        var by = wrapPrint(index - from, itemCount)
        if (by > itemCount / 2) by -= itemCount
        return from + by
    }

    /** Turns the wheel the short way until sheet [slot] is at the front. */
    internal fun bringRound(slot: Int) {
        val from = currentSlot
        var by = wrapPrint(slot - from, slotCount)
        if (by > slotCount / 2) by -= slotCount
        travelTo(from + by)
    }

    private fun travelTo(slot: Int) {
        atRest = false
        wheelTimeout = 0f
        target = slot.toFloat()
        moving = true
    }

    /** A turn of the wheel: [by] is prints it will have coasted. */
    internal fun push(by: Float) {
        if (dragging) return
        if (studio) {
            atRest = false
            // Accumulate trackpad fractions, then snap once at the end of the gesture.
            val from = if (target.isNaN()) front else target
            if (wheelTimeout <= 0f) wheelStart = from.roundToInt().toFloat()
            target = (from + by).coerceIn(front - 3f, front + 3f)
            wheelTimeout = 0.11f
            moving = true
            return
        }
        target = Float.NaN
        velocity = (velocity + by / COAST_SECONDS).clamped(-MAX_SPEED, MAX_SPEED)
        moving = true
    }

    internal fun onDragStart(seconds: Float) {
        atRest = false
        wheelTimeout = 0f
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
        if (studio) travelTo((front + velocity * 0.19f).roundToInt())
        moving = true
    }

    internal fun onOrbitStart(seconds: Float) {
        orbiting = true
        target = Float.NaN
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
        // Wherever the walk ends, a print is turned to face it.
        if (settle) moving = true
    }

    // --- frame -----------------------------------------------------------------

    internal fun advance(deltaMs: Float) {
        val dt = deltaMs / 1000f
        clock += dt
        turnEye(dt)
        turnWheel(dt)
        swingSheets(dt)
        switchLight(dt)
        // The archive uses finished paper. Neither light can spoil the roll.
        if (!studio || developSeconds > 0f) developSheets(dt)
        swingCord(dt)
        tick++
        if (studio && settled()) atRest = true
    }

    // The fixed set has no ambient drips or breeze. Stop requesting frames
    // when the print is complete and the springs have died down.
    private fun settled(): Boolean {
        if (dragging || moving || cordHeld || sinceSwitch < FRESH_SECONDS) return false
        if (!isLightOn && developedAt(wrapPrint(currentSlot, slotCount)) < 1f) return false
        if (abs(cordSway) + abs(cordPull) > 0.001f || abs(cordSwayRate) + abs(cordPullRate) > 0.006f) return false
        for (i in flare.indices) {
            if (abs(flare[i]) + abs(lean[i]) + abs(bob[i]) > 0.001f) return false
            if (abs(flareRate[i]) + abs(leanRate[i]) + abs(bobRate[i]) > 0.01f) return false
        }
        return true
    }

    private fun turnWheel(dt: Float) {
        if (studio && !target.isNaN()) {
            settleStudio(dt)
            return
        }
        velocity = when {
            // Read off the wheel itself, so a finger held still stills it.
            dragging -> lerp(velocity, (position - drawnAt) / dt, 1f - exp(-26f * dt)).clamped(-MAX_SPEED, MAX_SPEED)
            !target.isNaN() -> {
                // Critically damped, so it arrives without running past.
                val pull = TRAVEL_RATE * TRAVEL_RATE * (target - front) - 2f * TRAVEL_RATE * velocity
                (velocity + pull * dt).clamped(-TRAVEL_SPEED, TRAVEL_SPEED)
            }
            else -> velocity * exp(-dt / COAST_SECONDS)
        }
        if (!dragging) {
            position += velocity * dt
            if (!target.isNaN()) {
                if (abs(target - front) < 0.0005f && abs(velocity) < STILL) {
                    position = target - round
                    target = Float.NaN
                    velocity = 0f
                    moving = false
                }
            } else if (moving && !orbiting && abs(yawRate) < 0.4f) {
                if (settle && abs(velocity) < SETTLE_SPEED) {
                    travelTo((front + velocity * COAST_SECONDS * 0.6f).roundToInt())
                } else if (abs(velocity) < STILL) {
                    velocity = 0f
                    moving = false
                }
            }
        }
        drawnAt = position
        val at = front.roundToInt()
        if (at != frontIndex) frontIndex = at
    }

    /** Closed-form critically damped spring, in prints. No integration error at uneven frame times. */
    private fun settleStudio(dt: Float) {
        if (wheelTimeout > 0f) {
            wheelTimeout -= dt
            if (wheelTimeout <= 0f) {
                val distance = target - wheelStart
                // Short wheel detents can be less than half a nominal notch.
                target = when {
                    distance in 0.24f..0.5f -> wheelStart + 1f
                    distance in -0.5f..-0.24f -> wheelStart - 1f
                    else -> target.roundToInt().toFloat()
                }
            }
        }
        // Limit the spring's reach on long trips so a distant tap doesn't whip
        // three large prints across the viewport in a fraction of a second.
        val error = (front - target).coerceIn(-1.1f, 1.1f)
        val decay = exp(-10f * dt)
        val b = velocity + 10f * error
        position += (error + b * dt) * decay - error
        velocity = (velocity - 10f * b * dt) * decay
        if (wheelTimeout <= 0f && abs(target - front) < 0.0008f && abs(velocity) < STILL) {
            position = target - round
            velocity = 0f
            target = Float.NaN
            moving = false
        }
        drawnAt = position
        frontIndex = currentSlot
    }

    private fun swingSheets(dt: Float) {
        val jolt = (velocity - drawnVelocity).clamped(-1.2f, 1.2f)
        drawnVelocity = velocity
        val fast = velocity / FLARE_SPEED
        val out = FLARE_LIMIT * tanh(fast * fast) * swing
        val back = LEAN_LIMIT * tanh(velocity / LEAN_SPEED) * swing
        for (i in flare.indices) {
            // No two sheets are quite as wet.
            val heavy = 1f + 0.08f * sin(i * 2.1f)
            val f = FLARE_RATE * heavy
            flareRate[i] += (f * f * (out - flare[i]) - 2f * FLARE_DAMPING * f * flareRate[i]) * dt
            flare[i] += flareRate[i] * dt
            val l = LEAN_RATE * heavy
            leanRate[i] += (l * l * (back - lean[i]) - 2f * LEAN_DAMPING * l * leanRate[i]) * dt
            lean[i] += leanRate[i] * dt
            bobRate[i] += (-BOB_RATE * BOB_RATE * bob[i] - 2f * BOB_DAMPING * BOB_RATE * bobRate[i]) * dt -
                abs(jolt) * BOB_KICK * swing * (0.7f + 0.3f * sin(i * 3.7f))
            bob[i] = (bob[i] + bobRate[i] * dt).clamped(-0.12f, 0.09f)
        }
    }

    private fun switchLight(dt: Float) {
        sinceSwitch += dt
        if (studio) {
            val step = dt / 0.32f
            whiteness = if (isLightOn) min(1f, whiteness + step) else max(0f, whiteness - step)
            return
        }
        whiteness = if (isLightOn) {
            // An old tube: it catches twice before it stays lit.
            val t = sinceSwitch
            when {
                t < 0.05f -> 0f
                t < 0.12f -> 0.75f
                t < 0.24f -> 0.06f
                t < 0.30f -> 0.9f
                t < 0.42f -> 0.25f
                else -> max(whiteness, smoothstep(0.42f, 0.6f, t) * 0.75f + 0.25f)
            }
        } else {
            max(whiteness - dt / 0.28f, 0f)
        }
    }

    private fun developSheets(dt: Float) {
        if (studio) {
            if (isLightOn) {
                for (i in developed.indices) {
                    if (developed[i] < 0.8f) fog[i] = whiteness
                }
            } else if (sinceSwitch < FRESH_SECONDS) {
                for (i in developed.indices) {
                    fog[i] = min(fog[i], whiteness)
                    developed[i] = max(0f, developed[i] - dt / 0.32f)
                }
            } else if (!dragging && abs(front - currentSlot) < 0.1f && abs(velocity) < DEVELOP_SPEED) {
                val i = wrapPrint(currentSlot, slotCount)
                developed[i] = min(1f, developed[i] + dt / developSeconds)
            }
            return
        }
        val slots = developed.size
        val pace = if (developSeconds <= 0f) 0f else
            dt / developSeconds / (1f + (velocity / DEVELOP_SPEED) * (velocity / DEVELOP_SPEED))
        for (i in 0 until slots) {
            if (isLightOn) {
                val ruined = 1f - smoothstep(0.45f, 0.85f, developedAt(i))
                if (sinceSwitch > 0.35f && fog[i] < ruined) fog[i] = min(fog[i] + dt / FOG_SECONDS, ruined)
                continue
            }
            if (sinceSwitch < FRESH_SECONDS) {
                // The dark between one set of sheets and the next.
                fog[i] = max(fog[i] - dt / FRESH_SECONDS * 1.2f, 0f)
                developed[i] = max(developed[i] - dt / FRESH_SECONDS * 1.2f, 0f)
                continue
            }
            fog[i] = 0f
            var d = wrapPrint(i, slots) - front % slots
            if (d > slots / 2f) d -= slots
            if (d < -slots / 2f) d += slots
            val near = abs(d) / 1.35f
            val share = max(1f / (1f + near * near * near) - 0.05f, 0f)
            developed[i] = min(developed[i] + pace * share, 1f)
        }
    }

    private fun swingCord(dt: Float) {
        if (cordHeld) return
        cordPullRate += (-260f * cordPull - 18f * cordPullRate) * dt
        cordPull = (cordPull + cordPullRate * dt).clamped(-0.12f, 1.25f)
        cordSwayRate += (-22f * cordSway - 1.5f * cordSwayRate) * dt
        cordSway += cordSwayRate * dt
    }

    private fun turnEye(dt: Float) {
        if (viewTarget) {
            val k = 1f - exp(-dt * 5f)
            yaw += (START_YAW - yaw) * k
            pitch += (START_PITCH - pitch) * k
            if (abs(START_YAW - yaw) + abs(START_PITCH - pitch) < 0.0005f) {
                viewTarget = false
                moving = moving || settle
            }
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

/** Index of sheet [index] of the endless wheel, wrapped into [count]. */
internal fun wrapPrint(index: Int, count: Int): Int = ((index % count) + count) % count
