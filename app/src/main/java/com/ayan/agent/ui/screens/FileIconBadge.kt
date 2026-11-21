package com.ayan.agent.ui.screens

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DataObject as JsonIcon
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Html
import androidx.compose.material.icons.filled.InsertChart
import androidx.compose.material.icons.filled.Javascript
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.DataObject as PythonIcon
import androidx.compose.material.icons.filled.DataObject as PhpIcon
import androidx.compose.material.icons.filled.DataObject as ReactIcon
import androidx.compose.material.icons.filled.DataObject as RustIcon
import androidx.compose.material.icons.filled.DataObject as SwiftIcon
import androidx.compose.material.icons.filled.DataObject as TypeScriptIcon
import androidx.compose.material.icons.filled.DataObject as DockerIcon
import androidx.compose.material.icons.filled.DataObject as GitIcon
import androidx.compose.material.icons.filled.DataObject as CppIcon
import androidx.compose.material.icons.filled.DataObject as DatabaseIcon
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.DataObject as MarkdownIcon
import androidx.compose.material.icons.filled.DataObject as CSharpIcon
import androidx.compose.material.icons.filled.DataObject as GradleIcon
import androidx.compose.material.icons.filled.DataObject as ConfigIcon
import androidx.compose.material.icons.filled.DataObject as YamlIcon
import androidx.compose.material.icons.filled.DataObject as ShellIcon
import androidx.compose.material.icons.filled.DataObject as SqlIcon
import androidx.compose.material.icons.filled.DataObject as GoIcon
import androidx.compose.material.icons.filled.DataObject as RubyIcon
import androidx.compose.material.icons.filled.DataObject as CIcon
import androidx.compose.material.icons.filled.DataObject as HtmlIcon
import androidx.compose.material.icons.filled.DataObject as CssIcon
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun FileIconBadge(
    fileName: String,
    isDirectory: Boolean,
    isExpanded: Boolean = false,
    size: Dp = 16.dp
) {
    if (isDirectory) {
        Icon(
            imageVector = if (isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
            contentDescription = null,
            tint = Color(0xFFFBBF24),
            modifier = Modifier.size(size)
        )
        return
    }

    val meta = FileTypeRegistry.getMeta(fileName)
    val iconVector = when (meta.iconName) {
        "code", "kts" -> Icons.Default.Code
        "settings" -> Icons.Default.Settings
        "coffee" -> Icons.Default.Coffee
        "memory" -> Icons.Default.Memory
        "archive" -> Icons.Default.Archive
        "web", "html" -> Icons.Default.Html
        "palette" -> Icons.Default.Palette
        "javascript", "js" -> Icons.Default.Javascript
        "typescript", "ts" -> Icons.Default.Language
        "react" -> Icons.Default.DeveloperBoard
        "python", "py" -> Icons.Default.DataObject
        "php" -> Icons.Default.DataObject
        "notebook" -> Icons.Default.InsertChart
        "database", "sql" -> Icons.Default.Storage
        "json" -> Icons.Default.DataObject
        "config", "yaml" -> Icons.Default.Settings
        "key" -> Icons.Default.Key
        "markdown", "md" -> Icons.Default.Description
        "document", "txt" -> Icons.Default.Description
        "terminal", "sh" -> Icons.Default.Terminal
        "pdf" -> Icons.Default.PictureAsPdf
        "table", "csv" -> Icons.Default.GridOn
        "docker" -> Icons.Default.ElectricalServices
        "hammer" -> Icons.Default.Settings
        "award" -> Icons.Default.Book
        "book" -> Icons.Default.Book
        "git" -> Icons.Default.Code
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }

    Icon(
        imageVector = iconVector,
        contentDescription = null,
        tint = meta.color,
        modifier = Modifier.size(size)
    )
}
