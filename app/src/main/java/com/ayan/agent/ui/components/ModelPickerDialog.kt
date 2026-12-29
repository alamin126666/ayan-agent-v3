package com.ayan.agent.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ayan.agent.R
import com.ayan.agent.data.provider.ModelInfo
import com.ayan.agent.data.provider.ModelTypeFilter
import com.ayan.agent.data.provider.OllamaConnectStage
import com.ayan.agent.data.provider.OllamaConnector
import com.ayan.agent.data.provider.POPULAR_OLLAMA_MODELS
import com.ayan.agent.data.provider.ProviderCategory
import com.ayan.agent.data.provider.ProviderConfig
import com.ayan.agent.data.provider.classifyProviderCategory
import com.ayan.agent.data.provider.popularModelsForProvider
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.SuccessGreen
import kotlinx.coroutines.launch

private enum class ProviderFilterTab(val label: String) {
    ALL("সব"),
    KEYLESS("Key ছাড়াই ফ্রি"),
    FREE_TIER("ফ্রি API"),
    READY("রেডি"),
    LOCAL("লোকাল / কাস্টম")
}

private fun formatContextLengthLabel(ctx: Int?): String? {
    if (ctx == null || ctx <= 0) return null
    return when {
        ctx >= 1_000_000 -> "${ctx / 1_000_000}M ctx"
        ctx >= 1_000 -> "${ctx / 1_000}K ctx"
        else -> "$ctx ctx"
    }
}

