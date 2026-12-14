package com.dinoe.clockwise.ui.design

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The app's motion, in one place.
 *
 * The dial sets the tempo: a second hand does not ease in and out of a bounce, it arrives. So the
 * durations are short, the curves leave fast and land flat, and overshoot is spent exactly once — on
 * the press of a control, where the finger is still touching the screen and expects an answer. Every
 * surface the app moves is drawn; nothing here animates a shadow, because the dial has none.
 *
 * These are tokens, not a theme: a screen that needs motion takes a name from here rather than
 * inventing a fifth duration, so two screens that swap content at the same moment feel like one
 * instrument.
 *
 * One rule outranks the curves: a whole screen moves, it never fades. A dark theme draws its type in
 * light ink, and a light element at partial alpha over the dark surface under it is a grey wash; a
 * grey wash reads as if every row on the page had been pressed. A page is replaced by travel, never
 * by strength.
 */
object ClockwiseMotion {

    /** Press feedback, colour changes, small toggles: the answer has to arrive under the finger. */
    const val Quick: Int = 120

    /** Enter and exit of something small — a strip, an icon, a pressed state that ends. */
    const val Short: Int = 200

    /** Layout changes and content swaps: long enough to read as movement, short enough to skip. */
    const val Medium: Int = 300

    /** A whole screen replacing another. The slowest the app is allowed to be. */
    const val Long: Int = 420

    /**
     * The default curve: it leaves almost immediately and spends its time settling. Read as a hand
     * that starts on the beat, which is what makes a 200 ms transition feel like a decision rather
     * than a delay.
     */
    val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /**
     * For what arrives: most of the distance is covered early, so the eye has the new content before
     * the animation is over.
     */
    val Decelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /**
     * For what leaves: it gives way at once. Content that lingers on its way out competes with what
     * is coming in, which is the one thing a replacement must never do.
     */
    val Accelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** A duration from this object, on one of its curves. */
    fun <T> tween(durationMillis: Int, easing: Easing = Emphasized): TweenSpec<T> =
        TweenSpec(durationMillis = durationMillis, easing = easing)

    /**
     * The app's default settling motion: a high-damping spring rather than a tween, because it is
     * correct at any distance — a size that changes by a pixel and one that changes by a screen both
     * finish in the same gesture. It does not overshoot.
     */
    fun <T> snappy(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = 0.85f,
        stiffness = 900f,
        visibilityThreshold = visibilityThreshold,
    )

    /**
     * Critically damped and slower: for movement the reader is meant to follow rather than feel —
     * layout that reflows while they are reading it.
     */
    fun <T> gentle(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = 1.0f,
        stiffness = 380f,
        visibilityThreshold = visibilityThreshold,
    )

    /**
     * The only spring in the app that overshoots, and only where a finger is holding the screen: the
     * answer to a press is allowed to be physical because the hand can feel that it was answered.
     */
    fun <T> tactile(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = 0.6f,
        stiffness = 600f,
        visibilityThreshold = visibilityThreshold,
    )

    /** The part of a replacement the outgoing content owns; the entrance takes the rest. */
    private const val EXIT_SHARE = 0.3f

    /** How long the outgoing content stays on screen: about a third, to the millisecond. */
    private fun exitDuration(durationMillis: Int): Int =
        (durationMillis * EXIT_SHARE).roundToInt()

