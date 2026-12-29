package com.example.data.local

import com.example.data.model.SourceType

/**
 * Curated, actively maintained Turnip / AdrenoTools driver sources for portable emulation handhelds.
 * Specifically targets Ayn Thor (Snapdragon 8 Gen 2 / Adreno 740, Lite: Snapdragon 865 / Adreno 650)
 * as well as newer Adreno 8xx builds.
 *
 * Includes Atom RSS feeds as both standalone RSS entries and automatic rate-limit fallbacks
 * for GitHub API sources.
 */
object DefaultSources {
    val builtIn: List<DriverSourceEntity> = listOf(
        DriverSourceEntity(
            id = "gh_k11mch1_adreno",
            name = "K11MCH1 AdrenoTools",
            maintainer = "K11MCH1",
            url = "https://api.github.com/repos/K11MCH1/AdrenoToolsDrivers/releases?per_page=15",
            fallbackRssUrl = "https://github.com/K11MCH1/AdrenoToolsDrivers/releases.atom",
            type = SourceType.GITHUB.name,
            description = "Primary stable community Mesa Turnip builds with broad emulator compatibility.",
            archHint = "A6xx · A7xx · A8xx",
            recommendedForThor = true,
            enabled = true,
            isBuiltIn = true,
            sortOrder = 10
        ),
        DriverSourceEntity(
            id = "gh_mrpurple_turnip",
            name = "MrPurple Purple-Turnip",
            maintainer = "MrPurple666",
            url = "https://api.github.com/repos/MrPurple666/purple-turnip/releases?per_page=15",
            fallbackRssUrl = "https://github.com/MrPurple666/purple-turnip/releases.atom",
            type = SourceType.GITHUB.name,
            description = "Performance-tuned Turnip builds favored for Snapdragon 8 Gen 2 (Adreno 740) handhelds.",
            archHint = "A6xx · A7xx · A8xx",
            recommendedForThor = true,
            enabled = true,
            isBuiltIn = true,
            sortOrder = 20
        ),
        DriverSourceEntity(
            id = "gh_stevenmxz_adreno",
            name = "StevenMXZ Adreno-Tools",
            maintainer = "StevenMXZ",
            url = "https://api.github.com/repos/StevenMXZ/Adreno-Tools-Drivers/releases?per_page=15",
            fallbackRssUrl = "https://github.com/StevenMXZ/Adreno-Tools-Drivers/releases.atom",
            type = SourceType.GITHUB.name,
            description = "Frequent automated CI Mesa Turnip packages with stability and rendering fixes.",
            archHint = "A6xx · A7xx · A8xx",
            recommendedForThor = true,
            enabled = true,
            isBuiltIn = true,
            sortOrder = 30
        ),
        DriverSourceEntity(
            id = "gh_whitebelyash_adreno",
            name = "Whitebelyash AdrenoTools",
            maintainer = "whitebelyash",
            url = "https://api.github.com/repos/whitebelyash/AdrenoToolsDrivers/releases?per_page=12",
            fallbackRssUrl = "https://github.com/whitebelyash/AdrenoToolsDrivers/releases.atom",
            type = SourceType.GITHUB.name,
            description = "Bleeding-edge upstream Mesa Turnip CI builds including experimental A7xx/A8xx patches.",
            archHint = "A7xx · A8xx",
            recommendedForThor = true,
            enabled = true,
            isBuiltIn = true,
            sortOrder = 40
        ),
        DriverSourceEntity(
            id = "gh_winnative_drivers",
            name = "WinNative-Emu Drivers",
            maintainer = "WinNative-Emu",
            url = "https://api.github.com/repos/WinNative-Emu/Drivers/releases?per_page=12",
            fallbackRssUrl = "https://github.com/WinNative-Emu/Drivers/releases.atom",
            type = SourceType.GITHUB.name,
            description = "WN-Turnip packages tuned for modern Switch and PC emulation layers (Eden, Winlator).",
            archHint = "A7xx · A8xx",
            recommendedForThor = false,
            enabled = true,
            isBuiltIn = true,
            sortOrder = 50
        ),
        DriverSourceEntity(
            id = "gh_justcallmejade_mesa",
            name = "JustCallMeJade Mesa CI",
            maintainer = "JustCallMeJade",
            url = "https://api.github.com/repos/JustCallMeJade/Drivers_Android_Mesa/releases?per_page=12",
            fallbackRssUrl = "https://github.com/JustCallMeJade/Drivers_Android_Mesa/releases.atom",
            type = SourceType.GITHUB.name,
            description = "Automated Mesa Android Turnip CI builds compiled straight from upstream commits.",
            archHint = "A6xx · A7xx",
            recommendedForThor = false,
            enabled = true,
            isBuiltIn = true,
            sortOrder = 60
        ),
        DriverSourceEntity(
            id = "gh_k11mch1_winlator",
            name = "K11MCH1 Winlator Turnip",
            maintainer = "K11MCH1",
            url = "https://api.github.com/repos/K11MCH1/WinlatorTurnipDrivers/releases?per_page=10",
            fallbackRssUrl = "https://github.com/K11MCH1/WinlatorTurnipDrivers/releases.atom",
            type = SourceType.GITHUB.name,
            description = "Winlator-specific Turnip driver archives packaged separately from standard AdrenoTools.",
            archHint = "Winlator · A7xx",
            recommendedForThor = false,
            enabled = true,
            isBuiltIn = true,
            sortOrder = 70
        ),
        DriverSourceEntity(
            id = "rss_k11mch1_atom",
            name = "K11MCH1 Releases Atom",
            maintainer = "K11MCH1",
            url = "https://github.com/K11MCH1/AdrenoToolsDrivers/releases.atom",
            fallbackRssUrl = "",
            type = SourceType.RSS.name,
            description = "Rate-limit-free Atom feed tracking new K11MCH1 AdrenoTools release notes.",
            archHint = "RSS · A6xx/A7xx",
            recommendedForThor = false,
            enabled = false,
            isBuiltIn = true,
            sortOrder = 80
        ),
        DriverSourceEntity(
            id = "rss_mrpurple_atom",
            name = "MrPurple Releases Atom",
            maintainer = "MrPurple666",
            url = "https://github.com/MrPurple666/purple-turnip/releases.atom",
            fallbackRssUrl = "",
            type = SourceType.RSS.name,
            description = "Rate-limit-free Atom feed tracking MrPurple unified Turnip releases.",
            archHint = "RSS · A6xx/A7xx",
            recommendedForThor = false,
            enabled = false,
            isBuiltIn = true,
            sortOrder = 90
        )
    )
}
