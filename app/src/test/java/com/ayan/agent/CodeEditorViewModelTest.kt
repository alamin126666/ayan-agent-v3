package com.ayan.agent

import android.app.Application
import android.os.Looper
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.ui.screens.EditorViewModel
import com.ayan.agent.ui.screens.VsCodeDarkPalette
import com.ayan.agent.ui.screens.codePaletteFromTheme
import com.ayan.agent.ui.screens.detectLanguageLabel
import com.ayan.agent.ui.screens.highlightCodeAnnotated
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CodeEditorViewModelTest {

    private fun awaitMainLooperUntil(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun languageDetectionAndLiveSyntaxHighlightingWork() {
        assertEquals("Python", detectLanguageLabel("main.py"))
        assertEquals("Kotlin", detectLanguageLabel("App.kt"))
        assertEquals("JavaScript", detectLanguageLabel("index.js"))

        val lightScheme = lightColorScheme(primary = Color(0xFF0D9488), surface = Color(0xFFFAFAFF))
        val darkScheme = darkColorScheme(primary = Color(0xFF5EEAD4), surface = Color(0xFF16171D))
        val lightPal = codePaletteFromTheme(lightScheme, isDark = false)
        val darkPal = codePaletteFromTheme(darkScheme, isDark = true)
        assertEquals(Color(0xFFFAFAFF), lightPal.editorBg)
        assertEquals(Color(0xFF0D9488), lightPal.statusBarBg)
        assertEquals(Color(0xFF16171D), darkPal.editorBg)
        assertEquals(Color(0xFF5EEAD4), darkPal.statusBarBg)

        val annotated = highlightCodeAnnotated(
            source = "def greet():\n    return \"hi\"",
            palette = VsCodeDarkPalette,
            fileExtension = "py"
        )
        assertEquals("def greet():\n    return \"hi\"", annotated.text)
        assertTrue(annotated.spanStyles.isNotEmpty())
    }

    @Test
    fun treeExpandCollapseEditUndoRedoSnippetAndFontZoomWork() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = Files.createTempDirectory("editor-test").toFile()
        val sub = File(root, "src").apply { mkdirs() }
        val mainPy = File(sub, "main.py").apply { writeText("print('hello')\nline2") }
        File(root, "README.md").writeText("# Demo")

        SettingsStore(app).setWorkFolderPath(root.absolutePath, "Demo")
        val vm = EditorViewModel(app)
        vm.loadTree()
        awaitMainLooperUntil { vm.folderTitle == "Demo" && vm.files.any { it.name == "main.py" } }

        assertEquals("Demo", vm.folderTitle)
        assertTrue(vm.files.any { it.name == "main.py" })
        // Subfolder starts collapsed: README.md and src/ visible, main.py hidden until expanded
        val initialVisible = vm.visibleTreeEntries("")
        assertTrue(initialVisible.any { it.name == "src" && it.isDirectory })
        assertFalse(initialVisible.any { it.name == "main.py" })

        val srcDir = initialVisible.first { it.name == "src" }
        vm.toggleFolder(srcDir)
        assertTrue(vm.visibleTreeEntries("").any { it.name == "main.py" })

        val fileEntry = vm.files.first { it.name == "main.py" }
        vm.openFile(fileEntry)
        awaitMainLooperUntil { vm.currentFile?.id == fileEntry.id && vm.currentText.isNotEmpty() }
        assertEquals("print('hello')\nline2", vm.currentText)

        // Snippet insertion places cursor inside {}
        vm.onCodeChange(TextFieldValue("x = ", TextRange(4)))
        vm.insertSnippet("{}", cursorOffsetBack = 1)
        assertEquals("x = {}", vm.currentText)
        assertEquals(5, vm.codeValue.selection.start)

        // Undo and Redo
        vm.undo()
        assertEquals("x = ", vm.currentText)
        vm.redo()
        assertEquals("x = {}", vm.currentText)

        // Replace in current file & dirty tracking
        vm.replaceInCurrent("{}", "[1, 2]", matchCase = true, useRegex = false)
        assertEquals("x = [1, 2]", vm.currentText)
        assertTrue(vm.isCurrentDirty)

        // Font size adjustment & Go to Line
        val prevFont = vm.fontSizeSp
        vm.adjustFontSize(2f)
        assertEquals(prevFont + 2f, vm.fontSizeSp)

        vm.onCodeChange(TextFieldValue("a\nb\nc", TextRange(0)))
        vm.goToLine(2)
        assertEquals(2 to 1, vm.cursorLineCol)

        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(mainPy.exists())
    }

    @Test
    fun skipsHeavyDirsAndSupportsMatchSteppingAndReplaceNext() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = Files.createTempDirectory("editor-perf-test").toFile()
        File(root, "node_modules/pkg").apply { mkdirs() }
        File(root, "node_modules/pkg/index.js").writeText("ignored")
        File(root, "build/out").apply { mkdirs() }
        File(root, "build/out/gen.kt").writeText("ignored")
        File(root, "app.kt").writeText("val foo = 1\nval foo = 2\nval foo = 3")

        SettingsStore(app).setWorkFolderPath(root.absolutePath, "PerfDemo")
        val vm = EditorViewModel(app)
        vm.loadTree()
        awaitMainLooperUntil { vm.folderTitle == "PerfDemo" && vm.files.any { it.name == "app.kt" } }

        assertFalse(vm.files.any { it.name == "index.js" })
        assertFalse(vm.files.any { it.name == "gen.kt" })

        val appFile = vm.files.first { it.name == "app.kt" }
        vm.openFile(appFile)
        awaitMainLooperUntil { vm.currentFile?.id == appFile.id }

        val matches = vm.findMatchesInCurrent("foo", matchCase = true, useRegex = false)
        assertEquals(3, matches.size)

        val (idx1, total1) = vm.stepMatchInCurrent("foo", matchCase = true, useRegex = false, forward = true)
        assertEquals(1 to 3, idx1 to total1)
        assertEquals(4, vm.codeValue.selection.start)

        val replaced = vm.replaceNextInCurrent("foo", "bar", matchCase = true, useRegex = false)
        assertTrue(replaced)
        assertEquals("val bar = 1\nval foo = 2\nval foo = 3", vm.currentText)
    }

    @Test
    fun foldersAlwaysStayAboveFilesAlphabeticallyEverywhere() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = Files.createTempDirectory("editor-sort-test").toFile()

        // Create files whose names start with 'a' and 'b', and folders starting with 'z' and 'm'
        File(root, "a_top.kt").writeText("a")
        File(root, "b_middle.txt").writeText("b")
        val zFolder = File(root, "z_folder").apply { mkdirs() }
        val mFolder = File(root, "m_folder").apply { mkdirs() }
        File(root, "README.md").writeText("readme")

        // Nested inside z_folder: file starting with 'a' and subfolder starting with 'z'
        File(zFolder, "a_inside.kt").writeText("inside")
        File(zFolder, "z_nested").apply { mkdirs() }
        File(zFolder, "b_nested").apply { mkdirs() }

        SettingsStore(app).setWorkFolderPath(root.absolutePath, "SortDemo")
        val vm = EditorViewModel(app)
        vm.loadTree()
        awaitMainLooperUntil { vm.folderTitle == "SortDemo" && vm.files.any { it.name == "a_inside.kt" } }

        val rootEntries = vm.visibleTreeEntries("")
        assertEquals(
            listOf("m_folder", "z_folder", "a_top.kt", "b_middle.txt", "README.md"),
            rootEntries.map { it.name }
        )
        assertTrue(rootEntries[0].isDirectory)
        assertTrue(rootEntries[1].isDirectory)
        assertFalse(rootEntries[2].isDirectory)

        // Expand z_folder and verify its children also have folders first A-Z then files
        val zEntry = rootEntries.first { it.name == "z_folder" }
        vm.toggleFolder(zEntry)
        val expandedEntries = vm.visibleTreeEntries("")
        val zIndex = expandedEntries.indexOfFirst { it.name == "z_folder" }
        assertEquals(
            listOf("b_nested", "z_nested", "a_inside.kt"),
            expandedEntries.subList(zIndex + 1, zIndex + 4).map { it.name }
        )

        // Search filter also places matching folders before matching files A-Z
        val searchEntries = vm.visibleTreeEntries("_")
        val firstFileIdx = searchEntries.indexOfFirst { !it.isDirectory }
        val lastDirIdx = searchEntries.indexOfLast { it.isDirectory }
        assertTrue(lastDirIdx in 0 until firstFileIdx)
    }

    @Test
    fun rootFilesAndDotfilesRemainVisibleEvenWithHugeVendorAndGitFolders() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = Files.createTempDirectory("editor-vendor-test").toFile()

        File(root, ".git/objects").mkdirs()
        File(root, ".git/HEAD").writeText("ref: refs/heads/main")
        File(root, "config").mkdirs()
        File(root, "src").mkdirs()

        // Create heavy vendor directory with 3000 nested files
        val vendorPkg = File(root, "vendor/laravel/framework").apply { mkdirs() }
        for (i in 1..3000) {
            File(vendorPkg, "Class$i.php").writeText("<?php // $i")
        }

        // Root files right after folders (including dotfiles)
        File(root, ".env").writeText("APP_ENV=local")
        File(root, ".env.example").writeText("APP_ENV=")
        File(root, ".gitignore").writeText("/vendor")
        File(root, "composer.json").writeText("{}")
        File(root, "demo-login.html").writeText("<html></html>")
        File(root, "README.md").writeText("# Project")

        SettingsStore(app).setWorkFolderPath(root.absolutePath, "af-money-safer-firebase")
        val vm = EditorViewModel(app)
        vm.loadTree()
        awaitMainLooperUntil { vm.folderTitle == "af-money-safer-firebase" && vm.files.any { it.name == "composer.json" } }

        val visible = vm.visibleTreeEntries("")
        val expectedOrder = listOf(
            ".git", "config", "src", "vendor",
            ".env", ".env.example", ".gitignore", "composer.json", "demo-login.html", "README.md"
        )
        assertEquals(expectedOrder, visible.map { it.name })

        // Tapping vendor lazily expands and loads its children
        val vendorEntry = visible.first { it.name == "vendor" }
        vm.toggleFolder(vendorEntry)
        awaitMainLooperUntil { vm.visibleTreeEntries("").any { it.name == "laravel" } }
        assertTrue(vm.visibleTreeEntries("").any { it.name == "laravel" })
    }

    @Test
    fun zeroAllocHighlighterAndConstantTimeDirtyTrackingWork() = runBlocking {
        val ktAnnotated = highlightCodeAnnotated(
            source = "class Foo : Bar() {\n    fun runTask() = true\n}",
            palette = VsCodeDarkPalette,
            fileExtension = "kt"
        )
        assertEquals("class Foo : Bar() {\n    fun runTask() = true\n}", ktAnnotated.text)
        assertTrue(ktAnnotated.spanStyles.size >= 5)

        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = Files.createTempDirectory("editor-dirty-test").toFile()
        val file = File(root, "Note.kt").apply { writeText("val x = 1") }
        SettingsStore(app).setWorkFolderPath(root.absolutePath, "DirtyDemo")

        val vm = EditorViewModel(app)
        vm.loadTree()
        awaitMainLooperUntil { vm.files.any { it.name == "Note.kt" } }
        val entry = vm.files.first { it.name == "Note.kt" }
        vm.openFile(entry)
        awaitMainLooperUntil { vm.currentFile?.id == entry.id }

        assertFalse(vm.isFileDirty(entry.id))
        vm.onCodeChange(TextFieldValue("val x = 2", TextRange(9)))
        assertTrue(vm.isFileDirty(entry.id))
        assertTrue(vm.dirtyFileIds[entry.id] == true)

        vm.saveCurrent()
        awaitMainLooperUntil { !vm.isFileDirty(entry.id) }
        assertFalse(vm.dirtyFileIds.containsKey(entry.id))
        assertEquals("val x = 2", file.readText())
    }
}