    /**
     * One thing replaces another in order, never both at once: the outgoing content is gone before
     * the incoming content is painted.
     *
     * Overlapping the two halves is a visible defect, not a nuance. At partial alpha a light element
     * — the ink of a dark theme — is composited over the dark surfaces under it, and what the reader
     * sees is a grey wash that reads as if every row on the page had been pressed. Two pages at half
     * strength are also a double exposure, which is the one thing a replacement must not be.
     *
     * The exit owns the first 30% of [durationMillis] and the entrance the remaining 70%, and the
     * entrance starts when the exit is over. The whole change still takes exactly [durationMillis],
     * so the caller's tempo is unchanged.
     */
    fun fadeThrough(durationMillis: Int = Medium): ContentTransform {
        val exitMillis = exitDuration(durationMillis)
        val enterMillis = durationMillis - exitMillis
        // The core factory rather than this object's tween token: the entrance has to start only
        // after the exit has finished, and a token carrying a delay would be a second, hidden
        // duration beside the one the caller asked for.
        val enter = fadeIn(
            animationSpec = androidx.compose.animation.core.tween<Float>(
                durationMillis = enterMillis,
                delayMillis = exitMillis,
                easing = Decelerate,
            ),
        )
        val exit = fadeOut(
            animationSpec = tween<Float>(durationMillis = exitMillis, easing = Accelerate),
        )
        return enter togetherWith exit
    }

    /**
     * The same replacement, but the direction carries meaning: the new content comes from the side
     * its control lives on, so a tab moved to the right in the bar arrives from the right. The
     * distance is a fraction of the width on purpose — a full slide would be a navigation gesture,
     * and these are siblings, not a hierarchy.
     *
     * The sequencing is the same as [fadeThrough], and it has to hold for the slide as well as the
     * fade: both halves of the entrance share one delay, so the incoming content never sits offset at
     * partial alpha while the outgoing page is still on screen.
     */
    fun slideThrough(forward: Boolean, durationMillis: Int = Medium): ContentTransform {
        val direction = if (forward) 1 else -1
        fun offset(fullWidth: Int): Int = (fullWidth * SLIDE_FRACTION * direction).roundToInt()
        val exitMillis = exitDuration(durationMillis)
        val enterMillis = durationMillis - exitMillis
        val enter = slideInHorizontally(
            animationSpec = androidx.compose.animation.core.tween<IntOffset>(
                durationMillis = enterMillis,
                delayMillis = exitMillis,
                easing = Decelerate,
            ),
            initialOffsetX = { width -> offset(width) },
        ) + fadeIn(
            animationSpec = androidx.compose.animation.core.tween<Float>(
                durationMillis = enterMillis,
                delayMillis = exitMillis,
                easing = Decelerate,
            ),
        )
        val exit = slideOutHorizontally(
            animationSpec = tween<IntOffset>(durationMillis = exitMillis, easing = Accelerate),
            targetOffsetX = { width -> -offset(width) },
        ) + fadeOut(
            animationSpec = tween<Float>(durationMillis = exitMillis, easing = Accelerate),
        )
        return enter togetherWith exit
    }

    /** A sibling moves about an eighth of its width; enough to name the direction, no further. */
    private const val SLIDE_FRACTION = 1f / 8f

    /**
     * One whole screen replacing another: it moves, and nothing about it fades.
     *
     * A page is not a thing that appears out of the dark; it is a place beside the one on screen. So
     * both halves travel at once for the whole [durationMillis], each covering one full content
     * width on this object's [Emphasized] curve: the incoming page enters from the side its tab sits
     * on and the outgoing page leaves the other way, at the same speed. [forward] means the target
     * tab is further right in the bar, so the new page arrives from the right.
     *
     * There is no alpha in this transform, and none can be added. A light element — the ink of a dark
     * theme — at partial alpha over the dark surface under it is a grey wash, and a grey wash reads
     * as if every row on the page had been pressed. It also means both pages have to be opaque: the
     * incoming page covers the outgoing one as it arrives, so the caller must paint the background
     * each page shows rather than inherit it from the shell.
     */
    fun pagePush(forward: Boolean, durationMillis: Int = Long): ContentTransform {
        val direction = if (forward) 1 else -1
        val enter = slideInHorizontally(
            animationSpec = tween<IntOffset>(durationMillis = durationMillis),
            initialOffsetX = { width -> width * direction },
        )
        val exit = slideOutHorizontally(
            animationSpec = tween<IntOffset>(durationMillis = durationMillis),
            targetOffsetX = { width -> -width * direction },
        )
        return enter togetherWith exit
    }
}

