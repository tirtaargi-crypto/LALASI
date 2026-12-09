// DashEngine.kt

package com.danrey.lalasi.ui.player.styles.dash

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * The physics of Clone Dash (engine.ts), ported to Kotlin for the WaveBits arena. Same units
 * (blocks and seconds), same constants, the same 120 Hz step, the same contact rules for the
 * cube and the ship: floor, ceiling and block faces, hazard boxes inset like Clone Dash's, rings
 * that fire on a fresh tap, pads that fire on touch, gravity and speed portals.
 */

internal const val DashHeight = 6f
internal const val DashSize = 0.64f
internal const val DashPull = 16f
internal const val DashStep = 1f / 120f
internal val DashJump = sqrt(2f * DashPull * 2.25f)
internal val DashFall = sqrt(2f * DashPull)
private const val DeathInset = 0.12f
private const val SpikeInset = 0.06f
private const val ShipClimb = 14f
private const val ShipSink = 12f
private const val ShipLimit = 4f
internal const val FastMultiplier = 1.25f
internal const val AheadBlocks = 60f

internal enum class DashMode { Cube, Ship }

internal enum class DashKind {
    Block, Spike, SmallSpike, YellowPad, Ring,
    ShipPortal, CubePortal, GravityUp, GravityDown, SpeedFast, SpeedNormal,
}

internal class DashPiece(
    val kind: DashKind,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val flipped: Boolean = false,
) {
    /** a ring that has been used this run */
    var spent = false

    /** a pad the body is on right now, so it fires once per touch */
    var touching = false

    /** seconds since it was last used or touched, for its flash */
    var flash = 9f
    val right: Float get() = x + w
    val top: Float get() = y + h
}

/** what a run of the game needs to know about the song; [bpm] is null when the song has no measured tempo */
internal class DashTempo(val bpm: Float?, val firstBeatMs: Long) {
    val beatSec: Float get() = if (bpm != null) 60f / bpm else NeutralBeatSec
    val speed: Float get() = if (bpm != null) (bpm / 60f * 2f).coerceIn(4.4f, 5.8f) else NeutralSpeed

    companion object {
        /** the pacing a song without a measured tempo is played at; it is not a tempo of the song and the arena doesn't pulse to it */
        const val NeutralBeatSec = 0.5f
        const val NeutralSpeed = 5f
    }
}

/** the level, made as it is needed: the same song always makes the same level, laid on the beats when they are known */
internal class DashWorld(seed: Int, private val tempo: DashTempo, private val phaseSec: Float) {
    val pieces = ArrayList<DashPiece>(256)
    private val rng = Random(seed)
    private val baseSpeed = tempo.speed
    private val beatSec = tempo.beatSec

    // x as a function of run time: it bends where a speed portal changes the pace
    private var anchorX = 0f
    private var anchorT = 0f
    private var mult = 1f
    private var freeT = LeadSeconds
    private var inverted = false
    private var generatedTo = 0f
    private var cubeLeft = 3
    private var nextSpecial = 0
    private var lastEndX = 0f

    private fun pace() = baseSpeed * mult
    private fun xOf(t: Float) = anchorX + (t - anchorT) * pace()
    private fun tOf(x: Float) = anchorT + (x - anchorX) / pace()

    private fun beatAtOrAfter(t: Float): Float {
        val n = ceil((t - phaseSec) / beatSec).toInt().coerceAtLeast(0)
        return phaseSec + n * beatSec
    }

    fun ensure(untilX: Float) {
        var guard = 0
        while (generatedTo < untilX && guard++ < 64) emit()
    }

    fun prune(beforeX: Float) {
        pieces.removeAll { it.right < beforeX }
    }

    // how far the player has to get, as the level is made 60 blocks ahead of the player
    private fun progress(): Float = (lastEndX - AheadBlocks).coerceAtLeast(0f)

    private fun tier(): Int = (progress() / 60f).toInt().coerceIn(0, 3)
    private fun rest(): Float = 1.45f - 0.17f * tier()

