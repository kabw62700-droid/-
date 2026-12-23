package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.UrlValidator
import com.example.data.model.GitHubRepoItem
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SaraCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanOnPrimary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.IndigoSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SaraViewModel

@Composable
fun GitHubHubScreen(viewModel: SaraViewModel) {
    val context = LocalContext.current
    val repoResults by viewModel.repoResults.collectAsStateWithLifecycle()
    val savedTools by viewModel.savedTools.collectAsStateWithLifecycle()
    val isLoading by viewModel.isGitHubLoading.collectAsStateWithLifecycle()
    val errorMsg by viewModel.gitHubError.collectAsStateWithLifecycle()
    val selectedRepo by viewModel.selectedRepo.collectAsStateWithLifecycle()
    val repoPath by viewModel.repoPath.collectAsStateWithLifecycle()
    val repoContents by viewModel.repoContents.collectAsStateWithLifecycle()
    val codeViewer by viewModel.codeViewerFile.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }

    BackHandler(enabled = selectedRepo != null || codeViewer != null) {
        viewModel.navigateBackInRepo()
    }

    fun openSafeUrl(url: String) {
        if (!UrlValidator.isSafeHttpUrl(url)) return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        // Search Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("ابحث في مستودعات GitHub الحقيقية...") },
                modifier = Modifier.weight(1f).testTag("github_search_input"),
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
            Button(
                onClick = { viewModel.searchGitHub(query) },
                enabled = query.isNotBlank() && !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary),
                modifier = Modifier.height(52.dp).testTag("github_search_button")
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "بحث")
            }
        }

        if (isLoading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = CyanPrimary)
                Spacer(Modifier.width(10.dp))
                Text("جارٍ الاتصال بـ GitHub REST API...", style = MaterialTheme.typography.bodySmall)
            }
        }

        if (errorMsg != null) {
            Text(errorMsg.orEmpty(), color = CrimsonError, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
        }

        // Code Viewer
        if (codeViewer != null) {
            val (fileName, content) = codeViewer!!
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { viewModel.navigateBackInRepo() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                }
                Text(fileName, style = MaterialTheme.typography.titleMedium, color = CyanPrimary)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianBg,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Text(
                        text = content,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
            }
            return@Column
        }

        // Repository Directory Browser
        val repo = selectedRepo
        if (repo != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = { viewModel.navigateBackInRepo() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                    }
                    Column {
                        Text(repo.fullName, style = MaterialTheme.typography.titleSmall, color = CyanPrimary)
                        Text(if (repoPath.isBlank()) "/" else "/$repoPath", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
                OutlinedButton(onClick = { openSafeUrl(repo.zipUrl) }) {
                    Icon(Icons.Rounded.Download, contentDescription = "تحميل ZIP", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ZIP")
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(repoContents, key = { it.path }) { item ->
                    SaraCard(
                        modifier = Modifier.clickable {
                            if (item.type == "dir") viewModel.openRepository(repo, item.path)
                            else viewModel.openCodeFile(item)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (item.type == "dir") Icons.Rounded.Folder else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = if (item.type == "dir") AmberWarning else CyanPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(item.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                text = if (item.type == "dir") "مجلد" else "${item.size} B",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
            return@Column
        }

        // Main Results + Saved Tools Library
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (repoResults.isNotEmpty()) {
                item {
                    Text("نتائج البحث من GitHub", style = MaterialTheme.typography.titleMedium, color = CyanPrimary)
                }
                items(repoResults, key = { it.fullName }) { r ->
                    GitHubRepoCard(
                        repo = r,
                        onBrowse = { viewModel.openRepository(r) },
                        onSave = { viewModel.saveGitHubTool(r) },
                        onDownloadZip = { openSafeUrl(r.zipUrl) }
                    )
                }
            } else if (!isLoading) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Code,
                        title = "مستكشف GitHub المباشر",
                        subtitle = "ابحث عن أي مشروع مفتوح المصدر لعرض ملفاته، قراءة الكود، تنزيل ZIP، أو حفظه كأداة قابلة لإعادة الاستخدام بأمان (دون تنفيذ أوامر عشوائية)."
                    )
                }
            }

            if (savedTools.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("مكتبة الأدوات المحفوظة (${savedTools.size})", style = MaterialTheme.typography.titleMedium, color = IndigoSecondary)
                }
                items(savedTools, key = { it.id }) { tool ->
                    SaraCard(backgroundColor = ObsidianSurfaceHigh) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tool.fullName, style = MaterialTheme.typography.titleSmall, color = CyanPrimary)
                                StatusBadge(tool.language, BadgeTone.INFO)
                            }
                            if (tool.description.isNotBlank()) {
                                Text(tool.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { openSafeUrl(tool.zipUrl) }) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تنزيل ZIP")
                                }
                                OutlinedButton(onClick = { openSafeUrl(tool.htmlUrl) }) {
                                    Text("فتح GitHub")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GitHubRepoCard(
    repo: GitHubRepoItem,
    onBrowse: () -> Unit,
    onSave: () -> Unit,
    onDownloadZip: () -> Unit
) {
    SaraCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(repo.fullName, style = MaterialTheme.typography.titleSmall, color = CyanPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Star, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${repo.stars}", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (repo.description.isNotBlank()) {
                Text(repo.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 3)
            }
            StatusBadge(repo.language, BadgeTone.INFO)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onBrowse,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("الملفات")
                }
                OutlinedButton(onClick = onSave) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "حفظ كأداة", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(onClick = onDownloadZip) {
                    Icon(Icons.Rounded.Download, contentDescription = "تحميل ZIP", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
