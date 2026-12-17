package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.ApkIntegrityHelper
import com.example.data.AppLanguage
import com.example.data.AppPreferences
import com.example.model.CacheCleanResult
import com.example.model.CleanOutcome
import com.example.model.ClosedBackgroundApp
import com.example.model.RamAppCloseStatus
import com.example.model.RamCleanResult
import com.example.ui.BlueCleanBottomBar
import com.example.ui.BlueCleanTab
import com.example.ui.FunctionsSubTab
import com.example.ui.WelcomeScreen
import com.example.ui.components.AppFunctionsDialog
import com.example.ui.components.AppFunctionsPage
import com.example.ui.components.AppFunctionsSectionCard
import com.example.ui.components.CleanResultCard
import com.example.ui.components.DonateDialog
import com.example.ui.components.RamClosingDialog
import com.example.ui.components.VirusTotalVerificationCard
import com.example.ui.theme.BlueCleanTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "es")
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appName_matchesBlueClean() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("BlueClean", appName)
    }

    @Test
    fun appPreferences_switchesLanguageAndPersistsBlackTheme() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppPreferences.setBlackThemeEnabled(context, true)
        assertTrue(AppPreferences.isBlackThemeEnabled(context))

        AppPreferences.setAppLanguage(context, AppLanguage.ENGLISH)
        assertEquals(AppLanguage.ENGLISH, AppPreferences.getAppLanguage(context))
        val enContext = AppPreferences.wrapContextWithLocale(context)
        assertEquals("Clean", enContext.getString(R.string.nav_tab_clean))
        assertEquals("Settings", enContext.getString(R.string.functions_subtab_settings))

        AppPreferences.setAppLanguage(context, AppLanguage.SPANISH)
        assertEquals(AppLanguage.SPANISH, AppPreferences.getAppLanguage(context))
        val esContext = AppPreferences.wrapContextWithLocale(context)
        assertEquals("Limpiar", esContext.getString(R.string.nav_tab_clean))
        assertEquals("Ajustes", esContext.getString(R.string.functions_subtab_settings))
        AppPreferences.setBlackThemeEnabled(context, false)
    }

    @Test
    fun welcomeScreen_displaysTitleAndStartButton() {
        composeRule.setContent {
            BlueCleanTheme {
                WelcomeScreen(onStartClick = {})
            }
        }

        composeRule.onNodeWithText("BlueClean").assertIsDisplayed()
        composeRule.onNodeWithTag("welcome_start_button").assertIsDisplayed()
    }

    @Test
    fun donateDialog_displaysDetailsAndCopiesAlias() {
        composeRule.setContent {
            BlueCleanTheme {
                DonateDialog(onDismiss = {})
            }
        }

        composeRule.onNodeWithText("Mercado Pago").assertIsDisplayed()
        composeRule.onNodeWithText("Juan Lorenzo Tomas").assertDoesNotExist()
        composeRule.onNodeWithText("juanpalo78").assertIsDisplayed()

        composeRule.onNodeWithTag("copy_alias_button").performClick()

        composeRule.onNodeWithText("¡Alias copiado!").assertIsDisplayed()
    }

    @Test
    fun appFunctionsSection_expandsToExplainAppFeatures() {
        composeRule.setContent {
            BlueCleanTheme {
                AppFunctionsSectionCard()
            }
        }

        composeRule.onNodeWithTag("app_functions_section_card").assertIsDisplayed()
        composeRule.onNodeWithText("¿Qué hace BlueClean en tu celu?").assertIsDisplayed()

        composeRule.onNodeWithTag("app_functions_section_card").performClick()

        composeRule.onNodeWithText("Limpieza de caché (Botón de escoba)").assertIsDisplayed()
        composeRule.onNodeWithText("Liberar RAM (Ventanas recientes)").assertIsDisplayed()
    }

    @Test
    fun appFunctionsDialog_displaysExplanations() {
        composeRule.setContent {
            BlueCleanTheme {
                AppFunctionsDialog(onDismiss = {})
            }
        }

        composeRule.onNodeWithText("¿Qué hace cada función?").assertIsDisplayed()
        composeRule.onNodeWithText("Limpieza de caché (Botón de escoba)").assertIsDisplayed()
        composeRule.onNodeWithText("Recordatorio cada 5 días").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("close_functions_dialog_button").assertIsDisplayed()
    }

    @Test
    fun bottomBar_displaysThreeTabsAndSwitchesSelection() {
        var selectedTab = BlueCleanTab.CLEAN
        composeRule.setContent {
            BlueCleanTheme {
                BlueCleanBottomBar(
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                )
            }
        }

        composeRule.onNodeWithTag("main_bottom_navigation_bar").assertIsDisplayed()
        composeRule.onNodeWithText("Limpiar").assertIsDisplayed()
        composeRule.onNodeWithText("Duplicados").assertIsDisplayed()
        composeRule.onNodeWithText("Funciones").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_duplicates").performClick()
        assertEquals(BlueCleanTab.DUPLICATES, selectedTab)

        composeRule.onNodeWithTag("nav_tab_functions").performClick()
        assertEquals(BlueCleanTab.FUNCTIONS, selectedTab)
    }

    @Test
    fun appFunctionsPage_switchesAcrossAboutSettingsAndVirusTotalSubPages() {
        var subTab by mutableStateOf(FunctionsSubTab.ABOUT)
        var blackTheme by mutableStateOf(false)
        var selectedLang by mutableStateOf(AppLanguage.SPANISH)

        composeRule.setContent {
            BlueCleanTheme(isBlackTheme = blackTheme) {
                AppFunctionsPage(
                    selectedSubTab = subTab,
                    onSubTabSelected = { subTab = it },
                    isBlackTheme = blackTheme,
                    onBlackThemeChange = { blackTheme = it },
                    selectedLanguage = selectedLang,
                    onLanguageSelected = { selectedLang = it },
                    onOpenDonate = {},
                )
            }
        }

        composeRule.onNodeWithTag("functions_subtab_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("functions_page_list").assertIsDisplayed()
        composeRule.onNodeWithText("Limpieza de caché (Botón de escoba)").assertIsDisplayed()
        composeRule.onNodeWithTag("functions_page_list")
            .performScrollToNode(hasTestTag("functions_page_donate_button"))
        composeRule.onNodeWithTag("functions_page_donate_button").assertIsDisplayed()

        composeRule.onNodeWithTag("functions_subtab_settings").performClick()
        composeRule.onNodeWithTag("functions_settings_page").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_black_theme_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_lang_es_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_lang_en_button").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_black_theme_switch").performClick()
        assertTrue(blackTheme)

        composeRule.onNodeWithTag("settings_lang_en_button").performClick()
        assertEquals(AppLanguage.ENGLISH, selectedLang)

        composeRule.onNodeWithTag("functions_subtab_virustotal").performClick()
        composeRule.onNodeWithTag("functions_virustotal_page").assertIsDisplayed()
        composeRule.onNodeWithTag("apk_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("apk_save_copy_button").assertIsDisplayed()
        composeRule.onNodeWithTag("functions_virustotal_page")
            .performScrollToNode(hasTestTag("virustotal_upload_button"))
        composeRule.onNodeWithTag("virustotal_upload_button").assertIsDisplayed()
    }

    @Test
    fun apkIntegrityHelper_duplicatesApkAndBuildsVirusTotalUrls() {
        val sampleFile = File.createTempFile("blueclean_test", ".apk").apply {
            writeText("blueclean-apk-bytes")
            deleteOnExit()
        }
        val destDir = File(sampleFile.parentFile, "dup_out_${System.nanoTime()}").apply {
            deleteOnExit()
        }
        val copied = ApkIntegrityHelper.duplicateFileToDir(
            sourceFile = sampleFile,
            targetDir = destDir,
            fileName = "BlueClean-copy.apk",
        )
        assertNotNull(copied)
        assertEquals("blueclean-apk-bytes", copied!!.readText())

        val sha = ApkIntegrityHelper.computeFileSha256(sampleFile)!!
        assertEquals(64, sha.length)
        assertEquals("https://www.virustotal.com/gui/home/upload", ApkIntegrityHelper.VIRUSTOTAL_UPLOAD_URL)
        assertEquals(
            "https://www.virustotal.com/gui/file/$sha",
            ApkIntegrityHelper.buildVirusTotalFileUrl(sha),
        )

        composeRule.setContent {
            BlueCleanTheme {
                VirusTotalVerificationCard(overrideSha256 = sha)
            }
        }

        composeRule.onNodeWithTag("virustotal_upload_button").assertIsDisplayed()
        composeRule.onNodeWithText(sha).assertIsDisplayed()
        composeRule.onNodeWithTag("virustotal_copy_sha_button").performClick()
        composeRule.onNodeWithText("¡SHA-256 copiado!").assertIsDisplayed()
        composeRule.onNodeWithTag("virustotal_open_button").assertIsDisplayed()
    }

    @Test
    fun cleanResultCard_displaysApproximateFreedSpace() {
        val result = CacheCleanResult(
            outcome = CleanOutcome.SUCCESS,
            freedBytes = 250L * 1024L * 1024L,
            freeSpaceBeforeBytes = 10L * 1024L * 1024L * 1024L,
            freeSpaceAfterBytes = (10L * 1024L + 250L) * 1024L * 1024L,
            appsCleanedCount = 12,
        )

        composeRule.setContent {
            BlueCleanTheme {
                CleanResultCard(
                    result = result,
                    onDismiss = {},
                )
            }
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val expectedText = context.getString(
            R.string.result_approx_freed_format,
            com.example.data.CacheRepository.formatBytes(result.freedBytes),
        )
        composeRule.onNodeWithTag("clean_result_card").assertIsDisplayed()
        composeRule.onNodeWithTag("freed_space_value").assertIsDisplayed()
        composeRule.onNodeWithText(expectedText).assertIsDisplayed()
    }

    @Test
    fun ramClosingDialog_displaysClosedAppsAndFreedSummary() {
        val ramResult = RamCleanResult(
            freedRamBytes = 420L * 1024L * 1024L,
            ramBeforeBytes = 2L * 1024L * 1024L * 1024L,
            ramAfterBytes = (2L * 1024L + 420L) * 1024L * 1024L,
            closedApps = listOf(
                ClosedBackgroundApp("com.google.android.youtube", "YouTube", RamAppCloseStatus.WINDOW_CLOSED),
                ClosedBackgroundApp("com.supercell.brawlstars", "Brawl Stars", RamAppCloseStatus.STOPPED),
                ClosedBackgroundApp("com.whatsapp", "WhatsApp", RamAppCloseStatus.ALREADY_INACTIVE),
            ),
        )

        composeRule.setContent {
            BlueCleanTheme {
                RamClosingDialog(
                    result = ramResult,
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("ram_closing_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ram_closing_apps_list").assertIsDisplayed()
        composeRule.onNodeWithText("Brawl Stars").assertIsDisplayed()
        composeRule.onNodeWithTag("close_ram_dialog_button").assertIsDisplayed()
    }
}
