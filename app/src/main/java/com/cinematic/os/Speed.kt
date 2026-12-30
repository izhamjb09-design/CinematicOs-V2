package com.cinematic.os

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The speed of every movement in the launcher, as chosen under Appearance. 1 is the usual one; larger takes longer. */
object SpeedScale : MotionDurationScale { override var scaleFactor by mutableFloatStateOf(1f) }
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun android.view.View.speedRecomposer(owner: androidx.lifecycle.LifecycleOwner): androidx.compose.runtime.CompositionContext = createLifecycleAwareWindowRecomposer(SpeedScale, owner.lifecycle)

/** One of the painted wallpapers behind Home instead of the bedroom. It darkens towards the lower part of the page as the bedroom does. */
@Composable
fun HomePaper(id: String) { val ground = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize()) { PaperPicture(id, Modifier.drift(alive(), glass = true)); androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawRect(ground.copy(alpha = Room.part(density) * .8f)); drawRect(Brush.verticalGradient(0f to ground.copy(alpha = .6f), .26f to Color.Transparent)) } } }
