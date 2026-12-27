package com.praveenpuglia.cleansms.ui.inbox

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutBounce
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.praveenpuglia.cleansms.R
import java.time.LocalDate
import java.time.Month
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The year being welcomed, from 26 December to 7 January; null the rest of the time. */
internal fun newYearAround(today: LocalDate): Int? = when {
    today.month == Month.DECEMBER && today.dayOfMonth >= 26 -> today.year + 1
    today.month == Month.JANUARY && today.dayOfMonth <= 7 -> today.year
    else -> null
}

internal object NewYearTestTags {
    const val FIREWORK = "main_firework"
    const val SHOW = "new_year_show"
}

internal const val TAPS_TO_LAUNCH = 3

/** A firework that wiggles now and then, spitting sparks. Each tap makes it bigger and wilder, and the last one sets it off:
 * [onLaunch] gets its place in the window, and the button stays empty while it's [flying]. */
@Composable
internal fun FireworkButton(flying: Boolean, onLaunch: (Offset) -> Unit) {
    var place by remember { mutableStateOf(Offset.Zero) }
    var taps by remember { mutableIntStateOf(0) }
    val angle = remember { Animatable(0f) }
    val burning = remember { Animatable(1f) } // 0 to 1 over one wiggle; nothing burns at either end
    val embers = remember(taps) { List(12 + taps * 8) { Ember(Random.nextFloat() * 0.65f, Random.nextFloat() - 0.5f, 0.5f + Random.nextFloat() * 0.5f, EmberColors.random()) } }
    val scale by animateFloatAsState(1f + taps * 0.25f, spring(Spring.DampingRatioMediumBouncy), label = "firework")
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(taps) {
        while (true) {
            val swings = 4 + taps * 3
            launch {
                burning.snapTo(0f)
                burning.animateTo(1f, tween(swings * 80 + 600, easing = LinearEasing))
            }
            repeat(swings) { angle.animateTo((if (it % 2 == 0) 14f else -14f) * (1f + taps * 0.4f), tween(80)) }
            angle.animateTo(0f, spring(Spring.DampingRatioHighBouncy))
            delay(2_500) // still in between, so an open inbox isn't redrawing all the time
        }
    }
    val description = stringResource(R.string.new_year_firework)
    // Not an IconButton: that clips to its circle, and with it the sparks
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clickable(interactionSource = null, indication = ripple(bounded = false, radius = 24.dp), role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                if (++taps == TAPS_TO_LAUNCH) {
                    taps = 0
                    onLaunch(place)
                }
            }
            .semantics { contentDescription = description }
            .testTag(NewYearTestTags.FIREWORK)
            .onGloballyPositioned { place = it.boundsInWindow().center }
            .graphicsLayer { alpha = if (flying) 0f else 1f }
            .drawBehind { embers.forEach { ember(it, burning.value, Math.toRadians(TILT + angle.value.toDouble()).toFloat(), scale) } },
    ) {
        Icon(
            painterResource(R.drawable.ic_firework),
            contentDescription = null,
            tint = Color.Unspecified, // keeps its own colors
            modifier = Modifier.size(28.dp).graphicsLayer {
                rotationZ = TILT + angle.value
                scaleX = scale
                scaleY = scale
            },
        )
    }
}

private const val TILT = 25f
private val EmberColors = listOf(Color(0xFFFFC107), Color(0xFFFF9800), Color(0xFFFF5722))

/** One spark from the rocket's tail. [start] is when in the wiggle it flies out, [spread] how far to the side. */
private class Ember(val start: Float, val spread: Float, val speed: Float, val color: Color)

private fun DrawScope.ember(ember: Ember, burning: Float, tilt: Float, scale: Float) {
    val age = (burning - ember.start) / 0.35f
    if (age <= 0f || age >= 1f) return
    val tail = center + Offset(-sin(tilt), cos(tilt)) * (13.dp.toPx() * scale)
    val direction = Offset(-sin(tilt + ember.spread), cos(tilt + ember.spread))
    fun at(t: Float) = tail + direction * (17.dp.toPx() * scale * ember.speed * t) + Offset(0f, 5.dp.toPx() * t * t)
    drawLine(ember.color, at((age - 0.2f).coerceAtLeast(0f)), at(age), 2.dp.toPx() * (1f - age * 0.6f), StrokeCap.Round, alpha = 1f - age * age)
}

/**
 * Full screen: the rocket flies from its button at [from] around the inbox, a night sky fades in behind it, and it
 * hits the old year's last digit, which turns into [newYear], and fireworks and confetti follow.
 * Taps set off more fireworks and keep it going, as people arrive here tapping. It ends by itself, or with Back.
 */
