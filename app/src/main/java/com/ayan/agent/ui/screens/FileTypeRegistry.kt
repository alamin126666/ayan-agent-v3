package com.ayan.agent.ui.screens

import androidx.compose.ui.graphics.Color

data class FileTypeMeta(
    val extension: String,
    val iconName: String,
    val color: Color
)

object FileTypeRegistry {
    private val extensions = mapOf(
        "kt" to FileTypeMeta("kt", "code", Color(0xFFA855F7)),
        "kts" to FileTypeMeta("kts", "settings", Color(0xFF9333EA)),
        "java" to FileTypeMeta("java", "coffee", Color(0xFFEF4444)),
        "class" to FileTypeMeta("class", "memory", Color(0xFFDC2626)),
        "jar" to FileTypeMeta("jar", "archive", Color(0xFFB91C1C)),
        "html" to FileTypeMeta("html", "web", Color(0xFFF97316)),
        "htm" to FileTypeMeta("htm", "web", Color(0xFFEA580C)),
        "css" to FileTypeMeta("css", "palette", Color(0xFF06B6D4)),
        "scss" to FileTypeMeta("scss", "palette", Color(0xFFEC4899)),
        "sass" to FileTypeMeta("sass", "palette", Color(0xFFDB2777)),
        "less" to FileTypeMeta("less", "palette", Color(0xFF3B82F6)),
        "js" to FileTypeMeta("js", "javascript", Color(0xFFEAB308)),
        "mjs" to FileTypeMeta("mjs", "javascript", Color(0xFFCA8A04)),
        "cjs" to FileTypeMeta("cjs", "javascript", Color(0xFFA16207)),
        "jsx" to FileTypeMeta("jsx", "react", Color(0xFF06B6D4)),
        "ts" to FileTypeMeta("ts", "typescript", Color(0xFF0EA5E9)),
        "tsx" to FileTypeMeta("tsx", "react", Color(0xFF0284C7)),
        "py" to FileTypeMeta("py", "python", Color(0xFF3B82F6)),
        "pyw" to FileTypeMeta("pyw", "python", Color(0xFF2563EB)),
        "ipynb" to FileTypeMeta("ipynb", "notebook", Color(0xFFF97316)),
        "rb" to FileTypeMeta("rb", "ruby", Color(0xFFEF4444)),
        "php" to FileTypeMeta("php", "php", Color(0xFF8B5CF6)),
        "lua" to FileTypeMeta("lua", "moon", Color(0xFF0000FF)),
        "pl" to FileTypeMeta("pl", "perl", Color(0xFF3B82F6)),
        "pm" to FileTypeMeta("pm", "perl", Color(0xFF1D4ED8)),
        "go" to FileTypeMeta("go", "gopher", Color(0xFF06B6D4)),
        "rs" to FileTypeMeta("rs", "gear", Color(0xFFF97316)),
        "cpp" to FileTypeMeta("cpp", "cplusplus", Color(0xFF00599C)),
        "cc" to FileTypeMeta("cc", "cplusplus", Color(0xFF004080)),
        "c" to FileTypeMeta("c", "c", Color(0xFFA8B9CC)),
        "h" to FileTypeMeta("h", "header", Color(0xFF6366F1)),
        "hpp" to FileTypeMeta("hpp", "header", Color(0xFF4F46E5)),
        "cs" to FileTypeMeta("cs", "csharp", Color(0xFF68217A)),
        "fs" to FileTypeMeta("fs", "fsharp", Color(0xFFB845FC)),
        "swift" to FileTypeMeta("swift", "swift", Color(0xFFFA7343)),
        "scala" to FileTypeMeta("scala", "scala", Color(0xFFDC322F)),
        "clj" to FileTypeMeta("clj", "clojure", Color(0xFF63B132)),
        "json" to FileTypeMeta("json", "json", Color(0xFF22C55E)),
        "jsonc" to FileTypeMeta("jsonc", "json", Color(0xFF16A34A)),
        "xml" to FileTypeMeta("xml", "xml", Color(0xFF06B6D4)),
        "yaml" to FileTypeMeta("yaml", "config", Color(0xFFEC4899)),
        "yml" to FileTypeMeta("yml", "config", Color(0xFFDB2777)),
        "toml" to FileTypeMeta("toml", "config", Color(0xFF94A3B8)),
        "ini" to FileTypeMeta("ini", "settings", Color(0xFF64748B)),
        "env" to FileTypeMeta("env", "key", Color(0xFFF59E0B)),
        "properties" to FileTypeMeta("properties", "settings", Color(0xFF64748B)),
        "conf" to FileTypeMeta("conf", "settings", Color(0xFF475569)),
        "config" to FileTypeMeta("config", "settings", Color(0xFF475569)),
        "sql" to FileTypeMeta("sql", "database", Color(0xFF00B4D8)),
        "db" to FileTypeMeta("db", "database", Color(0xFF0077B6)),
        "sqlite" to FileTypeMeta("sqlite", "database", Color(0xFF03045E)),
        "md" to FileTypeMeta("md", "markdown", Color(0xFF38BDF8)),
        "markdown" to FileTypeMeta("markdown", "markdown", Color(0xFF0EA5E9)),
        "txt" to FileTypeMeta("txt", "document", Color(0xFF94A3B8)),
        "log" to FileTypeMeta("log", "terminal", Color(0xFF10B981)),
        "pdf" to FileTypeMeta("pdf", "pdf", Color(0xFFEF4444)),
        "csv" to FileTypeMeta("csv", "table", Color(0xFF10B981)),
        "tsv" to FileTypeMeta("tsv", "table", Color(0xFF059669)),
        "sh" to FileTypeMeta("sh", "terminal", Color(0xFF10B981)),
        "bash" to FileTypeMeta("bash", "terminal", Color(0xFF059669)),
        "zsh" to FileTypeMeta("zsh", "terminal", Color(0xFF34D399)),
        "fish" to FileTypeMeta("fish", "terminal", Color(0xFF6EE7B7)),
        "bat" to FileTypeMeta("bat", "terminal", Color(0xFFF59E0B)),
        "cmd" to FileTypeMeta("cmd", "terminal", Color(0xFFD97706)),
        "ps1" to FileTypeMeta("ps1", "powershell", Color(0xFF002451)),
        "gradle" to FileTypeMeta("gradle", "gradle", Color(0xFF02303A))
    )

    private val specialNameMap = mapOf(
        "dockerfile" to FileTypeMeta("dockerfile", "docker", Color(0xFF2496ED)),
        "dockerfile.dev" to FileTypeMeta("dockerfile", "docker", Color(0xFF2496ED)),
        "makefile" to FileTypeMeta("makefile", "hammer", Color(0xFFE2E8F0)),
        "license" to FileTypeMeta("license", "award", Color(0xFFEAB308)),
        "readme.md" to FileTypeMeta("readme.md", "book", Color(0xFF38BDF8)),
        "gitignore" to FileTypeMeta("gitignore", "git", Color(0xFFF97316)),
        "editorconfig" to FileTypeMeta("editorconfig", "settings", Color(0xFFCBD5E1))
    )

    fun getMeta(fileName: String): FileTypeMeta {
        val lowerName = fileName.lowercase()
        specialNameMap[lowerName]?.let { return it }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) {
            return FileTypeMeta("", "document", Color(0xFF94A3B8))
        }
        return extensions[ext] ?: FileTypeMeta(ext, "file", Color(0xFF8B5CF6))
    }
}
