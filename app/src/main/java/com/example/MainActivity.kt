package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutSara
import com.example.ui.components.WorkspaceSwitcherBar
import com.example.ui.screens.AutomationsScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.GitHubHubScreen
import com.example.ui.screens.VaultMemoryScreen
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SaraAiMaxTheme
import com.example.ui.viewmodel.SaraViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

enum class SaraTab(
    val route: String,
    val labelAr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CHAT("chat", "الدردشة", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    FEED("feed", "الرئيسية", Icons.Rounded.DynamicFeed, Icons.Outlined.DynamicFeed),
    GITHUB("github", "GitHub", Icons.Rounded.Code, Icons.Outlined.Code),
    AUTOMATIONS("automations", "الأتمتة", Icons.Rounded.SmartToy, Icons.Outlined.SmartToy),
    VAULT("vault", "الخزنة", Icons.Rounded.Lock, Icons.Outlined.Lock)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before UI, ViewModels, or Firebase ops.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            SaraAiMaxTheme {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            SaraMainShell(
                userId = user.uid,
                displayName = user.displayName ?: "مستخدم SARA",
                userEmail = user.email,
                photoUrl = user.photoUrl?.toString()
            )
        }
    }
}

@Composable
private fun SaraMainShell(
    userId: String,
    displayName: String,
    userEmail: String?,
    photoUrl: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SaraViewModel = viewModel(
        key = userId,
        factory = SaraViewModel.provideFactory(context, userId, displayName, photoUrl)
    )

    val workspaces by viewModel.workspaces.collectAsStateWithLifecycle()
    val activeWsId by viewModel.activeWorkspaceId.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(SaraTab.CHAT) }
    var showAddWorkspaceDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMsg) {
        val msg = toastMsg
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    BackHandler(enabled = currentTab != SaraTab.CHAT) {
        currentTab = SaraTab.CHAT
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = ObsidianSurface) {
                        SaraTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelAr
                                    )
                                },
                                label = { Text(tab.labelAr, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight().safeDrawingPadding()
                    ) {
                        Spacer(Modifier.size(12.dp))
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = "SARA AI MAX",
                            tint = CyanPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.size(16.dp))
                        SaraTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelAr
                                    )
                                },
                                label = { Text(tab.labelAr) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    // Branded Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "SARA AI MAX",
                                style = MaterialTheme.typography.titleLarge,
                                color = CyanPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = currentTab.labelAr,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Isolated Workspace Switcher Bar + Kill Switch
                    WorkspaceSwitcherBar(
                        workspaces = workspaces,
                        activeWorkspaceId = activeWsId,
                        killSwitchActive = profile?.killSwitch ?: false,
                        onSelectWorkspace = { viewModel.selectWorkspace(it) },
                        onAddWorkspaceClick = { showAddWorkspaceDialog = true },
                        onToggleKillSwitch = { viewModel.toggleKillSwitch() }
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (currentTab) {
                            SaraTab.CHAT -> ChatScreen(
                                viewModel = viewModel,
                                onNavigateToVault = { currentTab = SaraTab.VAULT }
                            )
                            SaraTab.FEED -> FeedScreen(viewModel = viewModel)
                            SaraTab.GITHUB -> GitHubHubScreen(viewModel = viewModel)
                            SaraTab.AUTOMATIONS -> AutomationsScreen(
                                viewModel = viewModel,
                                onNavigateToVault = { currentTab = SaraTab.VAULT }
                            )
                            SaraTab.VAULT -> VaultMemoryScreen(
                                viewModel = viewModel,
                                userEmail = userEmail,
                                onSignOut = {
                                    signOutSara(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddWorkspaceDialog) {
        var wsName by remember { mutableStateOf("") }
        var wsDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddWorkspaceDialog = false },
            title = { Text("مساحة عمل جديدة") },
            text = {
                Column {
                    OutlinedTextField(
                        value = wsName,
                        onValueChange = { wsName = it },
                        label = { Text("اسم المساحة (مثال: تسويق)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.size(8.dp))
                    OutlinedTextField(
                        value = wsDesc,
                        onValueChange = { wsDesc = it },
                        label = { Text("وصف مختصر") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addWorkspace(wsName, wsDesc, "#22D3EE")
                        showAddWorkspaceDialog = false
                    },
                    enabled = wsName.isNotBlank()
                ) {
                    Text("إنشاء")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddWorkspaceDialog = false }) { Text("إلغاء") }
            }
        )
    }
}
