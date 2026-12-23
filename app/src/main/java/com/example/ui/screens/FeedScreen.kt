package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.UrlValidator
import com.example.data.model.FeedPost
import com.example.data.model.PostComment
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SaraCard
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanOnPrimary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoSecondary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SaraViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(viewModel: SaraViewModel) {
    val posts by viewModel.posts.collectAsStateWithLifecycle()
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val savedTools by viewModel.savedTools.collectAsStateWithLifecycle()
    val automations by viewModel.automations.collectAsStateWithLifecycle()

    var postText by remember { mutableStateOf("") }
    var mediaUrl by remember { mutableStateOf("") }
    var cardType by remember { mutableStateOf("none") }
    var cardTitle by remember { mutableStateOf("") }
    var activeCommentPost by remember { mutableStateOf<FeedPost?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Composer card (Facebook-style)
        item(key = "composer") {
            SaraCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("مشاركة فكرة أو أداة أو أتمتة", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = postText,
                        onValueChange = { postText = it },
                        placeholder = { Text("بمَ تفكر داخل مساحة عملك؟") },
                        modifier = Modifier.fillMaxWidth().testTag("feed_post_input"),
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = mediaUrl,
                        onValueChange = { mediaUrl = it },
                        placeholder = { Text("رابط صورة اختياري (https://...)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = cardType == "none",
                            onClick = { cardType = "none"; cardTitle = "" },
                            label = { Text("نص فقط") }
                        )
                        FilterChip(
                            selected = cardType == "github_tool",
                            onClick = {
                                cardType = "github_tool"
                                cardTitle = savedTools.firstOrNull()?.fullName ?: ""
                            },
                            label = { Text("أداة GitHub") }
                        )
                        FilterChip(
                            selected = cardType == "automation",
                            onClick = {
                                cardType = "automation"
                                cardTitle = automations.firstOrNull()?.name ?: ""
                            },
                            label = { Text("أتمتة") }
                        )
                    }
                    if (cardType != "none") {
                        OutlinedTextField(
                            value = cardTitle,
                            onValueChange = { cardTitle = it },
                            label = { Text(if (cardType == "github_tool") "اسم المستودع أو الأداة" else "اسم قاعدة الأتمتة") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    Button(
                        onClick = {
                            val safeUrl = mediaUrl.trim().takeIf { UrlValidator.isSafeHttpUrl(it) }
                            viewModel.createPost(postText, safeUrl, cardTitle.ifBlank { null }, cardType)
                            postText = ""
                            mediaUrl = ""
                            cardType = "none"
                            cardTitle = ""
                        },
                        enabled = postText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary),
                        modifier = Modifier.align(Alignment.End).testTag("feed_publish_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("نشر", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (posts.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.DynamicFeed,
                    title = "التغذية الاجتماعية فارغة",
                    subtitle = "انشر ملاحظاتك وشارك بطاقات أدوات GitHub أو الأتمتة وتفاعل بالإعجابات والتعليقات."
                )
            }
        } else {
            items(posts, key = { it.id }) { post ->
                PostCard(
                    post = post,
                    onLike = { viewModel.toggleLike(post) },
                    onOpenComments = { activeCommentPost = post }
                )
            }
        }
    }

    val targetPost = activeCommentPost
    if (targetPost != null) {
        val postComments = comments.filter { it.postId == targetPost.id }
        CommentsSheet(
            comments = postComments,
            onSend = { text -> viewModel.addComment(targetPost, text) },
            onDismiss = { activeCommentPost = null }
        )
    }
}

@Composable
private fun PostCard(
    post: FeedPost,
    onLike: () -> Unit,
    onOpenComments: () -> Unit
) {
    SaraCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(CyanContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(post.authorName, style = MaterialTheme.typography.titleSmall)
                    Text("منشور محفوظ في Firestore", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }

            Text(post.content, style = MaterialTheme.typography.bodyLarge)

            if (!post.mediaUrl.isNullOrBlank() && UrlValidator.isSafeHttpUrl(post.mediaUrl)) {
                AsyncImage(
                    model = post.mediaUrl,
                    contentDescription = "صورة المنشور",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Crop
                )
            }

            if (post.cardType != "none" && !post.cardTitle.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IndigoContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth().border(1.dp, IndigoSecondary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (post.cardType == "github_tool") Icons.Rounded.Code else Icons.Rounded.SmartToy,
                            contentDescription = null,
                            tint = IndigoSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (post.cardType == "github_tool") "بطاقة أداة GitHub" else "بطاقة أتمتة",
                                style = MaterialTheme.typography.labelSmall,
                                color = IndigoSecondary
                            )
                            Text(post.cardTitle, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }

            HorizontalDivider(color = ObsidianBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = onLike, modifier = Modifier.testTag("like_button_${post.id}")) {
                    Icon(
                        imageVector = if (post.likedByUser) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "إعجاب",
                        tint = if (post.likedByUser) CrimsonError else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("${post.likesCount}", color = if (post.likedByUser) CrimsonError else TextSecondary)
                }
                TextButton(onClick = onOpenComments, modifier = Modifier.testTag("comment_button_${post.id}")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Comment,
                        contentDescription = "تعليقات",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("تعليق (${post.commentsCount})", color = TextSecondary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsSheet(
    comments: List<PostComment>,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ObsidianSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("التعليقات (${comments.size})", style = MaterialTheme.typography.titleLarge)
            if (comments.isEmpty()) {
                Text("لا توجد تعليقات بعد.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            } else {
                LazyColumn(
                    modifier = Modifier.height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(comments, key = { it.id }) { c ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianSurfaceHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(c.authorName, style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
                                Text(c.content, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("اكتب تعليقاً...") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                IconButton(
                    onClick = {
                        onSend(draft)
                        draft = ""
                    },
                    enabled = draft.isNotBlank()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "إرسال التعليق", tint = CyanPrimary)
                }
            }
        }
    }
}