@Composable
internal fun NewYearShow(newYear: Int, from: Offset, onEnd: () -> Unit) {
    val end by rememberUpdatedState(onEnd)
    Dialog(onDismissRequest = onEnd, properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { // the inbox must stay as it is under the rocket: no dimming, no dialog fading in
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
        }
        val sky = remember { Sky() }
        var turned by remember { mutableStateOf(false) }
        var target by remember { mutableStateOf(Offset.Zero) }
        val haptics = LocalHapticFeedback.current
        LaunchedEffect(Unit) {
            if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) { // animations are off on the phone
                turned = true
                sky.time = HIT + 1f
                delay(3_000)
            } else {
                val start = withFrameNanos { it }
                while (sky.time < sky.endsAt) {
                    withFrameNanos { sky.time = (it - start) / 1e9f }
                    if (!turned && sky.time >= HIT) {
                        turned = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
            }
            end()
        }
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = ((sky.endsAt - sky.time) / 0.5f).coerceIn(0f, 1f) }
                .drawBehind {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF070B24), Color(0xFF1B1148), Color(0xFF43185C))), alpha = nightfall(sky.time))
                }
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        sky.burstAt(it)
                    })
                }
                .testTag(NewYearTestTags.SHOW),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) { stars(sky); sky.bursts.forEach { burst(it, sky.time, target) } }
            // Sized to the screen, not the font setting: four digits must always fit
            val digitSize = with(LocalDensity.current) { minOf(maxWidth * 0.34f, maxHeight * 0.4f).toSp() }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Year(
                    (if (turned) newYear else newYear - 1).toString(),
                    turned,
                    MaterialTheme.typography.displayLargeEmphasized.copy(fontSize = digitSize, lineHeight = digitSize),
                    time = { sky.time },
                    onLastDigitAt = { target = it },
                )
                val greeting by animateFloatAsState(if (turned) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "greeting")
                Text(
                    if (turned) stringResource(R.string.new_year_greeting) else "", // always laid out, so the year doesn't jump
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    color = Gold,
                    modifier = Modifier.graphicsLayer {
                        alpha = greeting.coerceIn(0f, 1f)
                        scaleX = greeting
                        scaleY = greeting
                    },
                )
            }
            val rocket = painterResource(R.drawable.ic_firework)
            Canvas(Modifier.fillMaxSize()) { rocket(rocket, sky.time, from, target); confetti(sky); flash(sky.time) }
        }
    }
}

@Composable
private fun Year(year: String, turned: Boolean, style: TextStyle, time: () -> Float, onLastDigitAt: (Offset) -> Unit) {
    // One number to a screen reader, read again when it changes, not four digits
    Row(
        Modifier.clearAndSetSemantics { contentDescription = year; liveRegion = LiveRegionMode.Polite }.graphicsLayer {
            val since = time() - HIT // the hit shakes the whole year
            if (since in 0f..0.6f) translationX = sin(since * 75f) * (0.6f - since) * 26.dp.toPx()
        },
    ) {
        year.forEachIndexed { index, digit ->
            val last = index == year.lastIndex
            AnimatedContent(
                digit,
                transitionSpec = {
                    (scaleIn(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), initialScale = 0f) + fadeIn(tween(120)))
                        .togetherWith(scaleOut(tween(450), targetScale = 3.2f) + fadeOut(tween(450)))
                        .using(SizeTransform(clip = false))
                },
                modifier = Modifier
                    .then(if (last) Modifier.onGloballyPositioned { onLastDigitAt(it.boundsInRoot().center) } else Modifier)
                    .graphicsLayer {
                        val now = time()
                        val landed = EaseOutBounce.transform(((now - DROP - index * 0.13f) / 0.75f).coerceIn(0f, 1f))
                        translationY = -(1f - landed) * 520.dp.toPx() // one by one from above
                        alpha = if (now < DROP) 0f else 1f
                        if (now > HIT) translationY += sin((now - HIT) * 5f - index * 0.8f) * 9.dp.toPx() // then a wave
                        else if (last && now > HIT - 0.7f) rotationZ = sin(now * 60f) * 8f * (now - HIT + 0.7f) / 0.7f // it sees the rocket coming
                    },
                label = "newYearDigit",
            ) { Text(it.toString(), style = style, color = if (last && turned) Gold else Color.White, softWrap = false) }
        }
    }
}

// The show has a night sky and colors of its own in light and dark theme alike, as fireworks need
private val Gold = Color(0xFFFFD54A)
private val Colors = listOf(Color(0xFFFF4D6D), Color(0xFF4DD0FF), Gold, Color(0xFF7CFF6B), Color(0xFFC77DFF), Color(0xFFFF9A3D), Color(0xFFFF7AD9))

