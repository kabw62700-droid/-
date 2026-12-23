package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.VaultKey
import com.example.data.model.ApprovalRequest
import com.example.data.model.AutomationRule
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SaraCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanOnPrimary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SaraViewModel

@Composable
fun AutomationsScreen(
    viewModel: SaraViewModel,
    onNavigateToVault: () -> Unit
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val automations by viewModel.automations.collectAsStateWithLifecycle()
    val approvals by viewModel.approvals.collectAsStateWithLifecycle()
    val configuredKeys by viewModel.configuredVaultKeys.collectAsStateWithLifecycle()
    val isRunning by viewModel.isAutomationRunning.collectAsStateWithLifecycle()

    val killSwitch = profile?.killSwitch ?: false
    var showBuilder by remember { mutableStateOf(false) }

    val tgReady = VaultKey.TELEGRAM_BOT_TOKEN in configuredKeys
    val webhookReady = VaultKey.WEBHOOK_URL in configuredKeys
    val gmailReady = VaultKey.GMAIL_ADDRESS in configuredKeys && VaultKey.GMAIL_APP_PASSWORD in configuredKeys
    val waReady = VaultKey.WHATSAPP_BRIDGE_URL in configuredKeys

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Kill Switch Control Card
        item(key = "kill_switch") {
            SaraCard(
                borderColor = if (killSwitch) CrimsonError else ObsidianBorder,
                backgroundColor = if (killSwitch) CrimsonContainer else ObsidianSurface
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Rounded.PowerSettingsNew,
                            contentDescription = "مفتاح الإيقاف الفوري",
                            tint = if (killSwitch) CrimsonError else EmeraldSuccess,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (killSwitch) "تم تفعيل الإيقاف الفوري (Kill Switch)" else "نظام الأتمتة جاهز وآمن",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (killSwitch) CrimsonError else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (killSwitch) "جميع الإجراءات الخارجية موقوفة تماماً" else "يتطلب الموافقة البشرية قبل الإرسال الحساس",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = killSwitch,
                        onCheckedChange = { viewModel.toggleKillSwitch() },
                        modifier = Modifier.testTag("kill_switch_toggle")
                    )
                }
            }
        }

        // Real Connector Status Strip
        item(key = "connectors") {
            SaraCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("حالة القنوات الفعلية", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onNavigateToVault) {
                            Text("إعداد في الخزنة", color = CyanPrimary)
                        }
                    }
                    ConnectorRow("Telegram Bot API", tgReady)
                    ConnectorRow("Webhook / n8n / Make", webhookReady)
                    ConnectorRow("Gmail SMTP (TLS)", gmailReady)
                    ConnectorRow("WhatsApp Bridge API", waReady)
                    OutlinedButton(
                        onClick = { viewModel.testTelegramConnection() },
                        modifier = Modifier.fillMaxWidth().testTag("test_telegram_button")
                    ) {
                        Text("اختبار اتصال Telegram الحقيقي (getUpdates)")
                    }
                }
            }
        }

        // Human-in-the-Loop Approvals Queue
        val pendingApprovals = approvals.filter { it.status == "pending" }
        if (pendingApprovals.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("طابور الموافقات البشرية (${pendingApprovals.size})", style = MaterialTheme.typography.titleMedium, color = AmberWarning)
                }
            }
            items(pendingApprovals, key = { it.id }) { req ->
                ApprovalCard(
                    req = req,
                    disabled = isRunning || killSwitch,
                    onApprove = { viewModel.approveAndExecute(req) },
                    onReject = { viewModel.rejectApproval(req) }
                )
            }
        }

        // Rules Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("قواعد الأتمتة (${automations.size})", style = MaterialTheme.typography.titleMedium)
                Button(
                    onClick = { showBuilder = true },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary),
                    modifier = Modifier.testTag("add_automation_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("قاعدة جديدة")
                }
            }
        }

        if (automations.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.SmartToy,
                    title = "لا توجد قواعد أتمتة بعد",
                    subtitle = "أنشئ قاعدة بصرية: مُشغِّل -> خطوة ذكاء اصطناعي -> Telegram / Webhook / Gmail مع خيار الموافقة البشرية."
                )
            }
        } else {
            items(automations, key = { it.id }) { rule ->
                AutomationRuleCard(
                    rule = rule,
                    isRunning = isRunning,
                    killSwitch = killSwitch,
                    onToggle = { viewModel.toggleAutomation(rule) },
                    onRun = { viewModel.runAutomation(rule) }
                )
            }
        }
    }

    if (showBuilder) {
        AutomationBuilderSheet(
            onCreate = { name, trigger, trigVal, prompt, target, cfg, reqApproval ->
                viewModel.addAutomation(name, trigger, trigVal, prompt, target, cfg, reqApproval)
                showBuilder = false
            },
            onDismiss = { showBuilder = false }
        )
    }
}