    private fun emit() {
        if (cubeLeft > 0) {
            cubeLeft--
            cubePattern()
            return
        }
        val distance = progress()
        val options = ArrayList<Int>(3)
        if (distance >= 70f) options.add(Special.Ship)
        if (distance >= 160f) options.add(Special.Gravity)
        if (distance >= 120f) options.add(Special.Fast)
        if (options.isEmpty()) {
            cubeLeft = 2
            return
        }
        val pick = options[nextSpecial++ % options.size]
        when (pick) {
            Special.Ship -> shipSection()
            Special.Gravity -> gravitySection()
            else -> fastSection()
        }
        cubeLeft = 3 + rng.nextInt(3)
    }

    private object Special {
        const val Ship = 0
        const val Gravity = 1
        const val Fast = 2
    }

    // ---- placing -------------------------------------------------------------------------

    /** the x a thing [len] blocks wide starts at, centred on the next beat that leaves [gapSec] after the last thing */
    private fun startFor(len: Float, gapSec: Float): Float {
        val lenSec = len / pace()
        val centre = beatAtOrAfter(freeT + gapSec + lenSec / 2f)
        return xOf(centre) - len / 2f
    }

    private fun done(endX: Float) {
        freeT = tOf(endX)
        lastEndX = endX
        generatedTo = endX
    }

    private fun yFor(y: Float, h: Float) = if (inverted) DashHeight - y - h else y

    private fun spike(x: Float, small: Boolean = false) {
        val s = if (small) 2f / 3f else 1f
        pieces.add(DashPiece(if (small) DashKind.SmallSpike else DashKind.Spike, x + (1f - s) / 2f, yFor(0f, s), s, s, inverted))
    }

    private fun block(x: Float, w: Float, h: Float, y: Float = 0f) {
        pieces.add(DashPiece(DashKind.Block, x, yFor(y, h), w, h, inverted))
    }

    private fun gate(kind: DashKind, x: Float) {
        pieces.add(DashPiece(kind, x, 0f, 0.6f, DashHeight))
    }

    // ---- the cube ------------------------------------------------------------------------

    private enum class Pattern(val len: Float, val tier: Int) {
        Single(1f, 0), Double(2f, 0), Triple(3f, 1), Mixed(1.67f, 1), Step(7.2f, 1),
        Stairs(7.5f, 2), Tower(5.5f, 2), PadDouble(4.2f, 2), RingHop(5f, 3),
    }

    private fun cubePattern() {
        val t = tier()
        val choices = Pattern.values().filter { it.tier <= t }
        // the newer patterns come up more often than the first ones
        val pattern = choices[(rng.nextFloat() * rng.nextFloat() * choices.size).toInt().let { choices.size - 1 - it }]
        val start = startFor(pattern.len, rest())
        when (pattern) {
            Pattern.Single -> spike(start)
            Pattern.Double -> { spike(start); spike(start + 1f) }
            Pattern.Triple -> { spike(start); spike(start + 1f); spike(start + 2f) }
            Pattern.Mixed -> { spike(start); spike(start + 1f, small = true) }
            Pattern.Step -> { block(start, 3f, 1f); spike(start + 6.2f) }
            Pattern.Stairs -> { block(start, 2f, 1f); block(start + 2f, 2f, 2f); spike(start + 6.5f) }
            Pattern.Tower -> { block(start, 3f, 2f); spike(start + 4.5f) }
            Pattern.PadDouble -> {
                pieces.add(DashPiece(DashKind.YellowPad, start, yFor(0f, 0.25f), 1f, 0.25f, inverted))
                spike(start + 2.2f); spike(start + 3.2f)
            }
            Pattern.RingHop -> {
                for (i in 0 until 5) spike(start + i)
                pieces.add(DashPiece(DashKind.Ring, start + 2.5f, yFor(1.7f, 1f), 1f, 1f))
            }
        }
        done(start + pattern.len)
    }

