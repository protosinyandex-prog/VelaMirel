package app.velamirel.client.ui.mirrly

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.velamirel.client.R
import app.velamirel.client.ui.TvFocusHelper
import app.velamirel.xraylab.SailScene
import kotlin.math.exp

enum class OrbVisualState { IDLE, PROBING, CONNECTED, WARNING }

/** The sail and action share one click and one D-pad focus stop. */
@Composable
fun VelaPrismOrbButton(
    sceneHeight: Dp,
    orbState: OrbVisualState,
    isProxyMode: Boolean,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    title: String,
    detail: String,
    stopping: Boolean,
    actionLabel: String? = null,
    waiting: Boolean = false,
    tiltRollDeg: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val palette = LocalVelaPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }
    var isFocused by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
                Lifecycle.Event.ON_RESUME, Lifecycle.Event.ON_START -> isResumed = true
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    var elapsedSec by remember { mutableDoubleStateOf(0.0) }
    var smoothRollDeg by remember { mutableFloatStateOf(0f) }
    val currentTiltRoll by rememberUpdatedState(tiltRollDeg)
    LaunchedEffect(isResumed, animationsEnabled) {
        if (!isResumed || !animationsEnabled) {
            smoothRollDeg = 0f
            return@LaunchedEffect
        }
        var prevNs = withFrameNanos { it }
        while (isResumed && animationsEnabled) {
            val nowNs = withFrameNanos { it }
            val dt = ((nowNs - prevNs).coerceIn(0L, 50_000_000L)) / 1_000_000_000.0
            prevNs = nowNs
            val k = (1.0 - exp(-dt * 6.0)).toFloat()
            smoothRollDeg += (currentTiltRoll - smoothRollDeg) * k
            elapsedSec += dt
        }
    }

    val active = orbState != OrbVisualState.IDLE
    val accent by animateColorAsState(
        when (orbState) {
            OrbVisualState.WARNING -> palette.warning
            OrbVisualState.PROBING -> palette.glow
            else -> palette.primary
        }, tween(if (animationsEnabled) 390 else 0), label = "sailTint",
    )
    val label = when {
        stopping -> R.string.home_xray_stopping
        isProxyMode && active -> R.string.action_socks_stop
        isProxyMode -> R.string.action_socks_start
        active -> R.string.action_disconnect
        else -> R.string.action_connect
    }
    val shape = RoundedCornerShape(14.dp)
    val fill = lerp(palette.sheetSurface, accent, if (stopping) .04f else .105f)
    val focus = TvFocusHelper.resolvePowerFocusStyle(isFocused, fill.toArgb(), palette.bg.toArgb(), accent.toArgb())
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .semantics { role = Role.Button }
            .springPress(enabled = !stopping && !waiting) {
                if (active) VelaHaptics.playDisconnect(context) else VelaHaptics.playConnectBurst(context)
                onClick()
            },
    ) {
        SailScene(
            Modifier.fillMaxWidth().height(sceneHeight), accent, palette.bg, palette.isLight,
            connected = orbState == OrbVisualState.CONNECTED, probing = orbState == OrbVisualState.PROBING,
            time = { if (animationsEnabled) (elapsedSec % 3600.0).toFloat() else 0f },
            tilt = { if (animationsEnabled) smoothRollDeg else 0f },
        )
        Text(title, color = palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold,
            letterSpacing = (-.5).sp, lineHeight = 26.sp, textAlign = TextAlign.Center)
        if (detail.isNotEmpty()) Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(if (active) accent else palette.textMuted, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(detail, color = if (orbState == OrbVisualState.WARNING) accent else palette.textMuted,
                fontSize = 13.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
        }
        Surface(
            shape = shape, color = fill,
            border = if (isFocused) BorderStroke(focus.strokeWidthDp.dp, Color(focus.strokeColor))
                else BorderStroke(1.dp, accent.copy(alpha = .29f)),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            val logoScale by animateFloatAsState(if(orbState==OrbVisualState.CONNECTED) 1.0f else if(orbState==OrbVisualState.PROBING) 0.96f else 0.90f, tween(380, easing=FastOutSlowInEasing), label="ls")
            val logoAlpha by animateFloatAsState(if(orbState==OrbVisualState.CONNECTED) 1.0f else if(orbState==OrbVisualState.PROBING) 0.85f else 0.55f, tween(380, easing=FastOutSlowInEasing), label="la")
            val pulse = if(!animationsEnabled) 1f else when(orbState){OrbVisualState.PROBING->1f+0.04f*sin(elapsedSec*5.0).toFloat(); OrbVisualState.CONNECTED->1f+0.035f*sin(elapsedSec*2.2).toFloat(); else->1f}
            androidx.compose.foundation.Image(painter=androidx.compose.ui.res.painterResource(R.mipmap.ic_launcher_foreground), contentDescription="BERA", modifier=Modifier.size((156f*logoScale*pulse).dp).clip(CircleShape), alpha=logoAlpha, contentScale=androidx.compose.ui.layout.ContentScale.Crop)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w * 0.5f
                val cy = h * 0.5f
                val t = if (animationsEnabled) (elapsedSec % 628.3185307179586).toFloat() else 0f

                val outerRadius = (w.coerceAtMost(h) * 0.45f)
                val ringColor = if (isFocused) Color(focusStyle.strokeColor) else animRingTint
                val strokePx = (if (isFocused) focusStyle.strokeWidthDp.toFloat() else 1.6f).dp.toPx()
                val innerRadius = (outerRadius - strokePx * 0.5f).coerceAtLeast(1f)

                val tiltOffset = if (animationsEnabled) smoothRollDeg else 0f
                val liftPx = when (orbState) {
                    OrbVisualState.IDLE -> sin(t * 1.15f) * 1.4.dp.toPx()
                    OrbVisualState.PROBING -> sin(t * 3.6f) * 2.2.dp.toPx()
                    OrbVisualState.CONNECTED -> (-1.6.dp.toPx()) + sin(t * 1.9f) * 1.8.dp.toPx()
                    OrbVisualState.WARNING -> sin(t * 3.2f) * 2.0.dp.toPx()
                }
                val bankDeg = when (orbState) {
                    OrbVisualState.CONNECTED -> sin(t * 1.35f) * 1.9f
                    OrbVisualState.PROBING -> sin(t * 3.0f) * 5.0f
                    OrbVisualState.WARNING -> sin(t * 2.7f) * 4.6f
                    OrbVisualState.IDLE -> sin(t * 0.9f) * 1.0f
                } + tiltOffset * 0.32f

                val beaconAlpha = when {
                    orbState == OrbVisualState.IDLE -> 0.62f
                    isStorm -> 0.66f + 0.34f * (0.5f + 0.5f * sin(t * 8.5f))
                    else -> 0.98f
                }
                val s = outerRadius * 0.56f
                val strokeMain = Stroke(
                    width = 1.65.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                val strokeFine = Stroke(
                    width = 1.3.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )

                // Clip interior strictly inside the circular orb ring for seamless edge-to-edge ocean
                orbClipPath.reset()
                orbClipPath.addOval(
                    Rect(
                        left = cx - innerRadius,
                        top = cy - innerRadius,
                        right = cx + innerRadius,
                        bottom = cy + innerRadius,
                    )
                )
                clipPath(orbClipPath) {
                    // Subtle interior night-ocean ambient glow
                    if (animHaloAlpha > 0.005f) {
                        drawCircle(
                            color = animRingTint.copy(alpha = animHaloAlpha * 0.85f),
                            radius = outerRadius,
                            center = Offset(cx, cy),
                        )
                    }

                    // Full-circle tilted liquid ocean (oversized span guarantees zero abrupt edges or gaps)
                    val waveStartX = cx - outerRadius * 1.45f
                    val waveEndX = cx + outerRadius * 1.45f
                    val waveBottomY = cy + outerRadius * 1.50f
                    val backWaveY = cy + 0.34f * outerRadius
                    val frontWaveY = cy + 0.43f * outerRadius
                    val waveAmp = animWaveAmpDp.dp.toPx()
                    val waveSpeed = if (isStorm) 3.0f else if (orbState == OrbVisualState.CONNECTED) 1.9f else 0.85f
                    val segments = 28
                    val stepX = (waveEndX - waveStartX) / segments.toFloat()

                    rotate(degrees = tiltOffset * 0.85f, pivot = Offset(cx, cy)) {
                        backWaveCrestPath.reset()
                        frontWaveCrestPath.reset()
                        var prevWx = waveStartX
                        var prevBackWy = backWaveY
                        var prevFrontWy = frontWaveY
                        for (st in 0..segments) {
                            val norm = st / segments.toFloat()
                            val wx = waveStartX + st * stepX
                            val backWy = backWaveY + sin(norm * 6.2831855f * 1.65f - t * waveSpeed * 0.72f + 1.3f) * (waveAmp * 0.85f)
                            val frontWy = frontWaveY + sin(norm * 6.2831855f * 1.85f + t * waveSpeed) * waveAmp
                            if (st == 0) {
                                backWaveCrestPath.moveTo(wx, backWy)
                                frontWaveCrestPath.moveTo(wx, frontWy)
                            } else {
                                backWaveCrestPath.quadraticTo(prevWx, prevBackWy, (prevWx + wx) * 0.5f, (prevBackWy + backWy) * 0.5f)
                                frontWaveCrestPath.quadraticTo(prevWx, prevFrontWy, (prevWx + wx) * 0.5f, (prevFrontWy + frontWy) * 0.5f)
                            }
                            prevWx = wx
                            prevBackWy = backWy
                            prevFrontWy = frontWy
                        }
                        backWaveCrestPath.lineTo(prevWx, prevBackWy)
                        frontWaveCrestPath.lineTo(prevWx, prevFrontWy)

                        backWaveFillPath.reset()
                        backWaveFillPath.addPath(backWaveCrestPath)
                        backWaveFillPath.lineTo(waveEndX, waveBottomY)
                        backWaveFillPath.lineTo(waveStartX, waveBottomY)
                        backWaveFillPath.close()
                        drawPath(
                            path = backWaveFillPath,
                            color = animSecondaryTint.copy(alpha = if (palette.isLight) 0.14f else animOceanFillAlpha * 0.55f),
                        )
                        drawPath(
                            path = backWaveCrestPath,
                            color = animSecondaryTint.copy(alpha = animWaveAlpha * 0.42f),
                            style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round),
                        )

                        frontWaveFillPath.reset()
                        frontWaveFillPath.addPath(frontWaveCrestPath)
                        frontWaveFillPath.lineTo(waveEndX, waveBottomY)
                        frontWaveFillPath.lineTo(waveStartX, waveBottomY)
                        frontWaveFillPath.close()
                        drawPath(
                            path = frontWaveFillPath,
                            color = animRingTint.copy(alpha = animOceanFillAlpha),
                        )
                        drawPath(
                            path = frontWaveCrestPath,
                            color = animRingTint.copy(alpha = animWaveAlpha),
                            style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    // Active wake slipstream dots drifting beneath the yacht inside the ocean
                    if (orbState == OrbVisualState.CONNECTED && animationsEnabled) {
                        val blend = if (palette.isLight) BlendMode.SrcOver else BlendMode.Plus
                        for (k in 0..3) {
                            val phase = ((t * 0.85f + k * 0.25f) % 1f)
                            val px = cx + (k - 1.5f) * 14.dp.toPx()
                            val py = frontWaveY + 4.dp.toPx() + phase * 18.dp.toPx()
                            drawCircle(
                                color = animSailTint.copy(alpha = (1f - phase) * 0.68f),
                                radius = 1.6.dp.toPx(),
                                center = Offset(px, py),
                                blendMode = blend,
                            )
                        }
                    }

                    // Sleek sailboat floating right on the front wave crest (matching Vela Mirel flagship icon)
                    translate(left = cx, top = cy + liftPx - 2.dp.toPx()) {
                        rotate(degrees = bankDeg, pivot = Offset.Zero) {
                            // 4-point Polaris guiding star above mast tip
                            val starCx = 0.04f * s
                            val starCy = -1.04f * s
                            val starR = 0.145f * s
                            val starIn = 0.036f * s
                            beaconPath.reset()
                            beaconPath.moveTo(starCx, starCy - starR)
                            beaconPath.quadraticTo(starCx + starIn, starCy - starIn, starCx + starR, starCy)
                            beaconPath.quadraticTo(starCx + starIn, starCy + starIn, starCx, starCy + starR)
                            beaconPath.quadraticTo(starCx - starIn, starCy + starIn, starCx - starR, starCy)
                            beaconPath.quadraticTo(starCx - starIn, starCy - starIn, starCx, starCy - starR)
                            beaconPath.close()

                            if (orbState != OrbVisualState.IDLE) {
                                drawCircle(
                                    color = animSailTint.copy(alpha = 0.24f * beaconAlpha),
                                    radius = starR * 1.85f,
                                    center = Offset(starCx, starCy),
                                )
                            }

                            // Tall swept-back curved mainsail (left)
                            mainSailPath.reset()
                            mainSailPath.moveTo(-0.34f * s, -0.82f * s)
                            mainSailPath.cubicTo(
                                0.02f * s, -0.50f * s,
                                0.22f * s, -0.04f * s,
                                0.24f * s, 0.34f * s,
                            )
                            mainSailPath.cubicTo(
                                -0.06f * s, 0.24f * s,
                                -0.44f * s, 0.24f * s,
                                -0.78f * s, 0.34f * s,
                            )
                            mainSailPath.cubicTo(
                                -0.40f * s, -0.04f * s,
                                -0.24f * s, -0.44f * s,
                                -0.34f * s, -0.82f * s,
                            )
                            mainSailPath.close()

                            // Graceful overlapping curved forward jib sail (right)
                            jibSailPath.reset()
                            jibSailPath.moveTo(0.08f * s, -0.56f * s)
                            jibSailPath.cubicTo(
                                0.44f * s, -0.30f * s,
                                0.68f * s, 0.02f * s,
                                0.72f * s, 0.34f * s,
                            )
                            jibSailPath.cubicTo(
                                0.46f * s, 0.25f * s,
                                0.16f * s, 0.25f * s,
                                -0.08f * s, 0.37f * s,
                            )
                            jibSailPath.cubicTo(
                                0.15f * s, 0.08f * s,
                                0.22f * s, -0.24f * s,
                                0.08f * s, -0.56f * s,
                            )
                            jibSailPath.close()

                            // Streamlined tapered yacht hull with upturned bow
                            hullPath.reset()
                            hullPath.moveTo(-0.88f * s, 0.48f * s)
                            hullPath.quadraticTo(0.10f * s, 0.50f * s, 0.90f * s, 0.34f * s)
                            hullPath.cubicTo(
                                0.76f * s, 0.56f * s,
                                0.58f * s, 0.66f * s,
                                0.34f * s, 0.67f * s,
                            )
                            hullPath.lineTo(-0.62f * s, 0.64f * s)
                            hullPath.quadraticTo(-0.78f * s, 0.62f * s, -0.88f * s, 0.48f * s)
                            hullPath.close()

                            // Subtle low cabin crown resting cleanly on hull deck
                            cabinPath.reset()
                            cabinPath.moveTo(-0.40f * s, 0.48f * s)
                            cabinPath.lineTo(-0.26f * s, 0.38f * s)
                            cabinPath.lineTo(0.18f * s, 0.37f * s)
                            cabinPath.lineTo(0.32f * s, 0.46f * s)
                            cabinPath.close()

                            // Subtle hull waterline sheen
                            hullLinePath.reset()
                            hullLinePath.moveTo(-0.56f * s, 0.56f * s)
                            hullLinePath.quadraticTo(0.08f * s, 0.58f * s, 0.66f * s, 0.46f * s)

                                                    }
                    }
                }

                // Crisp circular outer ring + TV focus ring
                drawCircle(
                    color = ringColor.copy(alpha = if (orbState == OrbVisualState.IDLE && !isFocused) 0.85f else 1f),
                    radius = outerRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokePx),
                )

                // Kinetic sweep arc during active / probing state (smooth alpha fade)
                if (animSweepAlpha > 0.01f) {
                    val arcTopLeft = Offset(cx - outerRadius, cy - outerRadius)
                    val arcSize = Size(outerRadius * 2f, outerRadius * 2f)
                    val speedDeg = if (orbState == OrbVisualState.PROBING) 170f else 62f
                    drawArc(
                        color = animSecondaryTint.copy(alpha = animSweepAlpha),
                        startAngle = (t * speedDeg) % 360f,
                        sweepAngle = if (orbState == OrbVisualState.PROBING) 88f else 58f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center) {
                Text(actionLabel ?: stringResource(label), color = if (stopping || waiting) palette.textMuted else accent,
                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