// Seconds into the show
private const val NIGHT = 1.9f
private const val DROP = 2.5f
private const val HIT = 4.2f
private const val RISE = 0.55f
private const val FINALE = HIT + 4.2f
private const val LENGTH = HIT + 7f

private fun nightfall(time: Float) = ((time - NIGHT) / 0.7f).coerceIn(0f, 1f)

private enum class Shape(val glow: Float) {
    BALL(1.6f),
    RING(1.5f),
    /** Long golden trails that droop. */
    WILLOW(2.4f),
    /** Flickers as it fades. */
    CRACKLE(1.9f),
}

private class Spark(val angle: Float, val speed: Float, val size: Float)

/** [start] is when it launches, or goes off if it doesn't [rise]. [at] is a fraction of the screen, or null for the last digit; [point] is an exact place. */
private class Burst(val start: Float, val shape: Shape, val color: Color, val size: Float, val at: Offset? = null, val point: Offset? = null, val rise: Boolean = false) {
    val inner = Colors.random()
    val sparks = List(46) {
        Spark(
            ((it + Random.nextFloat()) / 46 * 2 * PI).toFloat(),
            if (shape == Shape.RING) 0.95f + Random.nextFloat() * 0.05f else 0.25f + Random.nextFloat() * 0.75f,
            0.6f + Random.nextFloat() * 0.7f,
        )
    }
    val endsAt = start + (if (rise) RISE else 0f) + shape.glow
}

private class Confetto(val x: Float, val delay: Float, val fall: Float, val phase: Float, val color: Color)

private class Sky {
    var time by mutableFloatStateOf(0f)
    var endsAt by mutableFloatStateOf(LENGTH)
    val bursts = mutableStateListOf<Burst>()
    val stars = List(70) { Offset(Random.nextFloat(), Random.nextFloat()) to Random.nextFloat() * 6f }
    val confetti = List(90) { Confetto(Random.nextFloat(), Random.nextFloat() * 3f, 0.22f + Random.nextFloat() * 0.2f, Random.nextFloat() * 6f, Colors.random()) }

    init {
        bursts += Burst(HIT, Shape.BALL, Gold, 1.4f)
        bursts += Burst(HIT + 0.08f, Shape.RING, Color.White, 1.5f)
        repeat(12) { rocket(HIT + 0.1f + it * 0.31f, 0.7f + Random.nextFloat() * 0.6f) }
        repeat(7) { rocket(FINALE + it * 0.06f, 1f + Random.nextFloat() * 0.5f, x = 0.08f + it * 0.14f) }
    }

    private fun rocket(start: Float, size: Float, x: Float = 0.1f + Random.nextFloat() * 0.8f) {
        val shape = Shape.entries.random()
        bursts += Burst(start, shape, if (shape == Shape.WILLOW) Gold else Colors.random(), size, at = Offset(x, 0.08f + Random.nextFloat() * 0.6f), rise = true)
    }

    fun burstAt(point: Offset) {
        bursts.removeAll { it.endsAt < time }
        val burst = Burst(time, Shape.entries.random(), Colors.random(), 0.8f + Random.nextFloat() * 0.4f, point = point)
        bursts += burst
        endsAt = maxOf(endsAt, burst.endsAt + 0.5f)
    }
}

private fun DrawScope.stars(sky: Sky) = sky.stars.forEach { (at, phase) ->
    drawCircle(Color.White, 1.2.dp.toPx(), Offset(at.x * size.width, at.y * size.height), alpha = (0.35f + 0.3f * sin(sky.time * 2.5f + phase)) * nightfall(sky.time))
}

