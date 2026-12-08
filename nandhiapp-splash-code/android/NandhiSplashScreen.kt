// NandhiApp 3D glowing splash with logo sound (Jetpack Compose, 4.0 s).
//
// Copy into your Android project:
//   android/res/drawable-nodpi/*   ->  app/src/main/res/drawable-nodpi/
//   android/res/raw/nandhi_logo_sound.wav  ->  app/src/main/res/raw/
//   (use ONLY the .wav in res/raw. Do not add the .mp3 with the same name.)
//
// Change the package line, and import your app's R class if needed.
// No extra dependencies: the sound uses the built-in MediaPlayer.
//
// Usage (MainActivity):
//   setContent {
//       var splashDone by remember { mutableStateOf(false) }
//       if (!splashDone) NandhiSplashScreen { splashDone = true }
//       else YourAppNavigation()
//   }

package com.nandhiapp.splash

import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
// import com.nandhiapp.R   // <- your app's R class, if it is not in this package

private const val DURATION_S = 4.0f            // total length, same as the sound
private const val LOGO_ASPECT = 1180f / 1206f
private const val WORD_ASPECT = 1300f / 433f

// If the sound is heard slightly BEFORE the picture on some phones (Bluetooth,
// slow devices), raise this value (milliseconds) to delay the animation.
private const val ANIMATION_DELAY_MS = 0L

private val Red = Color(0xFFE0121A)

// Progress (0..1) of time t between a and b, shaped by an easing curve.
private fun seg(t: Float, a: Float, b: Float, easing: Easing = EaseOut): Float =
    easing.transform(((t - a) / (b - a)).coerceIn(0f, 1f))

// Pulls a composable up by [by] so transparent glow margins do not add gaps.
private fun Modifier.pullUp(by: Dp) = layout { m, c ->
    val p = m.measure(c)
    val px = by.roundToPx()
    layout(p.width, p.height - px) { p.place(0, -px) }
}

