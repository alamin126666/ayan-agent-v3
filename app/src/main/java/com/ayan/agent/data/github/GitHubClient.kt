package com.ayan.agent.data.github

import android.util.Base64
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class GitHubAccount(
    val login: String,
    val name: String = "",
    val avatarUrl: String = "",
    val htmlUrl: String = "",
    val publicRepos: Int = 0,
    val totalPrivateRepos: Int = 0
)

data class GitHubRepo(
    val id: Long,
    val name: String,
    val fullName: String,
    val ownerLogin: String,
    val isPrivate: Boolean,
    val defaultBranch: String,
    val description: String = "",
    val htmlUrl: String = "",
    val cloneUrl: String = "",
    val language: String = "",
    val stargazersCount: Int = 0,
    val updatedAt: String = ""
)

data class GitHubContentEntry(
    val name: String,
    val path: String,
    val type: String,
    val size: Long,
    val sha: String
)

data class GitHubReadFileResult(
    val path: String,
    val branch: String,
    val sha: String,
    val size: Long,
    val textContent: String,
    val isBinary: Boolean = false
)

data class GitHubBranchInfo(
    val name: String,
    val sha: String,
    val isProtected: Boolean
)

data class GitHubCommitInfo(
    val sha: String,
    val shortSha: String,
    val message: String,
    val author: String,
    val date: String,
    val htmlUrl: String
)

data class GitHubIssuePrInfo(
    val number: Int,
    val title: String,
    val state: String,
    val isPullRequest: Boolean,
    val author: String,
    val htmlUrl: String,
    val createdAt: String
)

class GitHubApiException(val code: Int, override val message: String) : Exception(message)

object GitHubClient {

    private const val API_BASE = "https://api.github.com"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val gson = Gson()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    fun parseOwnerAndRepo(fullName: String?): Pair<String, String>? {
        val clean = fullName?.trim()?.removePrefix("https://github.com/")?.removeSuffix(".git")?.trim('/') ?: return null
        val parts = clean.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        return parts[0] to parts[1]
    }

    fun parseAccountJson(rawJson: String): GitHubAccount {
        val obj = gson.fromJson(rawJson, JsonObject::class.java)
            ?: throw GitHubApiException(500, "Invalid GitHub user payload")
        val login = obj.str("login")
        if (login.isBlank()) throw GitHubApiException(401, "GitHub account login missing")
        return GitHubAccount(
            login = login,
            name = obj.str("name"),
            avatarUrl = obj.str("avatar_url"),
            htmlUrl = obj.str("html_url"),
            publicRepos = obj.int("public_repos"),
            totalPrivateRepos = obj.int("total_private_repos")
        )
    }

