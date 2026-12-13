// DashEngine.kt

package com.danrey.lalasi.ui.player.styles.dash

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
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
private const val SwingPull = 17f
private const val SwingLimit = 6.5f
private const val UfoKick = 6.6f
internal const val FastMultiplier = 1.25f
internal const val AheadBlocks = 60f

/**
 * The speed-up of a run: the level's pace is multiplied by [start] at [epoch], and the factor rises by
 * [rate] a second up to [cap]. [integral] and [inverse] are the distance it covers and its inverse, so a
 * level can be laid on the beats however the run speeds up.
 */
internal class DashRamp(val start: Float, rate: Float, cap: Float, val epoch: Float) {
    private val top = max(cap, start)
    private val rise = max(rate, 0.0005f)
    private val riseEnd = (top - start) / rise
    private val riseDistance = start * riseEnd + rise * riseEnd * riseEnd / 2f

    /** how many times the level's own pace the run goes at [t] */
    fun at(t: Float): Float = min(top, start + rise * (t - epoch).coerceAtLeast(0f))

    /** the distance the ramp covers from its epoch to [t], in units of the level's pace */
    fun integral(t: Float): Float {
        val s = (t - epoch).coerceAtLeast(0f)
        return if (s <= riseEnd) start * s + rise * s * s / 2f else riseDistance + top * (s - riseEnd)
    }

    /** the time at which [integral] reaches [g] */
    fun inverse(g: Float): Float {
        val c = g.coerceAtLeast(0f)
        val s = if (c <= riseDistance) (sqrt(start * start + 2f * rise * c) - start) / rise else riseEnd + (c - riseDistance) / top
        return epoch + s
    }
}

internal enum class DashMode { Cube, Ship, Ball, Ufo, Wave, Robot, Spider, Swing }

internal enum class DashKind {
    Block, Spike, SmallSpike, Saw, YellowPad, Ring, Warp,
    ShipPortal, CubePortal, GravityUp, GravityDown, SpeedFast, SpeedNormal,
    BallPortal, UfoPortal, WavePortal, RobotPortal, SpiderPortal, SwingPortal,
    SizeMini, SizeNormal, TeleportIn, TeleportOut,
    MovingSaw, MovingBlock,
}

internal class DashPiece(
    val kind: DashKind,
    val x: Float,
    y: Float,
    val w: Float,
    val h: Float,
    val flipped: Boolean = false,
) {
    /** where the bottom of it is now: a moving obstacle changes it as the run goes on */
    var y: Float = y

    /** a moving obstacle goes up and down: y = [baseY] + [amp] * sin([rate] * run time + [phase]) */
    var baseY: Float = y
    var amp = 0f
    var rate = 0f
    var phase = 0f

    /** the exit a teleport portal sends the body to */
    var link: DashPiece? = null

    /** a ring that has been used this run */
    var spent = false

    /** a pad the body is on right now, so it fires once per touch */
    var touching = false

    /** seconds since it was last used or touched, for its flash */
    var flash = 9f
    val right: Float get() = x + w
    val top: Float get() = y + h
}

/**
 * What a run of the game needs to know about the song. [bpm] is null when the song has no measured
 * tempo. [energy], [minor] and [brightness] are the song's mood from the same analysis, each null when
 * it was not read: a song without them is played at the pace its tempo alone gives, nothing is guessed.
 */
internal class DashTempo(
    val bpm: Float?,
    val firstBeatMs: Long,
    val energy: Float? = null,
    val minor: Boolean? = null,
    val brightness: Float? = null,
) {
    val beatSec: Float get() = if (bpm != null) 60f / bpm else NeutralBeatSec

    /** 0 for a slow song, 1 for a fast one */
    private val tempoPart: Float get() = if (bpm != null) ((bpm - 70f) / 110f).coerceIn(0f, 1f) else 0.4f

    /** a major song lifts the pace, a minor one lowers it, an unread key leaves it in the middle */
    private val modeScore: Float get() = when (minor) {
        true -> 0f
        false -> 1f
        null -> 0.5f
    }

    /** how fast the song feels, 0..1: the tempo leads, the energy adds, and a major key lifts it */
    private val liveliness: Float get() =
        if (bpm == null) NeutralLiveliness else (0.55f * tempoPart + 0.25f * (energy ?: tempoPart) + 0.2f * modeScore).coerceIn(0f, 1f)

    /** blocks a second the run starts at: a quiet minor song at 4, a bright fast one at 6 */
    val speed: Float get() = 4f + 2f * liveliness

    /** how much the run speeds up with time, and how far: the more lively the song, the more */
    val rampRate: Float get() = 0.0035f + 0.0035f * liveliness
    val rampCap: Float get() = 1.15f + 0.3f * liveliness

    /** how hard the level is, 0..1: a driving, loud, fast and bright song is hard, a calm or sad one is easy */
    val hardness: Float get() =
        if (bpm == null) NeutralHardness
        else (0.4f * (energy ?: tempoPart) + 0.3f * tempoPart + 0.15f * (brightness ?: 0.5f) + 0.15f * modeScore).coerceIn(0f, 1f)

    companion object {
        /** the pacing a song without a measured tempo is played at; it is not a tempo of the song and the arena doesn't pulse to it */
        const val NeutralBeatSec = 0.5f
        const val NeutralLiveliness = 0.5f
        const val NeutralHardness = 0.4f
    }
}

/**
 * The level from [startX] on, made as it is needed: the same song always makes the same level, laid on
 * the beats when they are known. A level is made for one song; a change of song starts a new one that
 * carries on from the run's place, sharing the [pieces] with the old one. [startT] is the run time at
 * [startX], [ramp] the speed-up from there, [lead] the seconds of clear track before the first thing,
 * and [tierBonus] how many steps of the patterns it starts ahead of the distance it has run.
 */
