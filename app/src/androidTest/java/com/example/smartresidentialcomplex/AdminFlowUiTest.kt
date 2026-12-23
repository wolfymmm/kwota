package com.example.smartresidentialcomplex

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.smartresidentialcomplex.data.auth.AuthSessionManager
import com.example.smartresidentialcomplex.data.records.RecordForm
import com.example.smartresidentialcomplex.data.records.RecordFormErrors
import com.example.smartresidentialcomplex.data.records.StationKind
import com.example.smartresidentialcomplex.data.settings.ThemeMode
import com.example.smartresidentialcomplex.data.settings.ThemePreferences
import com.example.smartresidentialcomplex.data.stream.SubstationSensorReading
import com.example.smartresidentialcomplex.ui.components.AnimatedTelemetryGauge
import com.example.smartresidentialcomplex.ui.components.RecordFormCard
import com.example.smartresidentialcomplex.ui.theme.SmartResidentialComplexTheme
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Наскрізні сценарії в реальному застосунку: вхід, запис у файл, PDF, тема. */
@RunWith(AndroidJUnit4::class)
class AdminFlowUiTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before fun openAdminPanel() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        AuthSessionManager.clearSession()
        File(context.filesDir, "records").deleteRecursively()
        ThemePreferences.init(context)
        ThemePreferences.setMode(ThemeMode.LIGHT)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        rule.onNodeWithText("Адмін ЖК").performClick()
        rule.onNodeWithText("Увійти").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("tab_REPORTS").fetchSemanticsNodes().isNotEmpty() }
    }

    @After fun closeApp() = scenario.close()

    // Плаваюча навігація перекриває низ списку, тому після прокрутки елемент піднімається вище
    private fun SemanticsNodeInteraction.scrollAndClick() {
        // Клавіатура піднімає навігацію над кнопками, тому спершу її закриваємо
        Espresso.closeSoftKeyboard()
        rule.waitForIdle()
        performScrollTo()
        // performScrollTo прокручує лише найближчий контейнер (для чипів це горизонтальний рядок)
        repeat(8) {
            val limit = rule.onNodeWithTag("tab_REPORTS").getUnclippedBoundsInRoot().top
            if (getUnclippedBoundsInRoot().bottom < limit - 24.dp) return@repeat
            rule.onRoot().performTouchInput { swipe(center, center.copy(y = center.y - 300f), 400) }
            rule.waitForIdle()
        }
        performClick()
    }

    @Test fun addRecord_showsErrorsThenSavesToFile() {
        rule.onNodeWithTag("tab_REPORTS").performClick()
        rule.onNodeWithTag("save_record").scrollAndClick()
        rule.onAllNodesWithText("Введіть число").assertCountEquals(2)
        rule.onNodeWithTag("field_power").performScrollTo().performTextInput("42.5")
        rule.onNodeWithTag("field_temperature").performScrollTo().performTextInput("37")
        rule.onNodeWithTag("save_record").scrollAndClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("record_row").fetchSemanticsNodes().size == 1 }
        rule.onNodeWithText("42.5").assertExists()
    }

    @Test fun generatePdf_requiresAuthor_andOpensPreview() {
        rule.onNodeWithTag("tab_REPORTS").performClick()
        rule.onNodeWithTag("demo_button").scrollAndClick()
        rule.onNodeWithTag("report_author").performScrollTo().performTextClearance()
        rule.onNodeWithTag("generate_report").scrollAndClick()
        rule.onNodeWithText("Вкажіть автора").assertExists()
        rule.onNodeWithTag("report_author").performScrollTo().performTextInput("Тест")
        rule.onNodeWithTag("generate_report").scrollAndClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithText("Переглянути").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("Переглянути").onFirst().scrollAndClick()
        rule.onNodeWithTag("file_preview").assertIsDisplayed()
    }

    @Test fun themeChoice_isPersisted() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        rule.onNodeWithTag("tab_SYSTEM").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("stress_button").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Темна").scrollAndClick()
        rule.waitForIdle()
        ThemePreferences.init(context) // повторне читання зі сховища
        assertEquals(ThemeMode.DARK, ThemePreferences.mode.value)
        rule.onNodeWithText("Світла").scrollAndClick()
    }
}

/** Ізольовані тести компонентів без запуску всього застосунку. */
@RunWith(AndroidJUnit4::class)
class ComponentUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun form_displaysErrorsAndReportsChanges() {
        var form = RecordForm()
        rule.setContent {
            SmartResidentialComplexTheme(darkTheme = false) {
                RecordFormCard(form, RecordFormErrors(power = "Від 0 до 120 кВт"), { form = it(form) }, {})
            }
        }
        rule.onNodeWithText("Від 0 до 120 кВт").assertIsDisplayed()
        rule.onNodeWithText("СЕС").performClick()
        assertEquals(StationKind.SOLAR, form.kind)
    }

    @Test fun gauge_opensDetailsOnTap_andShowsCriticalState() {
        rule.setContent {
            SmartResidentialComplexTheme(darkTheme = false) {
                AnimatedTelemetryGauge(SubstationSensorReading(instantLoadKw = 110.0))
            }
        }
        rule.onNodeWithTag("gauge_details").assertDoesNotExist()
        rule.onNodeWithTag("gauge").performClick()
        rule.onNodeWithText("Стан: Критичне значення").assertIsDisplayed()
    }
}