@Composable
private fun ConnectorRow(label: String, ready: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        StatusBadge(if (ready) "مُعدّ في الخزنة" else "غير مُعدّ", if (ready) BadgeTone.SUCCESS else BadgeTone.WARNING)
    }
}

@Composable
private fun ApprovalCard(
    req: ApprovalRequest,
    disabled: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    SaraCard(borderColor = AmberWarning.copy(alpha = 0.6f)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(req.automationName, style = MaterialTheme.typography.titleSmall)
                StatusBadge("بانتظار موافقتك", BadgeTone.WARNING)
            }
            Text("الهدف: ${req.targetType} (${req.targetSummary})", style = MaterialTheme.typography.bodySmall, color = CyanPrimary)
            Text(req.payloadPreview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onApprove,
                    enabled = !disabled,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("موافقة وإرسال")
                }
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("رفض", color = CrimsonError)
                }
            }
        }
    }
}

@Composable
private fun AutomationRuleCard(
    rule: AutomationRule,
    isRunning: Boolean,
    killSwitch: Boolean,
    onToggle: () -> Unit,
    onRun: () -> Unit
) {
    SaraCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(rule.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Switch(checked = rule.enabled, onCheckedChange = { onToggle() })
            }
            Text("المسار: ${rule.triggerType} ← AI ← ${rule.targetType}", style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
            Text(rule.aiPromptTemplate, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2)
            HorizontalDivider(color = ObsidianBorder)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    StatusBadge(
                        if (rule.requiresApproval) "يتطلب موافقة بشرية" else "تنفيذ مباشر",
                        if (rule.requiresApproval) BadgeTone.INFO else BadgeTone.WARNING
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("آخر حالة: ${rule.lastRunStatus}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Button(
                    onClick = onRun,
                    enabled = rule.enabled && !isRunning && !killSwitch,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary)
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CyanOnPrimary)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تشغيل")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutomationBuilderSheet(
    onCreate: (String, String, String, String, String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var triggerType by remember { mutableStateOf("manual") }
    var triggerValue by remember { mutableStateOf("") }
    var aiPrompt by remember { mutableStateOf("") }
    var targetType by remember { mutableStateOf("telegram") }
    var targetConfig by remember { mutableStateOf("") }
    var requiresApproval by remember { mutableStateOf(true) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ObsidianSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("منشئ قواعد الأتمتة", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم القاعدة") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Text("1) المُشغِّل (Trigger)", style = MaterialTheme.typography.labelLarge, color = CyanPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("manual" to "يدوي", "chat_keyword" to "كلمة مفتاحية", "schedule_note" to "تقرير دوري").forEach { (k, label) ->
                    FilterChip(selected = triggerType == k, onClick = { triggerType = k }, label = { Text(label) })
                }
            }
            OutlinedTextField(value = triggerValue, onValueChange = { triggerValue = it }, label = { Text("مدخل / سياق المُشغِّل (اختياري)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Text("2) خطوة الذكاء الاصطناعي (AI Step)", style = MaterialTheme.typography.labelLarge, color = CyanPrimary)
            OutlinedTextField(value = aiPrompt, onValueChange = { aiPrompt = it }, label = { Text("أمر التوليد أو التلخيص") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            Text("3) القناة الهدف (Action Target)", style = MaterialTheme.typography.labelLarge, color = CyanPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("telegram" to "Telegram", "webhook" to "Webhook", "gmail_smtp" to "Gmail", "whatsapp_bridge" to "WhatsApp").forEach { (k, label) ->
                    FilterChip(selected = targetType == k, onClick = { targetType = k }, label = { Text(label) })
                }
            }
            OutlinedTextField(
                value = targetConfig,
                onValueChange = { targetConfig = it },
                label = {
                    Text(
                        when (targetType) {
                            "telegram" -> "Chat ID (أو اتركه فارغاً للافتراضي)"
                            "webhook" -> "رابط Webhook (أو الافتراضي في الخزنة)"
                            "gmail_smtp" -> "بريد المستلم (أو الافتراضي)"
                            else -> "رقم/معرف المستلم"
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("طلب موافقة بشرية قبل التنفيذ", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = requiresApproval, onCheckedChange = { requiresApproval = it })
            }
            Button(
                onClick = { onCreate(name, triggerType, triggerValue, aiPrompt, targetType, targetConfig, requiresApproval) },
                enabled = name.isNotBlank() && aiPrompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("حفظ قاعدة الأتمتة", fontWeight = FontWeight.Bold)
            }
        }
    }
}
