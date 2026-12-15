package com.ayan.agent.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayan.agent.R
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily

private data class DevInfoField(
    val id: String,
    val label: String,
    val value: String,
    val icon: ImageVector,
    val accent: Color
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeveloperInfoScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val openTelegram: () -> Unit = {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/BDALAMINHACKER")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val neonMint = Color(0xFF00F5D4)
    val neonCyan = Color(0xFF38BDF8)
    val neonViolet = Color(0xFFA855F7)
    val crownGold = Color(0xFFFBBF24)
    val roseAccent = Color(0xFFF472B6)

    val infoFields = listOf(
        DevInfoField(
            id = "name",
            label = "NAME",
            value = "MD ALAMIN ISLAM",
            icon = Icons.Default.Badge,
            accent = neonMint
        ),
        DevInfoField(
            id = "religion",
            label = "RELIGION",
            value = "ISLAM",
            icon = Icons.Default.Mosque,
            accent = neonCyan
        ),
        DevInfoField(
            id = "age",
            label = "AGE",
            value = "18+",
            icon = Icons.Default.Cake,
            accent = crownGold
        ),
        DevInfoField(
            id = "gender",
            label = "GENDER",
            value = "Male",
            icon = Icons.Default.Wc,
            accent = neonViolet
        ),
        DevInfoField(
            id = "hobby",
            label = "HOBBY",
            value = "Coder • Moder • Hacker • Ceo",
            icon = Icons.Default.Code,
            accent = neonMint
        ),
        DevInfoField(
            id = "income_source",
            label = "INCOME SOURCE",
            value = "Top Secret",
            icon = Icons.Default.Lock,
            accent = roseAccent
        ),
        DevInfoField(
            id = "monthly_income",
            label = "PER MONTH INCOME",
            value = "35k - 47k",
            icon = Icons.Default.AccountBalanceWallet,
            accent = crownGold
        )
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("dev_info_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Developer Info",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("dev_info_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "dev_hero") {
                    DeveloperProfileHeroCard(
                        neonMint = neonMint,
                        neonCyan = neonCyan,
                        neonViolet = neonViolet,
                        crownGold = crownGold,
                        onOpenTelegram = openTelegram
                    )
                }

                // Pair short metadata cards side-by-side (Religion / Age / Gender), full boxes for longer entries
                item(key = "box_name") {
                    DeveloperInfoBox(field = infoFields[0])
                }

                item(key = "box_religion_age") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DeveloperInfoBox(
                            field = infoFields[1],
                            modifier = Modifier.weight(1f)
                        )
                        DeveloperInfoBox(
                            field = infoFields[2],
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "box_gender") {
                    DeveloperInfoBox(field = infoFields[3])
                }

                item(key = "box_hobby") {
                    DeveloperInfoBox(field = infoFields[4])
                }

                item(key = "box_income_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DeveloperInfoBox(
                            field = infoFields[5],
                            modifier = Modifier.weight(1f)
                        )
                        DeveloperInfoBox(
                            field = infoFields[6],
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "box_telegram") {
                    DeveloperTelegramBox(
                        neonCyan = neonCyan,
                        neonMint = neonMint,
                        onClick = openTelegram
                    )
                }

                item(key = "dev_bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeveloperProfileHeroCard(
    neonMint: Color,
    neonCyan: Color,
    neonViolet: Color,
    crownGold: Color,
    onOpenTelegram: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "dev_hero_anim")
    val ringRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_rotation"
    )
    val glowPulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )

    val cardShape = RoundedCornerShape(24.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF06040F),
                        Color(0xFF100B29),
                        Color(0xFF09192E)
                    )
                )
            )
            .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        neonMint.copy(alpha = 0.65f),
                        neonViolet.copy(alpha = 0.65f),
                        neonCyan.copy(alpha = 0.65f)
                    )
                ),
                shape = cardShape
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        neonViolet.copy(alpha = 0.22f + 0.10f * glowPulse),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.18f, size.height * 0.25f),
                    radius = size.width * 0.55f
                ),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.18f, size.height * 0.25f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        neonMint.copy(alpha = 0.16f + 0.10f * (1f - glowPulse)),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.78f),
                    radius = size.width * 0.50f
                ),
                radius = size.width * 0.50f,
                center = Offset(size.width * 0.85f, size.height * 0.78f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(118.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    rotate(degrees = ringRotation, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    neonMint,
                                    neonCyan,
                                    neonViolet,
                                    crownGold,
                                    neonMint
                                )
                            ),
                            radius = (size.minDimension / 2f) - 2.dp.toPx(),
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }
                }
                Image(
                    painter = painterResource(id = R.drawable.dev_alamin_logo),
                    contentDescription = "MD ALAMIN ISLAM Developer Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .border(2.dp, Color(0xFF06040F), CircleShape)
                        .testTag("dev_info_logo")
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = neonMint.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, neonMint.copy(alpha = 0.50f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = neonMint,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "DEV BY BD ALAMIN",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = neonMint
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "MD ALAMIN ISLAM",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp
                    ),
                    color = Color.White
                )

                Text(
                    text = "TG : @BDALAMINHACKER",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = neonCyan,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenTelegram)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Coder", "Moder", "Hacker", "Ceo").forEachIndexed { idx, tag ->
                    val pillAccent = when (idx) {
                        0 -> neonMint
                        1 -> neonCyan
                        2 -> neonViolet
                        else -> crownGold
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = pillAccent.copy(alpha = 0.13f),
                        border = BorderStroke(1.dp, pillAccent.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeveloperInfoBox(
    field: DevInfoField,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, field.accent.copy(alpha = 0.38f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("dev_info_box_${field.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(field.accent.copy(alpha = 0.14f))
                    .border(1.dp, field.accent.copy(alpha = 0.42f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = field.icon,
                    contentDescription = field.label,
                    tint = field.accent,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = field.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = field.value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun DeveloperTelegramBox(
    neonCyan: Color,
    neonMint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0A1426),
        border = BorderStroke(1.2.dp, neonCyan.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .testTag("dev_info_box_telegram")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(neonCyan.copy(alpha = 0.18f))
                    .border(1.dp, neonCyan.copy(alpha = 0.50f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Telegram",
                    tint = neonCyan,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "TELEGRAM",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    color = neonMint
                )
                Text(
                    text = "TG : @BDALAMINHACKER",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = neonCyan.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, neonCyan.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = "Open Telegram",
                        tint = neonCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Open",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }
    }
}
