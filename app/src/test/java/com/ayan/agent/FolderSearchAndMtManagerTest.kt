package com.ayan.agent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ayan.agent.data.FileSearchAndCreationHelper
import com.ayan.agent.data.WorkspaceTools
import com.ayan.agent.data.provider.ApiLimitException
import com.ayan.agent.data.provider.NetworkResilience
import com.ayan.agent.mtmanager.MtCompareStatus
import com.ayan.agent.mtmanager.MtDiffOp
import com.ayan.agent.mtmanager.MtManagerEngine
import com.ayan.agent.mtmanager.MtPaneLocation
import com.ayan.agent.mtmanager.MtSortBy
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FolderSearchAndMtManagerTest {

    @Test
    fun folderCreationValidationAndNestedCreationWork() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.cacheDir, "folder_create_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            // Simple & nested folder creation
            val nested = FileSearchAndCreationHelper.createFolderSafe(
                parentDir = root,
                rawName = "projects/MyNewFolder",
                hasStorageAccess = true
            )
            assertTrue(nested.success)
            assertFalse(nested.alreadyExisted)
            assertTrue(nested.folder?.isDirectory == true)

            // Re-creating existing folder reports alreadyExisted = true cleanly
            val dup = FileSearchAndCreationHelper.createFolderSafe(
                parentDir = root,
                rawName = "projects/MyNewFolder",
                hasStorageAccess = true
            )
            assertTrue(dup.success)
            assertTrue(dup.alreadyExisted)

            // File collision check
            File(root, "occupied.txt").writeText("data")
            val collision = FileSearchAndCreationHelper.createFolderSafe(
                parentDir = root,
                rawName = "occupied.txt",
                hasStorageAccess = true
            )
            assertFalse(collision.success)
            assertTrue(collision.errorMessage.isNotBlank())

            // Invalid name checks
            assertFalse(FileSearchAndCreationHelper.createFolderSafe(root, "   ", true).success)
            assertFalse(FileSearchAndCreationHelper.createFolderSafe(root, "../escape", true).success)
            assertFalse(FileSearchAndCreationHelper.createFolderSafe(root, "bad:name*", true).success)

            // Scoped storage missing permission diagnostic
            val sdSimulated = File("/sdcard/Download")
            val noPerm = FileSearchAndCreationHelper.createFolderSafe(
                parentDir = sdSimulated,
                rawName = "TestFolder",
                hasStorageAccess = false
            )
            if (sdSimulated.exists() && sdSimulated.isDirectory) {
                assertFalse(noPerm.success)
                assertTrue(noPerm.needsStoragePermission)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun recursiveFolderAndFileSearchIsStrictlyCaseInsensitive() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.cacheDir, "search_ci_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val nestedUpper = File(root, "clients/bd-alamin-WINGO-firebase").apply { mkdirs() }
            val deepMixed = File(root, "archive/2026/WiNgO_App").apply { mkdirs() }
            val lower = File(root, "wingo_bot").apply { mkdirs() }
            File(nestedUpper, "MainConfig.kt").writeText("object MainConfig")
            File(deepMixed, "wingo_helper.py").writeText("print('hi')")
            assertTrue(lower.isDirectory)

            // Lowercase query finds mixed/uppercase folders recursively
            val lowerQueryMatches = FileSearchAndCreationHelper.searchRecursiveCaseInsensitive(
                rootDir = root,
                query = "wingo",
                includeFiles = false,
                includeDirs = true
            )
            val matchedDirNames = lowerQueryMatches.map { it.file.name }.toSet()
            assertTrue(matchedDirNames.contains("bd-alamin-WINGO-firebase"))
            assertTrue(matchedDirNames.contains("WiNgO_App"))
            assertTrue(matchedDirNames.contains("wingo_bot"))

            // Uppercase query finds lowercase files & folders
            val upperQueryMatches = FileSearchAndCreationHelper.searchRecursiveCaseInsensitive(
                rootDir = root,
                query = "WINGO",
                includeFiles = true,
                includeDirs = true
            )
            val matchedNames = upperQueryMatches.map { it.file.name }.toSet()
            assertTrue(matchedNames.contains("wingo_bot"))
            assertTrue(matchedNames.contains("wingo_helper.py"))
            assertTrue(matchedNames.contains("bd-alamin-WINGO-firebase"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun workspaceToolsSupportsCaseInsensitivePathsAndFolderGlob(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.cacheDir, "ws_ci_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            File(root, "projects/BD-WINGO-App/src").mkdirs()
            File(root, "projects/BD-WINGO-App/src/AppCore.kt").writeText("class AppCore\n")

            val readCi = WorkspaceTools.executeTool(
                app,
                root.absolutePath,
                null,
                "read_file",
                """{"path":"PROJECTS/bd-wingo-app/SRC/appcore.kt"}"""
            )
            assertTrue(readCi.success)
            assertTrue(readCi.outputForModel.contains("class AppCore"))

            val globRes = WorkspaceTools.executeTool(
                app,
                root.absolutePath,
                null,
                "glob_files",
                """{"pattern":"*wingo*"}"""
            )
            assertTrue(globRes.success)
            assertTrue(globRes.outputForModel.contains("BD-WINGO-App/"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun networkResilienceClassifiesTransientVsFatalErrorsProperly() {
        assertTrue(NetworkResilience.isTransientNetworkException(SocketTimeoutException("timeout")))
        assertTrue(NetworkResilience.isTransientNetworkException(SocketException("Software caused connection abort")))
        assertTrue(NetworkResilience.isTransientNetworkException(UnknownHostException("api.example.com")))
        assertTrue(NetworkResilience.isTransientNetworkException(ConnectException("refused")))
        assertTrue(NetworkResilience.isTransientNetworkException(SSLException("Connection reset by peer")))
        assertTrue(NetworkResilience.isTransientNetworkException(EOFException("unexpected end")))
        assertTrue(NetworkResilience.isTransientNetworkException(ApiLimitException(502, "Bad Gateway")))
        assertTrue(NetworkResilience.isTransientNetworkException(ApiLimitException(503, "Service Unavailable")))

        assertFalse(NetworkResilience.isTransientNetworkException(CancellationException("user cancelled")))
        assertFalse(NetworkResilience.isTransientNetworkException(ApiLimitException(401, "Unauthorized")))
        assertFalse(NetworkResilience.isTransientNetworkException(IllegalArgumentException("bad argument")))
    }

    @Test
    fun mtManagerEngineFileOpsCompareZipDiffAndHexWorkEndToEnd() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.cacheDir, "mt_engine_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val leftDir = File(root, "left").apply { mkdirs() }
            val rightDir = File(root, "right").apply { mkdirs() }

            // Create file & folder
            assertTrue(MtManagerEngine.createFolder(leftDir, "sub").success)
            assertTrue(MtManagerEngine.createFile(leftDir, "alpha.txt").success)
            assertTrue(MtManagerEngine.createFile(leftDir, "beta.txt").success)
            File(leftDir, "alpha.txt").writeText("line1\nline2\nline3\n")
            File(leftDir, "beta.txt").writeText("shared content")
            File(rightDir, "beta.txt").writeText("shared content")
            File(rightDir, "alpha.txt").writeText("line1\nchanged\nline3\nextra\n")
            File(rightDir, "only_right.log").writeText("log")

            // Directory comparison
            val (leftCmp, rightCmp) = MtManagerEngine.compareDirectories(leftDir, rightDir)
            assertEquals(MtCompareStatus.ONLY_LEFT, leftCmp[File(leftDir, "sub").absolutePath])
            assertEquals(MtCompareStatus.SAME, leftCmp[File(leftDir, "beta.txt").absolutePath])
            assertEquals(MtCompareStatus.DIFFERENT, leftCmp[File(leftDir, "alpha.txt").absolutePath])
            assertEquals(MtCompareStatus.ONLY_RIGHT, rightCmp[File(rightDir, "only_right.log").absolutePath])

            // Text Diff
            val diff = MtManagerEngine.computeTextDiff(
                File(leftDir, "alpha.txt").readText(),
                File(rightDir, "alpha.txt").readText()
            )
            assertTrue(diff.any { it.op == MtDiffOp.REMOVED && it.text == "line2" })
            assertTrue(diff.any { it.op == MtDiffOp.ADDED && it.text == "changed" })
            assertTrue(diff.any { it.op == MtDiffOp.ADDED && it.text == "extra" })

            // Copy & Move & Rename & Batch Rename
            val listLeft = MtManagerEngine.listPaneItems(
                MtPaneLocation.Directory(leftDir),
                MtSortBy.NAME,
                ascending = true,
                showHidden = false
            )
            val betaItem = listLeft.items.first { it.name == "beta.txt" }
            val subDest = File(root, "dest_copy").apply { mkdirs() }
            assertTrue(MtManagerEngine.copyItems(listOf(betaItem), subDest).success)
            assertTrue(File(subDest, "beta.txt").exists())

            val batchItems = listLeft.items.filter { !it.isUpEntry && !it.isDirectory }
            val previews = MtManagerEngine.previewBatchRename(
                items = batchItems,
                findPattern = "",
                replaceWith = "",
                prefix = "v2_",
                suffix = "",
                useRegex = false,
                ignoreCase = true
            )
            assertEquals(2, previews.count { it.changed && !it.conflict })
            assertTrue(MtManagerEngine.applyBatchRename(previews).success)
            assertTrue(File(leftDir, "v2_alpha.txt").exists())

            // ZIP create, browse, edit entry, delete entry, extract + Zip Slip protection
            val zipFile = File(root, "bundle.zip")
            assertTrue(
                MtManagerEngine.createZip(
                    listOf(File(leftDir, "v2_alpha.txt"), File(leftDir, "v2_beta.txt")),
                    zipFile
                ).success
            )
            val zipListing = MtManagerEngine.listPaneItems(
                MtPaneLocation.Archive(zipFile),
                MtSortBy.NAME,
                ascending = true,
                showHidden = false
            )
            assertEquals(2, zipListing.fileCount)
            val readEntry = MtManagerEngine.readArchiveEntryText(zipFile, "v2_alpha.txt")
            assertTrue(readEntry.getOrThrow().contains("line1"))
            assertTrue(MtManagerEngine.updateArchiveTextEntry(zipFile, "v2_alpha.txt", "updated zip line").success)
            assertEquals("updated zip line", MtManagerEngine.readArchiveEntryText(zipFile, "v2_alpha.txt").getOrThrow())

            // Zip Slip craft & verify safe extraction skips traversal
            val slipZip = File(root, "slip.zip")
            ZipOutputStream(FileOutputStream(slipZip)).use { zos ->
                zos.putNextEntry(ZipEntry("../../evil.txt"))
                zos.write("bad".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("safe.txt"))
                zos.write("good".toByteArray())
                zos.closeEntry()
            }
            val extractTarget = File(root, "extracted").apply { mkdirs() }
            val extRes = MtManagerEngine.extractArchive(slipZip, extractTarget)
            assertTrue(extRes.success)
            assertTrue(File(extractTarget, "safe.txt").exists())
            assertFalse(File(root, "evil.txt").exists())

            // Checksums & Hex Editor
            val props = MtManagerEngine.computeFileProperties(
                MtManagerEngine.listPaneItems(
                    MtPaneLocation.Directory(extractTarget),
                    MtSortBy.NAME,
                    true,
                    false
                ).items.first { it.name == "safe.txt" }
            )
            assertEquals(64, props.sha256.length)
            assertEquals(32, props.md5.length)
            assertEquals(8, props.crc32.length)

            val binFile = File(root, "payload.bin").apply {
                writeBytes(byteArrayOf(0x7F, 0x45, 0x4C, 0x46, 0x01, 0x02, 0x03, 0x04))
            }
            val hexWin = MtManagerEngine.loadHexWindow(binFile, 0L, 16).getOrThrow()
            assertEquals(8, hexWin.bytes.size)
            val pat = MtManagerEngine.parseHexBytes("4C 46 01")
            assertNotNull(pat)
            assertEquals(2L, MtManagerEngine.searchBytesInFile(binFile, pat!!, 0L))
            assertTrue(MtManagerEngine.patchHexBytes(binFile, 4L, byteArrayOf(0xAA.toByte(), 0xBB.toByte())).success)
            val patched = MtManagerEngine.loadHexWindow(binFile, 4L, 2).getOrThrow()
            assertArrayEquals(byteArrayOf(0xAA.toByte(), 0xBB.toByte()), patched.bytes)
        } finally {
            root.deleteRecursively()
        }
    }
}
