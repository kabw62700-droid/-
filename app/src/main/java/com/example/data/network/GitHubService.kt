package com.example.data.network

import com.example.core.VaultKey
import com.example.core.VaultManager
import com.example.data.model.GitHubContentItem
import com.example.data.model.GitHubRepoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class GitHubService(private val vaultManager: VaultManager) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun buildRequest(url: String): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "SARA-AI-MAX-Android")
        val pat = vaultManager.getValue(VaultKey.GITHUB_PAT)
        if (!pat.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $pat")
        }
        return builder.build()
    }

    suspend fun searchRepositories(query: String): Result<List<GitHubRepoItem>> =
        withContext(Dispatchers.IO) {
            try {
                val clean = query.trim()
                require(clean.isNotBlank()) { "أدخل كلمة بحث أولاً" }
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val url = "https://api.github.com/search/repositories?q=$encoded&sort=stars&per_page=15"
                client.newCall(buildRequest(url)).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("GitHub HTTP ${resp.code}: ${body.take(160)}"))
                    }
                    val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
                    val results = buildList {
                        for (i in 0 until items.length()) {
                            val obj = items.getJSONObject(i)
                            val fullName = obj.optString("full_name")
                            val defaultBranch = obj.optString("default_branch", "main").ifBlank { "main" }
                            val owner = obj.optJSONObject("owner")?.optString("login").orEmpty()
                            add(
                                GitHubRepoItem(
                                    fullName = fullName,
                                    name = obj.optString("name"),
                                    owner = owner,
                                    description = obj.optString("description").takeIf { it != "null" }.orEmpty(),
                                    htmlUrl = obj.optString("html_url"),
                                    zipUrl = "https://github.com/$fullName/archive/refs/heads/$defaultBranch.zip",
                                    language = obj.optString("language").takeIf { it != "null" && it.isNotBlank() } ?: "متنوع",
                                    stars = obj.optLong("stargazers_count", 0L),
                                    defaultBranch = defaultBranch
                                )
                            )
                        }
                    }
                    Result.success(results)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun listContents(fullName: String, path: String = ""): Result<List<GitHubContentItem>> =
        withContext(Dispatchers.IO) {
            try {
                val safePath = path.trimStart('/')
                val url = if (safePath.isBlank()) {
                    "https://api.github.com/repos/$fullName/contents"
                } else {
                    "https://api.github.com/repos/$fullName/contents/$safePath"
                }
                client.newCall(buildRequest(url)).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("GitHub HTTP ${resp.code}"))
                    }
                    val arr = JSONArray(body)
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            add(
                                GitHubContentItem(
                                    name = obj.optString("name"),
                                    path = obj.optString("path"),
                                    type = obj.optString("type"),
                                    size = obj.optLong("size", 0L),
                                    downloadUrl = obj.optString("download_url").takeIf { it != "null" && it.isNotBlank() }
                                )
                            )
                        }
                    }.sortedWith(compareBy<GitHubContentItem> { it.type != "dir" }.thenBy { it.name.lowercase() })
                    Result.success(list)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchRawFile(downloadUrl: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "SARA-AI-MAX-Android")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                val content = resp.body?.string().orEmpty()
                val capped = if (content.length > 24_000) {
                    content.take(24_000) + "\n\n... [تم اختصار الملف لعرض آمن]"
                } else content
                Result.success(capped)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
