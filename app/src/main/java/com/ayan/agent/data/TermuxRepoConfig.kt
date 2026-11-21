package com.ayan.agent.data

import java.io.File
import java.nio.file.Files

/**
 * Configures and auto-heals Termux's `pkg` / `apt` mirror selection and
 * non-interactive dpkg defaults inside the guest `$PREFIX`.
 *
 * Stock Termux bootstraps can ship without `$PREFIX/etc/termux/chosen_mirrors`
 * initialized, causing `pkg` to warn "No mirror or mirror group selected" and
 * fall back to stale community mirrors (such as `mirrors.sau.edu.cn`) whose
 * outdated package indexes conflict with libraries bundled in the bootstrap
 * (e.g. `ncurses`). Pinning `chosen_mirrors` to `mirrors/default` and routing
 * stale/empty `sources.list` entries to Termux's official Cloudflare CDN ensures
 * `pkg` and `apt` behave identically to a freshly configured Termux install.
 */
object TermuxRepoConfig {

    const val OFFICIAL_MAIN_MIRROR = "https://packages-cf.termux.dev/apt/termux-main"
    const val OFFICIAL_ROOT_MIRROR = "https://packages-cf.termux.dev/apt/termux-root"
    const val OFFICIAL_X11_MIRROR = "https://packages-cf.termux.dev/apt/termux-x11"

    private val STALE_MIRROR_HOSTS = listOf(
        "mirrors.sau.edu.cn",
        "dl.bintray.com",
        "termux.net"
    )