    // ---- the ship ------------------------------------------------------------------------

    private fun shipSection() {
        val portalX = startFor(0.6f, rest() + 0.4f)
        gate(DashKind.ShipPortal, portalX)
        var x = portalX + 0.6f + 5f
        var floor = 0
        var ceiling = 0
        val columns = 6 + rng.nextInt(4)
        for (i in 0 until columns) {
            floor = (floor + rng.nextInt(3) - 1).coerceIn(0, 2)
            ceiling = (ceiling + rng.nextInt(3) - 1).coerceIn(0, 2)
            while (floor + ceiling > 3) if (rng.nextBoolean()) floor-- else ceiling--
            if (floor > 0) pieces.add(DashPiece(DashKind.Block, x, 0f, 3f, floor.toFloat()))
            if (ceiling > 0) pieces.add(DashPiece(DashKind.Block, x, DashHeight - ceiling, 3f, ceiling.toFloat(), true))
            // an island in a wide gap, with room to pass above or below it
            if (floor + ceiling <= 1 && rng.nextFloat() < 0.4f) {
                val low = floor + 1.6f
                val high = 3.3f - ceiling
                pieces.add(DashPiece(DashKind.Block, x + 0.75f, low + (high - low) * rng.nextFloat(), 1.5f, 1f))
            }
            x += 3f
        }
        // a flat run before the way back to the cube, so it lands on level ground
        x += 3f
        gate(DashKind.CubePortal, x)
        done(x + 0.6f + 5f)
    }

    // ---- gravity -------------------------------------------------------------------------

    private fun gravitySection() {
        val upX = startFor(0.6f, rest() + 0.5f)
        gate(DashKind.GravityUp, upX)
        // the fall to the ceiling takes about three blocks; the first spike waits for it
        done(upX + 0.6f + 6f)
        inverted = true
        val count = 3 + rng.nextInt(2)
        for (i in 0 until count) cubePatternOf(if (i % 2 == 0) Pattern.Single else Pattern.Double)
        val downX = startFor(0.6f, rest() + 0.5f)
        gate(DashKind.GravityDown, downX)
        inverted = false
        done(downX + 0.6f + 6f)
    }

    private fun cubePatternOf(pattern: Pattern) {
        val start = startFor(pattern.len, rest())
        when (pattern) {
            Pattern.Single -> spike(start)
            else -> { spike(start); spike(start + 1f) }
        }
        done(start + pattern.len)
    }

    // ---- speed ---------------------------------------------------------------------------

    private fun fastSection() {
        val fastX = startFor(0.6f, rest() + 0.3f)
        gate(DashKind.SpeedFast, fastX)
        val t = tOf(fastX)
        anchorX = fastX
        anchorT = t
        mult = FastMultiplier
        done(fastX + 0.6f + 5f)
        for (i in 0 until 3) cubePatternOf(if (i == 1) Pattern.Double else Pattern.Single)
        val normalX = startFor(0.6f, rest() + 0.3f)
        gate(DashKind.SpeedNormal, normalX)
        anchorX = normalX
        anchorT = tOf(normalX)
        mult = 1f
        done(normalX + 0.6f + 4f)
    }

    private companion object {
        const val LeadSeconds = 2.6f
    }
}

/** a pool of particles, drawn in the arena's own colours */
internal class DashParticles(val capacity: Int = 192) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val life = FloatArray(capacity)
    val span = FloatArray(capacity)
    val size = FloatArray(capacity)
    val tint = IntArray(capacity)
    val spin = FloatArray(capacity)
    private var cursor = 0

    fun spawn(px: Float, py: Float, pvx: Float, pvy: Float, seconds: Float, blocks: Float, colour: Int, turn: Float = 0f) {
        val i = cursor
        cursor = (cursor + 1) % capacity
        x[i] = px; y[i] = py; vx[i] = pvx; vy[i] = pvy
        life[i] = seconds; span[i] = seconds; size[i] = blocks; tint[i] = colour; spin[i] = turn
    }

    fun update(dt: Float, gravity: Float) {
        for (i in 0 until capacity) {
            if (life[i] <= 0f) continue
            life[i] -= dt
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            vy[i] += gravity * dt
        }
    }

    fun clear() {
        life.fill(0f)
    }
}