    fun parseReposJson(rawJson: String): List<GitHubRepo> {
        val arr = gson.fromJson(rawJson, JsonArray::class.java) ?: return emptyList()
        return arr.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            parseRepoObject(el.asJsonObject)
        }
    }

    private fun parseRepoObject(obj: JsonObject): GitHubRepo? {
        val fullName = obj.str("full_name")
        val name = obj.str("name")
        if (fullName.isBlank() || name.isBlank()) return null
        val ownerObj = obj.getAsJsonObject("owner")
        val ownerLogin = ownerObj?.str("login")?.ifBlank { fullName.substringBefore('/') }
            ?: fullName.substringBefore('/')
        return GitHubRepo(
            id = obj.long("id"),
            name = name,
            fullName = fullName,
            ownerLogin = ownerLogin,
            isPrivate = obj.bool("private"),
            defaultBranch = obj.str("default_branch").ifBlank { "main" },
            description = obj.str("description"),
            htmlUrl = obj.str("html_url"),
            cloneUrl = obj.str("clone_url"),
            language = obj.str("language"),
            stargazersCount = obj.int("stargazers_count"),
            updatedAt = obj.str("updated_at")
        )
    }

    suspend fun verifyTokenAndFetchUser(token: String): GitHubAccount = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) {
            throw GitHubApiException(400, "GitHub Token খালি রাখা যাবে না।")
        }
        val body = executeGet("$API_BASE/user", cleanToken)
        parseAccountJson(body)
    }

    suspend fun fetchUserRepos(token: String, maxPages: Int = 2): List<GitHubRepo> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) throw GitHubApiException(401, "GitHub Token পাওয়া যায়নি।")
        val result = mutableListOf<GitHubRepo>()
        val seenIds = mutableSetOf<Long>()
        for (page in 1..maxPages) {
            val url = "$API_BASE/user/repos?sort=updated&direction=desc&per_page=100&affiliation=owner,collaborator,organization_member&page=$page"
            val raw = executeGet(url, cleanToken)
            val batch = parseReposJson(raw)
            if (batch.isEmpty()) break
            batch.forEach { repo ->
                if (seenIds.add(repo.id)) result.add(repo)
            }
            if (batch.size < 100) break
        }
        result
    }

    suspend fun listRepoContents(
        token: String,
        owner: String,
        repo: String,
        path: String = "",
        branch: String = ""
    ): List<GitHubContentEntry> = withContext(Dispatchers.IO) {
        val encodedPath = encodeRepoPath(path)
        val refQuery = if (branch.isNotBlank()) "?ref=${urlEncode(branch)}" else ""
        val url = if (encodedPath.isEmpty()) {
            "$API_BASE/repos/$owner/$repo/contents$refQuery"
        } else {
            "$API_BASE/repos/$owner/$repo/contents/$encodedPath$refQuery"
        }
        val raw = executeGet(url, token)
        val parsed = gson.fromJson(raw, com.google.gson.JsonElement::class.java)
        val entries = mutableListOf<GitHubContentEntry>()
        when {
            parsed != null && parsed.isJsonArray -> {
                parsed.asJsonArray.forEach { el ->
                    if (el.isJsonObject) {
                        val o = el.asJsonObject
                        entries.add(
                            GitHubContentEntry(
                                name = o.str("name"),
                                path = o.str("path"),
                                type = o.str("type").ifBlank { "file" },
                                size = o.long("size"),
                                sha = o.str("sha")
                            )
                        )
                    }
                }
            }
            parsed != null && parsed.isJsonObject -> {
                val o = parsed.asJsonObject
                entries.add(
                    GitHubContentEntry(
                        name = o.str("name"),
                        path = o.str("path"),
                        type = o.str("type").ifBlank { "file" },
                        size = o.long("size"),
                        sha = o.str("sha")
                    )
                )
            }
        }
        entries.sortedWith(compareByDescending<GitHubContentEntry> { it.type == "dir" }.thenBy { it.name.lowercase() })
    }

    suspend fun getRepoTree(
        token: String,
        owner: String,
        repo: String,
        branch: String
    ): List<String> = withContext(Dispatchers.IO) {
        val targetBranch = branch.ifBlank { "main" }
        val url = "$API_BASE/repos/$owner/$repo/git/trees/${urlEncode(targetBranch)}?recursive=1"
        val raw = executeGet(url, token)
        val obj = gson.fromJson(raw, JsonObject::class.java) ?: return@withContext emptyList()
        val tree = obj.getAsJsonArray("tree") ?: return@withContext emptyList()
        tree.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val o = el.asJsonObject
            val path = o.str("path")
            val type = o.str("type")
            if (path.isBlank()) null else if (type == "tree") "[DIR] $path/" else path
        }
    }

    suspend fun readFile(
        token: String,
        owner: String,
        repo: String,
        path: String,
        branch: String = ""
    ): GitHubReadFileResult = withContext(Dispatchers.IO) {
        val encodedPath = encodeRepoPath(path)
        val refQuery = if (branch.isNotBlank()) "?ref=${urlEncode(branch)}" else ""
        val url = "$API_BASE/repos/$owner/$repo/contents/$encodedPath$refQuery"
        val raw = executeGet(url, token)
        val obj = gson.fromJson(raw, JsonObject::class.java)
            ?: throw GitHubApiException(500, "Invalid file response")
        val type = obj.str("type")
        if (type == "dir") {
            throw GitHubApiException(400, "'$path' একটি ডিরেক্টরি, ফাইল নয়।")
        }
        val sha = obj.str("sha")
        val size = obj.long("size")
        val encoding = obj.str("encoding")
        val contentB64 = obj.str("content").replace("\n", "").replace("\r", "")
        if (encoding != "base64" || contentB64.isBlank()) {
            // Try raw download_url fallback for larger files (up to 1 MB)
            val dlUrl = obj.str("download_url")
            if (dlUrl.isNotBlank() && size <= 1_000_000L) {
                val req = Request.Builder()
                    .url(dlUrl)
                    .header("Authorization", "Bearer ${token.trim()}")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                    val isBin = bytes.take(1024).any { it == 0.toByte() }
                    return@withContext GitHubReadFileResult(
                        path = path,
                        branch = branch,
                        sha = sha,
                        size = size,
                        textContent = if (isBin) "" else String(bytes, Charsets.UTF_8),
                        isBinary = isBin
                    )
                }
            }
            return@withContext GitHubReadFileResult(
                path = path,
                branch = branch,
                sha = sha,
                size = size,
                textContent = "",
                isBinary = true
            )
        }
        val decodedBytes = Base64.decode(contentB64, Base64.DEFAULT)
        val isBinary = decodedBytes.take(1024).any { it == 0.toByte() }
        GitHubReadFileResult(
            path = path,
            branch = branch,
            sha = sha,
            size = size,
            textContent = if (isBinary) "" else String(decodedBytes, Charsets.UTF_8),
            isBinary = isBinary
        )
    }

    suspend fun createOrUpdateFile(
        token: String,
        owner: String,
        repo: String,
        path: String,
        content: String,
        commitMessage: String,
        branch: String = ""
    ): String = withContext(Dispatchers.IO) {
        val cleanPath = path.trim().trim('/')
        val encodedPath = encodeRepoPath(cleanPath)
        val baseUrl = "$API_BASE/repos/$owner/$repo/contents/$encodedPath"
        val existingSha = runCatching {
            val refQuery = if (branch.isNotBlank()) "?ref=${urlEncode(branch)}" else ""
            val existingJson = executeGet("$baseUrl$refQuery", token)
            gson.fromJson(existingJson, JsonObject::class.java)?.str("sha")?.takeIf { it.isNotBlank() }
        }.getOrNull()

        val payload = JsonObject().apply {
            addProperty("message", commitMessage.ifBlank { "Update $cleanPath via Ayan Agent" })
            addProperty("content", Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
            if (branch.isNotBlank()) addProperty("branch", branch)
            if (!existingSha.isNullOrBlank()) addProperty("sha", existingSha)
        }
        val rawResp = executeMutation("PUT", baseUrl, token, gson.toJson(payload))
        val respObj = gson.fromJson(rawResp, JsonObject::class.java)
        val commitSha = respObj?.getAsJsonObject("commit")?.str("sha")?.take(7).orEmpty()
        val htmlUrl = respObj?.getAsJsonObject("content")?.str("html_url").orEmpty()
        buildString {
            append(if (existingSha != null) "Updated" else "Created")
            append(" '$cleanPath' on GitHub")
            if (branch.isNotBlank()) append(" (branch: $branch)")
            if (commitSha.isNotBlank()) append(" • commit $commitSha")
            if (htmlUrl.isNotBlank()) append("\nURL: $htmlUrl")
        }
    }

    suspend fun deleteFile(
        token: String,
        owner: String,
        repo: String,
        path: String,
        commitMessage: String,
        branch: String = ""
    ): String = withContext(Dispatchers.IO) {
        val cleanPath = path.trim().trim('/')
        val encodedPath = encodeRepoPath(cleanPath)
        val baseUrl = "$API_BASE/repos/$owner/$repo/contents/$encodedPath"
        val refQuery = if (branch.isNotBlank()) "?ref=${urlEncode(branch)}" else ""
        val existingJson = executeGet("$baseUrl$refQuery", token)
        val existingSha = gson.fromJson(existingJson, JsonObject::class.java)?.str("sha")
            ?.takeIf { it.isNotBlank() }
            ?: throw GitHubApiException(404, "ফাইল '$cleanPath' খুঁজে পাওয়া যায়নি।")

        val payload = JsonObject().apply {
            addProperty("message", commitMessage.ifBlank { "Delete $cleanPath via Ayan Agent" })
            addProperty("sha", existingSha)
            if (branch.isNotBlank()) addProperty("branch", branch)
        }
        val rawResp = executeMutation("DELETE", baseUrl, token, gson.toJson(payload))
        val respObj = gson.fromJson(rawResp, JsonObject::class.java)
        val commitSha = respObj?.getAsJsonObject("commit")?.str("sha")?.take(7).orEmpty()
        "Deleted '$cleanPath' from GitHub${if (commitSha.isNotBlank()) " • commit $commitSha" else ""}"
    }

    suspend fun listBranches(token: String, owner: String, repo: String): List<GitHubBranchInfo> =
        withContext(Dispatchers.IO) {
            val raw = executeGet("$API_BASE/repos/$owner/$repo/branches?per_page=60", token)
            val arr = gson.fromJson(raw, JsonArray::class.java) ?: return@withContext emptyList()
            arr.mapNotNull { el ->
                if (!el.isJsonObject) return@mapNotNull null
                val o = el.asJsonObject
                val name = o.str("name")
                if (name.isBlank()) return@mapNotNull null
                val sha = o.getAsJsonObject("commit")?.str("sha").orEmpty()
                GitHubBranchInfo(name = name, sha = sha, isProtected = o.bool("protected"))
            }
        }

    suspend fun createBranch(
        token: String,
        owner: String,
        repo: String,
        newBranch: String,
        fromBranch: String
    ): String = withContext(Dispatchers.IO) {
        val refJson = executeGet("$API_BASE/repos/$owner/$repo/git/ref/heads/${urlEncode(fromBranch)}", token)
        val sha = gson.fromJson(refJson, JsonObject::class.java)
            ?.getAsJsonObject("object")?.str("sha")
            ?.takeIf { it.isNotBlank() }
            ?: throw GitHubApiException(404, "Source branch '$fromBranch' পাওয়া যায়নি।")

        val payload = JsonObject().apply {
            addProperty("ref", "refs/heads/${newBranch.trim()}")
            addProperty("sha", sha)
        }
        executeMutation("POST", "$API_BASE/repos/$owner/$repo/git/refs", token, gson.toJson(payload))
        "Created branch '$newBranch' from '$fromBranch' (${sha.take(7)})"
    }

    suspend fun listCommits(
        token: String,
        owner: String,
        repo: String,
        branch: String = ""
    ): List<GitHubCommitInfo> = withContext(Dispatchers.IO) {
        val shaPart = if (branch.isNotBlank()) "&sha=${urlEncode(branch)}" else ""
        val raw = executeGet("$API_BASE/repos/$owner/$repo/commits?per_page=20$shaPart", token)
        val arr = gson.fromJson(raw, JsonArray::class.java) ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val o = el.asJsonObject
            val sha = o.str("sha")
            val commitObj = o.getAsJsonObject("commit")
            val authorObj = commitObj?.getAsJsonObject("author")
            GitHubCommitInfo(
                sha = sha,
                shortSha = sha.take(7),
                message = commitObj?.str("message")?.lineSequence()?.firstOrNull().orEmpty(),
                author = o.getAsJsonObject("author")?.str("login")?.ifBlank { authorObj?.str("name").orEmpty() }
                    ?: authorObj?.str("name").orEmpty(),
                date = authorObj?.str("date").orEmpty(),
                htmlUrl = o.str("html_url")
            )
        }
    }

    suspend fun listIssuesAndPrs(
        token: String,
        owner: String,
        repo: String,
        state: String = "open"
    ): List<GitHubIssuePrInfo> = withContext(Dispatchers.IO) {
        val raw = executeGet("$API_BASE/repos/$owner/$repo/issues?state=${urlEncode(state)}&per_page=30", token)
        val arr = gson.fromJson(raw, JsonArray::class.java) ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            parseIssueObject(el.asJsonObject)
        }
    }

    suspend fun createIssue(
        token: String,
        owner: String,
        repo: String,
        title: String,
        body: String
    ): GitHubIssuePrInfo = withContext(Dispatchers.IO) {
        val payload = JsonObject().apply {
            addProperty("title", title)
            if (body.isNotBlank()) addProperty("body", body)
        }
        val raw = executeMutation("POST", "$API_BASE/repos/$owner/$repo/issues", token, gson.toJson(payload))
        val obj = gson.fromJson(raw, JsonObject::class.java)
            ?: throw GitHubApiException(500, "Failed to parse created issue")
        parseIssueObject(obj) ?: throw GitHubApiException(500, "Created issue missing fields")
    }

    suspend fun createRepository(
        token: String,
        name: String,
        description: String = "",
        isPrivate: Boolean = false,
        autoInit: Boolean = true
    ): GitHubRepo = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) throw GitHubApiException(400, "Repository name cannot be empty.")
        val payload = JsonObject().apply {
            addProperty("name", cleanName)
            if (description.isNotBlank()) addProperty("description", description.trim())
            addProperty("private", isPrivate)
            addProperty("auto_init", autoInit)
        }
        val raw = executeMutation("POST", "$API_BASE/user/repos", token, gson.toJson(payload))
        val obj = gson.fromJson(raw, JsonObject::class.java)
            ?: throw GitHubApiException(500, "Failed to parse created repository")
        parseRepoObject(obj) ?: throw GitHubApiException(500, "Created repository missing fields")
    }

    suspend fun editRepoFile(
        token: String,
        owner: String,
        repo: String,
        path: String,
        oldString: String,
        newString: String,
        commitMessage: String,
        branch: String = "",
        replaceAll: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val cleanPath = path.trim().trim('/')
        val current = readFile(token, owner, repo, cleanPath, branch)
        if (current.isBinary) {
            throw GitHubApiException(400, "'$cleanPath' একটি বাইনারি ফাইল, টেক্সট এডিট সম্ভব নয়।")
        }
        val content = current.textContent
        if (oldString.isEmpty() || !content.contains(oldString)) {
            throw GitHubApiException(400, "exact `old_string` '$cleanPath' ফাইলে পাওয়া যায়নি।")
        }
        val updated = if (replaceAll) {
            content.replace(oldString, newString)
        } else {
            val idx = content.indexOf(oldString)
            content.substring(0, idx) + newString + content.substring(idx + oldString.length)
        }
        val encodedPath = encodeRepoPath(cleanPath)
        val baseUrl = "$API_BASE/repos/$owner/$repo/contents/$encodedPath"
        val payload = JsonObject().apply {
            addProperty("message", commitMessage.ifBlank { "Edit $cleanPath via Ayan Agent" })
            addProperty("content", Base64.encodeToString(updated.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
            addProperty("sha", current.sha)
            if (branch.isNotBlank()) addProperty("branch", branch)
        }
        val rawResp = executeMutation("PUT", baseUrl, token, gson.toJson(payload))
        val respObj = gson.fromJson(rawResp, JsonObject::class.java)
        val commitSha = respObj?.getAsJsonObject("commit")?.str("sha")?.take(7).orEmpty()
        "Edited '$cleanPath' on GitHub${if (branch.isNotBlank()) " (branch: $branch)" else ""}${if (commitSha.isNotBlank()) " • commit $commitSha" else ""}"
    }

    suspend fun createPullRequest(
        token: String,
        owner: String,
        repo: String,
        title: String,
        head: String,
        base: String,
        body: String
    ): GitHubIssuePrInfo = withContext(Dispatchers.IO) {
        val payload = JsonObject().apply {
            addProperty("title", title)
            addProperty("head", head)
            addProperty("base", base)
            if (body.isNotBlank()) addProperty("body", body)
        }
        val raw = executeMutation("POST", "$API_BASE/repos/$owner/$repo/pulls", token, gson.toJson(payload))
        val obj = gson.fromJson(raw, JsonObject::class.java)
            ?: throw GitHubApiException(500, "Failed to parse created pull request")
        parseIssueObject(obj, forcePr = true) ?: throw GitHubApiException(500, "Created PR missing fields")
    }

    suspend fun addIssueOrPrComment(
        token: String,
        owner: String,
        repo: String,
        number: Int,
        commentBody: String
    ): String = withContext(Dispatchers.IO) {
        if (number <= 0 || commentBody.isBlank()) {
            throw GitHubApiException(400, "Valid issue/PR number and non-empty comment body required.")
        }
        val payload = JsonObject().apply { addProperty("body", commentBody) }
        val raw = executeMutation(
            "POST",
            "$API_BASE/repos/$owner/$repo/issues/$number/comments",
            token,
            gson.toJson(payload)
        )
        val url = gson.fromJson(raw, JsonObject::class.java)?.str("html_url").orEmpty()
        "Added comment on #$number${if (url.isNotBlank()) "\nURL: $url" else ""}"
    }

    suspend fun updateIssueOrPrState(
        token: String,
        owner: String,
        repo: String,
        number: Int,
        state: String
    ): String = withContext(Dispatchers.IO) {
        val cleanState = if (state.equals("closed", ignoreCase = true)) "closed" else "open"
        val payload = JsonObject().apply { addProperty("state", cleanState) }
        executeMutation(
            "PATCH",
            "$API_BASE/repos/$owner/$repo/issues/$number",
            token,
            gson.toJson(payload)
        )
        "Updated #$number state to '$cleanState'"
    }

    suspend fun mergePullRequest(
        token: String,
        owner: String,
        repo: String,
        pullNumber: Int,
        commitTitle: String = "",
        mergeMethod: String = "merge"
    ): String = withContext(Dispatchers.IO) {
        if (pullNumber <= 0) throw GitHubApiException(400, "Valid pull request number required.")
        val cleanMethod = mergeMethod.lowercase().takeIf { it in listOf("merge", "squash", "rebase") } ?: "merge"
        val payload = JsonObject().apply {
            if (commitTitle.isNotBlank()) addProperty("commit_title", commitTitle.trim())
            addProperty("merge_method", cleanMethod)
        }
        val raw = executeMutation(
            "PUT",
            "$API_BASE/repos/$owner/$repo/pulls/$pullNumber/merge",
            token,
            gson.toJson(payload)
        )
        val obj = gson.fromJson(raw, JsonObject::class.java)
        val sha = obj?.str("sha")?.take(7).orEmpty()
        val msg = obj?.str("message").orEmpty().ifBlank { "Pull Request #$pullNumber merged" }
        "$msg${if (sha.isNotBlank()) " ($sha)" else ""}"
    }

    suspend fun searchCode(
        token: String,
        owner: String,
        repo: String,
        query: String
    ): List<String> = withContext(Dispatchers.IO) {
        val q = urlEncode("${query.trim()} repo:$owner/$repo")
        val raw = executeGet("$API_BASE/search/code?q=$q&per_page=25", token)
        val obj = gson.fromJson(raw, JsonObject::class.java) ?: return@withContext emptyList()
        val items = obj.getAsJsonArray("items") ?: return@withContext emptyList()
        items.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val o = el.asJsonObject
            val path = o.str("path")
            if (path.isBlank()) null else path
        }
    }

    private fun parseIssueObject(obj: JsonObject, forcePr: Boolean = false): GitHubIssuePrInfo? {
        val number = obj.int("number")
        val title = obj.str("title")
        if (number <= 0 || title.isBlank()) return null
        val isPr = forcePr || obj.has("pull_request")
        val author = obj.getAsJsonObject("user")?.str("login").orEmpty()
        return GitHubIssuePrInfo(
            number = number,
            title = title,
            state = obj.str("state"),
            isPullRequest = isPr,
            author = author,
            htmlUrl = obj.str("html_url"),
            createdAt = obj.str("created_at")
        )
    }

    private fun executeGet(url: String, token: String): String {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer ${token.trim()}")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "AyanAgent-Android")
            .get()
            .build()
        return executeCall(req)
    }

    private fun executeMutation(method: String, url: String, token: String, jsonBody: String): String {
        val body = jsonBody.toRequestBody(jsonMediaType)
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer ${token.trim()}")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "AyanAgent-Android")
        when (method.uppercase()) {
            "PUT" -> builder.put(body)
            "POST" -> builder.post(body)
            "DELETE" -> builder.delete(body)
            "PATCH" -> builder.patch(body)
            else -> builder.method(method, body)
        }
        return executeCall(builder.build())
    }

    private fun executeCall(request: Request): String {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val apiMsg = runCatching {
                    gson.fromJson(raw, JsonObject::class.java)?.str("message")
                }.getOrNull().orEmpty()
                val readable = when (resp.code) {
                    401 -> "GitHub Token অবৈধ বা মেয়াদোত্তীর্ণ (401 Unauthorized)।"
                    403 -> if (apiMsg.contains("rate limit", ignoreCase = true)) {
                        "GitHub API rate limit শেষ হয়েছে। কিছুক্ষণ পর চেষ্টা করুন।"
                    } else {
                        "GitHub অনুমতি নেই (403 Forbidden): ${apiMsg.ifBlank { "Token scope চেক করুন" }}"
                    }
                    404 -> "GitHub রিপোজিটরি/পাথ পাওয়া যায়নি (404): $apiMsg"
                    422 -> "GitHub ডেটা ত্রুটি (422): $apiMsg"
                    else -> "GitHub API ত্রুটি (${resp.code}): ${apiMsg.ifBlank { resp.message }}"
                }
                throw GitHubApiException(resp.code, readable)
            }
            return raw
        }
    }

    private fun encodeRepoPath(path: String): String {
        val clean = path.trim().trim('/')
        if (clean.isEmpty()) return ""
        return clean.split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value.trim(), "UTF-8").replace("+", "%20")

    private fun JsonObject.str(key: String): String =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString.orEmpty()

    private fun JsonObject.int(key: String): Int =
        runCatching { get(key)?.takeIf { !it.isJsonNull }?.asInt ?: 0 }.getOrDefault(0)

    private fun JsonObject.long(key: String): Long =
        runCatching { get(key)?.takeIf { !it.isJsonNull }?.asLong ?: 0L }.getOrDefault(0L)

    private fun JsonObject.bool(key: String): Boolean =
        runCatching { get(key)?.takeIf { !it.isJsonNull }?.asBoolean ?: false }.getOrDefault(false)
}