    fun ensureHealthyConfig(filesDir: File) {
        val prefix = TermuxBootstrap.prefixDir(filesDir)
        if (!prefix.exists()) return

        // 1. Ensure standard apt/dpkg directories exist
        File(prefix, "var/lib/apt/lists/partial").mkdirs()
        File(prefix, "var/cache/apt/archives/partial").mkdirs()
        File(prefix, "var/lib/dpkg/updates").mkdirs()
        File(prefix, "var/lib/dpkg/info").mkdirs()

        // 2. Ensure etc/termux/mirrors/default exists and is healthy
        val termuxEtc = File(prefix, "etc/termux").apply { mkdirs() }
        val mirrorsDir = File(termuxEtc, "mirrors").apply { mkdirs() }
        val defaultMirror = File(mirrorsDir, "default")
        val defaultMirrorText = runCatching {
            if (defaultMirror.exists()) defaultMirror.readText() else ""
        }.getOrDefault("")
        if (!defaultMirror.exists() ||
            defaultMirrorText.isBlank() ||
            STALE_MIRROR_HOSTS.any { defaultMirrorText.contains(it, ignoreCase = true) }
        ) {
            runCatching {
                defaultMirror.writeText(
                    """
                    # This file is sourced by pkg
                    WEIGHT=1
                    MAIN="$OFFICIAL_MAIN_MIRROR"
                    ROOT="$OFFICIAL_ROOT_MIRROR"
                    X11="$OFFICIAL_X11_MIRROR"
                    """.trimIndent() + "\n"
                )
            }
        }

        // 3. Heal sources.list if missing, blank, or pointing to a stale/broken mirror
        val aptEtc = File(prefix, "etc/apt").apply { mkdirs() }
        val sourcesList = File(aptEtc, "sources.list")
        val existingSources = runCatching {
            if (sourcesList.exists()) sourcesList.readText() else ""
        }.getOrDefault("")
        val hasActiveDebLine = existingSources.lineSequence()
            .map { it.trim() }
            .any { it.startsWith("deb ") }
        val hasStaleMirror = STALE_MIRROR_HOSTS.any {
            existingSources.contains(it, ignoreCase = true)
        }
        var repairedMirror = false

        if (!sourcesList.exists() || !hasActiveDebLine || hasStaleMirror) {
            runCatching {
                sourcesList.writeText(
                    "# The main termux repository, with cloudflare cache\n" +
                        "deb $OFFICIAL_MAIN_MIRROR stable main\n"
                )
                repairedMirror = true
            }
        }

        // Heal any additional repo lists (e.g. root-repo, x11-repo, tur-repo) referencing stale mirrors
        val sourcesListD = File(aptEtc, "sources.list.d")
        if (sourcesListD.isDirectory) {
            sourcesListD.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".list") }
                ?.forEach { listFile ->
                    runCatching {
                        var content = listFile.readText()
                        var changed = false
                        for (badHost in STALE_MIRROR_HOSTS) {
                            if (content.contains(badHost, ignoreCase = true)) {
                                content = content
                                    .replace(
                                        Regex("https?://$badHost/termux/apt", RegexOption.IGNORE_CASE),
                                        "https://packages-cf.termux.dev/apt"
                                    )
                                    .replace(
                                        Regex("https?://$badHost/termux", RegexOption.IGNORE_CASE),
                                        "https://packages-cf.termux.dev/apt"
                                    )
                                    .replace(badHost, "packages-cf.termux.dev", ignoreCase = true)
                                changed = true
                            }
                        }
                        if (changed) {
                            listFile.writeText(content)
                            repairedMirror = true
                        }
                    }
                }
        }

        // 4. Pin chosen_mirrors -> mirrors/default if missing, broken symlink, or stale
        val chosenMirrors = File(termuxEtc, "chosen_mirrors")
        val chosenPath = chosenMirrors.toPath()
        val chosenValid = Files.exists(chosenPath) && !isChosenMirrorStale(chosenMirrors)
        if (!chosenValid || repairedMirror) {
            runCatching {
                if (Files.isSymbolicLink(chosenPath) || chosenMirrors.exists()) {
                    chosenMirrors.delete()
                }
                Files.createSymbolicLink(chosenPath, File("mirrors/default").toPath())
            }.onFailure {
                runCatching { defaultMirror.copyTo(chosenMirrors, overwrite = true) }
            }
        }

        // 5. Purge stale cached apt indexes when a broken mirror was replaced
        val aptListsDir = File(prefix, "var/lib/apt/lists")
        if (aptListsDir.isDirectory) {
            val hasStaleIndex = aptListsDir.listFiles()?.any { f ->
                f.isFile && STALE_MIRROR_HOSTS.any { host -> f.name.contains(host, ignoreCase = true) }
            } == true
            if (repairedMirror || hasStaleIndex) {
                aptListsDir.listFiles()?.forEach { entry ->
                    if (entry.isFile && entry.name != "lock") {
                        runCatching { entry.delete() }
                    } else if (entry.isDirectory && entry.name == "partial") {
                        entry.listFiles()?.forEach { p -> runCatching { p.delete() } }
                    }
                }
            }
        }

        // 6. Preserve customized configs (such as Ayan banner in bash.bashrc), prevent
        //    interactive dpkg conffile prompts, and always show fancy % progress bars in Terminal.
        val aptConfD = File(aptEtc, "apt.conf.d").apply { mkdirs() }
        val ayanConf = File(aptConfD, "99ayan-termux.conf")
        val existingConf = runCatching { if (ayanConf.exists()) ayanConf.readText() else "" }.getOrDefault("")
        if (!ayanConf.exists() || !existingConf.contains("Dpkg::Progress-Fancy")) {
            runCatching {
                ayanConf.writeText(
                    """
                    Dpkg::Options {
                        "--force-confdef";
                        "--force-confold";
                    };
                    Dpkg::Progress-Fancy "1";
                    APT::Color "1";
                    """.trimIndent() + "\n"
                )
            }
        }
    }

    private fun isChosenMirrorStale(chosen: File): Boolean {
        return runCatching {
            val path = chosen.toPath()
            if (!chosen.exists() && !Files.isSymbolicLink(path)) return false
            val target = if (Files.isSymbolicLink(path)) {
                val linkTarget = Files.readSymbolicLink(path).toFile()
                if (linkTarget.isAbsolute) linkTarget else File(chosen.parentFile, linkTarget.path)
            } else {
                chosen
            }
            if (!target.exists()) return true
            if (target.isFile) {
                val txt = target.readText()
                STALE_MIRROR_HOSTS.any { txt.contains(it, ignoreCase = true) }
            } else {
                false
            }
        }.getOrDefault(false)
    }
}
