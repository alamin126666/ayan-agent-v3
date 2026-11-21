package com.ayan.agent.data

import java.io.File

/**
 * Custom Ayan Agent Aurora Cyber-Shell branding & persistent terminal banner helper.
 * Applies deep obsidian-aurora PTY colors (OSC 10/11/12), suppresses stock Termux MOTD,
 * and ensures `clear`, `cls`, Ctrl+L, and header Clear always restore our custom banner.
 */
object AyanTerminalBanner {

    private const val BASHRC_MARKER = "# ayan-agent-custom-banner"

    /** Clean, mobile-friendly banner lines for fallback/host shell and unit assertions. */
    fun fallbackBannerLines(): List<String> = listOf(
        "╔══════════════════════════════════╗",
        "║   ◆   AYAN AGENT TERMINAL   ◆    ║",
        "║   ◈ AURORA CYBER SHELL • CODE    ║",
        "╠══════════════════════════════════╣",
        "║   DEV  : MD ALAMIN ISLAM         ║",
        "║   TG   : @BDALAMINHACKER         ║",
        "╚══════════════════════════════════╝",
        ""
    )

    /** Builds the standalone POSIX/Bash script sourced by interactive login shells. */
    fun buildShellScript(): String = """
        # Ayan Agent Aurora Cyber-Shell Banner (auto-managed)
        ayan_banner() {
            printf '\033]11;#06040F\007\033]10;#E8F7FF\007\033]12;#00F5D4\007'
            printf '\033[1;38;5;43m╔══════════════════════════════════╗\033[0m\n'
            printf '\033[1;38;5;51m║\033[0m   \033[1;38;5;49m◆\033[0m   \033[1;38;5;87mAYAN AGENT TERMINAL\033[0m   \033[1;38;5;49m◆\033[0m    \033[1;38;5;51m║\033[0m\n'
            printf '\033[1;38;5;141m║\033[0m   \033[38;5;177m◈ AURORA CYBER SHELL • CODE\033[0m    \033[1;38;5;141m║\033[0m\n'
            printf '\033[1;38;5;99m╠══════════════════════════════════╣\033[0m\n'
            printf '\033[1;38;5;141m║\033[0m   \033[1;38;5;221mDEV  : MD ALAMIN ISLAM\033[0m         \033[1;38;5;141m║\033[0m\n'
            printf '\033[1;38;5;51m║\033[0m   \033[1;38;5;50mTG   : @BDALAMINHACKER\033[0m         \033[1;38;5;51m║\033[0m\n'
            printf '\033[1;38;5;43m╚══════════════════════════════════╝\033[0m\n\n'
        }

        clear() {
            command clear 2>/dev/null || printf '\033[2J\033[H'
            ayan_banner
        }

        alias cls='clear'

        case "$-" in
            *i*)
                export PS1='\[\e[38;5;49m\]╭─[\[\e[1;38;5;87m\]alamin@ayan\[\e[0;38;5;49m\]]─[\[\e[38;5;177m\]\w\[\e[0;38;5;49m\]]\n╰─\[\e[1;38;5;50m\]◈❯ \[\e[0m\]'
                if [ -n "${'$'}{BASH_VERSION:-}" ]; then
                    bind -x '"\C-l": "clear"' 2>/dev/null || true
                fi
                if [ -z "${'$'}{_AYAN_BANNER_INITIALIZED:-}" ]; then
                    export _AYAN_BANNER_INITIALIZED=1
                    command clear 2>/dev/null || printf '\033[2J\033[H'
                    ayan_banner
                fi
                ;;
        esac
    """.trimIndent() + "\n"

    /**
     * Installs the custom banner into Termux guest files and disables stock Termux MOTD.
     * Safe to invoke repeatedly and from tests.
     */
    fun installIntoGuest(filesDir: File) {
        val prefixDir = TermuxBootstrap.prefixDir(filesDir)
        val homeDir = TermuxBootstrap.homeDir(filesDir)
        val etcDir = File(prefixDir, "etc").apply { mkdirs() }
        val profileDDir = File(etcDir, "profile.d").apply { mkdirs() }
        homeDir.mkdirs()

        // Suppress stock Termux MOTD / welcome text completely
        runCatching { File(etcDir, "motd").writeText("") }
        runCatching { File(etcDir, "motd-playstore").writeText("") }
        runCatching {
            val motdSh = File(etcDir, "motd.sh")
            if (motdSh.exists()) motdSh.writeText("# suppressed by Ayan Agent\n")
        }
        runCatching { File(homeDir, ".hushlogin").createNewFile() }

        // Install main banner script
        val bannerScript = File(etcDir, "ayan_banner.sh")
        runCatching {
            bannerScript.writeText(buildShellScript())
            bannerScript.setReadable(true, true)
            bannerScript.setExecutable(true, true)
        }

        val guestScriptPath = "${ProotSession.GUEST_PREFIX}/usr/etc/ayan_banner.sh"
        val sourceSnippet = "\n$BASHRC_MARKER\n[ -r \"$guestScriptPath\" ] && . \"$guestScriptPath\"\n"

        // Source from profile.d
        runCatching {
            File(profileDDir, "ayan_banner.sh").writeText(
                "$BASHRC_MARKER\n[ -r \"$guestScriptPath\" ] && . \"$guestScriptPath\"\n"
            )
        }

        // Source idempotently from global bash.bashrc and user .bashrc/.bash_profile
        listOf(
            File(etcDir, "bash.bashrc"),
            File(homeDir, ".bashrc"),
            File(homeDir, ".bash_profile")
        ).forEach { rcFile ->
            runCatching {
                val existing = if (rcFile.exists()) rcFile.readText() else ""
                if (!existing.contains(BASHRC_MARKER)) {
                    rcFile.writeText(existing + sourceSnippet)
                }
            }
        }
    }
}
