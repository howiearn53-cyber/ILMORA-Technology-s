package com.example

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AasaniBgSoftBlue
import com.example.ui.theme.AasaniBlueDeep
import com.example.ui.theme.AasaniBlueMid
import com.example.ui.theme.AasaniBluePrimary
import com.example.ui.theme.AasaniBorderBlue
import com.example.ui.theme.AasaniOrangeBright
import com.example.ui.theme.AasaniOrangePrimary
import com.example.ui.theme.AasaniOrangeSoft
import com.example.ui.theme.IlmoraMutedText
import com.example.ui.theme.IlmoraSlateText
import com.example.ui.theme.IlmoraWhite

@Composable
fun IlmoraSplashOverlay(visible: Boolean, versionName: String) {
  var revealed by remember { mutableStateOf(false) }
  LaunchedEffect(visible) {
    if (visible) revealed = true
  }

  val entryScale by
    animateFloatAsState(
      targetValue = if (revealed) 1f else 0.86f,
      animationSpec = spring(dampingRatio = 0.68f, stiffness = 260f),
      label = "aasani_splash_entry_scale",
    )

  val infinite = rememberInfiniteTransition(label = "aasani_3d_splash")
  val floatY by
    infinite.animateFloat(
      initialValue = -5f,
      targetValue = 5f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "floatY",
    )
  val tiltY by
    infinite.animateFloat(
      initialValue = -7f,
      targetValue = 7f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "tiltY",
    )
  val tiltX by
    infinite.animateFloat(
      initialValue = 3f,
      targetValue = -3f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "tiltX",
    )
  val shimmerFraction by
    infinite.animateFloat(
      initialValue = -0.4f,
      targetValue = 1.4f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2100, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "shimmer",
    )

  val density = LocalDensity.current.density

  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(260)),
    exit = fadeOut(tween(340)),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(IlmoraWhite, AasaniBgSoftBlue, AasaniBorderBlue)
            )
          )
          .padding(24.dp)
          .testTag("ilmora_splash_screen"),
      contentAlignment = Alignment.Center,
    ) {
      // Soft ambient 3D halo depth behind the AASANI emblem
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
          brush =
            Brush.radialGradient(
              colors =
                listOf(
                  AasaniBluePrimary.copy(alpha = 0.14f),
                  AasaniOrangeBright.copy(alpha = 0.08f),
                  Color.Transparent,
                ),
              center = Offset(size.width * 0.5f, size.height * 0.42f),
              radius = size.minDimension * 0.45f,
            ),
          center = Offset(size.width * 0.5f, size.height * 0.42f),
          radius = size.minDimension * 0.45f,
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        // 3D Floating Luxury Emblem Card
        Box(contentAlignment = Alignment.Center) {
          // Soft shadow plane underneath floating emblem
          Canvas(
            modifier =
              Modifier.size(width = 112.dp, height = 20.dp)
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                  translationY = 18f - (floatY * 0.4f)
                  val s = 1f - (floatY / 60f)
                  scaleX = s
                  scaleY = s
                }
          ) {
            drawOval(
              color = AasaniBlueDeep.copy(alpha = 0.14f),
            )
          }

          Surface(
            modifier =
              Modifier.size(124.dp)
                .graphicsLayer {
                  scaleX = entryScale
                  scaleY = entryScale
                  translationY = floatY * density
                  rotationY = tiltY
                  rotationX = tiltX
                  cameraDistance = 14f * density
                }
                .testTag("aasani_3d_logo_mark"),
            shape = RoundedCornerShape(34.dp),
            color = IlmoraWhite,
            border =
              BorderStroke(
                width = 1.5.dp,
                brush =
                  Brush.linearGradient(
                    colors = listOf(AasaniBluePrimary.copy(alpha = 0.35f), AasaniOrangeBright.copy(alpha = 0.45f))
                  ),
              ),
            shadowElevation = 18.dp,
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.fillMaxSize().padding(14.dp),
            ) {
              Image(
                painter = painterResource(id = R.drawable.aasani_symbol),
                contentDescription = stringResource(R.string.app_name),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
              )
              // Luxury diagonal ribbon shimmer across emblem
              Canvas(modifier = Modifier.fillMaxSize()) {
                val startX = size.width * shimmerFraction
                drawRect(
                  brush =
                    Brush.linearGradient(
                      colors =
                        listOf(
                          Color.Transparent,
                          IlmoraWhite.copy(alpha = 0.34f),
                          AasaniOrangeBright.copy(alpha = 0.14f),
                          Color.Transparent,
                        ),
                      start = Offset(startX - size.width * 0.25f, 0f),
                      end = Offset(startX + size.width * 0.25f, size.height),
                    )
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(26.dp))

        Text(
          text = stringResource(R.string.app_name),
          color = AasaniBlueDeep,
          fontSize = 34.sp,
          fontWeight = FontWeight.Black,
          letterSpacing = 4.sp,
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
          text = stringResource(R.string.splash_subtitle),
          color = AasaniOrangePrimary,
          fontSize = 14.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.8.sp,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
          shape = RoundedCornerShape(50),
          color = AasaniOrangeSoft,
          border = BorderStroke(1.dp, AasaniOrangeBright.copy(alpha = 0.45f)),
        ) {
          Text(
            text = stringResource(R.string.splash_badge),
            color = AasaniBlueDeep,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
          )
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Sleek indeterminate Soft-Blue & Peach Orange shimmer progress track
        Box(
          modifier =
            Modifier.width(148.dp)
              .height(5.dp)
              .clip(RoundedCornerShape(50))
              .background(AasaniBorderBlue)
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val sweepWidth = size.width * 0.46f
            val x = (size.width + sweepWidth) * ((shimmerFraction + 0.4f) / 1.8f) - sweepWidth
            drawRoundRect(
              brush = Brush.horizontalGradient(listOf(AasaniBluePrimary, AasaniOrangeBright)),
              topLeft = Offset(x, 0f),
              size = androidx.compose.ui.geometry.Size(sweepWidth, size.height),
              cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
            )
          }
        }
      }

      Column(
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = stringResource(R.string.company_name),
          color = IlmoraSlateText,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.4.sp,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "v$versionName",
          color = IlmoraMutedText,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}
