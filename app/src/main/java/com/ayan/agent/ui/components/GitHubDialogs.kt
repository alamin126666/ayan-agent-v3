package com.ayan.agent.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.github.GitHubConnectStage
import com.ayan.agent.data.github.GitHubConnector
import com.ayan.agent.data.github.GitHubRepo
import com.ayan.agent.ui.theme.JetBrainsMonoFontFamily
import com.ayan.agent.ui.theme.SuccessGreen
import kotlinx.coroutines.launch

enum class GitHubConnectTab {
    AUTHORIZE,
    TOKEN
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubConnectDialog(
    connected: Boolean,
    username: String,
    selectedRepo: String,
    busy: Boolean,
    errorMessage: String?,
    onConnectToken: (String) -> Unit,
    onDisconnect: () -> Unit,
    onOpenRepoPicker: () -> Unit,
    onDismiss: () -> Unit,
    initialTab: GitHubConnectTab = GitHubConnectTab.AUTHORIZE
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { SettingsStore(context.applicationContext) }
    val savedClientId by store.githubOauthClientId.collectAsState(initial = "")
    val savedClientSecret by store.githubOauthClientSecret.collectAsState(initial = "")
    val connectorStage by GitHubConnector.stage.collectAsState()

    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var tokenInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var showOauthSetup by remember { mutableStateOf(false) }
    var showSecret by remember { mutableStateOf(false) }
    var clientIdDraft by remember(savedClientId) { mutableStateOf(savedClientId) }
    var clientSecretDraft by remember(savedClientSecret) { mutableStateOf(savedClientSecret) }

    val effectiveClientId = savedClientId.ifBlank { GitHubConnector.buildConfigOauthClientId() }
    val hasConfiguredOAuth = effectiveClientId.isNotBlank()

    val effectiveBusy = busy ||
        connectorStage is GitHubConnectStage.RequestingCode ||
        connectorStage is GitHubConnectStage.Verifying

    val effectiveError = errorMessage ?: (connectorStage as? GitHubConnectStage.Failed)?.message

    LaunchedEffect(initialTab) {
        selectedTab = initialTab
    }

    LaunchedEffect(connectorStage) {
        when (connectorStage) {
            is GitHubConnectStage.NeedsOAuthSetup -> {
                selectedTab = GitHubConnectTab.AUTHORIZE
                showOauthSetup = true
            }
            is GitHubConnectStage.WaitingBrowserToken -> {
                selectedTab = GitHubConnectTab.TOKEN
            }
            is GitHubConnectStage.AuthorizingInBrowser,
            is GitHubConnectStage.WaitingDeviceAuth,
            is GitHubConnectStage.RequestingCode -> {
                selectedTab = GitHubConnectTab.AUTHORIZE
            }
            else -> Unit
        }
    }

    LaunchedEffect(Unit) {
        GitHubConnector.clearErrorOrConnected()
    }

    Dialog(
        onDismissRequest = {
            if (!effectiveBusy) {
                GitHubConnector.clearErrorOrConnected()
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .heightIn(max = 720.dp)
                .padding(vertical = 16.dp)
                .testTag("github_connect_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (connected) SuccessGreen.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.primaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = "GitHub",
                            tint = if (connected) SuccessGreen else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (connected) "GitHub সংযুক্ত (@$username)" else "GitHub সংযুক্ত করুন",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (connected) {
                                "সফলভাবে সংযুক্ত — এজেন্ট এখন GitHub অ্যাক্সেস করতে পারবে"
                            } else {
                                "সরাসরি GitHub OAuth Authorize করুন অথবা Token ব্যবহার করুন"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            GitHubConnector.clearErrorOrConnected()
                            onDismiss()
                        },
                        enabled = !effectiveBusy
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close GitHub dialog")
                    }
                }

                HorizontalDivider()

                if (connected) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SuccessGreen.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Success Connected: @$username",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = SuccessGreen
                                )
                            }
                            Text(
                                text = if (selectedRepo.isNotBlank()) {
                                    "সক্রিয় রিপোজিটরি: $selectedRepo"
                                } else {
                                    "এখনো কোনো রিপোজিটরি সিলেক্ট করা হয়নি"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onDismiss()
                            onOpenRepoPicker()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("github_choose_repo_from_connect")
                    ) {
                        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedRepo.isNotBlank()) "রিপোজিটরি পরিবর্তন করুন" else "রিপোজিটরি সিলেক্ট করুন",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            GitHubConnector.resetStage()
                            onDisconnect()
                        },
                        enabled = !effectiveBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("github_disconnect_button")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("GitHub ডিসকানেক্ট করুন")
                    }
                } else {
                    SecondaryTabRow(
                        selectedTabIndex = if (selectedTab == GitHubConnectTab.AUTHORIZE) 0 else 1,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Tab(
                            selected = selectedTab == GitHubConnectTab.AUTHORIZE,
                            onClick = { selectedTab = GitHubConnectTab.AUTHORIZE },
                            enabled = !effectiveBusy,
                            text = {
                                Text(
                                    text = "সরাসরি Authorize",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.testTag("github_tab_authorize")
                        )
                        Tab(
                            selected = selectedTab == GitHubConnectTab.TOKEN,
                            onClick = { selectedTab = GitHubConnectTab.TOKEN },
                            enabled = !effectiveBusy,
                            text = {
                                Text(
                                    text = "Token দিয়ে কানেক্ট",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.testTag("github_tab_token")
                        )
                    }

                    if (selectedTab == GitHubConnectTab.AUTHORIZE) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Render / Railway স্টাইল GitHub OAuth",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "কোনো টোকেন তৈরি বা কপি করতে হবে না — Authorize চাপলেই সরাসরি GitHub অনুমোদন হবে এবং অ্যাপে ফিরে কানেক্ট সম্পন্ন হবে।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                when (val st = connectorStage) {
                                    is GitHubConnectStage.RequestingCode,
                                    is GitHubConnectStage.Verifying -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                            Text(
                                                text = if (st is GitHubConnectStage.RequestingCode) {
                                                    "GitHub OAuth সেশন শুরু হচ্ছে…"
                                                } else {
                                                    "GitHub Authorize কোড ও অ্যাকাউন্ট যাচাই হচ্ছে…"
                                                },
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                            )
                                        }
                                    }

                                    is GitHubConnectStage.AuthorizingInBrowser -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Text(
                                                text = "Browser-এ GitHub \"Authorize\" বাটনে চাপুন — অনুমোদন করলেই অটো অ্যাপ ওপেন হয়ে কানেক্ট হবে।",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { GitHubConnector.openUrlInChrome(context, st.authUrl) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Authorize খুলুন")
                                            }
                                            OutlinedButton(
                                                onClick = { GitHubConnector.resetStage() },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("বাতিল")
                                            }
                                        }
                                    }

                                    is GitHubConnectStage.WaitingDeviceAuth -> {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column {
                                                    Text(
                                                        text = "OAuth কোড (অটো কপি হয়েছে):",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = st.userCode,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 18.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("GitHub Code", st.userCode))
                                                        Toast.makeText(context, "কোড কপি হয়েছে: ${st.userCode}", Toast.LENGTH_SHORT).show()
                                                    }
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy code")
                                                }
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Text(
                                                text = "GitHub-এ Authorize সম্পন্ন হলেই অটো অ্যাপ ওপেন হয়ে কানেক্ট হবে…",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    GitHubConnector.openUrlInChrome(
                                                        context,
                                                        "${st.verificationUri}?user_code=${Uri.encode(st.userCode)}"
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("আবার খুলুন")
                                            }
                                            OutlinedButton(
                                                onClick = { GitHubConnector.resetStage() },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("বাতিল")
                                            }
                                        }
                                    }

                                    else -> {
                                        if (hasConfiguredOAuth) {
                                            Button(
                                                onClick = {
                                                    GitHubConnector.startDirectAuthorize(
                                                        context = context,
                                                        oauthClientIdOverride = clientIdDraft.trim().takeIf { it.isNotBlank() },
                                                        oauthClientSecretOverride = clientSecretDraft.trim().takeIf { it.isNotBlank() }
                                                    )
                                                },
                                                enabled = !effectiveBusy,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("github_direct_authorize_button")
                                            ) {
                                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("GitHub Authorize ও কানেক্ট", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }

                                if (connectorStage is GitHubConnectStage.NeedsOAuthSetup || !hasConfiguredOAuth) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("github_oauth_setup_card")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "একবার OAuth App যুক্ত করুন (টোকেন জেনারেট ছাড়া সরাসরি Authorize-এর জন্য)",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "১) 'OAuth App তৈরি' চাপুন — Callback URL আগে থেকেই ayanagent://github-callback সেট থাকবে।\n২) Client ID পেস্ট করুন। ইনস্ট্যান্ট রিডাইরেক্ট চাইলে Client Secret-ও দিন (অথবা শুধু Device Flow অন করুন)।",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            OutlinedTextField(
                                                value = clientIdDraft,
                                                onValueChange = { clientIdDraft = it },
                                                label = { Text("GitHub OAuth Client ID *") },
                                                placeholder = { Text("Ov23li...") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("github_oauth_client_id_input")
                                            )
                                            OutlinedTextField(
                                                value = clientSecretDraft,
                                                onValueChange = { clientSecretDraft = it },
                                                label = { Text("Client Secret (ঐচ্ছিক — Render/Railway Redirect-এর জন্য)") },
                                                placeholder = { Text("ফাঁকা রাখলে Device Flow চলবে") },
                                                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                                                trailingIcon = {
                                                    IconButton(onClick = { showSecret = !showSecret }) {
                                                        Icon(
                                                            imageVector = if (showSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                            contentDescription = if (showSecret) "Hide secret" else "Show secret"
                                                        )
                                                    }
                                                },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("github_oauth_client_secret_input")
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        GitHubConnector.openUrlInChrome(
                                                            context,
                                                            GitHubConnector.GITHUB_CREATE_OAUTH_APP_URL
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                ) {
                                                    Text("OAuth App তৈরি", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Button(
                                                    onClick = {
                                                        val id = clientIdDraft.trim()
                                                        val sec = clientSecretDraft.trim()
                                                        if (id.isBlank()) {
                                                            Toast.makeText(context, "আগে GitHub OAuth Client ID দিন", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            GitHubConnector.startDirectAuthorize(
                                                                context = context,
                                                                oauthClientIdOverride = id,
                                                                oauthClientSecretOverride = sec.ifBlank { null }
                                                            )
                                                        }
                                                    },
                                                    enabled = clientIdDraft.trim().isNotEmpty(),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("github_oauth_save_and_authorize_button")
                                                ) {
                                                    Text("Save ও Authorize", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { showOauthSetup = !showOauthSetup }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "OAuth Client ID সেট করা আছে ✓ (পরিবর্তন করতে ট্যাপ করুন)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SuccessGreen
                                        )
                                        Icon(
                                            imageVector = if (showOauthSetup) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = "Toggle OAuth Client ID setup",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (showOauthSetup) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = clientIdDraft,
                                                onValueChange = { clientIdDraft = it },
                                                label = { Text("GitHub OAuth Client ID") },
                                                placeholder = { Text("Ov23li...") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("github_oauth_client_id_input")
                                            )
                                            OutlinedTextField(
                                                value = clientSecretDraft,
                                                onValueChange = { clientSecretDraft = it },
                                                label = { Text("Client Secret (ঐচ্ছিক)") },
                                                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                                                trailingIcon = {
                                                    IconButton(onClick = { showSecret = !showSecret }) {
                                                        Icon(
                                                            imageVector = if (showSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                            contentDescription = if (showSecret) "Hide secret" else "Show secret"
                                                        )
                                                    }
                                                },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("github_oauth_client_secret_input")
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        GitHubConnector.openUrlInChrome(
                                                            context,
                                                            GitHubConnector.GITHUB_CREATE_OAUTH_APP_URL
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                ) {
                                                    Text("OAuth App তৈরি", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Button(
                                                    onClick = {
                                                        scope.launch {
                                                            store.setGitHubOauthClientId(clientIdDraft.trim())
                                                            store.setGitHubOauthClientSecret(clientSecretDraft.trim())
                                                            Toast.makeText(context, "OAuth সেটিংস সেভ হয়েছে", Toast.LENGTH_SHORT).show()
                                                            showOauthSetup = false
                                                        }
                                                    },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("Save")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Tab 2: Completely separate Manual Token Connect system
                        Text(
                            text = "ম্যানুয়াল Personal Access Token (PAT) দিয়ে আলাদাভাবে কানেক্ট করুন:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (connectorStage is GitHubConnectStage.WaitingBrowserToken) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = "GitHub-এ Token কপি করে অ্যাপে ফিরলেই অটো ভেরিফাই হবে, অথবা নিচে পেস্ট করুন।",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text("GitHub Personal Access Token") },
                            placeholder = { Text("ghp_xxxxxxxxxxxx বা github_pat_...") },
                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showToken = !showToken }) {
                                    Icon(
                                        imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showToken) "Hide token" else "Show token"
                                    )
                                }
                            },
                            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !effectiveBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("github_token_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { GitHubConnector.launchQuickTokenAuthorize(context) },
                                enabled = !effectiveBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("github_create_token_link_button")
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Token তৈরি")
                            }
                            Button(
                                onClick = { onConnectToken(tokenInput.trim()) },
                                enabled = !effectiveBusy && tokenInput.trim().isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("github_connect_button")
                            ) {
                                if (effectiveBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("যাচাই হচ্ছে…")
                                } else {
                                    Text("Token দিয়ে কানেক্ট", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (!effectiveError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = effectiveError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GitHubRepoPickerDialog(
    username: String,
    repos: List<GitHubRepo>,
    selectedRepoFullName: String,
    loading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onClearSelection: () -> Unit,
    onOpenConnectionSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filteredRepos = remember(repos, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) repos
        else repos.filter {
            it.fullName.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.language.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp)
                .heightIn(max = 680.dp)
                .padding(vertical = 16.dp)
                .testTag("github_repo_picker_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GitHub রিপোজিটরি সিলেক্ট (${repos.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "@$username • এজেন্ট এই রিপোজিটরি নিয়ে কাজ করবে",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !loading,
                        modifier = Modifier.testTag("github_repo_refresh_button")
                    ) {
                        if (loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh repositories")
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("রিপোজিটরি নাম বা ভাষা দিয়ে খুঁজুন…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_repo_search_input")
                )

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (selectedRepoFullName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "সিলেক্টেড: $selectedRepoFullName",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    onClearSelection()
                                    onDismiss()
                                }
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }

                if (loading && repos.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                            Text("GitHub রিপোজিটরি লোড হচ্ছে…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else if (filteredRepos.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (repos.isEmpty()) "কোনো রিপোজিটরি পাওয়া যায়নি। Refresh চাপুন।"
                            else "'$query' এর সাথে মিলে এমন রিপোজিটরি নেই।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(filteredRepos, key = { it.id }) { repo ->
                            val isSelected = repo.fullName.equals(selectedRepoFullName, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onSelectRepo(repo)
                                        onDismiss()
                                    }
                                    .testTag("github_repo_item_${repo.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (repo.isPrivate) Icons.Default.Lock else Icons.Default.Public,
                                        contentDescription = if (repo.isPrivate) "Private" else "Public",
                                        tint = if (repo.isPrivate) Color(0xFFD97706) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = repo.fullName,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (repo.description.isNotBlank()) {
                                            Text(
                                                text = repo.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "branch: ${repo.defaultBranch}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (repo.language.isNotBlank()) {
                                                Text(
                                                    text = "• ${repo.language}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (repo.stargazersCount > 0) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Star,
                                                        contentDescription = null,
                                                        tint = Color(0xFFF59E0B),
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = repo.stargazersCount.toString(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selected repository",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        onDismiss()
                        onOpenConnectionSettings()
                    }) {
                        Text("অ্যাকাউন্ট ম্যানেজ করুন")
                    }
                    OutlinedButton(onClick = onDismiss) {
                        Text("বন্ধ করুন")
                    }
                }
            }
        }
    }
}