internal class DashWorld(
    seed: Int,
    tempo: DashTempo,
    private val phaseSec: Float,
    val pieces: ArrayList<DashPiece>,
    val startX: Float,
    startT: Float,
    val ramp: DashRamp,
    lead: Float,
    private val tierBonus: Int,
) {
    private val rng = Random(seed)

    /** blocks a second of this level, before the speed-up and the speed portals */
    val base = tempo.speed
    private val beatSec = tempo.beatSec
    private val hardness = tempo.hardness

    // the patterns this song allows: a calm one stays with the first ones, a driving one gets them all
    private val allowed = (hardness * 3.2f).toInt().coerceIn(1, 3)

    // x as a function of run time: it bends with the speed-up as well as with the portals
    private var anchorX = startX
    private var anchorT = startT
    private var mult = 1f
    private var freeT = startT + lead
    private var inverted = false
    private var generatedTo = startX
    private var cubeLeft = 3
    private var nextSpecial = 0
    private var lastEndX = startX

    private fun pace() = base * mult
    private fun xOf(t: Float) = anchorX + (ramp.integral(t) - ramp.integral(anchorT)) * pace()
    private fun tOf(x: Float) = ramp.inverse(ramp.integral(anchorT) + (x - anchorX) / pace())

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

    // how far the player has got in this level, as the level is made 60 blocks ahead of the player
    private fun progress(): Float = (lastEndX - startX - AheadBlocks).coerceAtLeast(0f)

    private fun tier(): Int = min(allowed, (progress() / 60f).toInt() + tierBonus).coerceIn(0, 3)
    private fun rest(): Float = (1.55f - 0.45f * hardness - 0.12f * tier()).coerceAtLeast(0.9f)

    private fun emit() {
        if (cubeLeft > 0) {
            cubeLeft--
            cubePattern()
            return
        }
        val distance = progress()
        val options = ArrayList<Int>(12)
        if (distance >= 50f) options.add(Special.Ship)
        if (distance >= 90f) options.add(Special.Ball)
        if (distance >= 110f) options.add(Special.Mini)
        if (distance >= 120f && hardness >= 0.35f) options.add(Special.Fast)
        if (distance >= 130f) options.add(Special.Wave)
        if (distance >= 150f) options.add(Special.Teleport)
        if (distance >= 160f && hardness >= 0.45f) options.add(Special.Gravity)
        if (distance >= 170f) options.add(Special.Ufo)
        if (distance >= 210f) options.add(Special.Robot)
        if (distance >= 250f && hardness >= 0.3f) options.add(Special.Spider)
        if (distance >= 300f && hardness >= 0.4f) options.add(Special.Swing)
        if (options.isEmpty()) {
            cubeLeft = 2
            return
        }
        val pick = options[nextSpecial++ % options.size]
        when (pick) {
            Special.Ship -> shipSection()
            Special.Gravity -> gravitySection()
            Special.Ball -> flipSection(DashKind.BallPortal, 4 + rng.nextInt(3), 1.55f)
            Special.Wave -> corridorSection(DashKind.WavePortal, 3, 2, 7, 4, false)
            Special.Ufo -> corridorSection(DashKind.UfoPortal, 2, 1, 6, 4, false)
            Special.Robot -> robotSection()
            Special.Spider -> flipSection(DashKind.SpiderPortal, 5 + rng.nextInt(3), 0.95f)
            Special.Swing -> corridorSection(DashKind.SwingPortal, 3, 2, 6, 3, false)
            Special.Mini -> miniSection()
            Special.Teleport -> teleportSection()
            else -> fastSection()
        }
        cubeLeft = 3 + rng.nextInt(3)
    }

    private object Special {
        const val Ship = 0
        const val Gravity = 1
        const val Fast = 2
        const val Ball = 3
        const val Wave = 4
        const val Ufo = 5
        const val Robot = 6
        const val Spider = 7
        const val Swing = 8
        const val Mini = 9
        const val Teleport = 10
    }

    /** how many blocks the run covers in [seconds] at the pace it has near [atX] */
    private fun blocksFor(seconds: Float, atX: Float): Float = seconds * base * mult * ramp.at(tOf(atX))

    // ---- placing -------------------------------------------------------------------------

    /** the x a thing [len] blocks wide starts at, centred on the next beat that leaves [gapSec] after the last thing */
    private fun startFor(len: Float, gapSec: Float): Float {
        val earliest = xOf(freeT + gapSec)
        val centre = beatAtOrAfter(tOf(earliest + len / 2f))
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

    private fun saw(x: Float) {
        pieces.add(DashPiece(DashKind.Saw, x, yFor(0f, SawSize), SawSize, SawSize, inverted))
    }

    private fun block(x: Float, w: Float, h: Float, y: Float = 0f) {
        pieces.add(DashPiece(DashKind.Block, x, yFor(y, h), w, h, inverted))
    }

    private fun gate(kind: DashKind, x: Float) {
        pieces.add(DashPiece(kind, x, 0f, 0.6f, DashHeight))
    }

    // ---- the cube ------------------------------------------------------------------------

    private enum class Pattern(val len: Float, val tier: Int) {
        Single(1f, 0), Double(2f, 0), Triple(3f, 1), SawPatrol(3.5f, 2), Mixed(1.67f, 1), SawSingle(1.4f, 1), Step(7.2f, 1),
        GateBlock(4f, 3), Stairs(7.5f, 2), Tower(5.5f, 2), PadDouble(4.2f, 2), SawDouble(2.8f, 2), RingHop(5f, 3),
        Slab(5f, 1), Pillars(6.8f, 2),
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
            Pattern.SawSingle -> saw(start + 0.15f)
            Pattern.SawDouble -> { saw(start + 0.15f); saw(start + 1.45f) }
            Pattern.Step -> { block(start, 3f, 1f); spike(start + 6.2f) }
            Pattern.Stairs -> { block(start, 2f, 1f); block(start + 2f, 2f, 2f); spike(start + 6.5f) }
            Pattern.Tower -> { block(start, 3f, 2f); spike(start + 4.5f) }
            Pattern.PadDouble -> {
                pieces.add(DashPiece(DashKind.YellowPad, start, yFor(0f, 0.25f), 1f, 0.25f, inverted))
                spike(start + 2.2f); spike(start + 3.2f)
            }
            // a half-height slab to step onto, and a spike waiting past it
            Pattern.Slab -> { block(start, 2f, 0.5f); spike(start + 4f) }
            // three pillars, each a block taller than the last, to hop up from one to the next
            Pattern.Pillars -> { block(start, 1f, 1f); block(start + 2.4f, 1f, 2f); block(start + 4.8f, 1f, 3f) }
            // a saw that swings up and down, high when the body passes under it, on the beat
            Pattern.SawPatrol -> movingSaw(start + 1f)
            // a block that slides up and down like a gate, open when the body reaches it
            Pattern.GateBlock -> movingBlock(start + 1.5f)
            Pattern.RingHop -> {
                for (i in 0 until 5) spike(start + i)
                pieces.add(DashPiece(DashKind.Ring, start + 2.5f, yFor(1.7f, 1f), 1f, 1f))
            }
        }
        done(start + pattern.len)
    }

    // ---- the ship ------------------------------------------------------------------------

    private fun shipSection() {
        corridorSection(DashKind.ShipPortal, 3, if (hardness < 0.35f) 1 else 2, 6, 4, true)
    }

    /**
     * A corridor of columns for the modes that fly (ship, UFO, wave, swing): [gateKind] turns the body
     * into it, the floor and the roof rise and fall by a block at a time, never closing the way
     * to less than 6 - [maxTotal] blocks, and a portal back to the cube ends it.
     */
    private fun corridorSection(gateKind: DashKind, maxTotal: Int, reach: Int, minColumns: Int, extraColumns: Int, islands: Boolean) {
        val portalX = startFor(0.6f, rest() + 0.4f)
        gate(gateKind, portalX)
        var x = portalX + 0.6f + 5f * ramp.at(tOf(portalX))
        var floor = 0
        var ceiling = 0
        val columns = minColumns + rng.nextInt(extraColumns)
        for (i in 0 until columns) {
            floor = (floor + rng.nextInt(3) - 1).coerceIn(0, reach)
            ceiling = (ceiling + rng.nextInt(3) - 1).coerceIn(0, reach)
            while (floor + ceiling > maxTotal) if (rng.nextBoolean()) floor-- else ceiling--
            // the faster the run, the longer a column, so the body has the same time to climb
            val colW = 3f * ramp.at(tOf(x))
            if (floor > 0) pieces.add(DashPiece(DashKind.Block, x, 0f, colW, floor.toFloat()))
            if (ceiling > 0) pieces.add(DashPiece(DashKind.Block, x, DashHeight - ceiling, colW, ceiling.toFloat(), true))
            // an island in a wide gap, with room to pass above or below it
            if (islands && floor + ceiling <= 1 && rng.nextFloat() < 0.4f) {
                val low = floor + 1.6f
                val high = 3.3f - ceiling
                pieces.add(DashPiece(DashKind.Block, x + colW * 0.25f, low + (high - low) * rng.nextFloat(), colW * 0.5f, 1f))
            }
            x += colW
        }
        // a flat run before the way back to the cube, so it lands on level ground
        x += 3f * ramp.at(tOf(x))
        gate(DashKind.CubePortal, x)
        done(x + 0.6f + 5f * ramp.at(tOf(x)))
    }

    // ---- the ball and the spider: the floor and the roof take turns --------------------------

    private fun ceilSpike(x: Float) {
        pieces.add(DashPiece(DashKind.Spike, x, DashHeight - 1f, 1f, 1f, true))
    }

    private fun ceilSaw(x: Float) {
        pieces.add(DashPiece(DashKind.Saw, x, DashHeight - SawSize, SawSize, SawSize, true))
    }

    /**
     * The body switches between the floor and the roof (the ball by rolling, the spider by jumping across):
     * the hazards stand on one and then the other, so it has to cross before each, [gapSec] apart.
     */
    private fun flipSection(gateKind: DashKind, count: Int, gapSec: Float) {
        val portalX = startFor(0.6f, rest() + 0.4f)
        gate(gateKind, portalX)
        var x = portalX + 0.6f + blocksFor(1.4f, portalX)
        var onFloor = true
        for (i in 0 until count) {
            val shape = rng.nextInt(3)
            if (onFloor) {
                when (shape) {
                    0 -> spike(x)
                    1 -> { spike(x); spike(x + 1f) }
                    else -> saw(x)
                }
            } else {
                when (shape) {
                    0 -> ceilSpike(x)
                    1 -> { ceilSpike(x); ceilSpike(x + 1f) }
                    else -> ceilSaw(x)
                }
            }
            x += blocksFor(gapSec, x) + 1f
            onFloor = !onFloor
        }
        gate(DashKind.CubePortal, x)
        done(x + 0.6f + blocksFor(1.2f, x))
    }

    // ---- the robot ---------------------------------------------------------------------------

    private fun robotSection() {
        val portalX = startFor(0.6f, rest() + 0.4f)
        gate(DashKind.RobotPortal, portalX)
        done(portalX + 0.6f + blocksFor(1.2f, portalX))
        val count = 3 + rng.nextInt(2)
        for (i in 0 until count) cubePattern()
        val exitX = startFor(0.6f, rest() + 0.2f)
        gate(DashKind.CubePortal, exitX)
        done(exitX + 0.6f + blocksFor(1f, exitX))
    }

    // ---- the size portals --------------------------------------------------------------------

    /** a mini cube, a low tunnel to run through and a few small spikes to hop, then back to normal size */
    private fun miniSection() {
        val miniX = startFor(0.6f, rest() + 0.4f)
        gate(DashKind.SizeMini, miniX)
        val tunnelX = miniX + 0.6f + blocksFor(1.1f, miniX)
        val tunnelLen = blocksFor(4.2f, tunnelX)
        pieces.add(DashPiece(DashKind.Block, tunnelX, 2.2f, tunnelLen, DashHeight - 2.2f, true))
        var x = tunnelX + blocksFor(0.9f, tunnelX)
        val limit = tunnelX + tunnelLen - blocksFor(0.7f, tunnelX)
        while (x < limit) {
            spike(x, small = true)
            x += blocksFor(1.15f, x) + rng.nextInt(2)
        }
        val normalX = max(x, tunnelX + tunnelLen) + blocksFor(0.6f, tunnelX)
        gate(DashKind.SizeNormal, normalX)
        done(normalX + 0.6f + blocksFor(1.1f, normalX))
    }

    // ---- the teleport ------------------------------------------------------------------------

    /** a teleport portal that carries the body over a field of spikes to its exit, four beats on */
    private fun teleportSection() {
        val inX = startFor(0.6f, rest() + 0.5f)
        val jump = blocksFor(beatSec * 4f, inX)
        val enter = DashPiece(DashKind.TeleportIn, inX, 0f, 0.6f, 2.4f)
        val outX = inX + 0.6f + jump
        val exit = DashPiece(DashKind.TeleportOut, outX, 0f, 0.6f, 2.4f)
        enter.link = exit
        pieces.add(enter)
        pieces.add(exit)
        // what lies between is only to be skipped
        var x = inX + 2.2f
        while (x < outX - 2.2f) {
            if (rng.nextFloat() < 0.65f) { spike(x); spike(x + 1f) } else saw(x + 0.2f)
            x += 2.6f
        }
        done(outX + 0.6f + blocksFor(1.2f, outX))
    }

    // ---- moving obstacles --------------------------------------------------------------------

    /** a saw that swings up and down: at its highest, clear above the body, as the body passes under it */
    private fun movingSaw(x: Float) {
        val arrive = tOf(x + SawSize / 2f)
        val rate = 6.2831855f / (beatSec * 4f)
        val piece = DashPiece(DashKind.MovingSaw, x, 2.6f, SawSize, SawSize)
        piece.baseY = 1.3f
        piece.amp = 1.3f
        piece.rate = rate
        piece.phase = 1.5707964f - rate * arrive
        piece.y = piece.baseY + piece.amp * sin(rate * arrive + piece.phase)
        pieces.add(piece)
    }

    /** a block that slides up and down like a gate, up out of the way when the body reaches it */
    private fun movingBlock(x: Float) {
        val arrive = tOf(x + 0.5f)
        val rate = 6.2831855f / (beatSec * 4f)
        val piece = DashPiece(DashKind.MovingBlock, x, 3f, 1f, 1.6f)
        piece.baseY = 1.5f
        piece.amp = 1.5f
        piece.rate = rate
        piece.phase = 1.5707964f - rate * arrive
        piece.y = piece.baseY + piece.amp * sin(rate * arrive + piece.phase)
        pieces.add(piece)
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
}

/** a run from the start of the song's level: nothing before it, and the speed-up begins at the start */
internal fun firstWorld(seed: Int, tempo: DashTempo, phaseSec: Float, pieces: ArrayList<DashPiece>): DashWorld =
    DashWorld(seed, tempo, phaseSec, pieces, 0f, 0f, DashRamp(1f, tempo.rampRate, tempo.rampCap, 0f), LeadSeconds, 0)

private const val LeadSeconds = 2.6f
internal const val SawSize = 1.1f

/** a pool of particles, drawn in the arena's own colours */
internal class DashParticles(val capacity: Int = 320) {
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

/** rings that spread from a point and fade: what a portal, a pad, an orb, a landing or a crash sends out */
internal class DashPulses(val capacity: Int = 24) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val age = FloatArray(capacity)
    val span = FloatArray(capacity)
    val reach = FloatArray(capacity)
    val tint = IntArray(capacity)
    private var cursor = 0

    init {
        span.fill(1f)
        age.fill(1f)
    }

    fun spawn(px: Float, py: Float, seconds: Float, blocks: Float, colour: Int) {
        val i = cursor
        cursor = (cursor + 1) % capacity
        x[i] = px; y[i] = py; age[i] = 0f; span[i] = seconds; reach[i] = blocks; tint[i] = colour
    }

    fun update(dt: Float) {
        for (i in 0 until capacity) if (age[i] < span[i]) age[i] += dt
    }

    fun clear() {
        for (i in 0 until capacity) age[i] = span[i]
    }
}

internal object Tint {
    const val Accent = 0
    const val Light = 1
    const val Gold = 2
    const val Cyan = 3
    const val Magenta = 4
    const val Orange = 5
    const val Green = 6
    const val Red = 7
    const val Purple = 8
    const val Blue = 9
}

/** one run of the arena: the cube or ship, the level in front of it, the particles around it */
internal class DashGame {
    var x = 0f
    var y = 0f
    var vy = 0f
    var gravity = -1f
    var mode = DashMode.Cube
    var mult = 1f

    /** how big the body is: 1, or a half after a mini portal */
    var scale = 1f

    /** the side of the body now: the wave is a small arrow, and the size portals change the rest */
    val body: Float get() = DashSize * scale * (if (mode == DashMode.Wave) 0.62f else 1f)
    private var robotHold = 9f

    /** the modes that fly and keep to the roof as well as the floor: blocks hold them up from both sides */
    private val flightLike: Boolean get() = mode == DashMode.Ship || mode == DashMode.Ufo || mode == DashMode.Swing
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
    // every level of a run keeps its pieces in this one list, so a new level carries on from the old
    private val shared = ArrayList<DashPiece>(256)

    /** the level being made now: the last one, which may still lie ahead of the player */
    var world = firstWorld(0, tempo, 0f, shared)
        private set

    // the level whose pace the run goes at; a change of song makes a new one that takes over at its warp
    private var live: DashWorld = world
    private var pendingWorld: DashWorld? = null
    private var deferredSeed = 0
    private var deferredTempo: DashTempo? = null
    private var lastLevel = -1

    /** blocks a second the run goes at now, speed portals and all */
    val pace: Float get() = live.base * live.ramp.at(runTime) * mult

    /** 0 for the slowest pace, 1 for the fastest */
    var heat = 0f
        private set

    /** a flare that comes with every step the pace goes up, 1 at the step and fading away */
    var boost = 0f
        private set

    private var seed = 0
    private var pending: DashTempo? = null
    private var phaseSec = 0f
    private var accumulator = 0f
    private var pruneClock = 0f
    private var trailClock = 0f

    val particles = DashParticles()
    val pulses = DashPulses()

    /** seconds since the song's title card began: it comes first in every run and with every new song */
    var titleClock = 0f
        private set

    /** how many times the run has crashed and started over; the arena puts the song back to its start for each */
    var crashes = 0
        private set

    /** where the lyrics are in the song, ms, set by the arena before every step */
    var lyricMs = 0L

    /** the title card begins again, as a new song starts under the run */
    fun announce() {
        titleClock = 0f
    }

    // the last positions of the body, a ring buffer, for the trail
    val trailX = FloatArray(TrailLength)
    val trailY = FloatArray(TrailLength)
    val trailAngle = FloatArray(TrailLength)
    var trailHead = 0
    var trailCount = 0

    val tempoKnown: Boolean get() = tempo.bpm != null
    val beatSec: Float get() = tempo.beatSec

    // the beat the arena pulses to is the song's that is playing now, read from the song's own position:
    // the run goes on over a change of song, and the pulse follows the new one at once
    private var heard: DashTempo? = null
    private var songMs = 0L
    private var lastBeat = Long.MIN_VALUE

    /** a hit on every beat, 1 on it and fading away quickly */
    var kick = 0f
        private set

    /** whether the song playing has a measured tempo to pulse to */
    val beating: Boolean get() = heard?.bpm != null

    /** the song playing now, with its tempo or null when it has none measured */
    fun hear(song: DashTempo?) {
        heard = song
        lastBeat = Long.MIN_VALUE
        finaleArmed = true
    }

    /** how far through the beat the song is, 0 on the beat; only meaningful while [beating] */
    fun beatPhase(): Float {
        val h = heard ?: return 0f
        if (h.bpm == null) return 0f
        val t = (songMs - h.firstBeatMs) / 1000f / h.beatSec
        return t - floor(t)
    }

    // ---- the beat drop: what the arena does on the big beats of the song ----------------------

    /** a drop, 1 at the hit and fading in about a second: the glow burst and the light rays follow it */
    var drop = 0f
        private set
    var flash = 0f
        private set

    /** the camera's punch in at the drop */
    var zoom = 0f
        private set
    var rgb = 0f
        private set
    var glitch = 0f
        private set

    /** the colour split of the whole picture, at a drop and at a teleport */
    var chroma = 0f
        private set
    var lightning = 0f
        private set
    var shock = 0f
        private set

    /** the camera's shake, from the drops and the downbeats */
    var jolt = 0f
        private set

    /** the weight of the bass: 1 on the first beat of a bar, less on the others, gone in a moment */
    var bass = 0f
        private set

    /** 0 to 1 over the eight beats before a drop: the build-up */
    var build = 0f
        private set

    /** how big the drop is: the song's phrase ends are bigger, the end of the song the biggest */
    var power = 1f
        private set

    /** the last beat of the song: a long white-out that comes to rest in about a second */
    var finale = 0f
        private set
    var dropIndex = 0
        private set

    /** the background changes at every drop: this counts the changes, [sceneT] the seconds since the last */
    var scene = 0
        private set
    var sceneT = 9f
        private set
    var lightSeed = 1
        private set

    /** the colours turn through the hues with the music: how far, in degrees */
    var hue = 0f
        private set
    private var hueTarget = 0f

    /** how long the song is, ms, set by the arena, 0 when not known; the last beat of it is the finale */
    var songLengthMs = 0L
    private var finaleArmed = true

    private fun resetFx() {
        drop = 0f; flash = 0f; zoom = 0f; rgb = 0f; glitch = 0f; chroma = 0f; lightning = 0f; shock = 0f
        jolt = 0f; bass = 0f; build = 0f; finale = 0f; sceneT = 9f
        finaleArmed = true
    }

    private fun listen(songPositionMs: Long, dt: Float) {
        songMs = songPositionMs
        kick = max(0f, kick - dt * 5f)
        bass = max(0f, bass - dt * 6f)
        drop = max(0f, drop - dt * 1.1f)
        flash = max(0f, flash - dt * 3.2f)
        zoom = max(0f, zoom - dt * 3.6f)
        rgb = max(0f, rgb - dt * 2.4f)
        glitch = max(0f, glitch - dt * 3.2f)
        chroma = max(0f, chroma - dt * 3.4f)
        lightning = max(0f, lightning - dt * 2.4f)
        shock = max(0f, shock - dt * 1.3f)
        jolt = max(0f, jolt - dt * 4.5f)
        finale = max(0f, finale - dt * 0.9f)
        sceneT += dt
        hue += (hueTarget - hue) * min(1f, dt * 1.6f)
        // the last beat of the song
        val length = songLengthMs
        if (length > 0L) {
            if (songMs < length - 4000L) {
                finaleArmed = true
            } else if (finaleArmed && alive && songMs >= length - 450L) {
                finaleArmed = false
                triggerDrop(1.45f, true, heard)
            }
        }
        val h = heard
        if (h == null || h.bpm == null) {
            build = 0f
            return
        }
        val beats = (songMs - h.firstBeatMs) / 1000f / h.beatSec
        val n = floor(beats).toLong()
        val inPhrase = beats - floor(beats / 32f) * 32f
        build = if (alive && beats > 8f) ((inPhrase - 24f) / 8f).coerceIn(0f, 1f) else 0f
        if (n != lastBeat) {
            if (lastBeat != Long.MIN_VALUE && n > lastBeat) {
                kick = 1f
                onBeat(n, h)
            }
            lastBeat = n
        }
    }

    private fun onBeat(n: Long, h: DashTempo) {
        val inBar = Math.floorMod(n, 4L).toInt()
        bass = if (inBar == 0) 1f else 0.55f
        if (inBar == 0) jolt = max(jolt, 0.16f)
        if (alive && n > 0L && Math.floorMod(n, 32L) == 0L) {
            triggerDrop(if (Math.floorMod(n, 64L) == 0L) 1.2f else 0.85f, false, h)
        }
    }

    /**
     * A drop: a flash, a burst of light, a shockwave, a punch of the camera, a split of the colours,
     * a strike of lightning, a glitch, a new background and an explosion of particles. A calm song gets the
     * lighter one of it; the end of the song gets all of it, and more.
     */
    private fun triggerDrop(strength: Float, last: Boolean, h: DashTempo?) {
        if (!alive) return
        val rich = last || (h?.energy ?: 0.6f) >= 0.35f
        dropIndex++
        power = strength
        drop = 1f
        flash = 1f
        zoom = 1f
        shock = 1f
        jolt = max(jolt, 0.55f * strength)
        scene++
        sceneT = 0f
        hueTarget += 41f
        if (rich) {
            rgb = 1f
            glitch = 1f
            chroma = 1f
            lightning = 1f
            lightSeed = dropIndex * 7 + 3
        }
        if (last) finale = 1f
        val cx = x + body / 2f
        val cy = y + body / 2f
        val count = if (last) 130 else 70
        for (i in 0 until count) {
            val a = rnd() * 6.2831855f
            val sp = (3f + rnd() * 9f) * strength
            val colour = when (i % 4) {
                0 -> Tint.Light
                1 -> Tint.Accent
                2 -> Tint.Gold
                else -> Tint.Cyan
            }
            particles.spawn(cx, cy, cos(a) * sp, sin(a) * sp, 0.7f + rnd() * 0.7f, 0.08f + rnd() * 0.14f, colour, (rnd() - 0.5f) * 10f)
        }
        pulses.spawn(cx, cy, 0.9f, 14f * strength, Tint.Light)
        pulses.spawn(cx, cy, 1.1f, 9f * strength, Tint.Accent)
        if (rich) pulses.spawn(cx, cy, 1.3f, 19f * strength, Tint.Gold)
    }

    fun begin(songSeed: Int, newTempo: DashTempo, songPositionMs: Long) {
        seed = songSeed
        tempo = newTempo
        pending = null
        attempts = 0
        reset(songPositionMs)
    }

    /** the run goes back to the start; the beats of the level are laid on the song's own from the song's position now */
    fun reset(songPositionMs: Long, countAttempt: Boolean = true) {
        if (countAttempt) attempts++
        pending?.let { tempo = it; pending = null }
        x = 0f; y = 0f; vy = 0f; gravity = -1f; mode = DashMode.Cube; mult = 1f; scale = 1f; robotHold = 9f
        grounded = true; alive = true; runTime = 0f; deadTime = 0f; angle = 0f; tilt = 0f
        inputHeld = false; shake = 0f; landed = 0f; jumped = 0f; portalFlash = 0f
        accumulator = 0f; pruneClock = 0f; trailClock = 0f
        trailHead = 0; trailCount = 0
        particles.clear()
        pulses.clear()
        titleClock = 0f
        resetFx()
        val beat = tempo.beatSec
        phaseSec = if (tempo.bpm != null) {
            val sinceFirst = (songPositionMs - tempo.firstBeatMs) / 1000f
            val into = sinceFirst - floor(sinceFirst / beat) * beat
            if (into <= 0f) 0f else beat - into
        } else 0f
        shared.clear()
        world = firstWorld(seed, tempo, phaseSec, shared)
        live = world
        pendingWorld = null
        deferredTempo = null
        lastLevel = -1
        boost = 0f
        world.ensure(AheadBlocks)
    }

    /** the song's own tempo arrived: the next run is laid on it, and a run that has hardly begun starts over on it now */
    fun adopt(newTempo: DashTempo, songPositionMs: Long) {
        pending = newTempo
        if (x < 12f || !alive) {
            reset(songPositionMs, countAttempt = !alive)
        } else if (pendingWorld != null) {
            // the level made for this song is still ahead: lay it again on the song's own tempo
            swap(seed, newTempo, songPositionMs)
        }
    }

    /**
     * A new song begins while the run goes on. The run is not started over: what is already on screen
     * stays, the way is cleared of what lay beyond it, any portal the player is still to take is put
     * right with a gate or two, and a warp carries it into the new song's level (its own seed, its
     * own tempo and mood, laid on its own beats). [songPositionMs] is the song's position now.
     */
    fun swap(newSeed: Int, newTempo: DashTempo, songPositionMs: Long) {
        seed = newSeed
        pending = newTempo
        // a crash restarts the run on the new song anyway
        if (!alive) return
        val upcoming = pendingWorld
        // a warp already on screen can't be taken back: the new song waits for it
        if (upcoming != null && upcoming.startX <= x + SwapAhead) {
            deferredSeed = newSeed
            deferredTempo = newTempo
            return
        }
        deferredTempo = null
        tempo = newTempo
        var cut = x + SwapAhead
        // a teleport the body is to take has its exit as part of the way: the cut falls after it
        for (o in shared) {
            val exit = o.link
            if (o.kind == DashKind.TeleportIn && exit != null && o.x > x - 1f && o.x < cut && exit.right + 1f > cut) cut = exit.right + 1f
        }
        shared.removeAll { it.x > cut || (it.kind == DashKind.Warp && it.x > x) }
        pendingWorld = null

        // what the player will be by the cut, from the portals that are left ahead
        var nextMode = mode
        var nextGravity = gravity
        var nextMult = mult
        var nextScale = scale
        val ahead = shared.filter { it.x > x + 0.3f && isPortal(it.kind) }.sortedBy { it.x }
        for (o in ahead) when (o.kind) {
            DashKind.ShipPortal -> nextMode = DashMode.Ship
            DashKind.CubePortal -> nextMode = DashMode.Cube
            DashKind.BallPortal -> nextMode = DashMode.Ball
            DashKind.UfoPortal -> nextMode = DashMode.Ufo
            DashKind.WavePortal -> nextMode = DashMode.Wave
            DashKind.RobotPortal -> nextMode = DashMode.Robot
            DashKind.SpiderPortal -> nextMode = DashMode.Spider
            DashKind.SwingPortal -> nextMode = DashMode.Swing
            DashKind.SizeMini -> nextScale = 0.5f
            DashKind.SizeNormal -> nextScale = 1f
            DashKind.GravityUp -> nextGravity = 1f
            DashKind.GravityDown -> nextGravity = -1f
            DashKind.SpeedFast -> nextMult = FastMultiplier
            DashKind.SpeedNormal -> nextMult = 1f
            else -> Unit
        }

        // gates that put the cube back on the ground at normal speed, for the new level to begin from
        var gateX = max(cut, shared.maxOfOrNull { it.right } ?: cut) + 1.5f
        val gates = ArrayList<DashPiece>(3)
        fun addGate(kind: DashKind) {
            val gate = DashPiece(kind, gateX, 0f, 0.6f, DashHeight)
            shared.add(gate)
            gates.add(gate)
            gateX += 3.5f
        }
        if (nextMode != DashMode.Cube) addGate(DashKind.CubePortal)
        if (nextScale < 1f) addGate(DashKind.SizeNormal)
        if (nextGravity > 0f) addGate(DashKind.GravityDown)
        if (nextMult > 1f) addGate(DashKind.SpeedNormal)

        // the warp, and the new level from the middle of it
        val warpX = gateX
        shared.add(DashPiece(DashKind.Warp, warpX, 0f, WarpWidth, DashHeight))
        val startX = warpX + WarpWidth / 2f
        val speedPortals = (ahead + gates).filter { it.kind == DashKind.SpeedFast || it.kind == DashKind.SpeedNormal }.sortedBy { it.x }
        val startT = timeAt(startX, speedPortals)
        val ramp = DashRamp(min(newTempo.rampCap, live.ramp.at(startT)), newTempo.rampRate, newTempo.rampCap, startT)
        val beat = newTempo.beatSec
        val phase = if (newTempo.bpm != null) {
            val sinceFirst = (songPositionMs - newTempo.firstBeatMs) / 1000f
            val into = sinceFirst - floor(sinceFirst / beat) * beat
            runTime + (if (into <= 0f) 0f else beat - into)
        } else 0f
        val next = DashWorld(newSeed, newTempo, phase, shared, startX, startT, ramp, 0.9f, 1)
        world = next
        pendingWorld = next
        next.ensure(x + AheadBlocks)
    }

    private fun isPortal(kind: DashKind): Boolean = when (kind) {
        DashKind.ShipPortal, DashKind.CubePortal, DashKind.GravityUp, DashKind.GravityDown,
        DashKind.SpeedFast, DashKind.SpeedNormal, DashKind.BallPortal, DashKind.UfoPortal,
        DashKind.WavePortal, DashKind.RobotPortal, DashKind.SpiderPortal, DashKind.SwingPortal,
        DashKind.SizeMini, DashKind.SizeNormal -> true
        else -> false
    }

    /** the run time at which the player reaches [target], at the pace of the level now and the speed portals on the way */
    private fun timeAt(target: Float, portals: List<DashPiece>): Float {
        var px = x
        var t = runTime
        var m = mult
        var next = 0
        var guard = 0
        while (px < target && guard++ < 4000) {
            while (next < portals.size && portals[next].x <= px) {
                m = if (portals[next].kind == DashKind.SpeedFast) FastMultiplier else 1f
                next++
            }
            val v = live.base * live.ramp.at(t) * m
            val dt = min(1f / 60f, (target - px) / v)
            px += v * dt
            t += dt
        }
        return t
    }

    /** the run reaches the warp: the new song's level takes over, with its pace */
    private fun enter(next: DashWorld) {
        live = next
        pendingWorld = null
        portalFlash = 1f
        portalTint = Tint.Light
        pulses.spawn(x + body / 2f, y + body / 2f, 0.7f, 4.5f, Tint.Light)
        pulses.spawn(x + body / 2f, y + body / 2f, 0.9f, 7f, Tint.Gold)
        burst(x + body / 2f, y + body / 2f, 22, 5f, Tint.Light)
        burst(x + body / 2f, y + body / 2f, 12, 4f, Tint.Gold)
        val queued = deferredTempo
        if (queued != null) {
            deferredTempo = null
            swap(deferredSeed, queued, songMs)
        }
    }

    /** moves the run on by [dt] seconds of the frame, in fixed steps */
    fun advance(dt: Float, held: Boolean, tapped: Boolean, songPositionMs: Long) {
        listen(songPositionMs, dt)
        if (!alive) {
            deadTime += dt
            particles.update(dt, -9f)
            pulses.update(dt)
            shake = max(0f, shake - dt * 4f)
            if (deadTime > RestartDelay) {
                // the run starts over and so does the song: the arena puts it back to 0, so the level is laid from there
                crashes++
                reset(0L)
            }
            return
        }
        titleClock += dt
        accumulator += min(dt, 0.05f)
        var tap = tapped
        while (accumulator >= DashStep && alive) {
            step(held || tap, tap || (held && !inputHeld), DashStep)
            tap = false
            accumulator -= DashStep
        }
        val now = pace
        heat = ((now - 4f) / 4.8f).coerceIn(0f, 1f)
        val level = floor(now / 0.4f).toInt()
        boost = max(0f, boost - dt * 1.6f)
        // every step the pace goes up is a flare; going slower is not
        if (lastLevel >= 0 && level > lastLevel) boost = 1f
        lastLevel = level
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
        particles.update(dt, if (flightLike || mode == DashMode.Wave) 0f else -6f)
        pulses.update(dt)
        for (p in world.pieces) if (p.flash < 9f) p.flash += dt
        emitMotion(dt)
        turn(dt)
    }

    private var exhaust = 0f

    private fun emitMotion(dt: Float) {
        if (flightLike) {
            exhaust += dt
            while (exhaust > 0.03f) {
                exhaust -= 0.03f
                val rise = if (inputHeld) 1f else 0.4f
                particles.spawn(
                    x + 0.02f, y + body * 0.35f,
                    -2.2f - rise, -vy * 0.2f + (rnd() - 0.5f) * 1.2f,
                    0.35f, 0.12f + 0.1f * rise, if (inputHeld) Tint.Gold else Tint.Accent,
                )
            }
        } else if (mode == DashMode.Wave) {
            // sparks off the tail of the arrow
            exhaust += dt
            while (exhaust > 0.025f) {
                exhaust -= 0.025f
                particles.spawn(
                    x, y + body / 2f,
                    -2.4f - rnd(), (rnd() - 0.5f) * 1.4f,
                    0.4f, 0.07f + 0.05f * rnd(), if (inputHeld) Tint.Cyan else Tint.Accent,
                )
            }
        } else if (grounded) {
            exhaust += dt
            while (exhaust > 0.045f) {
                exhaust -= 0.045f
                val footY = if (gravity < 0f) y else y + body
                particles.spawn(
                    x + 0.05f, footY,
                    -1.4f - rnd(), (if (gravity < 0f) 1f else -1f) * (0.4f + rnd() * 0.9f),
                    0.3f, 0.08f, Tint.Light,
                )
            }
        }
    }

    private fun turn(dt: Float) {
        when (mode) {
            DashMode.Ship, DashMode.Swing -> {
                // the nose follows where the body is going
                val target = -atan2(vy, pace) * 0.9f
                tilt += (target - tilt) * min(1f, dt * 14f)
                angle = 0f
                return
            }
            DashMode.Ufo -> {
                val target = (-vy * 0.045f).coerceIn(-0.35f, 0.35f)
                tilt += (target - tilt) * min(1f, dt * 14f)
                angle = 0f
                return
            }
            DashMode.Wave -> {
                val target = -atan2(vy, pace)
                tilt += (target - tilt) * min(1f, dt * 40f)
                angle = 0f
                return
            }
            DashMode.Robot, DashMode.Spider -> {
                tilt = 0f
                angle = 0f
                return
            }
            DashMode.Ball -> {
                tilt = 0f
                angle += pace / (body / 2f) * dt * 0.55f * (if (gravity < 0f) 1f else -1f)
                return
            }
            DashMode.Cube -> Unit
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

    /** the body changes into [next], keeping its centre where it was; leaving a mode that turns gravity over puts it back */
    private fun changeMode(next: DashMode) {
        if (next == mode) return
        val before = body
        val flips = mode == DashMode.Ball || mode == DashMode.Spider || mode == DashMode.Swing
        mode = next
        val after = body
        y = (y + (before - after) / 2f).coerceIn(0f, DashHeight - after)
        val keepsFlipping = next == DashMode.Ball || next == DashMode.Spider || next == DashMode.Swing
        if (flips && !keepsFlipping) gravity = -1f
        robotHold = 9f
    }

    private fun changeScale(next: Float) {
        val before = body
        scale = next
        val after = body
        y = (y + (before - after) / 2f).coerceIn(0f, DashHeight - after)
    }

    /** a mini body jumps a little lower, a normal one as it did */
    private fun jumpScale(): Float = 0.65f + 0.35f * scale

    /** the spider jumps to the other side: to the roof, or the floor, or the first block in the way */
    private fun spiderFlip() {
        val up = gravity < 0f
        var target = if (up) DashHeight - body else 0f
        for (o in shared) {
            if (o.kind != DashKind.Block && o.kind != DashKind.MovingBlock) continue
            if (o.x >= x + body - 0.001f || o.right <= x + 0.001f) continue
            if (up) {
                if (o.y >= y + body - 0.01f) target = min(target, o.y - body)
            } else {
                if (o.top <= y + 0.01f) target = max(target, o.top)
            }
        }
        // a line of sparks between where it was and where it is
        val steps = 10
        for (i in 0..steps) {
            val k = i / steps.toFloat()
            particles.spawn(x + body / 2f, y + (target - y) * k + body / 2f, -0.8f - rnd(), (rnd() - 0.5f) * 1.2f, 0.35f, 0.09f, Tint.Purple)
        }
        pulses.spawn(x + body / 2f, target + body / 2f, 0.4f, 1.8f, Tint.Purple)
        y = target
        gravity = -gravity
        vy = 0f
        grounded = true
        jumped = 1f
    }

    /** the teleport portal [o] sends the body to its exit: the picture splits and glitches over the jump */
    private fun teleport(o: DashPiece) {
        val exit = o.link ?: return
        burst(o.x + 0.3f, y + body / 2f, 16, 4f, Tint.Orange)
        x = exit.x + 0.3f
        y = (exit.y + exit.h / 2f - body / 2f).coerceIn(0f, DashHeight - body)
        trailCount = 0
        trailHead = 0
        chroma = 1f
        glitch = 1f
        flash = max(flash, 0.5f)
        burst(x + body / 2f, y + body / 2f, 18, 4.5f, Tint.Orange)
        pulses.spawn(x + body / 2f, y + body / 2f, 0.6f, 4f, Tint.Orange)
    }

    // ---- one fixed step, Clone Dash's step() ----------------------------------------------

    private fun step(held: Boolean, tapped: Boolean, dt: Float) {
        inputHeld = held
        val oldY = y
        val oldX = x
        // the moving obstacles are where their swing has them at this moment
        for (o in shared) if (o.amp != 0f) o.y = o.baseY + o.amp * sin(o.rate * runTime + o.phase)

        // a ring fires on a fresh tap when the body is within its reach
        var halt = false
        if (tapped) {
            val ring = world.pieces.firstOrNull { it.kind == DashKind.Ring && !it.spent && ringReach(it) }
            if (ring != null) {
                ring.spent = true
                ring.flash = 0f
                if (mode == DashMode.Ball || mode == DashMode.Swing) {
                    gravity = -gravity
                    vy = gravity * DashFall * 0.6f
                } else {
                    vy = -gravity * DashJump * jumpScale()
                }
                grounded = false
                halt = true
                burst(ring.x + 0.5f, ring.y + 0.5f, 10, 3f, Tint.Gold)
                pulses.spawn(ring.x + 0.5f, ring.y + 0.5f, 0.45f, 1.6f, Tint.Gold)
                jumped = 1f
            }
        }

        if (!halt) {
            val footY = if (gravity < 0f) y else y + body
            when (mode) {
                DashMode.Cube -> if (grounded && held) {
                    vy = -gravity * DashJump * jumpScale()
                    grounded = false
                    jumped = 1f
                    burst(x + body / 2f, footY, 5, 1.8f, Tint.Light)
                }
                // the robot jumps as high as the finger stays down
                DashMode.Robot -> if (grounded && held) {
                    vy = -gravity * DashJump * 0.8f * jumpScale()
                    robotHold = 0f
                    grounded = false
                    jumped = 1f
                    burst(x + body / 2f, footY, 6, 2f, Tint.Light)
                }
                // the ball turns gravity over when it is on a surface
                DashMode.Ball -> if (tapped && grounded) {
                    gravity = -gravity
                    vy = gravity * 1.5f
                    grounded = false
                    jumped = 1f
                    burst(x + body / 2f, footY, 8, 2.4f, Tint.Red)
                    pulses.spawn(x + body / 2f, footY, 0.3f, 1.2f, Tint.Red)
                }
                // the UFO hops in the air at every tap
                DashMode.Ufo -> if (tapped) {
                    vy = -gravity * UfoKick * (0.7f + 0.3f * scale)
                    grounded = false
                    jumped = 1f
                    burst(x + body / 2f, y + body * 0.2f, 6, 2.2f, Tint.Orange)
                    pulses.spawn(x + body / 2f, y + body * 0.2f, 0.3f, 1.1f, Tint.Orange)
                }
                DashMode.Spider -> if (tapped && grounded) spiderFlip()
                // the swing turns gravity over in the air
                DashMode.Swing -> if (tapped) {
                    gravity = -gravity
                    jumped = 1f
                    burst(x + body / 2f, y + body / 2f, 7, 2.2f, Tint.Gold)
                }
                DashMode.Ship, DashMode.Wave -> Unit
            }
        }

        val forward = live.base * live.ramp.at(runTime + dt / 2f) * mult
        var acceleration = gravity * DashPull
        when (mode) {
            DashMode.Ship -> acceleration = -gravity * (if (held) ShipClimb else -ShipSink)
            DashMode.Ball -> acceleration = gravity * DashPull * 0.9f
            DashMode.Ufo -> acceleration = gravity * DashPull * 0.85f
            DashMode.Wave -> acceleration = 0f
            DashMode.Swing -> acceleration = gravity * SwingPull
            DashMode.Robot -> {
                robotHold += dt
                if (held && vy * -gravity > 0f && robotHold < 0.28f) acceleration = gravity * DashPull * 0.35f
            }
            DashMode.Cube, DashMode.Spider -> Unit
        }
        x += forward * dt
        runTime += dt
        // the wave goes at a slant as fast as the level goes: up while the finger is down, down while not
        if (mode == DashMode.Wave) vy = (if (held) -gravity else gravity) * forward
        y += vy * dt + acceleration * dt * dt / 2f
        vy += acceleration * dt
        when (mode) {
            DashMode.Ship -> vy = vy.coerceIn(-ShipLimit, ShipLimit)
            DashMode.Ufo -> vy = vy.coerceIn(-9f, 9f)
            DashMode.Swing -> vy = vy.coerceIn(-SwingLimit, SwingLimit)
            DashMode.Ball -> vy = vy.coerceIn(-13f, 13f)
            else -> Unit
        }

        val wasAir = !grounded
        contact(oldX, oldY, forward, dt)
        val upcoming = pendingWorld
        if (alive && upcoming != null && x + body / 2f >= upcoming.startX) enter(upcoming)
        if (wasAir && grounded && (mode == DashMode.Cube || mode == DashMode.Robot)) {
            landed = 1f
            val footY = if (gravity < 0f) y else y + body
            burst(x + body / 2f, footY, 6, 2.2f, Tint.Light)
            pulses.spawn(x + body / 2f, footY, 0.3f, 0.9f, Tint.Light)
        }
    }

    private fun ringReach(o: DashPiece): Boolean {
        val cx = o.x + 0.5f
        val cy = o.y + 0.5f
        val dx = max(max(x - cx, 0f), cx - x - body)
        val dy = max(max(y - cy, 0f), cy - y - body)
        return dx * dx + dy * dy <= 0.36f
    }

    private fun contact(oldX: Float, oldY: Float, forward: Float, dt: Float) {
        val soft = flightLike
        // the cube and the robot die on the far side; every other body slides along the floor and the roof
        val edges = mode != DashMode.Cube && mode != DashMode.Robot
        grounded = false
        if (y <= 0f) {
            y = 0f
            vy = 0f
            grounded = gravity < 0f
            if (gravity > 0f && !edges) die()
        }
        if (y + body > DashHeight) {
            if (gravity > 0f || edges) {
                y = DashHeight - body
                vy = 0f
                grounded = gravity > 0f
            } else die()
        }
        for (i in 0 until world.pieces.size) {
            if (!alive) return
            val o = world.pieces[i]
            if (o.x > x + body + 1f) continue
            if (o.right < x - 1f) continue
            when (o.kind) {
                DashKind.Ring, DashKind.YellowPad, DashKind.Warp, DashKind.TeleportOut -> Unit
                DashKind.Block, DashKind.MovingBlock -> blockContact(o, oldX, oldY, soft)
                DashKind.Spike, DashKind.SmallSpike -> {
                    if (hitsSpike(o)) die()
                }
                DashKind.Saw, DashKind.MovingSaw -> if (hitsSaw(o)) die()
                else -> portalContact(o)
            }
        }
        if (!alive) return
        // pads are touched by the body where the step left it
        for (o in world.pieces) {
            if (o.kind != DashKind.YellowPad) continue
            if (o.x > x + body + 1f || o.right < x - 1f) continue
            val padBottom = if (o.flipped) o.y + o.h - 0.25f else o.y
            val touch = boxHits(x, y, x + body, y + body, o.x + 0.1f, padBottom, o.x + 0.9f, padBottom + 0.25f)
            if (touch && !o.touching) {
                if (mode == DashMode.Ball || mode == DashMode.Swing) {
                    gravity = -gravity
                    vy = gravity * DashFall * 0.6f
                } else {
                    vy = -gravity * DashJump * jumpScale()
                }
                grounded = false
                o.flash = 0f
                jumped = 1f
                burst(o.x + 0.5f, padBottom + 0.12f, 12, 3.4f, Tint.Gold)
                pulses.spawn(o.x + 0.5f, padBottom + 0.12f, 0.45f, 1.8f, Tint.Gold)
            }
            o.touching = touch
        }
    }

    private fun blockContact(o: DashPiece, oldX: Float, oldY: Float, soft: Boolean) {
        val left = o.x
        val right = o.right
        val bottom = o.y
        val top = o.top
        // the wave has no feet: anything of a block that it touches kills it
        if (mode == DashMode.Wave) {
            val trim = DeathInset * 0.5f
            if (boxHits(x + trim, y + trim, x + body - trim, y + body - trim, left, bottom, right, top)) die()
            return
        }
        // the faces that hold the body up
        if (x + body > left + 0.001f && x < right - 0.001f) {
            if ((gravity < 0f || soft) && vy <= 0f && oldY >= top - 0.015f && y <= top) {
                y = top
                vy = 0f
                grounded = gravity < 0f
            } else if ((gravity > 0f || soft) && vy >= 0f && oldY + body <= bottom + 0.015f && y + body >= bottom) {
                y = bottom - body
                vy = 0f
                grounded = gravity > 0f
            }
        }
        // anything else that reaches the hazard box is a wall
        if (boxHits(x + DeathInset, y + DeathInset, x + body - DeathInset, y + body - DeathInset, left, bottom, right, top)) {
            if (soft && oldY + body <= bottom + 0.015f && vy > 0f) {
                y = bottom - body
                vy = 0f
            } else die()
        }
    }

    private fun portalContact(o: DashPiece) {
        val inside = boxHits(x, y, x + body, y + body, o.x, o.y, o.right, o.top)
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
                changeMode(DashMode.Ship)
                y = y.coerceIn(0.5f, DashHeight - body - 0.5f)
                vy = -gravity * 3f
                grounded = false
                portalTint = Tint.Magenta
            }
            DashKind.CubePortal -> {
                changeMode(DashMode.Cube)
                portalTint = Tint.Green
            }
            DashKind.BallPortal -> {
                changeMode(DashMode.Ball)
                grounded = false
                portalTint = Tint.Red
            }
            DashKind.UfoPortal -> {
                changeMode(DashMode.Ufo)
                y = y.coerceIn(0.5f, DashHeight - body - 0.5f)
                vy = -gravity * 2f
                grounded = false
                portalTint = Tint.Orange
            }
            DashKind.WavePortal -> {
                changeMode(DashMode.Wave)
                grounded = false
                portalTint = Tint.Blue
            }
            DashKind.RobotPortal -> {
                changeMode(DashMode.Robot)
                portalTint = Tint.Light
            }
            DashKind.SpiderPortal -> {
                changeMode(DashMode.Spider)
                portalTint = Tint.Purple
            }
            DashKind.SwingPortal -> {
                changeMode(DashMode.Swing)
                y = y.coerceIn(0.5f, DashHeight - body - 0.5f)
                vy = 0f
                grounded = false
                portalTint = Tint.Gold
            }
            DashKind.SizeMini -> {
                changeScale(0.5f)
                portalTint = Tint.Magenta
            }
            DashKind.SizeNormal -> {
                changeScale(1f)
                portalTint = Tint.Cyan
            }
            DashKind.TeleportIn -> {
                teleport(o)
                portalTint = Tint.Orange
            }
            DashKind.GravityUp, DashKind.GravityDown -> {
                val target = if (o.kind == DashKind.GravityUp) 1f else -1f
                val flip = gravity != target
                gravity = target
                vy = if (flip) gravity * DashFall else 0f
                grounded = false
                portalTint = if (target > 0f) Tint.Gold else Tint.Cyan
            }
            DashKind.SpeedFast -> {
                mult = FastMultiplier
                portalTint = Tint.Orange
            }
            DashKind.SpeedNormal -> {
                mult = 1f
                portalTint = Tint.Cyan
            }
            else -> Unit
        }
        burst(o.x + 0.3f, y + body / 2f, 14, 3.6f, portalTint)
        pulses.spawn(o.x + 0.3f, y + body / 2f, 0.55f, 3f, portalTint)
    }

    /** the saw is a circle: it kills when the body, a little smaller than it looks, reaches into it */
    private fun hitsSaw(o: DashPiece): Boolean {
        val cx = o.x + o.w / 2f
        val cy = o.y + o.h / 2f
        val radius = o.w / 2f * 0.84f
        val nearX = cx.coerceIn(x + 0.08f, x + body - 0.08f)
        val nearY = cy.coerceIn(y + 0.08f, y + body - 0.08f)
        val dx = cx - nearX
        val dy = cy - nearY
        return dx * dx + dy * dy < radius * radius
    }

    private fun hitsSpike(o: DashPiece): Boolean {
        val left = x + SpikeInset
        val right = x + body - SpikeInset
        val bottom = y + SpikeInset
        val top = y + body - SpikeInset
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
        pulses.spawn(x + body / 2f, y + body / 2f, 0.55f, 5f, Tint.Light)
        pulses.spawn(x + body / 2f, y + body / 2f, 0.8f, 8f, Tint.Accent)
        for (i in 0 until 34) {
            val a = i * 0.9f + (rnd() * 0.5f)
            val sp = 2.5f + rnd() * 4f
            particles.spawn(
                x + body / 2f, y + body / 2f,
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
        const val TrailLength = 48
        const val SwapAhead = 11f
        const val WarpWidth = 1.4f
        const val RestartDelay = 0.75f
    }
}

private fun rnd(): Float = Random.nextFloat()

private fun boxHits(al: Float, ab: Float, ar: Float, at: Float, bl: Float, bb: Float, br: Float, bt: Float): Boolean =
    al < br && ar > bl && ab < bt && at > bb