@Composable
fun ModelPickerDialog(
    providerId: String = "openrouter",
    providerName: String,
    models: List<ModelInfo>,
    selectedModelId: String,
    isFetching: Boolean,
    fetchError: String?,
    hasApiKey: Boolean,
    requiresApiKey: Boolean = true,
    providerApiKeyUrl: String = "",
    isOllama: Boolean = false,
    ollamaConnected: Boolean = false,
    ollamaConnectStage: OllamaConnectStage = OllamaConnectStage.Idle,
    onConnectOllama: (() -> Unit)? = null,
    onFetchModels: () -> Unit,
    onSelectModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var dialogVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { dialogVisible = true }

    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf(ModelTypeFilter.ALL) }
    var customModelInput by remember(selectedModelId) { mutableStateOf(selectedModelId) }

    val freeCount = remember(models) { models.count { it.isFree } }
    val paidCount = remember(models) { models.count { !it.isFree } }

    val filteredModels = remember(models, searchQuery, typeFilter) {
        models.filter { m ->
            val matchesType = when (typeFilter) {
                ModelTypeFilter.ALL -> true
                ModelTypeFilter.FREE -> m.isFree
                ModelTypeFilter.PAID -> !m.isFree
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                m.id.contains(q, ignoreCase = true) ||
                m.name.contains(q, ignoreCase = true)
            matchesType && matchesQuery
        }
    }

    val quickPicks = remember(providerId, isOllama, models) {
        val curated = if (isOllama) POPULAR_OLLAMA_MODELS else popularModelsForProvider(providerId)
        curated.ifEmpty { models.filter { it.isFree }.take(6) }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "model_fetch_spin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fetch_rotation"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AnimatedVisibility(
            visible = dialogVisible,
            enter = fadeIn(tween(200)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 580.dp)
                    .heightIn(max = 720.dp)
                    .padding(vertical = 12.dp)
                    .animateContentSize(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$providerName Models",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isFetching -> "সার্ভার থেকে মডেল তালিকা আনা হচ্ছে…"
                                    models.isEmpty() -> "মডেল লোড করতে Fetch চাপুন"
                                    else -> "${models.size}টি মডেল • $freeCount টি ফ্রি"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = onFetchModels,
                            enabled = !isFetching && (!requiresApiKey || hasApiKey),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("dialog_fetch_models_button")
                        ) {
                            Icon(
                                imageVector = if (isFetching || models.isNotEmpty()) Icons.Default.Refresh else Icons.Default.CloudDownload,
                                contentDescription = "Fetch models",
                                modifier = Modifier
                                    .size(16.dp)
                                    .then(if (isFetching) Modifier.rotate(spinAngle) else Modifier)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isFetching -> "Loading"
                                    models.isEmpty() -> "Fetch"
                                    else -> "Refresh"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("model_picker_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }

                    // API key required warning card
                    AnimatedVisibility(
                        visible = requiresApiKey && !hasApiKey,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        val pickerCtx = LocalContext.current
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Settings-এ $providerName-এর API key দিন অথবা Keyless ফ্রি প্রোভাইডার ব্যবহার করুন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                if (providerApiKeyUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { OllamaConnector.openUrlInChrome(pickerCtx, providerApiKeyUrl) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("model_picker_open_api_url_button")
                                    ) {
                                        Icon(
                                            Icons.Default.OpenInBrowser,
                                            contentDescription = "Open provider site",
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Key নিন")
                                    }
                                }
                            }
                        }
                    }

                    // Ollama Connect Banner
                    if (isOllama && onConnectOllama != null) {
                        val isConn = ollamaConnected || ollamaConnectStage is OllamaConnectStage.Connected
                        val coroutineScope = rememberCoroutineScope()
                        val context = LocalContext.current
                        var cloudKeyPaste by remember { mutableStateOf("") }
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isConn) SuccessGreen.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                if (isConn) SuccessGreen.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    when (ollamaConnectStage) {
                                        is OllamaConnectStage.Probing, is OllamaConnectStage.WaitingInChrome -> {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Text(
                                                text = if (ollamaConnectStage is OllamaConnectStage.WaitingInChrome) {
                                                    "Chrome-এ অনুমোদন শেষ হলে অটো অ্যাপে ফিরে মডেল লোড হবে…"
                                                } else "Ollama যাচাই হচ্ছে…",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(onClick = { OllamaConnector.cancelConnect() }) {
                                                Text("Cancel")
                                            }
                                        }
                                        else -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                if (isConn) {
                                                    Icon(
                                                        painter = painterResource(id = R.drawable.ic_svg_check_circle),
                                                        contentDescription = "Connected",
                                                        tint = SuccessGreen,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                                Text(
                                                    text = if (isConn) "Ollama সংযুক্ত হয়েছে"
                                                    else "Ollama Connect করুন (Chrome)",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (isConn) SuccessGreen else MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                            if (!isConn) {
                                                Button(
                                                    onClick = onConnectOllama,
                                                    modifier = Modifier.testTag("dialog_connect_ollama_button")
                                                ) {
                                                    Text("Connect")
                                                }
                                            }
                                        }
                                    }
                                }
                                if (ollamaConnectStage is OllamaConnectStage.WaitingInChrome && ollamaConnectStage.isCloudKeyFlow) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = cloudKeyPaste,
                                            onValueChange = { cloudKeyPaste = it },
                                            label = { Text("Ollama Key Paste করুন") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                val key = cloudKeyPaste
                                                cloudKeyPaste = ""
                                                coroutineScope.launch {
                                                    OllamaConnector.verifyAndConnectCloudKey(context, key, bringBack = false)
                                                }
                                            },
                                            enabled = cloudKeyPaste.isNotBlank()
                                        ) {
                                            Text("Verify")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Fetch error card
                    AnimatedVisibility(
                        visible = !fetchError.isNullOrBlank(),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.68f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        ) {
                            Text(
                                text = fetchError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Search bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("মডেল খুঁজুন (নাম বা ID)…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("model_search_input")
                    )

                    // Quick Recommended Models tailored to active provider (hidden if empty)
                    AnimatedVisibility(visible = quickPicks.isNotEmpty()) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(top = 10.dp, bottom = 5.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_svg_star),
                                    contentDescription = "Recommended",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isOllama) "জনপ্রিয় Ollama মডেল (Quick Pick):"
                                    else "সুপারিশকৃত ফ্রি মডেল (Quick Pick):",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickPicks.forEach { pop ->
                                    val isSel = pop.id == selectedModelId
                                    val pillBg by animateColorAsState(
                                        targetValue = if (isSel) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        label = "quick_pill_bg"
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = pillBg,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSel) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                onSelectModel(pop.id)
                                                onDismiss()
                                            }
                                    ) {
                                        Text(
                                            text = pop.name,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Free / Paid / All filter chips
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = typeFilter == ModelTypeFilter.ALL,
                            onClick = { typeFilter = ModelTypeFilter.ALL },
                            label = { Text("সব (${models.size})") },
                            modifier = Modifier.testTag("filter_all_chip")
                        )
                        FilterChip(
                            selected = typeFilter == ModelTypeFilter.FREE,
                            onClick = { typeFilter = ModelTypeFilter.FREE },
                            label = { Text("ফ্রি ($freeCount)") },
                            modifier = Modifier.testTag("filter_free_chip")
                        )
                        FilterChip(
                            selected = typeFilter == ModelTypeFilter.PAID,
                            onClick = { typeFilter = ModelTypeFilter.PAID },
                            label = { Text("পেইড ($paidCount)") },
                            modifier = Modifier.testTag("filter_paid_chip")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    // Model List
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(min = 180.dp, max = 330.dp)
                    ) {
                        when {
                            isFetching && models.isEmpty() -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    CircularProgressIndicator()
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "মডেল তালিকা আনা হচ্ছে…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            filteredModels.isEmpty() -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = if (models.isEmpty()) "এখনো কোনো মডেল লোড হয়নি"
                                        else "মিলে এমন কোনো মডেল পাওয়া যায়নি",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    if (searchQuery.isNotBlank() || typeFilter != ModelTypeFilter.ALL) {
                                        OutlinedButton(
                                            onClick = {
                                                searchQuery = ""
                                                typeFilter = ModelTypeFilter.ALL
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("ফিল্টার রিসেট")
                                        }
                                    } else if (!requiresApiKey || hasApiKey) {
                                        FilledTonalButton(
                                            onClick = onFetchModels,
                                            enabled = !isFetching,
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("মডেল লোড করুন")
                                        }
                                    }
                                }
                            }
                            else -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    item { Spacer(modifier = Modifier.height(4.dp)) }
                                    items(filteredModels, key = { it.id }) { m ->
                                        val selected = m.id == selectedModelId
                                        val cardBg by animateColorAsState(
                                            targetValue = if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLowest
                                            },
                                            label = "model_row_bg"
                                        )
                                        val borderCol by animateColorAsState(
                                            targetValue = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                            label = "model_row_border"
                                        )
                                        Row(
                                            modifier = Modifier
                                                .animateItem()
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(cardBg)
                                                .border(
                                                    width = if (selected) 1.5.dp else 1.dp,
                                                    color = borderCol,
                                                    shape = RoundedCornerShape(14.dp)
                                                )
                                                .clickable {
                                                    onSelectModel(m.id)
                                                    onDismiss()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = m.name,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = m.id,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(
                                                horizontalAlignment = Alignment.End,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                val badgeBg = if (m.isFree) SuccessGreen.copy(alpha = 0.14f)
                                                else MaterialTheme.colorScheme.primaryContainer
                                                val badgeFg = if (m.isFree) SuccessGreen
                                                else MaterialTheme.colorScheme.primary
                                                Text(
                                                    text = m.pricingLabel.ifBlank { if (m.isFree) "Free" else "Paid" },
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = badgeFg,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(badgeBg)
                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                                val ctxLabel = formatContextLengthLabel(m.contextLength)
                                                if (ctxLabel != null) {
                                                    Text(
                                                        text = ctxLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            if (selected) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    item { Spacer(modifier = Modifier.height(4.dp)) }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Spacer(modifier = Modifier.height(8.dp))

                    // Manual fallback input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customModelInput,
                            onValueChange = { customModelInput = it },
                            label = { Text("Custom / Manual Model ID") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val cleaned = customModelInput.trim()
                                if (cleaned.isNotEmpty()) {
                                    onSelectModel(cleaned)
                                    onDismiss()
                                }
                            },
                            enabled = customModelInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("use_custom_model_button")
                        ) {
                            Text("Use")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProviderPickerDialog(
    providers: List<ProviderConfig>,
    selectedProviderId: String,
    keyCounts: Map<String, Int>,
    ollamaConnected: Boolean = false,
    baUnlimitedUnlocked: Boolean = false,
    onUnlockBaUnlimited: (suspend (String) -> Boolean)? = null,
    onConnectOllama: (() -> Unit)? = null,
    onSelectProvider: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var dialogVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { dialogVisible = true }

    var showBaPasswordDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(ProviderFilterTab.ALL) }

    fun isProviderReady(p: ProviderConfig): Boolean {
        val keys = keyCounts[p.id] ?: 0
        return when (p.id) {
            "ba_unlimited" -> baUnlimitedUnlocked
            "ollama" -> ollamaConnected
            else -> !p.requiresApiKey || keys > 0
        }
    }

    val keylessCount = remember(providers) {
        providers.count { classifyProviderCategory(it) == ProviderCategory.KEYLESS_FREE }
    }
    val freeTierCount = remember(providers) {
        providers.count { classifyProviderCategory(it) == ProviderCategory.FREE_TIER }
    }
    val readyCount = remember(providers, keyCounts, ollamaConnected, baUnlimitedUnlocked) {
        providers.count { isProviderReady(it) }
    }
    val localOrCustomCount = remember(providers) {
        providers.count {
            val cat = classifyProviderCategory(it, isCustom = it.id.startsWith("custom_"))
            cat == ProviderCategory.LOCAL_OR_UNLIMITED || cat == ProviderCategory.STANDARD
        }
    }

    val filteredProviders = remember(
        providers,
        searchQuery,
        activeTab,
        keyCounts,
        ollamaConnected,
        baUnlimitedUnlocked
    ) {
        val q = searchQuery.trim()
        providers.filter { p ->
            val cat = classifyProviderCategory(p, isCustom = p.id.startsWith("custom_"))
            val matchesTab = when (activeTab) {
                ProviderFilterTab.ALL -> true
                ProviderFilterTab.KEYLESS -> cat == ProviderCategory.KEYLESS_FREE
                ProviderFilterTab.FREE_TIER -> cat == ProviderCategory.FREE_TIER
                ProviderFilterTab.READY -> isProviderReady(p)
                ProviderFilterTab.LOCAL -> cat == ProviderCategory.LOCAL_OR_UNLIMITED || cat == ProviderCategory.STANDARD
            }
            val matchesQuery = q.isEmpty() ||
                p.name.contains(q, ignoreCase = true) ||
                p.id.contains(q, ignoreCase = true) ||
                p.freeTierNote.contains(q, ignoreCase = true) ||
                p.defaultModel.contains(q, ignoreCase = true) ||
                p.baseUrl.contains(q, ignoreCase = true)
            matchesTab && matchesQuery
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AnimatedVisibility(
            visible = dialogVisible,
            enter = fadeIn(tween(200)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 580.dp)
                    .heightIn(max = 720.dp)
                    .padding(vertical = 12.dp)
                    .animateContentSize(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AI Provider নির্বাচন করুন",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${providers.size}টি প্রোভাইডার • $keylessCount টি Key ছাড়াই ফ্রি",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("provider_picker_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("প্রোভাইডার খুঁজুন (নাম, ফ্রি, মডেল)…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_search_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Category Filter Chips
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        val chipSpecs = listOf(
                            Triple(ProviderFilterTab.ALL, "সব (${providers.size})", "provider_filter_all_chip"),
                            Triple(ProviderFilterTab.KEYLESS, "Key ছাড়াই ফ্রি ($keylessCount)", "provider_filter_keyless_chip"),
                            Triple(ProviderFilterTab.FREE_TIER, "ফ্রি API ($freeTierCount)", "provider_filter_free_chip"),
                            Triple(ProviderFilterTab.READY, "রেডি ($readyCount)", "provider_filter_ready_chip"),
                            Triple(ProviderFilterTab.LOCAL, "লোকাল/অন্য ($localOrCustomCount)", "provider_filter_local_chip")
                        )
                        chipSpecs.forEach { (tab, label, tag) ->
                            FilterChip(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                label = { Text(label) },
                                modifier = Modifier.testTag(tag)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    val pickerCtx = LocalContext.current
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(min = 220.dp, max = 420.dp)
                    ) {
                        if (filteredProviders.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "খোঁজা অনুযায়ী কোনো প্রোভাইডার পাওয়া যায়নি",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                OutlinedButton(
                                    onClick = {
                                        searchQuery = ""
                                        activeTab = ProviderFilterTab.ALL
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("provider_reset_filters_button")
                                ) {
                                    Text("সব দেখান")
                                }
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item { Spacer(modifier = Modifier.height(4.dp)) }
                                items(filteredProviders, key = { it.id }) { p ->
                                    val selected = p.id == selectedProviderId
                                    val keysCount = keyCounts[p.id] ?: 0
                                    val keyUrl = p.resolvedApiKeyUrl()
                                    val isBaLocked = p.id == "ba_unlimited" && !baUnlimitedUnlocked
                                    val category = classifyProviderCategory(p, isCustom = p.id.startsWith("custom_"))
                                    val cardBg by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                        },
                                        label = "provider_row_bg"
                                    )
                                    val borderCol by animateColorAsState(
                                        targetValue = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        label = "provider_row_border"
                                    )
                                    Row(
                                        modifier = Modifier
                                            .animateItem()
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(cardBg)
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = borderCol,
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .clickable {
                                                if (isBaLocked) {
                                                    showBaPasswordDialog = true
                                                } else {
                                                    onSelectProvider(p.id)
                                                    onDismiss()
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                            .testTag("provider_picker_item_${p.id}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = p.name,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                val (catBadgeLabel, catBg, catFg) = when {
                                                    isBaLocked -> Triple(
                                                        "Locked",
                                                        MaterialTheme.colorScheme.errorContainer,
                                                        MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                    category == ProviderCategory.KEYLESS_FREE -> Triple(
                                                        "No Key Free",
                                                        SuccessGreen.copy(alpha = 0.14f),
                                                        SuccessGreen
                                                    )
                                                    category == ProviderCategory.FREE_TIER -> Triple(
                                                        "Free Tier",
                                                        MaterialTheme.colorScheme.tertiaryContainer,
                                                        MaterialTheme.colorScheme.onTertiaryContainer
                                                    )
                                                    p.id == "ollama" -> Triple(
                                                        "Local",
                                                        MaterialTheme.colorScheme.secondaryContainer,
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    )
                                                    p.id == "ba_unlimited" -> Triple(
                                                        "Unlocked",
                                                        SuccessGreen.copy(alpha = 0.14f),
                                                        SuccessGreen
                                                    )
                                                    p.id.startsWith("custom_") -> Triple(
                                                        "Custom",
                                                        MaterialTheme.colorScheme.surfaceContainerHighest,
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    else -> Triple(
                                                        "API",
                                                        MaterialTheme.colorScheme.surfaceContainerHighest,
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Text(
                                                    text = catBadgeLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = catFg,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(catBg)
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                                if (isBaLocked) {
                                                    Icon(
                                                        Icons.Default.Lock,
                                                        contentDescription = "Locked",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            val subtitle = when {
                                                isBaLocked -> "পাসওয়ার্ড প্রোটেক্টেড — ব্যবহার করতে আনলক করুন"
                                                p.id == "ba_unlimited" -> "আনলক করা • ${p.freeTierNote}"
                                                p.id == "ollama" && ollamaConnected -> "Connected • ${p.baseUrl}"
                                                !p.requiresApiKey && keysCount > 0 -> "$keysCount টি optional key • ${p.freeTierNote.ifBlank { p.baseUrl }}"
                                                !p.requiresApiKey -> p.freeTierNote.ifBlank { "API key লাগে না • ${p.baseUrl}" }
                                                keysCount > 0 -> "$keysCount টি API key যুক্ত আছে • ${p.freeTierNote.ifBlank { p.defaultModel }}"
                                                p.freeTierNote.isNotBlank() -> p.freeTierNote
                                                else -> "API key যুক্ত নেই (Settings-এ দিন)"
                                            }
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = when {
                                                    isBaLocked -> MaterialTheme.colorScheme.error
                                                    !p.requiresApiKey || keysCount > 0 -> SuccessGreen
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Default: ${p.defaultModel}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (keyUrl.isNotBlank() && p.id != "ollama") {
                                            IconButton(
                                                onClick = { OllamaConnector.openUrlInChrome(pickerCtx, keyUrl) },
                                                modifier = Modifier.testTag("provider_picker_open_url_${p.id}")
                                            ) {
                                                Icon(
                                                    Icons.Default.OpenInBrowser,
                                                    contentDescription = "Open ${p.name} in Chrome",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        if (isBaLocked) {
                                            OutlinedButton(
                                                onClick = { showBaPasswordDialog = true },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.testTag("provider_picker_unlock_ba_button")
                                            ) {
                                                Text("Unlock")
                                            }
                                        } else if (p.id == "ollama" && !ollamaConnected && onConnectOllama != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    onSelectProvider(p.id)
                                                    onDismiss()
                                                    onConnectOllama()
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.testTag("provider_picker_connect_ollama_button")
                                            ) {
                                                Text("Connect")
                                            }
                                        } else if (selected) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                item { Spacer(modifier = Modifier.height(4.dp)) }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${filteredProviders.size} / ${providers.size} প্রদর্শিত",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onDismiss) {
                            Text("বন্ধ করুন")
                        }
                    }
                }
            }
        }
    }

    if (showBaPasswordDialog) {
        BaUnlimitedPasswordDialog(
            onVerifyAndUnlock = { pass ->
                onUnlockBaUnlimited?.invoke(pass) ?: false
            },
            onUnlocked = {
                showBaPasswordDialog = false
                onSelectProvider("ba_unlimited")
                onDismiss()
            },
            onDismiss = { showBaPasswordDialog = false }
        )
    }
}

@Composable
fun BaUnlimitedPasswordDialog(
    onVerifyAndUnlock: suspend (String) -> Boolean,
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!checking) onDismiss() },
        icon = {
            Icon(
                Icons.Default.Lock,
                contentDescription = "Unlock BA UNLIMITED",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "BA UNLIMITED আনলক",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "এই প্রোভাইডারটি ব্যবহার করতে নির্ধারিত অ্যাক্সেস পাসওয়ার্ড দিন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMsg = null
                    },
                    label = { Text("পাসওয়ার্ড") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    isError = errorMsg != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ba_unlimited_password_input")
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = password.isNotBlank() && !checking,
                onClick = {
                    checking = true
                    errorMsg = null
                    scope.launch {
                        val ok = runCatching { onVerifyAndUnlock(password) }.getOrDefault(false)
                        checking = false
                        if (ok) {
                            onUnlocked()
                        } else {
                            errorMsg = "পাসওয়ার্ড সঠিক নয়।"
                        }
                    }
                },
                modifier = Modifier.testTag("ba_unlimited_unlock_submit_button")
            ) {
                if (checking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("আনলক করুন")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !checking, onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}
