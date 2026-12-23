package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.ApprovalRequest
import com.example.data.model.AuditLog
import com.example.data.model.AutomationRule
import com.example.data.model.ChatMessage
import com.example.data.model.FeedPost
import com.example.data.model.GitHubTool
import com.example.data.model.MemoryItem
import com.example.data.model.PostComment
import com.example.data.model.UserProfile
import com.example.data.model.Workspace
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class SaraRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google للوصول إلى قاعدة البيانات.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> Flow<T>.guardFirestore(
        uid: String,
        operation: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val logErr = fsErr ?: (error as? Exception)
        if (logErr != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(logErr, operation, path)
        }
        throw error
    }

    // --- Real-time Observers ---

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.GET, path)
        )
    }

    fun observeWorkspaces(uid: String): Flow<List<Workspace>> = flow {
        val path = "users/$uid/workspaces"
        emitAll(
            userDoc(uid).collection("workspaces")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(Workspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.LIST, path)
        )
    }

    fun observeMessages(uid: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$uid/messages"
        emitAll(
            userDoc(uid).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.LIST, path)
        )
    }

    fun observeMemory(uid: String): Flow<List<MemoryItem>> = flow {
        val path = "users/$uid/memory_items"
        emitAll(
            userDoc(uid).collection("memory_items")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.LIST, path)
        )
    }

    fun observePosts(uid: String): Flow<List<FeedPost>> = flow {
        val path = "users/$uid/posts"
        emitAll(
            userDoc(uid).collection("posts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(FeedPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.LIST, path)
        )
    }

    fun observeComments(uid: String): Flow<List<PostComment>> = flow {
        val path = "users/$uid/comments"
        emitAll(
            userDoc(uid).collection("comments")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(PostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.LIST, path)
        )
    }

    fun observeGitHubTools(uid: String): Flow<List<GitHubTool>> = flow {
        val path = "users/$uid/github_tools"
        emitAll(
            userDoc(uid).collection("github_tools")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(GitHubTool::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.LIST, path)
        )
    }

    fun observeAutomations(uid: String): Flow<List<AutomationRule>> = flow {
        val path = "users/$uid/automations"
        emitAll(
            userDoc(uid).collection("automations")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(AutomationRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.LIST, path)
        )
    }

    fun observeApprovals(uid: String): Flow<List<ApprovalRequest>> = flow {
        val path = "users/$uid/approvals"
        emitAll(
            userDoc(uid).collection("approvals")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(ApprovalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.LIST, path)
        )
    }

    fun observeAuditLogs(uid: String): Flow<List<AuditLog>> = flow {
        val path = "users/$uid/audit_logs"
        emitAll(
            userDoc(uid).collection("audit_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestore(uid, OperationType.LIST, path)
        )
    }

    // --- Bootstrap Default Profile & Workspaces (شخصي, عمل, برمجة) ---

    suspend fun ensureUserAndWorkspaces(displayName: String, photoUrl: String?): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val profilePath = "users/$uid"
        return try {
            val profileSnap = userDoc(uid).get().await()
            if (!profileSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.ifBlank { "مستخدم SARA" }.take(120),
                    "photoUrl" to photoUrl?.take(1000),
                    "killSwitch" to false,
                    "activeWorkspaceId" to WS_PERSONAL_ID,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userDoc(uid).set(payload).await()
            }

            val defaults = listOf(
                Triple(WS_PERSONAL_ID, "شخصي", "المساعد الشخصي والمهام اليومية|#22D3EE"),
                Triple(WS_WORK_ID, "عمل", "الإنتاجية والأتمتة وتقارير القنوات|#818CF8"),
                Triple(WS_CODE_ID, "برمجة", "الهندسة البرمجية وأدوات GitHub|#10B981")
            )
            defaults.forEach { (wsId, name, descAndHex) ->
                val parts = descAndHex.split("|")
                val wsRef = userDoc(uid).collection("workspaces").document(wsId)
                if (!wsRef.get().await().exists()) {
                    wsRef.set(
                        mapOf(
                            "userId" to uid,
                            "name" to name,
                            "description" to parts[0],
                            "accentHex" to parts[1],
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profilePath)
            Result.failure(e)
        }
    }

    suspend fun setKillSwitch(enabled: Boolean): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            userDoc(uid).update(
                mapOf("killSwitch" to enabled, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            logAudit(
                workspaceId = "global",
                actionType = if (enabled) "KILL_SWITCH_ON" else "KILL_SWITCH_OFF",
                actor = auth.currentUser?.displayName ?: "User",
                target = "automations",
                status = if (enabled) "warning" else "success",
                details = if (enabled) "تم تفعيل مفتاح الإيقاف الفوري لجميع الأتمتة" else "تم إعادة تشغيل نظام الأتمتة"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addWorkspace(name: String, description: String, accentHex: String): Result<Unit> {
        var path = "users/unknown/workspaces"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("workspaces").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "name" to name.trim().take(60),
                    "description" to description.trim().take(240),
                    "accentHex" to accentHex.take(16),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Chat Messages ---

    suspend fun addMessage(
        workspaceId: String,
        role: String,
        content: String,
        provider: String,
        modelName: String,
        mediaUrl: String? = null,
        mediaType: String = "none",
        status: String = "sent"
    ): Result<Unit> {
        var path = "users/unknown/messages"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("messages").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "workspaceId" to workspaceId,
                "role" to role,
                "content" to content.take(32_000).ifBlank { "(رسالة)" },
                "provider" to provider.take(80),
                "modelName" to modelName.take(120),
                "mediaUrl" to mediaUrl?.take(2000),
                "mediaType" to mediaType,
                "status" to status,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Memory CRUD ---

    suspend fun addMemory(workspaceId: String, title: String, content: String, category: String): Result<Unit> {
        var path = "users/unknown/memory_items"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("memory_items").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "workspaceId" to workspaceId,
                    "title" to title.trim().take(120),
                    "content" to content.trim().take(4000),
                    "category" to category,
                    "enabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMemory(memoryId: String, enabled: Boolean): Result<Unit> {
        var path = "users/unknown/memory_items/$memoryId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("memory_items").document(memoryId)
            path = ref.path
            ref.update(mapOf("enabled" to enabled, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        var path = "users/unknown/memory_items/$memoryId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("memory_items").document(memoryId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Social Feed ---

    suspend fun addPost(
        workspaceId: String,
        authorName: String,
        content: String,
        mediaUrl: String?,
        cardTitle: String?,
        cardType: String
    ): Result<Unit> {
        var path = "users/unknown/posts"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("posts").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "workspaceId" to workspaceId,
                "authorName" to authorName.ifBlank { "مستخدم SARA" }.take(120),
                "content" to content.trim().take(8000),
                "mediaUrl" to mediaUrl?.trim()?.takeIf { it.isNotBlank() }?.take(2000),
                "cardTitle" to cardTitle?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                "cardType" to cardType,
                "likesCount" to 0L,
                "likedByUser" to false,
                "commentsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleLike(post: FeedPost): Result<Unit> {
        var path = "users/unknown/posts/${post.id}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("posts").document(post.id)
            path = ref.path
            val nowLiked = !post.likedByUser
            val nextCount = (post.likesCount + if (nowLiked) 1L else -1L).coerceAtLeast(0L)
            ref.update(
                mapOf(
                    "likedByUser" to nowLiked,
                    "likesCount" to nextCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addComment(post: FeedPost, authorName: String, content: String): Result<Unit> {
        var path = "users/unknown/comments"
        return try {
            val uid = requireUserId()
            val commentRef = userDoc(uid).collection("comments").document()
            path = commentRef.path
            commentRef.set(
                mapOf(
                    "userId" to uid,
                    "postId" to post.id,
                    "authorName" to authorName.ifBlank { "مستخدم SARA" }.take(120),
                    "content" to content.trim().take(2000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            userDoc(uid).collection("posts").document(post.id).update(
                mapOf(
                    "commentsCount" to (post.commentsCount + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- GitHub Tools ---

    suspend fun saveGitHubTool(
        workspaceId: String,
        fullName: String,
        description: String,
        htmlUrl: String,
        zipUrl: String,
        language: String,
        stars: Long,
        defaultBranch: String
    ): Result<Unit> {
        var path = "users/unknown/github_tools"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("github_tools").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "workspaceId" to workspaceId,
                    "fullName" to fullName.take(200),
                    "description" to description.take(1000),
                    "htmlUrl" to htmlUrl.take(500),
                    "zipUrl" to zipUrl.take(500),
                    "language" to language.take(80),
                    "stars" to stars.coerceAtLeast(0L),
                    "defaultBranch" to defaultBranch.take(120),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Automations & Approvals ---

    suspend fun addAutomation(
        workspaceId: String,
        name: String,
        triggerType: String,
        triggerValue: String,
        aiPromptTemplate: String,
        targetType: String,
        targetConfig: String,
        requiresApproval: Boolean
    ): Result<Unit> {
        var path = "users/unknown/automations"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("automations").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "workspaceId" to workspaceId,
                    "name" to name.trim().take(120),
                    "triggerType" to triggerType,
                    "triggerValue" to triggerValue.trim().take(300),
                    "aiPromptTemplate" to aiPromptTemplate.trim().take(4000),
                    "targetType" to targetType,
                    "targetConfig" to targetConfig.trim().take(500),
                    "requiresApproval" to requiresApproval,
                    "enabled" to true,
                    "lastRunStatus" to "جاهز للتشغيل",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAutomationStatus(automationId: String, enabled: Boolean? = null, lastRunStatus: String? = null): Result<Unit> {
        var path = "users/unknown/automations/$automationId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("automations").document(automationId)
            path = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (enabled != null) updates["enabled"] = enabled
            if (lastRunStatus != null) updates["lastRunStatus"] = lastRunStatus.take(200)
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createApprovalRequest(
        workspaceId: String,
        automationId: String,
        automationName: String,
        targetType: String,
        targetSummary: String,
        payloadPreview: String
    ): Result<Unit> {
        var path = "users/unknown/approvals"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("approvals").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "workspaceId" to workspaceId,
                    "automationId" to automationId,
                    "automationName" to automationName.take(120),
                    "targetType" to targetType,
                    "targetSummary" to targetSummary.take(300),
                    "payloadPreview" to payloadPreview.take(4000),
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateApprovalStatus(
        approvalId: String,
        status: String,
        resultMessage: String
    ): Result<Unit> {
        var path = "users/unknown/approvals/$approvalId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("approvals").document(approvalId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to status,
                    "resultMessage" to resultMessage.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun logAudit(
        workspaceId: String,
        actionType: String,
        actor: String,
        target: String,
        status: String,
        details: String
    ): Result<Unit> {
        var path = "users/unknown/audit_logs"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("audit_logs").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "workspaceId" to workspaceId.ifBlank { "global" },
                    "actionType" to actionType.take(80),
                    "actor" to actor.ifBlank { "SARA AI MAX" }.take(120),
                    "target" to target.take(300),
                    "status" to status,
                    "details" to details.take(2000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun buildNonSecretBackupJson(
        workspaces: List<Workspace>,
        memoryItems: List<MemoryItem>,
        posts: List<FeedPost>,
        githubTools: List<GitHubTool>,
        automations: List<AutomationRule>,
        auditLogs: List<AuditLog>
    ): String {
        val root = JSONObject()
        root.put("app", "SARA AI MAX")
        root.put("exportedAtMs", System.currentTimeMillis())
        root.put("note", "نسخة احتياطية آمنة بدون أي مفاتيح أو كلمات مرور من الخزنة المشفرة.")

        root.put("workspaces", JSONArray().apply {
            workspaces.forEach { w ->
                put(JSONObject().put("id", w.id).put("name", w.name).put("description", w.description))
            }
        })
        root.put("memory_items", JSONArray().apply {
            memoryItems.forEach { m ->
                put(JSONObject().put("workspaceId", m.workspaceId).put("title", m.title).put("content", m.content).put("category", m.category).put("enabled", m.enabled))
            }
        })
        root.put("posts", JSONArray().apply {
            posts.forEach { p ->
                put(JSONObject().put("workspaceId", p.workspaceId).put("content", p.content).put("cardTitle", p.cardTitle ?: "").put("likesCount", p.likesCount))
            }
        })
        root.put("github_tools", JSONArray().apply {
            githubTools.forEach { t ->
                put(JSONObject().put("fullName", t.fullName).put("htmlUrl", t.htmlUrl).put("zipUrl", t.zipUrl).put("language", t.language))
            }
        })
        root.put("automations", JSONArray().apply {
            automations.forEach { a ->
                put(JSONObject().put("name", a.name).put("triggerType", a.triggerType).put("targetType", a.targetType).put("requiresApproval", a.requiresApproval).put("enabled", a.enabled))
            }
        })
        root.put("audit_logs_count", auditLogs.size)
        return root.toString(2)
    }

    companion object {
        const val WS_PERSONAL_ID = "ws_personal"
        const val WS_WORK_ID = "ws_work"
        const val WS_CODE_ID = "ws_code"
    }
}