internal object Tint {
    const val Accent = 0
    const val Light = 1
    const val Gold = 2
    const val Cyan = 3
    const val Magenta = 4
    const val Orange = 5
}

/** one run of the arena: the cube or ship, the level in front of it, the particles around it */
internal class DashGame {
    var x = 0f
    var y = 0f
    var vy = 0f
    var gravity = -1f
    var mode = DashMode.Cube
    var mult = 1f
    var grounded = true
    var alive = true
    var runTime = 0f
    var deadTime = 0f
    var angle = 0f
    var tilt = 0f
    var attempts = 0

    // set as the hold begins and cleared as it ends
    private var inputHeld = false
    val holding: Boolean get() = inputHeld
    var shake = 0f
    var landed = 0f
    var jumped = 0f
    var portalFlash = 0f
    var portalTint = Tint.Accent

    var tempo = DashTempo(null, 0L)
        private set
    var world = DashWorld(0, tempo, 0f)
        private set
    private var seed = 0
    private var pending: DashTempo? = null
    private var phaseSec = 0f
    private var accumulator = 0f
    private var pruneClock = 0f
    private var trailClock = 0f

    val particles = DashParticles()

    // the last positions of the body, a ring buffer, for the trail
    val trailX = FloatArray(TrailLength)
    val trailY = FloatArray(TrailLength)
    val trailAngle = FloatArray(TrailLength)
    var trailHead = 0
    var trailCount = 0

    val tempoKnown: Boolean get() = tempo.bpm != null
    val beatSec: Float get() = tempo.beatSec

    /** how far through the beat the run is, 0 on the beat; only meaningful when the tempo is known */
    fun beatPhase(): Float {
        val t = (runTime - phaseSec) / tempo.beatSec
        return t - floor(t)
    }

    fun begin(songSeed: Int, newTempo: DashTempo, songPositionMs: Long) {
        seed = songSeed
        tempo = newTempo
        pending = null
        attempts = 0
        reset(songPositionMs)
    }

    /** the run goes back to the start; the beats of the level are laid on the song's own from the song's position now */
    fun reset(songPositionMs: Long) {
        attempts++
        pending?.let { tempo = it; pending = null }
        x = 0f; y = 0f; vy = 0f; gravity = -1f; mode = DashMode.Cube; mult = 1f
        grounded = true; alive = true; runTime = 0f; deadTime = 0f; angle = 0f; tilt = 0f
        inputHeld = false; shake = 0f; landed = 0f; jumped = 0f; portalFlash = 0f
        accumulator = 0f; pruneClock = 0f; trailClock = 0f
        trailHead = 0; trailCount = 0
        particles.clear()
        val beat = tempo.beatSec
        phaseSec = if (tempo.bpm != null) {
            val sinceFirst = (songPositionMs - tempo.firstBeatMs) / 1000f
            val into = sinceFirst - floor(sinceFirst / beat) * beat
            if (into <= 0f) 0f else beat - into
        } else 0f
        world = DashWorld(seed, tempo, phaseSec)
        world.ensure(AheadBlocks)
    }

    /** the song's own tempo arrived: the next run is laid on it, and a run that has hardly begun starts over on it now */
    fun adopt(newTempo: DashTempo, songPositionMs: Long) {
        pending = newTempo
        if (x < 12f || !alive) reset(songPositionMs)
    }

