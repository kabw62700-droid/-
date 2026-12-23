package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.VaultKey
import com.example.core.VaultManager
import com.example.data.model.AiProviderOption
import com.example.data.model.ApprovalRequest
import com.example.data.model.AuditLog
import com.example.data.model.AutomationRule
import com.example.data.model.ChatMessage
import com.example.data.model.FeedPost
import com.example.data.model.GitHubContentItem
import com.example.data.model.GitHubRepoItem
import com.example.data.model.GitHubTool
import com.example.data.model.MemoryItem
import com.example.data.model.PostComment
import com.example.data.model.UserProfile
import com.example.data.model.Workspace
import com.example.data.network.AiRouteResult
import com.example.data.network.AiRouterService
import com.example.data.network.ConnectorDispatchResult
import com.example.data.network.ConnectorService
import com.example.data.network.GitHubService
import com.example.data.network.MediaGenResult
import com.example.data.repository.SaraRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface MediaPreviewState {
    data object Idle : MediaPreviewState
    data object Loading : MediaPreviewState
    data class ImageBitmap(val bitmap: Bitmap, val modelUsed: String) : MediaPreviewState
    data class MediaUrl(val url: String, val modelUsed: String) : MediaPreviewState
    data class NotConfigured(val messageAr: String) : MediaPreviewState
    data class Error(val messageAr: String) : MediaPreviewState
}

