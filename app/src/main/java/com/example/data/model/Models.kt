package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val killSwitch: Boolean = false,
    val activeWorkspaceId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Workspace(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val accentHex: String = "#22D3EE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workspaceId: String = "",
    val role: String = "user",
    val content: String = "",
    val provider: String = "gemini-firebase",
    val modelName: String = "gemini-4-hydrogen",
    val mediaUrl: String? = null,
    val mediaType: String = "none",
    val status: String = "sent",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workspaceId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "fact",
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeedPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workspaceId: String = "",
    val authorName: String = "",
    val content: String = "",
    val mediaUrl: String? = null,
    val cardTitle: String? = null,
    val cardType: String = "none",
    val likesCount: Long = 0L,
    val likedByUser: Boolean = false,
    val commentsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val postId: String = "",
    val authorName: String = "",
    val content: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GitHubTool(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workspaceId: String = "",
    val fullName: String = "",
    val description: String = "",
    val htmlUrl: String = "",
    val zipUrl: String = "",
    val language: String = "",
    val stars: Long = 0L,
    val defaultBranch: String = "main",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AutomationRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workspaceId: String = "",
    val name: String = "",
    val triggerType: String = "manual",
    val triggerValue: String = "",
    val aiPromptTemplate: String = "",
    val targetType: String = "telegram",
    val targetConfig: String = "",
    val requiresApproval: Boolean = true,
    val enabled: Boolean = true,
    val lastRunStatus: String = "ready",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApprovalRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workspaceId: String = "",
    val automationId: String = "",
    val automationName: String = "",
    val targetType: String = "telegram",
    val targetSummary: String = "",
    val payloadPreview: String = "",
    val status: String = "pending",
    val resultMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workspaceId: String = "",
    val actionType: String = "",
    val actor: String = "",
    val target: String = "",
    val status: String = "success",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class AiProviderOption(
    val id: String,
    val labelAr: String,
    val defaultModel: String,
    val badgeAr: String
) {
    GEMINI_FIREBASE("gemini-firebase", "Gemini (مدمج)", "gemini-4-hydrogen", "مدمج عبر Firebase"),
    OPENAI("openai", "OpenAI", "gpt-4o-mini", "مفتاح في الخزنة"),
    DEEPSEEK("deepseek", "DeepSeek", "deepseek-chat", "مفتاح في الخزنة"),
    GROQ("groq", "Groq", "llama-3.3-70b-versatile", "مفتاح في الخزنة"),
    CUSTOM("custom", "خادم مخصص / IP", "custom-model", "رابط في الخزنة")
}

data class GitHubRepoItem(
    val fullName: String,
    val name: String,
    val owner: String,
    val description: String,
    val htmlUrl: String,
    val zipUrl: String,
    val language: String,
    val stars: Long,
    val defaultBranch: String
)

data class GitHubContentItem(
    val name: String,
    val path: String,
    val type: String,
    val size: Long,
    val downloadUrl: String?
)