    /** moves the run on by [dt] seconds of the frame, in fixed steps */
    fun advance(dt: Float, held: Boolean, tapped: Boolean, songPositionMs: Long) {
        if (!alive) {
            deadTime += dt
            particles.update(dt, -9f)
            shake = max(0f, shake - dt * 4f)
            if (deadTime > RestartDelay) reset(songPositionMs)
            return
        }
        accumulator += min(dt, 0.05f)
        var tap = tapped
        while (accumulator >= DashStep && alive) {
            step(held || tap, tap || (held && !inputHeld), DashStep)
            tap = false
            accumulator -= DashStep
        }
        world.ensure(x + AheadBlocks)
        pruneClock += dt
        if (pruneClock > 0.5f) {
            pruneClock = 0f
            world.prune(x - 14f)
        }
        trailClock += dt
        if (trailClock >= 1f / 60f) {
            trailClock = 0f
            trailX[trailHead] = x
            trailY[trailHead] = y
            trailAngle[trailHead] = angle
            trailHead = (trailHead + 1) % TrailLength
            if (trailCount < TrailLength) trailCount++
        }
        landed = max(0f, landed - dt * 5f)
        jumped = max(0f, jumped - dt * 4f)
        portalFlash = max(0f, portalFlash - dt * 3f)
        shake = max(0f, shake - dt * 4f)
        particles.update(dt, if (mode == DashMode.Ship) 0f else -6f)
        for (p in world.pieces) if (p.flash < 9f) p.flash += dt
        emitMotion(dt)
        turn(dt)
    }

    private var exhaust = 0f

    private fun emitMotion(dt: Float) {
        if (mode == DashMode.Ship) {
            exhaust += dt
            while (exhaust > 0.03f) {
                exhaust -= 0.03f
                val rise = if (inputHeld) 1f else 0.4f
                particles.spawn(
                    x + 0.02f, y + DashSize * 0.35f,
                    -2.2f - rise, -vy * 0.2f + (rnd() - 0.5f) * 1.2f,
                    0.35f, 0.12f + 0.1f * rise, if (inputHeld) Tint.Gold else Tint.Accent,
                )
            }
        } else if (grounded) {
            exhaust += dt
            while (exhaust > 0.045f) {
                exhaust -= 0.045f
                val footY = if (gravity < 0f) y else y + DashSize
                particles.spawn(
                    x + 0.05f, footY,
                    -1.4f - rnd(), (if (gravity < 0f) 1f else -1f) * (0.4f + rnd() * 0.9f),
                    0.3f, 0.08f, Tint.Light,
                )
            }
        }
    }

    private fun turn(dt: Float) {
        if (mode == DashMode.Ship) {
            // the nose follows where the ship is going
            val target = -atan2(vy, forwardSpeed * mult) * 0.9f
            tilt += (target - tilt) * min(1f, dt * 14f)
            angle = 0f
            return
        }
        tilt = 0f
        if (grounded) {
            // settle to the nearest quarter turn, the way the cube lands flat
            val quarter = (Math.PI / 2).toFloat()
            val to = (angle / quarter).roundToInt() * quarter
            angle += (to - angle) * min(1f, dt * 22f)
        } else {
            // a half turn over the length of a jump
            val rate = Math.PI.toFloat() / (2f * DashJump / DashPull)
            angle += rate * dt * (if (gravity < 0f) 1f else -1f)
        }
    }

    private val forwardSpeed: Float get() = tempo.speed

    // ---- one fixed step, Clone Dash's step() ----------------------------------------------