class SaraViewModel(
    private val userId: String,
    private val displayName: String,
    private val photoUrl: String?,
    private val repository: SaraRepository,
    val vaultManager: VaultManager,
    private val aiRouter: AiRouterService,
    private val gitHubService: GitHubService,
    private val connectorService: ConnectorService
) : ViewModel() {

    private fun <T> Flow<T>.safeStateIn(initial: T): StateFlow<T> =
        this.catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            _toastMessage.value = fsErr?.localizedMessage ?: error.localizedMessage
            emit(initial)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), initial)

    val profile: StateFlow<UserProfile?> = repository.observeProfile(userId).safeStateIn(null)
    val workspaces: StateFlow<List<Workspace>> = repository.observeWorkspaces(userId).safeStateIn(emptyList())
    val allMessages: StateFlow<List<ChatMessage>> = repository.observeMessages(userId).safeStateIn(emptyList())
    val allMemory: StateFlow<List<MemoryItem>> = repository.observeMemory(userId).safeStateIn(emptyList())
    val posts: StateFlow<List<FeedPost>> = repository.observePosts(userId).safeStateIn(emptyList())
    val comments: StateFlow<List<PostComment>> = repository.observeComments(userId).safeStateIn(emptyList())
    val savedTools: StateFlow<List<GitHubTool>> = repository.observeGitHubTools(userId).safeStateIn(emptyList())
    val automations: StateFlow<List<AutomationRule>> = repository.observeAutomations(userId).safeStateIn(emptyList())
    val approvals: StateFlow<List<ApprovalRequest>> = repository.observeApprovals(userId).safeStateIn(emptyList())
    val auditLogs: StateFlow<List<AuditLog>> = repository.observeAuditLogs(userId).safeStateIn(emptyList())
    val configuredVaultKeys: StateFlow<Set<VaultKey>> = vaultManager.configuredKeys

    private val _activeWorkspaceId = MutableStateFlow(SaraRepository.WS_PERSONAL_ID)
    val activeWorkspaceId: StateFlow<String> = _activeWorkspaceId.asStateFlow()

    private val _selectedProvider = MutableStateFlow(AiProviderOption.GEMINI_FIREBASE)
    val selectedProvider: StateFlow<AiProviderOption> = _selectedProvider.asStateFlow()

    private val _isChatSending = MutableStateFlow(false)
    val isChatSending: StateFlow<Boolean> = _isChatSending.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _providerNotice = MutableStateFlow<String?>(null)
    val providerNotice: StateFlow<String?> = _providerNotice.asStateFlow()

    private val _mediaState = MutableStateFlow<MediaPreviewState>(MediaPreviewState.Idle)
    val mediaState: StateFlow<MediaPreviewState> = _mediaState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // GitHub Explorer state
    private val _repoResults = MutableStateFlow<List<GitHubRepoItem>>(emptyList())
    val repoResults: StateFlow<List<GitHubRepoItem>> = _repoResults.asStateFlow()

    private val _isGitHubLoading = MutableStateFlow(false)
    val isGitHubLoading: StateFlow<Boolean> = _isGitHubLoading.asStateFlow()

    private val _gitHubError = MutableStateFlow<String?>(null)
    val gitHubError: StateFlow<String?> = _gitHubError.asStateFlow()

    private val _selectedRepo = MutableStateFlow<GitHubRepoItem?>(null)
    val selectedRepo: StateFlow<GitHubRepoItem?> = _selectedRepo.asStateFlow()

    private val _repoPath = MutableStateFlow("")
    val repoPath: StateFlow<String> = _repoPath.asStateFlow()

    private val _repoContents = MutableStateFlow<List<GitHubContentItem>>(emptyList())
    val repoContents: StateFlow<List<GitHubContentItem>> = _repoContents.asStateFlow()

    private val _codeViewerFile = MutableStateFlow<Pair<String, String>?>(null)
    val codeViewerFile: StateFlow<Pair<String, String>?> = _codeViewerFile.asStateFlow()

    private val _isAutomationRunning = MutableStateFlow(false)
    val isAutomationRunning: StateFlow<Boolean> = _isAutomationRunning.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserAndWorkspaces(displayName, photoUrl)
        }
    }

    fun clearToast() { _toastMessage.value = null }
    fun clearProviderNotice() { _providerNotice.value = null }
    fun resetMediaState() { _mediaState.value = MediaPreviewState.Idle }
    fun selectWorkspace(wsId: String) { _activeWorkspaceId.value = wsId }
    fun selectProvider(provider: AiProviderOption) {
        _selectedProvider.value = provider
        _providerNotice.value = null
    }

    private fun currentWorkspaceName(): String =
        workspaces.value.firstOrNull { it.id == _activeWorkspaceId.value }?.name ?: "شخصي"

    fun addWorkspace(name: String, description: String, accentHex: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val res = repository.addWorkspace(name, description, accentHex)
            _toastMessage.value = if (res.isSuccess) "تم إنشاء مساحة العمل: $name" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun toggleKillSwitch() {
        val next = !(profile.value?.killSwitch ?: false)
        viewModelScope.launch {
            val res = repository.setKillSwitch(next)
            _toastMessage.value = if (res.isSuccess) {
                if (next) "تم تفعيل الإيقاف الفوري لجميع الأتمتة" else "تم إعادة تفعيل الأتمتة"
            } else res.exceptionOrNull()?.localizedMessage
        }
    }

    // --- Chat & Media ---

    fun sendChatMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _isChatSending.value) return
        val wsId = _activeWorkspaceId.value
        val wsName = currentWorkspaceName()
        val provider = _selectedProvider.value
        val history = allMessages.value.filter { it.workspaceId == wsId }
        val wsMemory = allMemory.value.filter { it.workspaceId == wsId }

        viewModelScope.launch {
            _isChatSending.value = true
            _providerNotice.value = null
            _streamingReply.value = ""

            repository.addMessage(
                workspaceId = wsId,
                role = "user",
                content = prompt,
                provider = provider.id,
                modelName = provider.defaultModel
            )

            when (val result = aiRouter.streamChat(
                provider = provider,
                workspaceName = wsName,
                memoryItems = wsMemory,
                history = history,
                userPrompt = prompt,
                onChunk = { accumulated -> _streamingReply.value = accumulated }
            )) {
                is AiRouteResult.Success -> {
                    _streamingReply.value = null
                    repository.addMessage(
                        workspaceId = wsId,
                        role = "assistant",
                        content = result.text,
                        provider = provider.id,
                        modelName = result.modelUsed
                    )
                    repository.logAudit(wsId, "AI_CHAT", provider.labelAr, result.modelUsed, "success", "استجابة ناجحة (${result.text.length} حرف)")
                }
                is AiRouteResult.NotConfigured -> {
                    _streamingReply.value = null
                    _providerNotice.value = result.reasonAr
                    repository.addMessage(
                        workspaceId = wsId,
                        role = "system",
                        content = "⚠ غير مُعدّ: ${result.reasonAr}",
                        provider = provider.id,
                        modelName = provider.defaultModel,
                        status = "error"
                    )
                    repository.logAudit(wsId, "AI_NOT_CONFIGURED", provider.labelAr, provider.id, "warning", result.reasonAr)
                }
                is AiRouteResult.Error -> {
                    _streamingReply.value = null
                    _providerNotice.value = result.messageAr
                    repository.addMessage(
                        workspaceId = wsId,
                        role = "system",
                        content = "خطأ من المزود (${provider.labelAr}): ${result.messageAr}",
                        provider = provider.id,
                        modelName = provider.defaultModel,
                        status = "error"
                    )
                    repository.logAudit(wsId, "AI_ERROR", provider.labelAr, provider.id, "error", result.messageAr)
                }
            }
            _isChatSending.value = false
        }
    }

    fun generateImage(prompt: String, useCustomEndpoint: Boolean) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _mediaState.value = MediaPreviewState.Loading
            when (val res = aiRouter.generateImage(prompt.trim(), useCustomEndpoint)) {
                is MediaGenResult.ImageBitmapSuccess -> {
                    _mediaState.value = MediaPreviewState.ImageBitmap(res.bitmap, res.modelUsed)
                    repository.logAudit(_activeWorkspaceId.value, "AI_IMAGE_GEN", displayName, res.modelUsed, "success", "توليد صورة بنجاح")
                }
                is MediaGenResult.MediaUrlSuccess -> {
                    _mediaState.value = MediaPreviewState.MediaUrl(res.url, res.modelUsed)
                    repository.logAudit(_activeWorkspaceId.value, "AI_IMAGE_GEN", displayName, res.modelUsed, "success", "رابط صورة من نقطة نهاية مخصصة")
                }
                is MediaGenResult.NotConfigured -> {
                    _mediaState.value = MediaPreviewState.NotConfigured(res.reasonAr)
                }
                is MediaGenResult.Error -> {
                    _mediaState.value = MediaPreviewState.Error(res.messageAr)
                }
            }
        }
    }

    fun generateVideo(prompt: String) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _mediaState.value = MediaPreviewState.Loading
            when (val res = aiRouter.generateVideo(prompt.trim())) {
                is MediaGenResult.MediaUrlSuccess -> {
                    _mediaState.value = MediaPreviewState.MediaUrl(res.url, res.modelUsed)
                    repository.logAudit(_activeWorkspaceId.value, "AI_VIDEO_GEN", displayName, res.modelUsed, "success", "رابط فيديو من نقطة نهاية مخصصة")
                }
                is MediaGenResult.NotConfigured -> _mediaState.value = MediaPreviewState.NotConfigured(res.reasonAr)
                is MediaGenResult.Error -> _mediaState.value = MediaPreviewState.Error(res.messageAr)
                is MediaGenResult.ImageBitmapSuccess -> _mediaState.value = MediaPreviewState.Error("استجابة غير متوقعة")
            }
        }
    }

    // --- Memory ---

    fun addMemory(title: String, content: String, category: String) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            val res = repository.addMemory(_activeWorkspaceId.value, title, content, category)
            if (res.isSuccess) {
                repository.logAudit(_activeWorkspaceId.value, "MEMORY_ADD", displayName, title, "success", "إضافة عنصر ذاكرة جديد")
                _toastMessage.value = "تم حفظ عنصر الذاكرة"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun toggleMemory(item: MemoryItem) {
        viewModelScope.launch {
            repository.toggleMemory(item.id, !item.enabled)
        }
    }

    fun deleteMemory(item: MemoryItem) {
        viewModelScope.launch {
            repository.deleteMemory(item.id)
            repository.logAudit(_activeWorkspaceId.value, "MEMORY_DELETE", displayName, item.title, "warning", "حذف عنصر ذاكرة")
        }
    }

    // --- Social Feed ---

    fun createPost(content: String, mediaUrl: String?, cardTitle: String?, cardType: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            val res = repository.addPost(_activeWorkspaceId.value, displayName, content, mediaUrl, cardTitle, cardType)
            _toastMessage.value = if (res.isSuccess) "تم نشر المنشور" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun toggleLike(post: FeedPost) {
        viewModelScope.launch { repository.toggleLike(post) }
    }

    fun addComment(post: FeedPost, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            val res = repository.addComment(post, displayName, content)
            if (res.isFailure) _toastMessage.value = res.exceptionOrNull()?.localizedMessage
        }
    }

    // --- GitHub Explorer ---

    fun searchGitHub(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _isGitHubLoading.value = true
            _gitHubError.value = null
            _selectedRepo.value = null
            _codeViewerFile.value = null
            val res = gitHubService.searchRepositories(query)
            res.onSuccess { _repoResults.value = it }
                .onFailure { _gitHubError.value = it.localizedMessage ?: "تعذّر البحث في GitHub" }
            _isGitHubLoading.value = false
        }
    }

    fun openRepository(repo: GitHubRepoItem, path: String = "") {
        viewModelScope.launch {
            _isGitHubLoading.value = true
            _gitHubError.value = null
            _selectedRepo.value = repo
            _repoPath.value = path
            _codeViewerFile.value = null
            val res = gitHubService.listContents(repo.fullName, path)
            res.onSuccess { _repoContents.value = it }
                .onFailure { _gitHubError.value = it.localizedMessage ?: "تعذّر عرض محتويات المستودع" }
            _isGitHubLoading.value = false
        }
    }

    fun navigateBackInRepo() {
        val repo = _selectedRepo.value ?: return
        if (_codeViewerFile.value != null) {
            _codeViewerFile.value = null
            return
        }
        val current = _repoPath.value
        if (current.isBlank()) {
            _selectedRepo.value = null
            _repoContents.value = emptyList()
        } else {
            val parent = current.substringBeforeLast('/', "")
            openRepository(repo, parent)
        }
    }

    fun openCodeFile(item: GitHubContentItem) {
        val url = item.downloadUrl ?: return
        viewModelScope.launch {
            _isGitHubLoading.value = true
            val res = gitHubService.fetchRawFile(url)
            res.onSuccess { _codeViewerFile.value = item.name to it }
                .onFailure { _gitHubError.value = it.localizedMessage ?: "تعذّر قراءة الملف" }
            _isGitHubLoading.value = false
        }
    }

    fun saveGitHubTool(repo: GitHubRepoItem) {
        viewModelScope.launch {
            val res = repository.saveGitHubTool(
                workspaceId = _activeWorkspaceId.value,
                fullName = repo.fullName,
                description = repo.description,
                htmlUrl = repo.htmlUrl,
                zipUrl = repo.zipUrl,
                language = repo.language,
                stars = repo.stars,
                defaultBranch = repo.defaultBranch
            )
            if (res.isSuccess) {
                repository.logAudit(_activeWorkspaceId.value, "GITHUB_TOOL_SAVE", displayName, repo.fullName, "success", "حفظ تعريف أداة GitHub بدون تنفيذ غير آمن")
                _toastMessage.value = "تم حفظ ${repo.fullName} في مكتبة الأدوات"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    // --- Automations & Human-in-the-Loop Approvals ---

    fun addAutomation(
        name: String,
        triggerType: String,
        triggerValue: String,
        aiPromptTemplate: String,
        targetType: String,
        targetConfig: String,
        requiresApproval: Boolean
    ) {
        if (name.isBlank() || aiPromptTemplate.isBlank()) return
        viewModelScope.launch {
            val res = repository.addAutomation(
                workspaceId = _activeWorkspaceId.value,
                name = name,
                triggerType = triggerType,
                triggerValue = triggerValue,
                aiPromptTemplate = aiPromptTemplate,
                targetType = targetType,
                targetConfig = targetConfig,
                requiresApproval = requiresApproval
            )
            if (res.isSuccess) {
                repository.logAudit(_activeWorkspaceId.value, "AUTOMATION_CREATE", displayName, name, "success", "إنشاء قاعدة أتمتة نحو $targetType")
                _toastMessage.value = "تم إنشاء قاعدة الأتمتة"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun toggleAutomation(rule: AutomationRule) {
        viewModelScope.launch {
            repository.updateAutomationStatus(rule.id, enabled = !rule.enabled)
        }
    }

    fun runAutomation(rule: AutomationRule) {
        if (profile.value?.killSwitch == true) {
            _toastMessage.value = "مفتاح الإيقاف الفوري مفعّل — أطفئه لتشغيل الأتمتة"
            viewModelScope.launch {
                repository.logAudit(rule.workspaceId, "AUTOMATION_BLOCKED", displayName, rule.name, "blocked", "تم الحظر بسبب تفعيل Kill Switch")
            }
            return
        }
        if (!rule.enabled) {
            _toastMessage.value = "هذه القاعدة معطّلة حالياً"
            return
        }
        viewModelScope.launch {
            _isAutomationRunning.value = true
            val wsMemory = allMemory.value.filter { it.workspaceId == rule.workspaceId }
            when (val draft = aiRouter.generateAutomationDraft(currentWorkspaceName(), wsMemory, rule.aiPromptTemplate, rule.triggerValue)) {
                is AiRouteResult.Success -> {
                    if (rule.requiresApproval) {
                        repository.createApprovalRequest(
                            workspaceId = rule.workspaceId,
                            automationId = rule.id,
                            automationName = rule.name,
                            targetType = rule.targetType,
                            targetSummary = rule.targetConfig.ifBlank { rule.targetType },
                            payloadPreview = draft.text
                        )
                        repository.updateAutomationStatus(rule.id, lastRunStatus = "بانتظار الموافقة البشرية")
                        repository.logAudit(rule.workspaceId, "APPROVAL_QUEUED", displayName, rule.name, "warning", "تم وضع الإجراء في طابور الموافقات")
                        _toastMessage.value = "تم تجهيز المخرجات ووضعها في طابور الموافقات"
                    } else {
                        executeDispatch(rule.workspaceId, rule.id, rule.name, rule.targetType, rule.targetConfig, draft.text, approvalId = null)
                    }
                }
                is AiRouteResult.NotConfigured -> {
                    repository.updateAutomationStatus(rule.id, lastRunStatus = "غير مُعدّ")
                    _toastMessage.value = draft.reasonAr
                }
                is AiRouteResult.Error -> {
                    repository.updateAutomationStatus(rule.id, lastRunStatus = "فشل خطوة AI")
                    repository.logAudit(rule.workspaceId, "AUTOMATION_ERROR", displayName, rule.name, "error", draft.messageAr)
                    _toastMessage.value = draft.messageAr
                }
            }
            _isAutomationRunning.value = false
        }
    }

    fun approveAndExecute(req: ApprovalRequest) {
        if (profile.value?.killSwitch == true) {
            _toastMessage.value = "مفتاح الإيقاف الفوري مفعّل — لا يمكن تنفيذ إجراءات خارجية"
            return
        }
        viewModelScope.launch {
            _isAutomationRunning.value = true
            executeDispatch(req.workspaceId, req.automationId, req.automationName, req.targetType, req.targetSummary, req.payloadPreview, approvalId = req.id)
            _isAutomationRunning.value = false
        }
    }

    fun rejectApproval(req: ApprovalRequest) {
        viewModelScope.launch {
            repository.updateApprovalStatus(req.id, "rejected", "مرفوض من المستخدم")
            repository.updateAutomationStatus(req.automationId, lastRunStatus = "مرفوض")
            repository.logAudit(req.workspaceId, "APPROVAL_REJECTED", displayName, req.automationName, "blocked", "تم رفض الإجراء قبل الإرسال")
            _toastMessage.value = "تم رفض الإجراء ولن يُنفَّذ"
        }
    }

    private suspend fun executeDispatch(
        workspaceId: String,
        automationId: String,
        automationName: String,
        targetType: String,
        targetConfig: String,
        payload: String,
        approvalId: String?
    ) {
        when (val dispatch = connectorService.dispatchAction(targetType, targetConfig, payload)) {
            is ConnectorDispatchResult.Sent -> {
                if (approvalId != null) repository.updateApprovalStatus(approvalId, "executed", dispatch.summaryAr)
                repository.updateAutomationStatus(automationId, lastRunStatus = "تم الإرسال بنجاح")
                repository.logAudit(workspaceId, "CONNECTOR_SENT", displayName, targetType, "success", dispatch.summaryAr)
                _toastMessage.value = dispatch.summaryAr
            }
            is ConnectorDispatchResult.NotConfigured -> {
                if (approvalId != null) repository.updateApprovalStatus(approvalId, "failed", dispatch.reasonAr)
                repository.updateAutomationStatus(automationId, lastRunStatus = "غير مُعدّ في الخزنة")
                repository.logAudit(workspaceId, "CONNECTOR_NOT_CONFIGURED", displayName, targetType, "warning", dispatch.reasonAr)
                _toastMessage.value = dispatch.reasonAr
            }
            is ConnectorDispatchResult.Failed -> {
                if (approvalId != null) repository.updateApprovalStatus(approvalId, "failed", dispatch.reasonAr)
                repository.updateAutomationStatus(automationId, lastRunStatus = "فشل الإرسال")
                repository.logAudit(workspaceId, "CONNECTOR_ERROR", displayName, targetType, "error", dispatch.reasonAr)
                _toastMessage.value = dispatch.reasonAr
            }
        }
    }

    fun testTelegramConnection() {
        viewModelScope.launch {
            val res = connectorService.testTelegramGetUpdates()
            when (res) {
                is ConnectorDispatchResult.Sent -> {
                    repository.logAudit(_activeWorkspaceId.value, "TELEGRAM_TEST", displayName, "telegram", "success", res.summaryAr)
                    _toastMessage.value = res.summaryAr
                }
                is ConnectorDispatchResult.NotConfigured -> _toastMessage.value = res.reasonAr
                is ConnectorDispatchResult.Failed -> _toastMessage.value = res.reasonAr
            }
        }
    }

    // --- Vault & Backup ---

    fun saveVaultSecret(key: VaultKey, rawValue: String) {
        val res = vaultManager.setValue(key, rawValue)
        viewModelScope.launch {
            if (res.isSuccess) {
                repository.logAudit(_activeWorkspaceId.value, "VAULT_UPDATE", displayName, key.storageKey, "success", "تحديث بيانات الخزنة المشفرة محلياً")
                _toastMessage.value = "تم حفظ ${key.labelAr} مشفراً (AES-256-GCM)"
            } else {
                _toastMessage.value = "تعذّر التشفير: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun buildBackupJson(): String = repository.buildNonSecretBackupJson(
        workspaces = workspaces.value,
        memoryItems = allMemory.value,
        posts = posts.value,
        githubTools = savedTools.value,
        automations = automations.value,
        auditLogs = auditLogs.value
    )

    companion object {
        fun provideFactory(
            context: Context,
            userId: String,
            displayName: String,
            photoUrl: String?
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                val vault = VaultManager(appCtx)
                SaraViewModel(
                    userId = userId,
                    displayName = displayName,
                    photoUrl = photoUrl,
                    repository = SaraRepository(appCtx),
                    vaultManager = vault,
                    aiRouter = AiRouterService(vault),
                    gitHubService = GitHubService(vault),
                    connectorService = ConnectorService(vault)
                )
            }
        }
    }
}