private fun DrawScope.burst(burst: Burst, time: Float, target: Offset) {
    val center = burst.point ?: burst.at?.let { Offset(it.x * size.width, it.y * size.height) } ?: target
    val since = time - burst.start
    if (since < 0f || time > burst.endsAt) return
    val rise = if (burst.rise) RISE else 0f
    if (since < rise) {
        // The rocket slows as it climbs, trailing a short line
        fun height(at: Float) = size.height + (center.y - size.height) * (1f - (1f - at) * (1f - at))
        val at = since / rise
        drawLine(Brush.verticalGradient(listOf(Color.White, Color.Transparent), height(at), height((at - 0.2f).coerceAtLeast(0f)) + 1f), Offset(center.x, height(at)), Offset(center.x, height((at - 0.2f).coerceAtLeast(0f))), 3.dp.toPx(), StrokeCap.Round)
        return
    }
    val age = since - rise
    val left = 1f - age / burst.shape.glow
    if (age < 0.18f) drawCircle(Color.White, 46.dp.toPx() * burst.size * (0.4f + age * 4f), center, alpha = 0.55f * (1f - age / 0.18f))
    val willow = burst.shape == Shape.WILLOW
    val reach = 175.dp.toPx() * burst.size
    val droop = (if (willow) 60 else 38).dp.toPx()
    val tail = if (willow) 0.28f else 0.09f
    // Sparks fly out fast, slow down in the air and droop
    fun position(spark: Spark, at: Float): Offset {
        val out = reach * spark.speed * (1f - exp(-3.5f * at))
        return center + Offset(cos(spark.angle) * out, sin(spark.angle) * out + droop * at * at)
    }
    burst.sparks.forEachIndexed { index, spark ->
        val flicker = if (burst.shape == Shape.CRACKLE && age > 0.5f) (0.5f + 0.5f * sin(age * 45f + index * 2f)) else 1f
        drawLine(
            // White hot at first, then its own color
            lerp(Color.White, if (spark.speed < 0.55f) burst.inner else burst.color, (age / 0.25f).coerceIn(0f, 1f)),
            position(spark, (age - tail).coerceAtLeast(0f)),
            position(spark, age),
            4.dp.toPx() * spark.size * (0.35f + 0.65f * left),
            StrokeCap.Round,
            alpha = (left * 1.4f).coerceAtMost(1f) * flicker,
        )
    }
}

/** Where the rocket flies between its button and the old year, as fractions of the screen: evenly spaced, so its speed is too. */
private val Route = listOf(
    Offset(0.82f, 0.2f), Offset(0.78f, 0.45f), Offset(0.4f, 0.5f), Offset(0.14f, 0.33f), Offset(0.4f, 0.18f), Offset(0.8f, 0.36f),
    Offset(0.86f, 0.66f), Offset(0.52f, 0.84f), Offset(0.16f, 0.78f),
)

/** The rocket on its way from [from] to [target], growing, with a tail of sparks. */
private fun DrawScope.rocket(rocket: Painter, time: Float, from: Offset, target: Offset) {
    if (time !in 0f..HIT) return
    val stops = listOf(from) + Route.map { Offset(it.x * size.width, it.y * size.height) } + target
    // A smooth curve through every stop (Catmull-Rom)
    fun at(time: Float): Offset {
        val along = (time / HIT).coerceIn(0f, 1f) * (stops.size - 1)
        val i = along.toInt().coerceAtMost(stops.size - 2)
        val t = along - i
        val (a, b, c, d) = listOf(stops[(i - 1).coerceAtLeast(0)], stops[i], stops[i + 1], stops[(i + 2).coerceAtMost(stops.lastIndex)])
        return (b * 2f + (c - a) * t + (a * 2f - b * 5f + c * 4f - d) * (t * t) + (b * 3f - a - c * 3f + d) * (t * t * t)) * 0.5f
    }
    val side = (42 + 34 * (time / HIT)).dp.toPx()
    repeat(26) {
        val then = time - 0.03f - it * 0.014f
        if (then > 0f) drawCircle(lerp(Gold, Color(0xFFFF4D2E), it / 26f), side * 0.13f * (1f - it / 26f), at(then) + Offset(sin(time * 70f + it), cos(time * 60f + it * 2f)) * (it * 0.3.dp.toPx()), alpha = 0.85f * (1f - it / 26f))
    }
    val here = at(time)
    val heading = here - at(time - 0.02f) + if (time < 0.02f) at(0.02f) - here else Offset.Zero
    withTransform({
        rotate(Math.toDegrees(atan2(heading.y, heading.x).toDouble()).toFloat() + 90f, here)
        translate(here.x - side / 2, here.y - side / 2)
    }) { with(rocket) { draw(Size(side, side)) } }
}

private fun DrawScope.confetti(sky: Sky) = sky.confetti.forEach { piece ->
    val age = sky.time - HIT - piece.delay
    if (age < 0f) return@forEach
    val y = (age * piece.fall - 0.05f) * size.height
    if (y > size.height) return@forEach
    val center = Offset(piece.x * size.width + sin(age * 2.2f + piece.phase) * 22.dp.toPx(), y)
    val width = 9.dp.toPx() * abs(cos(age * 5f + piece.phase)) // flips as it falls
    rotate(age * 130f + piece.phase * 60f, center) { drawRect(piece.color, center - Offset(width / 2, 3.dp.toPx()), Size(width, 6.dp.toPx())) }
}

private fun DrawScope.flash(time: Float) {
    val since = time - HIT
    if (since in 0f..0.35f) drawRect(Color.White, alpha = 0.6f * (1f - since / 0.35f))
}