    private fun step(held: Boolean, tapped: Boolean, dt: Float) {
        inputHeld = held
        val oldY = y
        val oldX = x

        // a ring fires on a fresh tap when the body is within its reach
        var halt = false
        if (tapped) {
            val ring = world.pieces.firstOrNull { it.kind == DashKind.Ring && !it.spent && ringReach(it) }
            if (ring != null) {
                ring.spent = true
                ring.flash = 0f
                vy = -gravity * DashJump
                grounded = false
                halt = true
                burst(ring.x + 0.5f, ring.y + 0.5f, 10, 3f, Tint.Gold)
                jumped = 1f
            }
        }

        if (!halt && mode == DashMode.Cube && grounded && held) {
            vy = -gravity * DashJump
            grounded = false
            jumped = 1f
            val footY = if (gravity < 0f) y else y + DashSize
            burst(x + DashSize / 2f, footY, 5, 1.8f, Tint.Light)
        }

        val forward = forwardSpeed * mult
        val acceleration = if (mode == DashMode.Ship) -gravity * (if (held) ShipClimb else -ShipSink) else gravity * DashPull
        x += forward * dt
        runTime += dt
        y += vy * dt + acceleration * dt * dt / 2f
        vy += acceleration * dt
        if (mode == DashMode.Ship) vy = vy.coerceIn(-ShipLimit, ShipLimit)

        val wasAir = !grounded
        contact(oldX, oldY, forward, dt)
        if (wasAir && grounded && mode == DashMode.Cube) {
            landed = 1f
            val footY = if (gravity < 0f) y else y + DashSize
            burst(x + DashSize / 2f, footY, 6, 2.2f, Tint.Light)
        }
    }

    private fun ringReach(o: DashPiece): Boolean {
        val cx = o.x + 0.5f
        val cy = o.y + 0.5f
        val dx = max(max(x - cx, 0f), cx - x - DashSize)
        val dy = max(max(y - cy, 0f), cy - y - DashSize)
        return dx * dx + dy * dy <= 0.36f
    }

    private fun contact(oldX: Float, oldY: Float, forward: Float, dt: Float) {
        val soft = mode == DashMode.Ship
        grounded = false
        if (y <= 0f) {
            y = 0f
            vy = 0f
            grounded = gravity < 0f
            if (gravity > 0f && !soft) die()
        }
        if (y + DashSize > DashHeight) {
            if (gravity > 0f || soft) {
                y = DashHeight - DashSize
                vy = 0f
                grounded = gravity > 0f
            } else die()
        }
        for (i in 0 until world.pieces.size) {
            if (!alive) return
            val o = world.pieces[i]
            if (o.x > x + DashSize + 1f) continue
            if (o.right < x - 1f) continue
            when (o.kind) {
                DashKind.Ring -> Unit
                DashKind.YellowPad -> Unit
                DashKind.Block -> blockContact(o, oldX, oldY, soft)
                DashKind.Spike, DashKind.SmallSpike -> {
                    if (hitsSpike(o)) die()
                }
                else -> portalContact(o)
            }
        }
        if (!alive) return
        // pads are touched by the body where the step left it
        for (o in world.pieces) {
            if (o.kind != DashKind.YellowPad) continue
            if (o.x > x + DashSize + 1f || o.right < x - 1f) continue
            val padBottom = if (o.flipped) o.y + o.h - 0.25f else o.y
            val touch = boxHits(x, y, x + DashSize, y + DashSize, o.x + 0.1f, padBottom, o.x + 0.9f, padBottom + 0.25f)
            if (touch && !o.touching) {
                vy = -gravity * DashJump
                grounded = false
                o.flash = 0f
                jumped = 1f
                burst(o.x + 0.5f, padBottom + 0.12f, 12, 3.4f, Tint.Gold)
            }
            o.touching = touch
        }
    }

    private fun blockContact(o: DashPiece, oldX: Float, oldY: Float, soft: Boolean) {
        val left = o.x
        val right = o.right
        val bottom = o.y
        val top = o.top
        // the faces that hold the body up
        if (x + DashSize > left + 0.001f && x < right - 0.001f) {
            if ((gravity < 0f || soft) && vy <= 0f && oldY >= top - 0.015f && y <= top) {
                y = top
                vy = 0f
                grounded = gravity < 0f
            } else if ((gravity > 0f || soft) && vy >= 0f && oldY + DashSize <= bottom + 0.015f && y + DashSize >= bottom) {
                y = bottom - DashSize
                vy = 0f
                grounded = gravity > 0f
            }
        }
        // anything else that reaches the hazard box is a wall
        if (boxHits(x + DeathInset, y + DeathInset, x + DashSize - DeathInset, y + DashSize - DeathInset, left, bottom, right, top)) {
            if (soft && oldY + DashSize <= bottom + 0.015f && vy > 0f) {
                y = bottom - DashSize
                vy = 0f
            } else die()
        }
    }

