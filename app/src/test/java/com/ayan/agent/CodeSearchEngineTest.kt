package com.ayan.agent

import com.ayan.agent.ui.screens.CodeSearchEngine
import com.ayan.agent.ui.screens.EditorFile
import com.ayan.agent.ui.screens.SearchOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeSearchEngineTest {

    private val sampleFile = EditorFile(
        id = "/tmp/Sample.kt",
        name = "Sample.kt",
        path = "src/Sample.kt"
    )

    @Test
    fun findMatchesRespectsCaseWholeWordAndRegex() {
        val text = "foo Foo foobar\nbar foo_1 foo"

        val insensitive = CodeSearchEngine.findMatchesInText(text, SearchOptions("foo", matchCase = false))
        assertEquals(5, insensitive.size)

        val sensitive = CodeSearchEngine.findMatchesInText(text, SearchOptions("foo", matchCase = true))
        assertEquals(4, sensitive.size)

        val wholeWord = CodeSearchEngine.findMatchesInText(
            text,
            SearchOptions("foo", matchCase = true, wholeWord = true)
        )
        assertEquals(2, wholeWord.size)
        assertEquals(1 to 1, wholeWord[0].lineNo to wholeWord[0].colNo)
        assertEquals(2 to 11, wholeWord[1].lineNo to wholeWord[1].colNo)

        val regex = CodeSearchEngine.findMatchesInText(
            text,
            SearchOptions("foo_\\d+", useRegex = true)
        )
        assertEquals(1, regex.size)
        assertEquals("foo_1", text.substring(regex[0].start, regex[0].endExclusive))

        val invalid = CodeSearchEngine.buildRegex(SearchOptions("[unclosed", useRegex = true))
        assertTrue(invalid.isFailure)
    }

    @Test
    fun replaceSingleExpandsCaptureGroupsAndPreserveCase() {
        val text = "user_name = 'Ayan'"
        val opts = SearchOptions("(\\w+)_(\\w+)", useRegex = true)
        val (replaced, range) = CodeSearchEngine.replaceSingle(text, 0, 9, "$2Of$1", opts)
        assertEquals("nameOfuser = 'Ayan'", replaced)
        assertEquals(0, range.start)
        assertEquals("nameOfuser".length, range.end)

        val preserveOpts = SearchOptions("hello", matchCase = false, preserveCase = true)
        val (upper, _) = CodeSearchEngine.replaceSingle("HELLO", 0, 5, "world", preserveOpts)
        assertEquals("WORLD", upper)

        val (title, _) = CodeSearchEngine.replaceSingle("Hello", 0, 5, "world", preserveOpts)
        assertEquals("World", title)
    }

    @Test
    fun replaceAllReturnsExactCountAndRespectsWholeWord() {
        val text = "cat catalog CAT scatter cat"
        val (updated, count) = CodeSearchEngine.replaceAllInText(
            text = text,
            replacement = "dog",
            options = SearchOptions("cat", matchCase = false, wholeWord = true, preserveCase = true)
        )
        assertEquals(3, count)
        assertEquals("dog catalog DOG scatter dog", updated)
    }

    @Test
    fun searchFileWithContextExtractsBeforeAfterAndExactOffsets() {
        val text = "package demo\n    val targetValue = 42\nprintln(targetValue)"
        val hits = CodeSearchEngine.searchFileWithContext(
            file = sampleFile,
            text = text,
            options = SearchOptions("targetValue", matchCase = true),
            maxHitsRemaining = 10
        )
        assertEquals(2, hits.size)

        val first = hits[0]
        assertEquals(2, first.lineNo)
        assertEquals(9, first.colNo)
        assertEquals("package demo", first.beforeLine)
        assertEquals("println(targetValue)", first.afterLine)
        assertEquals("targetValue", text.substring(first.docStartOffset, first.docEndOffset))
        assertEquals(
            "targetValue",
            first.line.substring(first.matchStartInLine, first.matchStartInLine + first.matchLength)
        )
    }

    @Test
    fun globFilterSupportsIncludeAndExcludePatterns() {
        assertTrue(CodeSearchEngine.matchesGlobFilter("src/App.kt", "*.kt,*.py", "build/**"))
        assertTrue(CodeSearchEngine.matchesGlobFilter("scripts/run.py", "*.kt,*.py", "build/**"))
        assertFalse(CodeSearchEngine.matchesGlobFilter("web/index.js", "*.kt,*.py", "build/**"))
        assertFalse(CodeSearchEngine.matchesGlobFilter("build/generated/App.kt", "*.kt", "build/**"))
    }

    @Test
    fun toggleLineCommentWorksForKotlinAndPython() {
        val kt = "val a = 1\nval b = 2"
        val (commented, _) = CodeSearchEngine.toggleLineComment(kt, 0, kt.length, "Main.kt")
        assertEquals("// val a = 1\n// val b = 2", commented)
        val (uncommented, _) = CodeSearchEngine.toggleLineComment(commented, 0, commented.length, "Main.kt")
        assertEquals(kt, uncommented)

        val py = "    x = 1"
        val (pyCommented, _) = CodeSearchEngine.toggleLineComment(py, 0, py.length, "app.py")
        assertEquals("    # x = 1", pyCommented)
        val (pyUncommented, _) = CodeSearchEngine.toggleLineComment(pyCommented, 0, pyCommented.length, "app.py")
        assertEquals(py, pyUncommented)
    }

    @Test
    fun duplicateAndIndentOutdentAndSmartNewlineWork() {
        val dupLine = CodeSearchEngine.duplicateSelectionOrLine("alpha\nbeta", 2, 2)
        assertEquals("alpha\nalpha\nbeta", dupLine.first)

        val dupSel = CodeSearchEngine.duplicateSelectionOrLine("hello", 0, 2)
        assertEquals("hehello", dupSel.first)

        val indented = CodeSearchEngine.indentOrOutdentSelection("a\nb", 0, 3, outdent = false)
        assertEquals("    a\n    b", indented.first)
        val outdented = CodeSearchEngine.indentOrOutdentSelection(indented.first, 0, indented.first.length, outdent = true)
        assertEquals("a\nb", outdented.first)

        val afterBrace = CodeSearchEngine.applySmartNewline("fun f() {", "fun f() {\n", 10)
        assertNotNull(afterBrace)
        assertEquals("fun f() {\n    ", afterBrace!!.first)
        assertEquals(14, afterBrace.second)

        val braceSplit = CodeSearchEngine.applySmartNewline("fun f() {}", "fun f() {\n}", 10)
        assertNotNull(braceSplit)
        assertEquals("fun f() {\n    \n}", braceSplit!!.first)
        assertEquals(14, braceSplit.second)

        assertNull(CodeSearchEngine.applySmartNewline("plain", "plain\n", 6))
    }
}