/**
 * Whether the page that owns this composition is still travelling in.
 *
 * The rule this local carries: while a page is travelling in, nothing inside it may animate on its
 * own. A page replacement moves and never fades, so a second fade laid over the travel is two
 * movements competing for the same eye — and worse, a light element at partial alpha over the dark
 * surface under it is a grey wash that reads as if every row on the page had been pressed. Content
 * that appears after the page has settled animates as it always did.
 *
 * The shell provides this around the page it is moving and keeps it true until that page's enter
 * transition is over. A reader takes the value once, when the element is first composed, so the page
 * settling can never start the entrance that element declined.
 */
val LocalPageArriving = compositionLocalOf { false }

/**
 * [spec] as given, or a snap while the page is still arriving.
 *
 * A state animation guarded by this cannot wash while its page travels: the target still changes, the
 * change is just not drawn in between. A choice the reader makes after the page has settled still
 * animates on [spec].
 */
@Composable
fun <T> ClockwiseMotion.settled(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
    if (LocalPageArriving.current) snap() else spec

/**
 * The press state of one control, hoisted by the caller.
 *
 * A control that both reports presses and animates itself needs the same interaction source in two
 * places — its own clickable, so the press is the one the framework sees, and its scale, so the
 * answer is drawn. Keeping that source here, instead of letting the component invent a second one,
 * is what stops a button from being pressed through an interaction nothing is listening to.
 */
@Immutable
class ClockwisePress internal constructor(
    val interactionSource: MutableInteractionSource,
    val isPressed: Boolean,
)

/** A press for a control the caller wires into its own clickable, selectable or toggleable. */
@Composable
fun rememberClockwisePress(): ClockwisePress {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    return ClockwisePress(interactionSource = interactionSource, isPressed = isPressed)
}

/**
 * Draws a control slightly smaller while it is held. It is a layer, not a size: the row keeps its
 * height and its touch target, so nothing below it moves and the finger stays inside the control
 * that answered it.
 */
@Composable
fun Modifier.pressScale(press: ClockwisePress, pressedScale: Float = 0.97f): Modifier {
    val scale = animateFloatAsState(
        targetValue = if (press.isPressed) pressedScale else 1f,
        animationSpec = ClockwiseMotion.snappy(),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * A one-shot entrance: the element fades in and rises into place the first time it is composed, and
 * never again. It is for the thing a screen shows once — an empty notice, the first card of a new
 * content set — not for list items, which are recreated every time the reader scrolls past them.
 *
 * The animation starts from the hidden value on the first frame rather than being reset after it: a
 * reset would paint the finished state once, and the eye would catch a flash before the movement.
 *
 * An element composed while its page is still travelling in is the exception, and [LocalPageArriving]
 * states it: the element starts in its finished state and never animates, because a second entrance
 * laid over the page's travel is two movements competing for the same eye.
 */
@Composable
fun Modifier.clockwiseAppear(
    delayMillis: Int = 0,
    riseDp: Dp = 12.dp,
    durationMillis: Int = ClockwiseMotion.Medium,
): Modifier {
    // Asked once, on the element's first frame: one that arrives with a travelling page is already in
    // its finished state, and the page settling afterwards must not start the entrance it declined.
    val arrivingWithPage = LocalPageArriving.current
    val animate = remember { !arrivingWithPage }
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    // A stagger is a delay before the entrance, not a shorter entrance: the movement itself keeps
    // the same length for every element in the sequence.
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        if (delayMillis > 0) delay(delayMillis.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = ClockwiseMotion.tween(durationMillis = durationMillis),
        )
    }
    val risePx = with(LocalDensity.current) { riseDp.toPx() }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * risePx
    }
}
