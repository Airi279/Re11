package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.BgChocolateSoft
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CaramelDeep
import com.example.ui.theme.CaramelLight
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaffleBorder

/**
 * Custom Compose Canvas header drawing rich glossy "Melting Chocolate Drip" waves
 * dripping down smoothly from the top edge, paired with the Ice Cream cone logo.
 */
@Composable
fun MeltingChocolateDripHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
    ) {
        // Melting Chocolate Drip Wave Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp)
                .align(Alignment.TopCenter)
        ) {
            val w = size.width
            val h = size.height

            val dripPath = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.56f)

                // Drip wave 4 (right)
                cubicTo(
                    w * 0.94f, h * 0.52f,
                    w * 0.90f, h * 0.92f,
                    w * 0.84f, h * 0.90f
                )
                cubicTo(
                    w * 0.78f, h * 0.88f,
                    w * 0.76f, h * 0.50f,
                    w * 0.69f, h * 0.55f
                )
                // Drip wave 3 (center-right)
                cubicTo(
                    w * 0.63f, h * 0.60f,
                    w * 0.60f, h * 0.98f,
                    w * 0.53f, h * 0.95f
                )
                cubicTo(
                    w * 0.46f, h * 0.92f,
                    w * 0.45f, h * 0.52f,
                    w * 0.37f, h * 0.54f
                )
                // Drip wave 2 (center-left)
                cubicTo(
                    w * 0.30f, h * 0.56f,
                    w * 0.27f, h * 0.86f,
                    w * 0.21f, h * 0.84f
                )
                cubicTo(
                    w * 0.14f, h * 0.82f,
                    w * 0.12f, h * 0.52f,
                    w * 0.06f, h * 0.58f
                )
                quadraticTo(w * 0.02f, h * 0.62f, 0f, h * 0.56f)
                close()
            }

            // Soft drop shadow beneath melting chocolate
            drawPath(
                path = dripPath,
                color = Color.Black.copy(alpha = 0.45f)
            )

            // Main rich glossy chocolate sauce fill
            drawPath(
                path = dripPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF4B2B1C),
                        Color(0xFF331C12),
                        Color(0xFF26140D)
                    ),
                    startY = 0f,
                    endY = h
                )
            )

            // Glossy caramel sheen highlights on chocolate drip tips
            drawCircle(
                color = WaffleBorder.copy(alpha = 0.28f),
                radius = h * 0.055f,
                center = Offset(w * 0.525f, h * 0.83f)
            )
            drawCircle(
                color = WaffleBorder.copy(alpha = 0.24f),
                radius = h * 0.042f,
                center = Offset(w * 0.835f, h * 0.78f)
            )
            drawCircle(
                color = WaffleBorder.copy(alpha = 0.20f),
                radius = h * 0.036f,
                center = Offset(w * 0.205f, h * 0.73f)
            )
            // Subtle top waffle sheen line
            drawLine(
                color = CaramelLight.copy(alpha = 0.22f),
                start = Offset(w * 0.04f, h * 0.08f),
                end = Offset(w * 0.96f, h * 0.08f),
                strokeWidth = 2f
            )
        }

        // Foreground Logo + App Title row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = BgObsidian,
                shadowElevation = 6.dp,
                border = BorderStroke(1.5.dp, CaramelLight.copy(alpha = 0.75f)),
                modifier = Modifier.size(50.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_ice_cream_fg),
                    contentDescription = "Ice Cream Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displaySmall,
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
            trailing?.invoke()
        }
    }
}

/**
 * Milk Chocolate elevated card with 20.dp rounded corners and thin Waffle Cone border.
 */
@Composable
fun SundaeCard(
    modifier: Modifier = Modifier,
    borderColor: Color = WaffleBorder.copy(alpha = 0.35f),
    elevation: Dp = 6.dp,
    containerColor: Color = SurfaceSlate,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = elevation,
                shape = RoundedCornerShape(20.dp),
                ambientColor = Color.Black.copy(alpha = 0.55f),
                spotColor = Color.Black.copy(alpha = 0.55f)
            ),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

/**
 * Golden Caramel Sauce gradient 50% Pill Shape button with dark chocolate text (#160D09).
 */
@Composable
fun CaramelPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    gradientColors: List<Color> = listOf(CaramelLight, CaramelDeep),
    contentColor: Color = OnAccentDark
) {
    val shape = RoundedCornerShape(50)
    val bgBrush = if (enabled) {
        Brush.horizontalGradient(gradientColors)
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF4B372B), Color(0xFF3E2D22)))
    }
    val fgColor = if (enabled) contentColor else TextSecondary.copy(alpha = 0.6f)

    Box(
        modifier = modifier
            .height(50.dp)
            .shadow(
                elevation = if (enabled) 6.dp else 0.dp,
                shape = shape,
                ambientColor = gradientColors.first().copy(alpha = 0.4f),
                spotColor = gradientColors.first().copy(alpha = 0.4f)
            )
            .clip(shape)
            .background(bgBrush)
            .clickable(
                enabled = enabled && !loading,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = Color.White.copy(alpha = 0.3f)),
                onClick = onClick
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = fgColor
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

data class SundaeNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

/**
 * Floating rounded dark chocolate bottom navigation bar (#22130D)
 * with circular caramel highlight for the active tab.
 */
@Composable
fun FloatingSundaeNavBar(
    items: List<SundaeNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 14.dp,
                    shape = RoundedCornerShape(36.dp),
                    ambientColor = Color.Black.copy(alpha = 0.7f),
                    spotColor = Color.Black.copy(alpha = 0.7f)
                ),
            shape = RoundedCornerShape(36.dp),
            color = BgChocolateSoft,
            border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val textColor by animateColorAsState(
                        targetValue = if (selected) CaramelLight else TextSecondary,
                        animationSpec = spring(),
                        label = "nav_text_color"
                    )

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = CaramelLight.copy(alpha = 0.35f)),
                                onClick = { onSelect(index) }
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag(item.tag),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Circular Caramel Highlight when selected
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) {
                                        Brush.linearGradient(listOf(CaramelLight, CaramelDeep))
                                    } else {
                                        Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = if (selected) OnAccentDark else TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (selected) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = textColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact capsule switcher placed at the top-right corner of every screen header
 * for instant, persistent toggling between Master Phone and Cloud Worker modes.
 */
@Composable
fun TopRightModeSwitcherPill(
    isMasterMode: Boolean,
    onSelectMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .shadow(4.dp, RoundedCornerShape(50))
            .testTag("top_mode_switcher_pill"),
        shape = RoundedCornerShape(50),
        color = BgObsidian.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, WaffleBorder.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ModePillSegment(
                label = "📱 Master",
                selected = isMasterMode,
                onClick = { if (!isMasterMode) onSelectMode(true) },
                tag = "top_mode_master_btn"
            )
            ModePillSegment(
                label = "☁️ Cloud",
                selected = !isMasterMode,
                onClick = { if (isMasterMode) onSelectMode(false) },
                tag = "top_mode_worker_btn"
            )
        }
    }
}

@Composable
private fun ModePillSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) Brush.horizontalGradient(listOf(CaramelLight, CaramelDeep))
                else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) OnAccentDark else TextSecondary,
            maxLines = 1
        )
    }
}