    private fun portalContact(o: DashPiece) {
        val inside = boxHits(x, y, x + DashSize, y + DashSize, o.x, o.y, o.right, o.top)
        if (!inside) {
            o.touching = false
            return
        }
        if (o.touching) return
        o.touching = true
        o.flash = 0f
        portalFlash = 1f
        when (o.kind) {
            DashKind.ShipPortal -> {
                mode = DashMode.Ship
                y = y.coerceIn(0.5f, DashHeight - DashSize - 0.5f)
                vy = -gravity * 3f
                grounded = false
                portalTint = Tint.Magenta
            }
            DashKind.CubePortal -> {
                mode = DashMode.Cube
                portalTint = Tint.Accent
            }
            DashKind.GravityUp, DashKind.GravityDown -> {
                val target = if (o.kind == DashKind.GravityUp) 1f else -1f
                val flip = gravity != target
                gravity = target
                vy = if (flip) gravity * DashFall else 0f
                grounded = false
                portalTint = if (target > 0f) Tint.Cyan else Tint.Orange
            }
            DashKind.SpeedFast -> {
                mult = FastMultiplier
                portalTint = Tint.Gold
            }
            DashKind.SpeedNormal -> {
                mult = 1f
                portalTint = Tint.Light
            }
            else -> Unit
        }
        burst(o.x + 0.3f, y + DashSize / 2f, 14, 3.6f, portalTint)
    }

    private fun hitsSpike(o: DashPiece): Boolean {
        val left = x + SpikeInset
        val right = x + DashSize - SpikeInset
        val bottom = y + SpikeInset
        val top = y + DashSize - SpikeInset
        // the spike is a triangle on its base (on its roof when flipped): over any stretch of the
        // body the tallest part of it is the one nearest its tip
        val lo = max(left, o.x)
        val hi = min(right, o.right)
        if (lo >= hi) return false
        val mid = o.x + o.w / 2f
        val nearest = mid.coerceIn(lo, hi)
        val height = o.h * (1f - abs(nearest - mid) / (o.w / 2f))
        return if (!o.flipped) bottom < o.y + height && top > o.y else top > o.top - height && bottom < o.top
    }

    private fun die() {
        if (!alive) return
        alive = false
        deadTime = 0f
        shake = 1f
        for (i in 0 until 22) {
            val a = i * 0.9f + (rnd() * 0.5f)
            val sp = 2.5f + rnd() * 4f
            particles.spawn(
                x + DashSize / 2f, y + DashSize / 2f,
                kotlin.math.cos(a) * sp, kotlin.math.sin(a) * sp + 2f,
                0.6f + rnd() * 0.35f, 0.1f + rnd() * 0.12f,
                if (i % 3 == 0) Tint.Light else Tint.Accent,
                (rnd() - 0.5f) * 14f,
            )
        }
    }

    private fun burst(px: Float, py: Float, count: Int, speed: Float, tint: Int) {
        for (i in 0 until count) {
            val a = rnd() * 6.2831855f
            val sp = speed * (0.4f + rnd() * 0.6f)
            particles.spawn(px, py, kotlin.math.cos(a) * sp - 1f, kotlin.math.sin(a) * sp, 0.35f + rnd() * 0.25f, 0.07f + rnd() * 0.06f, tint)
        }
    }

    private companion object {
        const val TrailLength = 28
        const val RestartDelay = 0.75f
    }
}

private fun rnd(): Float = Random.nextFloat()

private fun boxHits(al: Float, ab: Float, ar: Float, at: Float, bl: Float, bb: Float, br: Float, bt: Float): Boolean =
    al < br && ar > bl && ab < bt && at > bb