@Composable
fun NandhiSplashScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val progress = remember { Animatable(0f) }
    val player = remember { MediaPlayer.create(context, R.raw.nandhi_logo_sound) }

    DisposableEffect(Unit) { onDispose { player?.release() } }

    LaunchedEffect(Unit) {
        player?.setVolume(1f, 1f)
        player?.start()                                   // sound starts...
        if (ANIMATION_DELAY_MS > 0) delay(ANIMATION_DELAY_MS)
        progress.animateTo(                               // ...and animation starts with it
            1f, tween((DURATION_S * 1000).toInt(), easing = LinearEasing)
        )
        onFinished()
    }

    val t = progress.value * DURATION_S                   // seconds on the shared timeline

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF050505))) {
        val w = maxWidth
        val h = maxHeight
        val markW = min(w * 0.76f, 302.dp)
        val wordW = min(w * 0.83f, 343.dp)

        // Soft red light behind everything
        Canvas(Modifier.fillMaxSize()) {
            val g = seg(t, 0f, 1f, LinearEasing)
            val pulse = 1f + 0.06f * sin(t * 2.6f)
            drawRect(
                Brush.radialGradient(
                    listOf(
                        Red.copy(alpha = 0.34f * g),
                        Red.copy(alpha = 0.07f * g),
                        Color.Transparent,
                    ),
                    center = Offset(size.width / 2, size.height * 0.42f),
                    radius = size.width * 0.65f * pulse,
                )
            )
        }

        // Speed streaks (with the bull bellow)
        Canvas(Modifier.fillMaxSize()) {
            val ys = floatArrayOf(.18f, .27f, .36f, .62f, .71f, .80f, .88f)
            val lens = floatArrayOf(.50f, .70f, .40f, .60f, .45f, .75f, .55f)
            val delays = floatArrayOf(0f, .08f, .16f, .04f, .12f, .20f, .10f)
            for (i in ys.indices) {
                val p = (t - delays[i]) / 0.9f
                if (p <= 0f || p >= 1f) continue
                val fromLeft = i % 2 == 0
                val len = size.width * lens[i]
                val travel = size.width + len
                val e = EaseIn.transform(p)
                val left = if (fromLeft) -len + travel * e else size.width - travel * e
                val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
                val c = Red.copy(alpha = fade)
                val colors = if (fromLeft) listOf(Color.Transparent, c) else listOf(c, Color.Transparent)
                drawRect(
                    Brush.horizontalGradient(colors, startX = left, endX = left + len),
                    topLeft = Offset(left, size.height * ys[i]),
                    size = Size(len, 2.dp.toPx()),
                )
            }
        }

        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ================= LOGO ICON =================
            val nV = seg(t, 0.05f, 1.55f, CubicBezierEasing(.16f, .85f, .25f, 1f))  // bull bellow
            val nAlpha = seg(t, 0.05f, 0.5f, LinearEasing)
            val hit = sin(seg(t, 2.7f, 3.1f, LinearEasing) * PI.toFloat())          // impact at rev peak
            val carV = seg(t, 1.6f, 2.8f, CubicBezierEasing(.35f, .2f, .25f, 1f))   // Ferrari rev
            val carAlpha = seg(t, 1.6f, 2.1f, LinearEasing)
            val eyeV = seg(t, 2.8f, 3.3f, CubicBezierEasing(.2f, 1.2f, .3f, 1f))    // eyes open
            val glowCe = seg(t, 2.2f, 3.0f, EaseOut)
            val pulseN = if (t > 1.6f) 0.8f + 0.2f * (0.5f + 0.5f * sin((t - 1.6f) * 5.2f)) else 1f
            val sh = seg(t, 3.0f, 3.8f, EaseInOut)

            Box(Modifier.width(markW).aspectRatio(LOGO_ASPECT)) {
                // Red glow around the N + horns (zooms with the N)
                Image(
                    painterResource(R.drawable.logo_glow_n), null,
                    Modifier.fillMaxSize().graphicsLayer {
                        val s = 3.4f - 2.4f * nV
                        scaleX = s; scaleY = s
                        alpha = (nAlpha * pulseN).coerceIn(0f, 1f)
                    }
                )
                // Glow around car + eyes
                Image(
                    painterResource(R.drawable.logo_glow_ce), null,
                    Modifier.fillMaxSize().graphicsLayer { alpha = glowCe }
                )

                // 3D layers + light sweep (sweep only touches the logo shapes)
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            if (sh > 0.001f && sh < 0.999f) {
                                val x = size.width * (sh * 2.2f - 0.6f)
                                drawRect(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, Color(0xE6FFFFFF), Color.Transparent),
                                        startX = x - size.width * 0.3f,
                                        endX = x + size.width * 0.3f,
                                    ),
                                    blendMode = BlendMode.SrcAtop,
                                )
                            }
                        }
                ) {
                    // Car + shield: grows from small, from behind the N (zoom in)
                    Image(
                        painterResource(R.drawable.logo_layer_car), null,
                        Modifier
                            .fillMaxSize()
                            .blur(((1f - carV) * 10f).coerceAtLeast(0f).dp, BlurredEdgeTreatment.Unbounded)
                            .graphicsLayer {
                                val s = 0.15f + 0.85f * carV
                                scaleX = s; scaleY = s
                                alpha = carAlpha
                                transformOrigin = TransformOrigin(0.5f, 0.73f)
                            }
                    )
                    // Red N + horns: starts large, shrinks into place (zoom out)
                    Image(
                        painterResource(R.drawable.logo_layer_red), null,
                        Modifier
                            .fillMaxSize()
                            .blur(((1f - nV) * 14f).coerceAtLeast(0f).dp, BlurredEdgeTreatment.Unbounded)
                            .graphicsLayer {
                                val s = (3.4f - 2.4f * nV) * (1f + 0.035f * hit)
                                scaleX = s; scaleY = s
                                alpha = nAlpha
                            }
                    )
                    // White bull's-eye shapes: open like eyes
                    Image(
                        painterResource(R.drawable.logo_layer_eyes), null,
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 0.5f + 0.5f * eyeV
                                scaleY = 0.02f + 0.98f * eyeV
                                alpha = (eyeV * 1.5f).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(0.5f, 0.454f)
                            }
                    )
                }
            }

            // ================= NAME =================
            val wv = seg(t, 2.85f, 3.45f, CubicBezierEasing(.3f, .7f, .2f, 1f))
            val wsh = seg(t, 3.3f, 3.95f, EaseInOut)
            Box(
                Modifier
                    .pullUp(40.dp)
                    .width(wordW)
                    .aspectRatio(WORD_ASPECT)
                    .graphicsLayer { translationY = (1f - wv) * 8.dp.toPx() }
                    .drawWithContent {
                        clipRect(right = size.width * wv) {
                            this@drawWithContent.drawContent()
                        }
                    }
            ) {
                Image(painterResource(R.drawable.logo_wordmark_glow), null, Modifier.fillMaxSize())
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            if (wsh > 0.001f && wsh < 0.999f) {
                                val x = size.width * (wsh * 2.2f - 0.6f)
                                drawRect(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, Color(0xE6FFFFFF), Color.Transparent),
                                        startX = x - size.width * 0.3f,
                                        endX = x + size.width * 0.3f,
                                    ),
                                    blendMode = BlendMode.SrcAtop,
                                )
                            }
                        }
                ) {
                    Image(painterResource(R.drawable.logo_wordmark), "NandhiApp", Modifier.fillMaxSize())
                }
            }

            // ================= TAGLINE =================
            val tag = seg(t, 3.3f, 3.95f, EaseOut)
            Text(
                "DRIVE • CONNECT • GROW",
                color = Color(0xFFCFCFCF),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (8f - 4.5f * tag).sp,
                modifier = Modifier
                    .pullUp(6.dp)
                    .graphicsLayer { alpha = tag * 0.9f },
            )
        }

        // Red horizon line
        val hz = seg(t, 3.0f, 3.6f, EaseOut)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = h * 0.21f)
                .fillMaxWidth(0.76f)
                .height(2.dp)
                .graphicsLayer { scaleX = hz }
                .background(Brush.horizontalGradient(listOf(Color.Transparent, Red, Color.Transparent)))
        )

        // Thin loading bar
        val ld = seg(t, 0.1f, 3.9f, EaseInOut)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = h * 0.11f)
                .width(120.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF1E1E1E))
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(ld).background(Red))
        }
    }
}
