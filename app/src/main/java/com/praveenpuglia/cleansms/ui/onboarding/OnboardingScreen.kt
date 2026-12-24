package com.praveenpuglia.cleansms.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import com.praveenpuglia.cleansms.R

data class OnboardingUiState(
    val isDefaultSmsApp: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
)

object OnboardingTestTags {
    const val SET_DEFAULT = "onboarding_set_default"
    const val ALLOW_BACKGROUND = "onboarding_allow_background"
    const val CONTINUE = "onboarding_continue"
}

@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onSetDefault: () -> Unit,
    onAllowBackground: () -> Unit,
    onContinue: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(32.dp))
                val logoDescription = stringResource(R.string.onboarding_logo_description)
                // The logo lands on a soft burst that spins into place: a friendly hello, once
                val entrance = remember { Animatable(0f) }
                val entranceSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
                LaunchedEffect(Unit) { entrance.animateTo(1f, entranceSpec) }
                Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(120.dp)
                        .graphicsLayer {
                            scaleX = 0.5f + 0.5f * entrance.value
                            scaleY = 0.5f + 0.5f * entrance.value
                            rotationZ = (1f - entrance.value) * -150f
                        }
                        .background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.SoftBurst.toShape()),
                )
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .graphicsLayer {
                            scaleX = 0.8f + 0.2f * entrance.value
                            scaleY = 0.8f + 0.2f * entrance.value
                        }
                        .clip(CircleShape)
                        .semantics { contentDescription = logoDescription },
                ) {
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher_background),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.onboarding_title),
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.onboarding_description),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(32.dp))
                SetupStep(
                    number = 1,
                    title = stringResource(R.string.onboarding_default_title),
                    description = stringResource(R.string.onboarding_default_description),
                    completed = state.isDefaultSmsApp,
                ) {
                    Button(
                        onClick = onSetDefault,
                        enabled = !state.isDefaultSmsApp,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(OnboardingTestTags.SET_DEFAULT),
                    ) {
                        Text(stringResource(R.string.onboarding_set_default))
                    }
                }
                Spacer(Modifier.height(12.dp))
                SetupStep(
                    number = 2,
                    title = stringResource(R.string.onboarding_background_title),
                    description = stringResource(R.string.onboarding_background_description),
                    completed = state.isBatteryOptimizationIgnored,
                ) {
                    FilledTonalButton(
                        onClick = onAllowBackground,
                        enabled = !state.isBatteryOptimizationIgnored,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(OnboardingTestTags.ALLOW_BACKGROUND),
                    ) {
                        Text(stringResource(R.string.onboarding_allow))
                    }
                }
                Spacer(Modifier.height(32.dp))
                Text(
                    text = stringResource(R.string.onboarding_privacy_note),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Spacer(Modifier.height(32.dp))
            }

            Button(
                onClick = onContinue,
                enabled = state.isDefaultSmsApp, // background access can wait: a banner keeps asking for it
                shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .heightIn(ButtonDefaults.MediumContainerHeight)
                    .testTag(OnboardingTestTags.CONTINUE),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_continue),
                    style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight),
                )
            }
        }
    }
}

@Composable
private fun SetupStep(
    number: Int,
    title: String,
    description: String,
    completed: Boolean,
    action: @Composable () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The step number turns into a check stamped on a cookie shape once the step is done
                val done by animateFloatAsState(if (completed) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stepDone")
                val completedDescription = stringResource(R.string.onboarding_completed)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .graphicsLayer { rotationZ = done * 360f / 9 } // a ninth of a turn lands the cookie on its own outline
                        .background(
                            if (completed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                            if (completed) MaterialShapes.Cookie9Sided.toShape() else CircleShape,
                        ),
                ) {
                    if (completed) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = completedDescription,
                            tint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(18.dp).graphicsLayer {
                                rotationZ = -done * 360f / 9
                                scaleX = done
                                scaleY = done
                            },
                        )
                    } else {
                        Text(
                            text = number.toString(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelLargeEmphasized,
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 40.dp, top = 8.dp),
            )
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}
