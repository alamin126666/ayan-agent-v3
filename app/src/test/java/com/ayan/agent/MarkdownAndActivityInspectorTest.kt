package com.ayan.agent

import com.ayan.agent.data.ActivityStepStatus
import com.ayan.agent.data.AgentActivityStep
import com.ayan.agent.data.FeedItem
import com.ayan.agent.data.FeedKind
import com.ayan.agent.data.formatConsolidatedActivityTitle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import com.ayan.agent.ui.components.MarkdownBlock
import com.ayan.agent.ui.components.extractChatActionLinks
import com.ayan.agent.ui.components.formatInlineMarkdown
import com.ayan.agent.ui.components.parseMarkdownBlocks
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownAndActivityInspectorTest {

    @Test
    fun parseMarkdownBlocksSupportsHeadingsTablesCalloutsListsAndVisualCharts() {
        val sample = """
            # প্রজেক্ট রিপোর্ট

            > [!TIP] দ্রুত টিপস
            > ক্যাশিং চালু থাকলে লোড টাইম কমে।

            | মডিউল | স্ট্যাটাস | স্কোর |
            | --- | --- | --- |
            | Auth | Ready | 95% |
            | Editor | Optimized | 98% |

            - **প্রথম** কাজ সম্পন্ন
            - ~~পুরনো কোড~~ সরানো হয়েছে

            ```chart
            title: পারফরম্যান্স উন্নতি
            Settings: 92%
            Code Editor: 88%
            Terminal: 95%
            ```
        """.trimIndent()

        val blocks = parseMarkdownBlocks(sample)

        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 1 && it.text == "প্রজেক্ট রিপোর্ট" })
        val callout = blocks.filterIsInstance<MarkdownBlock.Callout>().firstOrNull()
        assertEquals("দ্রুত টিপস", callout?.title)
        assertEquals(listOf("ক্যাশিং চালু থাকলে লোড টাইম কমে।"), callout?.lines)

        val table = blocks.filterIsInstance<MarkdownBlock.Table>().firstOrNull()
        assertEquals(listOf("মডিউল", "স্ট্যাটাস", "স্কোর"), table?.headers)
        assertEquals(2, table?.rows?.size)
        assertEquals(listOf("Editor", "Optimized", "98%"), table?.rows?.get(1))

        val list = blocks.filterIsInstance<MarkdownBlock.ListBlock>().firstOrNull()
        assertEquals(2, list?.items?.size)

        val chart = blocks.filterIsInstance<MarkdownBlock.Chart>().firstOrNull()
        assertEquals("পারফরম্যান্স উন্নতি", chart?.title)
        assertEquals(3, chart?.bars?.size)
        assertEquals(95f, chart?.bars?.get(2)?.value)
    }

    @Test
    fun feedItemSafeActivitiesHandlesLegacyGsonWithoutActivitiesField() {
        val legacyJson = """{"kind":"ANSWER","text":"Legacy message","timestamp":12345}"""
        val decoded = Gson().fromJson(legacyJson, FeedItem::class.java)
        assertEquals(FeedKind.ANSWER, decoded.kind)
        assertTrue(decoded.safeActivities().isEmpty())

        val steps = listOf(
            AgentActivityStep(
                id = "1",
                toolName = "read_file",
                title = "Read MainActivity.kt",
                targetFile = "MainActivity.kt",
                folderPath = "app/src",
                status = ActivityStepStatus.DONE
            ),
            AgentActivityStep(
                id = "2",
                toolName = "run_command",
                title = "$ ./test.sh",
                commandOrDetail = "$ ./test.sh",
                output = "Running tests...",
                status = ActivityStepStatus.RUNNING
            )
        )
        val runningSummary = formatConsolidatedActivityTitle(steps)
        assertTrue(runningSummary.contains("2টি ধাপ"))

        val finishedSteps = steps.map { it.copy(status = ActivityStepStatus.DONE) }
        val doneSummary = formatConsolidatedActivityTitle(finishedSteps)
        assertTrue(doneSummary.contains("2/2"))
    }

    @Test
    fun parseMarkdownBlocksSupportsBoxContainersChecklistsAndThinkingCompatibility() {
        val sample = """
            :::success প্রজেক্ট ডেলিভারি
            ধাপ-১ সম্পন্ন হয়েছে ==হাইলাইট== ও <small>নোট</small>
            - [x] ফোল্ডার তৈরি করা হয়েছে
            - [~] ব্যাচ ভেরিফিকেশন চলছে
            - [ ] অতিরিক্ত প্লাগিন
            :::

            :::step ধাপ ২: যাচাই
            > [!SUCCESS] সব ফাইল চেক সম্পন্ন
            > কোনো এরর পাওয়া যায়নি।
            :::
        """.trimIndent()

        val blocks = parseMarkdownBlocks(sample)
        val boxes = blocks.filterIsInstance<MarkdownBlock.BoxCard>()
        assertEquals(2, boxes.size)

        assertEquals("success", boxes[0].variant)
        assertEquals("প্রজেক্ট ডেলিভারি", boxes[0].title)
        val checklist = boxes[0].blocks.filterIsInstance<MarkdownBlock.Checklist>().firstOrNull()
        assertEquals(3, checklist?.items?.size)
        assertTrue(checklist?.items?.get(0)?.checked == true)
        assertTrue(checklist?.items?.get(1)?.inProgress == true)
        assertTrue(checklist?.items?.get(2)?.checked == false && checklist.items[2].inProgress == false)

        assertEquals("step", boxes[1].variant)
        val callout = boxes[1].blocks.filterIsInstance<MarkdownBlock.Callout>().firstOrNull()
        assertEquals("সব ফাইল চেক সম্পন্ন", callout?.title)

        val legacyJson = """{"kind":"ANSWER","text":"Final reply","timestamp":999}"""
        val decoded = Gson().fromJson(legacyJson, FeedItem::class.java)
        assertEquals("", decoded.safeThinkingText())

        val withThinking = FeedItem(kind = FeedKind.ANSWER, text = "Visible", thinkingText = "Deep plan")
        assertEquals("Deep plan", withThinking.safeThinkingText())
    }

    @Test
    fun readmeMarkdownSupportsNestedInlineLocalLinksHtmlAndDeepHeadings() {
        val blocks = parseMarkdownBlocks("###### ছোট হেডিং ######\n<hr/>")
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 6 && it.text == "ছোট হেডিং" })
        assertTrue(blocks.any { it is MarkdownBlock.Divider })

        val nested = formatInlineMarkdown(
            rawInput = "**ধাপ ১: `index.php` ও [README.md](docs/README.md)**<br><strong>সফল</strong> &amp; তৈরি",
            inlineCodeBg = Color.LightGray,
            inlineCodeFg = Color.Black,
            linkColor = Color.Blue
        ).text
        assertTrue(nested.contains("ধাপ ১:"))
        assertTrue(nested.contains("index.php"))
        assertTrue(nested.contains("README.md"))
        assertTrue(nested.contains("সফল & তৈরি"))
        assertTrue(!nested.contains("docs/README.md"))
        assertTrue(!nested.contains("**"))
        assertTrue(!nested.contains("`"))
        assertTrue(!nested.contains("<br>"))
        assertTrue(!nested.contains("<strong>"))
    }

    @Test
    fun mixedBengaliInlineCodeUnderscoreAndAsteriskPreservesShaping() {
        val codeWithSuffix = formatInlineMarkdown(
            rawInput = "`demo`ে ফাইল এবং ==হাইলাইট==টি দেখুন।",
            inlineCodeBg = Color.LightGray,
            inlineCodeFg = Color.Black,
            linkColor = Color.Blue
        ).text
        assertEquals("demoে ফাইল এবং হাইলাইটটি দেখুন।", codeWithSuffix)

        val bengaliUnderscore = formatInlineMarkdown(
            rawInput = "না_টি এবং টি_ও ও _italic_ শব্দ",
            inlineCodeBg = Color.LightGray,
            inlineCodeFg = Color.Black,
            linkColor = Color.Blue
        ).text
        assertTrue(bengaliUnderscore.contains("না_টি"))
        assertTrue(bengaliUnderscore.contains("টি_ও"))
        assertTrue(bengaliUnderscore.contains("italic"))
        assertTrue(!bengaliUnderscore.contains("_italic_"))

        val globAsterisk = formatInlineMarkdown(
            rawInput = "*.php এবং *.html ফাইলে *ধাপ* আছে",
            inlineCodeBg = Color.LightGray,
            inlineCodeFg = Color.Black,
            linkColor = Color.Blue
        ).text
        assertTrue(globAsterisk.contains("*.php এবং *.html"))
        assertTrue(globAsterisk.contains("ধাপ"))
    }

    @Test
    fun diffCardsAndReviewFixBoxesParseForBeforeAfterAndEndOfTaskReviews() {
        val sample = """
            :::fix লগইন বাগ ফিক্স
            সেশন টোকেন যাচাই ঠিক করা হয়েছে।
            :::

            :::diff AuthController.php — আগে বনাম এখন
            Before:
            if (${'$'}token == null) { return true; }
            After:
            if (empty(${'$'}token)) { return false; }
            :::

            ```diff
            --- a/src/App.kt
            +++ b/src/App.kt
            - val timeout = 1000
            + val timeout = 5000
            ```

            :::review
            - [x] সব ফাইল চেক সম্পন্ন
            - [x] Before/After পরিবর্তন যাচাই করা হয়েছে
            :::
        """.trimIndent()

        val blocks = parseMarkdownBlocks(sample)
        val boxes = blocks.filterIsInstance<MarkdownBlock.BoxCard>()
        assertEquals(2, boxes.size)
        assertEquals("fix", boxes[0].variant)
        assertEquals("লগইন বাগ ফিক্স", boxes[0].title)
        assertEquals("review", boxes[1].variant)
        assertEquals("সম্পূর্ণ কাজের রিভিউ", boxes[1].title)

        val diffs = blocks.filterIsInstance<MarkdownBlock.DiffCard>()
        assertEquals(2, diffs.size)
        assertEquals("AuthController.php — আগে বনাম এখন", diffs[0].title)
        assertTrue(diffs[0].lines.any { it.kind == com.ayan.agent.ui.components.DiffLineKind.REMOVED && it.text.contains("return true") })
        assertTrue(diffs[0].lines.any { it.kind == com.ayan.agent.ui.components.DiffLineKind.ADDED && it.text.contains("return false") })

        assertTrue(diffs[1].title.contains("src/App.kt"))
        assertTrue(diffs[1].lines.any { it.kind == com.ayan.agent.ui.components.DiffLineKind.REMOVED && it.text.contains("1000") })
        assertTrue(diffs[1].lines.any { it.kind == com.ayan.agent.ui.components.DiffLineKind.ADDED && it.text.contains("5000") })
    }

    @Test
    fun extractChatActionLinksAndInlineBareUrlLinkingWorkCleanly() {
        val message = """
            ডেভেলপারের সাথে যোগাযোগ করুন: [Telegram @BDALAMINHACKER](https://t.me/BDALAMINHACKER)
            ডকুমেন্টেশন দেখুন: https://developer.android.com/compose।
            পুনরাবৃত্তি: https://t.me/BDALAMINHACKER

            ```bash
            curl https://ignored-inside-code.example.com/test
            ```
        """.trimIndent()

        val links = extractChatActionLinks(message)
        assertEquals(2, links.size)
        assertEquals("Telegram @BDALAMINHACKER", links[0].label)
        assertEquals("https://t.me/BDALAMINHACKER", links[0].url)
        assertEquals("https://developer.android.com/compose", links[1].url)

        val annotated = formatInlineMarkdown(
            rawInput = "ভিজিট করুন https://t.me/BDALAMINHACKER এবং [Docs](https://developer.android.com/compose)।",
            inlineCodeBg = Color.LightGray,
            inlineCodeFg = Color.Black,
            linkColor = Color.Blue
        )
        val urlAnnotations = annotated.getLinkAnnotations(0, annotated.length)
            .mapNotNull { (it.item as? LinkAnnotation.Url)?.url }
        assertEquals(
            listOf("https://t.me/BDALAMINHACKER", "https://developer.android.com/compose"),
            urlAnnotations
        )
    }
}
