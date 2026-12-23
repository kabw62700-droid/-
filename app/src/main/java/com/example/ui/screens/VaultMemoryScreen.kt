package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.VaultKey
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SaraCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanOnPrimary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SaraViewModel

@Composable
fun VaultMemoryScreen(
    viewModel: SaraViewModel,
    userEmail: String?,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("الخزنة", "الذاكرة", "السجل", "الحساب")

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.labelLarge) }
                )
            }
        }

        when (selectedTab) {
            0 -> VaultTab(viewModel)
            1 -> MemoryTab(viewModel)
            2 -> AuditLogsTab(viewModel)
            3 -> AccountBackupTab(
                userEmail = userEmail,
                onExportJson = {
                    val json = viewModel.buildBackupJson()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_SUBJECT, "SARA AI MAX Backup (No Secrets)")
                        putExtra(Intent.EXTRA_TEXT, json)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "تصدير نسخة احتياطية JSON"))
                },
                onSignOut = onSignOut
            )
        }
    }
}

@Composable
private fun VaultTab(viewModel: SaraViewModel) {
    val configuredKeys by viewModel.configuredVaultKeys.collectAsStateWithLifecycle()
    var editingKey by remember { mutableStateOf<VaultKey?>(null) }
    var draftValue by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SaraCard(borderColor = EmeraldSuccess.copy(alpha = 0.4f)) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "خزنة محلية مشفّرة بالكامل عبر Android Keystore (AES-256-GCM). المفاتيح لا تُرفع إلى السحابة ولا تُضمَّن في النسخ الاحتياطي.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        val grouped = VaultKey.entries.groupBy { it.categoryAr }
        grouped.forEach { (category, keys) ->
            item(key = "cat_$category") {
                Text(category, style = MaterialTheme.typography.titleMedium, color = CyanPrimary, modifier = Modifier.padding(top = 6.dp))
            }
            items(keys, key = { it.storageKey }) { key ->
                val isSet = key in configuredKeys
                SaraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(key.labelAr, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = viewModel.vaultManager.getMaskedPreview(key),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSet) EmeraldSuccess else TextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusBadge(if (isSet) "مُفعّل" else "غير مُعدّ", if (isSet) BadgeTone.SUCCESS else BadgeTone.WARNING)
                            TextButton(
                                onClick = {
                                    draftValue = if (key.secret) "" else viewModel.vaultManager.getValue(key).orEmpty()
                                    editingKey = key
                                },
                                modifier = Modifier.testTag("edit_vault_${key.storageKey}")
                            ) {
                                Text(if (isSet) "تعديل" else "إضافة", color = CyanPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    val keyToEdit = editingKey
    if (keyToEdit != null) {
        AlertDialog(
            onDismissRequest = { editingKey = null },
            icon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = CyanPrimary) },
            title = { Text(keyToEdit.labelAr) },
            text = {
                OutlinedTextField(
                    value = draftValue,
                    onValueChange = { draftValue = it },
                    placeholder = { Text(keyToEdit.hint) },
                    visualTransformation = if (keyToEdit.secret) PasswordVisualTransformation() else VisualTransformation.None,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveVaultSecret(keyToEdit, draftValue)
                        editingKey = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary)
                ) {
                    Text("حفظ مشفّر")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingKey = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun MemoryTab(viewModel: SaraViewModel) {
    val activeWsId by viewModel.activeWorkspaceId.collectAsStateWithLifecycle()
    val allMemory by viewModel.allMemory.collectAsStateWithLifecycle()
    val wsMemory = remember(allMemory, activeWsId) { allMemory.filter { it.workspaceId == activeWsId } }

    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("fact") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SaraCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إضافة ذاكرة دائمة لمساحة العمل", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("المعلومة أو التعليمات") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("fact" to "حقيقة", "preference" to "تفضيل", "instruction" to "تعليمات", "context" to "سياق").forEach { (k, label) ->
                            FilterChip(selected = category == k, onClick = { category = k }, label = { Text(label) })
                        }
                    }
                    Button(
                        onClick = {
                            viewModel.addMemory(title, content, category)
                            title = ""
                            content = ""
                        },
                        enabled = title.isNotBlank() && content.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary),
                        modifier = Modifier.align(Alignment.End).testTag("add_memory_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("حفظ في الذاكرة")
                    }
                }
            }
        }

        if (wsMemory.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Memory,
                    title = "لا توجد ذاكرة محفوظة في هذه المساحة",
                    subtitle = "كل عنصر مُفعّل هنا يُحقَن تلقائياً في System Prompt للذكاء الاصطناعي."
                )
            }
        } else {
            items(wsMemory, key = { it.id }) { item ->
                SaraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall)
                                StatusBadge(item.category, BadgeTone.INFO)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(item.content, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(checked = item.enabled, onCheckedChange = { viewModel.toggleMemory(item) })
                        IconButton(onClick = { viewModel.deleteMemory(item) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف الذاكرة", tint = CrimsonError)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditLogsTab(viewModel: SaraViewModel) {
    val logs by viewModel.auditLogs.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (logs.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.History,
                    title = "سجل التدقيق فارغ",
                    subtitle = "سيتم تسجيل كل إجراء ذكاء اصطناعي وأتمتة وموافقة وتحديث للخزنة هنا بشكل غير قابل للتعديل."
                )
            }
        } else {
            items(logs, key = { it.id }) { log ->
                val tone = when (log.status) {
                    "success" -> BadgeTone.SUCCESS
                    "warning" -> BadgeTone.WARNING
                    "blocked", "error" -> BadgeTone.ERROR
                    else -> BadgeTone.INFO
                }
                SaraCard {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(log.actionType, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
                            StatusBadge(log.status, tone)
                        }
                        Text("${log.actor} ← ${log.target}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(log.details, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountBackupTab(
    userEmail: String?,
    onExportJson: () -> Unit,
    onSignOut: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SaraCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الحساب النشط", style = MaterialTheme.typography.titleMedium)
                    Text(userEmail ?: "Google Authenticated", style = MaterialTheme.typography.bodyMedium, color = CyanPrimary)
                    StatusBadge("مصادقة Firebase Google Sign-In مُفعّلة", BadgeTone.SUCCESS)
                }
            }
        }
        item {
            SaraCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("النسخ الاحتياطي الآمن (JSON)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "يصدّر مساحات العمل والذاكرة والمنشورات وأدوات GitHub وقواعد الأتمتة فقط — بدون أي مفاتيح سرية من الخزنة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onExportJson,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary),
                        modifier = Modifier.fillMaxWidth().testTag("export_backup_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تصدير النسخة الاحتياطية JSON", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("تسجيل الخروج", color = CrimsonError, fontWeight = FontWeight.Bold)
            }
        }
    }
}
