/*
 * SPDX-FileCopyrightText: 2026 abc0922001
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.theme

import com.osfans.trime.data.theme.model.KeyActionToken
import com.osfans.trime.ime.keyboard.KeyAction
import com.osfans.trime.ime.keyboard.KeyboardLayout
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe

class XperiaBopomofoThemeTest :
    BehaviorSpec({
        val (theme, node) = ThemeTestSupport.themeAndNode("../custom-rime/xperia_bopomofo.trime.yaml")

        Given("xperia_bopomofo.trime.yaml theme validation") {
            Then("ThemeDiagnostics reports zero non-platform findings") {
                val findings = ThemeDiagnostics.lint(theme, node, ThemeTestSupport::parseHexColor)
                val nonPlatformFindings =
                    findings.filterNot { it.code == ThemeDiagnostics.Code.UNRESOLVABLE_PRESET_SEND }
                nonPlatformFindings shouldBe emptyList()
            }

            Then("all referenced ic@ icons exist in CommunityMaterial typeface") {
                val iconStrings = linkedSetOf<String>()
                fun collectIfIcon(value: String?) {
                    if (value != null && value.startsWith("ic@")) {
                        iconStrings += value.removePrefix("ic@")
                    }
                }
                collectIfIcon(theme.toolBar.backStyle)
                theme.toolBar.primaryButton?.let {
                    collectIfIcon(it.foreground.style)
                    it.foreground.optionStyles.forEach(::collectIfIcon)
                }
                theme.toolBar.buttons.forEach {
                    collectIfIcon(it.foreground.style)
                    it.foreground.optionStyles.forEach(::collectIfIcon)
                }
                theme.presetKeys.values.forEach { preset ->
                    collectIfIcon(preset.label)
                    preset.states.forEach(::collectIfIcon)
                }
                theme.presetKeyboards.values.forEach { kb ->
                    kb.keys.forEach { key ->
                        collectIfIcon(key.label)
                        collectIfIcon(key.labelSymbol)
                    }
                }

                val availableIcons = loadCommunityMaterialIconNames()
                val missingIcons = iconStrings.filterNot { "cmd_$it" in availableIcons }
                missingIcons shouldBe emptyList()
            }

            Then("top toolbar defines 7 buttons with repeatable cursor arrows and clipboard entry") {
                theme.toolBar.primaryButton!!.action shouldBe "Settings"
                theme.toolBar.buttons shouldHaveSize 6
                // Visually left-to-right: Settings | VOICE_ASSIST | clipboard_window | Left | Right | Keyboard_editor | Hide
                theme.toolBar.buttons.map { it.action } shouldContainExactly
                    listOf("Hide", "Keyboard_editor", "Right", "Left", "clipboard_window", "VOICE_ASSIST")

                val clipboardButton = theme.toolBar.buttons[4]
                clipboardButton.size shouldBe listOf(42, 38)
                clipboardButton.foreground.style shouldBe "ic@clipboard_text_outline"

                val clipboardPreset = theme.presetKeys.getValue("clipboard_window")
                clipboardPreset.command shouldBe "clipboard_window"
                clipboardPreset.option shouldBe "0"

                val leftAction = KeyAction(KeyActionToken.Plain("Left"), theme.presetKeys)
                val rightAction = KeyAction(KeyActionToken.Plain("Right"), theme.presetKeys)
                leftAction.isRepeatable shouldBe true
                rightAction.isRepeatable shouldBe true
            }
        }

        Given("41-key Dachen Bopomofo layout and swipe gestures") {
            val kb = theme.presetKeyboards.getValue("default")

            Then("bopomofo and bopomofo_tw aliases match default") {
                theme.presetKeyboards.getValue("bopomofo") shouldBe kb
                theme.presetKeyboards.getValue("bopomofo_tw") shouldBe kb
            }

            Then("rows compute to exact 11-10-10-11-7 geometry across phone widths") {
                listOf(720, 1080, 1440, 1644).forEach { width ->
                    val layout =
                        KeyboardLayout.compute(
                            keyDefs = kb.keys,
                            allowedWidth = width,
                            keyHeight = 48,
                            keyboardHeight = 256,
                            keyboardKeyWidth = 10f,
                            maxColumns = kb.columns,
                            split = false,
                            splitRatio = 0f,
                            expandKeypressArea = false,
                        )
                    val countsByRow = layout.keys.groupingBy { it.row }.eachCount().toSortedMap()
                    countsByRow.values.toList() shouldBe listOf(11, 10, 10, 11, 7)
                }
            }

            Then("row 1 has ㄦ at top-right and swipe_up commits 1-0 and -") {
                val row1 = kb.keys.subList(0, 11)
                row1.map { it.label } shouldContainExactly
                    listOf("ㄅ", "ㄉ", "ˇ", "ˋ", "ㄓ", "ˊ", "˙", "ㄚ", "ㄞ", "ㄢ", "ㄦ")
                val expectedDigits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-")
                row1.map { (it.swipeUp as KeyActionToken.Inline).commit } shouldContainExactly expectedDigits
            }

            Then("all 26 letter-mapped keys swipe up to uppercase A-Z and down to lowercase a-z") {
                val byClick =
                    kb.keys.associateBy { (it.click as? KeyActionToken.Plain)?.token }
                ('a'..'z').forEach { ch ->
                    val key = byClick.getValue(ch.toString())
                    val up = key.swipeUp as KeyActionToken.Inline
                    val down = key.swipeDown as KeyActionToken.Inline
                    up.commit shouldBe ch.uppercase()
                    down.commit shouldBe ch.toString()
                }
            }

            Then("row 4 starts with ?!@ and row 5 contains direct-commit punctuation and repeatable backspace") {
                val row4 = kb.keys.subList(31, 42)
                row4.first().label shouldBe "?!@"
                row4.drop(1).map { it.label } shouldContainExactly
                    listOf("ㄈ", "ㄌ", "ㄏ", "ㄒ", "ㄖ", "ㄙ", "ㄩ", "ㄝ", "ㄡ", "ㄥ")

                val row5 = kb.keys.subList(42, 49)
                row5[0].label shouldBe "ABC"
                (row5[0].click as KeyActionToken.Plain).token shouldBe "Keyboard_letter"
                (row5[1].click as KeyActionToken.Plain).token shouldBe "liquid_keyboard_emoji"
                row5[1].labelSymbol shouldBe " "
                (row5[1].longClick as KeyActionToken.Plain).token shouldBe "Keyboard_symbols"
                (row5[2].click as KeyActionToken.Inline).commit shouldBe "，"
                (row5[3].click as KeyActionToken.Plain).token shouldBe "space"
                (row5[4].click as KeyActionToken.Inline).commit shouldBe "。"
                (row5[5].click as KeyActionToken.Plain).token shouldBe "BackSpace"
                KeyAction(KeyActionToken.Plain("BackSpace"), theme.presetKeys).isRepeatable shouldBe true
                (row5[6].click as KeyActionToken.Plain).token shouldBe "Return"
            }

            Then("style metrics separate main labels and upper-right symbols cleanly") {
                theme.style.horizontalGap shouldBe 4
                theme.style.verticalGap shouldBe 6
                theme.style.keyboardHeight shouldBe 270
                theme.style.keyHeight shouldBe 52
                theme.style.keyTextSize shouldBe 18f
                theme.style.symbolTextSize shouldBe 9f
                theme.style.keySymbolOffsetX shouldBe 6.5f
                theme.style.keySymbolOffsetY shouldBe 0f
                theme.style.keyTextOffsetY shouldBe 2.5f
                kb.height shouldBe 52f
            }

            Then("all 41 Bopomofo keys preserve exact label_symbol and avoid long_click fallback") {
                val expectedSymbols =
                    listOf(
                        "1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-",
                        "q", "w", "e", "r", "t", "y", "u", "i", "o", "p",
                        "a", "s", "d", "f", "g", "h", "j", "k", "l", ";",
                        "z", "x", "c", "v", "b", "n", "m", ",", ".", "/",
                    )
                val bopomofoKeys = kb.keys.subList(0, 31) + kb.keys.subList(32, 42)
                bopomofoKeys.map { it.labelSymbol } shouldContainExactly expectedSymbols
                bopomofoKeys.filter { it.longClick != null } shouldBe emptyList()
                kb.keys.filter { it.longClick != null && it.labelSymbol.isEmpty() } shouldBe emptyList()
            }

            Then("popup colors align with dark theme with crisp #ECEEEF text and gold selection highlight") {
                val scheme = theme.presetColorSchemes.getValue("default")
                scheme["popup_back_color"] shouldBe "#32353D"
                scheme["popup_text_color"] shouldBe "#ECEEEF"
                scheme["hilited_popup_back_color"] shouldBe "#CDBB83"
                scheme["hilited_popup_text_color"] shouldBe "#18191B"
            }
        }
    })

private fun loadCommunityMaterialIconNames(): Set<String> {
    val result = hashSetOf<String>()
    val holder = Class.forName("com.mikepenz.iconics.typeface.library.community.material.CommunityMaterial")
    holder.declaredClasses.forEach { nested ->
        if (nested.isEnum) {
            nested.enumConstants?.forEach { constant ->
                val name = (constant as Enum<*>).name
                result += name
            }
        }
    }
    return result
}
