package com.example.lumora.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LumoraBlack
import com.example.ui.theme.LumoraSilver
import com.example.ui.theme.LumoraWhite
import com.example.ui.theme.LumoraYellow

@Composable
fun DeveloperCreditOverlay(
    visible: Boolean,
    onContinue: () -> Unit
) {
    var animateIn by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) animateIn = true
    }

    AnimatedVisibility(
        visible = visible && animateIn,
        enter = fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
            scaleIn(
                initialScale = 0.90f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8000000))
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val glassBrush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xEB1B1E24),
                    Color(0xE0101216)
                )
            )
            val borderBrush = Brush.linearGradient(
                colors = listOf(
                    Color(0x55FFFFFF),
                    Color(0x22FACC15),
                    Color(0x18FFFFFF)
                )
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(glassBrush)
                    .border(
                        width = 1.dp,
                        brush = borderBrush,
                        shape = RoundedCornerShape(28.dp)
                    )
                    .padding(horizontal = 28.dp, vertical = 30.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = Color(0x1AFACC15),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color(0x4DFACC15))
                    ) {
                        Text(
                            text = "LUMORA",
                            style = MaterialTheme.typography.labelMedium.copy(
                                letterSpacing = 3.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = LumoraYellow,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Text(
                        text = stringResource(R.string.developed_by_raj),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = LumoraWhite
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        color = Color(0x14FFFFFF),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.75.dp, Color(0x26FFFFFF))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_instagram_logo),
                                contentDescription = "Instagram logo",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.instagram_handle),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    letterSpacing = 0.4.sp
                                ),
                                color = LumoraSilver
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(26.dp))

                    Button(
                        onClick = onContinue,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LumoraWhite,
                            contentColor = LumoraBlack
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("developer_credit_continue_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_continue),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }
}
