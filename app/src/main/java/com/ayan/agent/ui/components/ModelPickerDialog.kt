package com.ayan.agent.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import com.ayan.agent.data.provider.ProviderConfig
import com.ayan.agent.data.provider.popularModelsForProvider
import com.ayan.agent.ui.theme.SuccessGreen
import kotlinx.coroutines.launch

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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp)
                .padding(vertical = 16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$providerName Models",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (models.isEmpty()) "মডেল লোড করতে Fetch চাপুন"
                            else "${models.size}টি মডেল লোড হয়েছে",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onFetchModels,
                        enabled = !isFetching && (!requiresApiKey || hasApiKey),
                        modifier = Modifier.testTag("dialog_fetch_models_button")
                    ) {
                        if (isFetching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Default.CloudDownload,
                                contentDescription = "Fetch models",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (models.isEmpty()) "Fetch" else "Refresh")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                if (requiresApiKey && !hasApiKey) {
                    val pickerCtx = LocalContext.current
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "প্রথমে Settings-এ $providerName-এর API key যোগ করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        if (providerApiKeyUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { OllamaConnector.openUrlInChrome(pickerCtx, providerApiKeyUrl) },
                                modifier = Modifier.testTag("model_picker_open_api_url_button")
                            ) {
                                Icon(
                                    Icons.Default.OpenInBrowser,
                                    contentDescription = "Open provider site",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Key নিন")
                            }
                        }
                    }
                }

                if (isOllama && onConnectOllama != null) {
                    val isConn = ollamaConnected || ollamaConnectStage is OllamaConnectStage.Connected
                    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
                    val context = androidx.compose.ui.platform.LocalContext.current
                    var cloudKeyPaste by remember { mutableStateOf("") }
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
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

                AnimatedVisibility(visible = !fetchError.isNullOrBlank()) {
                    Text(
                        text = fetchError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp)
                    )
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("model_search_input")
                )

                // Quick Recommended Models tailored to selected provider
                val quickPicks = remember(providerId, isOllama) {
                    if (isOllama) POPULAR_OLLAMA_MODELS else popularModelsForProvider(providerId)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_svg_star),
                        contentDescription = "Recommended",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isOllama) "জনপ্রিয় Ollama মডেল (Quick Pick):"
                        else "জনপ্রিয় ফ্রি মডেল (Recommended Free):",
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
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (isSel) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onSelectModel(pop.id)
                                    onDismiss()
                                }
                        ) {
                            Text(
                                text = pop.name,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Free / Paid / All filter chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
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

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()

                // Model List
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 180.dp, max = 340.dp)
                ) {
                    when {
                        isFetching && models.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("মডেল তালিকা আনা হচ্ছে…", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        filteredModels.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (models.isEmpty()) "এখনো কোনো মডেল লোড হয়নি" else "মিলে এমন কোনো মডেল পাওয়া যায়নি",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                                else MaterialTheme.colorScheme.surface
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                                shape = RoundedCornerShape(12.dp)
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
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        // Free / Paid pill badge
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
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                        if (selected) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider()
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
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onSelectModel(customModelInput.trim())
                            onDismiss()
                        }
                    ) {
                        Text("Use")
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
    var showBaPasswordDialog by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI Provider নির্বাচন করুন",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val pickerCtx = LocalContext.current
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 380.dp)
                ) {
                    items(providers, key = { it.id }) { p ->
                        val selected = p.id == selectedProviderId
                        val keysCount = keyCounts[p.id] ?: 0
                        val keyUrl = p.resolvedApiKeyUrl()
                        val isBaLocked = p.id == "ba_unlimited" && !baUnlimitedUnlocked
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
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
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = p.name,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    if (isBaLocked) {
                                        Icon(
                                            Icons.Default.Lock,
                                            contentDescription = "Locked",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                val subtitle = when {
                                    isBaLocked -> "পাসওয়ার্ড প্রোটেক্টেড — ব্যবহার করতে আনলক করুন"
                                    p.id == "ba_unlimited" -> "আনলক করা • ${p.freeTierNote}"
                                    p.id == "ollama" && ollamaConnected -> "Connected • ${p.baseUrl}"
                                    !p.requiresApiKey && keysCount > 0 -> "$keysCount টি optional key • ${p.baseUrl}"
                                    !p.requiresApiKey -> "API key লাগে না • ${p.baseUrl}"
                                    keysCount > 0 -> "$keysCount টি API key যুক্ত আছে"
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
                                    modifier = Modifier.testTag("provider_picker_connect_ollama_button")
                                ) {
                                    Text("Connect")
                                }
                            } else if (selected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("বন্ধ করুন") }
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



