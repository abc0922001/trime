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
                theme.toolBar.primaryButton!!.size shouldBe listOf(42, 40)
                theme.toolBar.buttons shouldHaveSize 6
                theme.toolBar.buttons.all { it.size == listOf(42, 40) } shouldBe true
                // Visually left-to-right: Settings | VOICE_ASSIST | clipboard_window | Left | Right | Keyboard_editor | Hide
                theme.toolBar.buttons.map { it.action } shouldContainExactly
                    listOf("Hide", "Keyboard_editor", "Right", "Left", "clipboard_window", "VOICE_ASSIST")

                val clipboardButton = theme.toolBar.buttons[4]
                clipboardButton.size shouldBe listOf(42, 40)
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

        Given("41-key Dachen Bopomofo layout with targeted English and digit swipes") {
            val kb = theme.presetKeyboards.getValue("default")

            Then("bopomofo and bopomofo_tw aliases match default") {
                theme.presetKeyboards.getValue("bopomofo") shouldBe kb
                theme.presetKeyboards.getValue("bopomofo_tw") shouldBe kb
            }

            Then("only the 26 Bopomofo letter keys and letter row 1 digits define swipe actions") {
                val letterIndices = (10..19) + (20..28) + (30..36)
                val expectedLetters = "qwertyuiopasdfghjklzxcvbnm"
                letterIndices shouldHaveSize 26
                letterIndices.zip(expectedLetters.toList()).forEach { (index, ch) ->
                    val key = kb.keys[index]
                    val swipeUp = key.swipeUp as KeyActionToken.Inline
                    val swipeDown = key.swipeDown as KeyActionToken.Inline
                    swipeUp.commit shouldBe ch.uppercase()
                    swipeUp.label shouldBe ch.uppercase()
                    swipeDown.commit shouldBe ch.toString()
                    swipeDown.label shouldBe ch.toString()
                    key.swipeLeft shouldBe null
                    key.swipeRight shouldBe null
                }

                val letterIndexSet = letterIndices.toSet()
                val nonLetterKeys = kb.keys.filterIndexed { index, _ -> index !in letterIndexSet }
                nonLetterKeys shouldHaveSize 21
                nonLetterKeys.forEach { key ->
                    key.swipeUp shouldBe null
                    key.swipeDown shouldBe null
                    key.swipeLeft shouldBe null
                    key.swipeRight shouldBe null
                }

                val letterKb = theme.presetKeyboards.getValue("letter")
                val expectedDigits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
                letterKb.keys.subList(0, 10).zip(expectedDigits).forEach { (key, digit) ->
                    val swipeUp = key.swipeUp as KeyActionToken.Inline
                    swipeUp.commit shouldBe digit
                    swipeUp.label shouldBe digit
                    key.swipeDown shouldBe null
                    key.swipeLeft shouldBe null
                    key.swipeRight shouldBe null
                }
                letterKb.keys.drop(10).forEach { key ->
                    key.swipeUp shouldBe null
                    key.swipeDown shouldBe null
                    key.swipeLeft shouldBe null
                    key.swipeRight shouldBe null
                }

                listOf("symbols", "number", "editor").forEach { keyboardName ->
                    theme.presetKeyboards.getValue(keyboardName).keys.forEach { key ->
                        key.swipeUp shouldBe null
                        key.swipeDown shouldBe null
                        key.swipeLeft shouldBe null
                        key.swipeRight shouldBe null
                    }
                }
            }

            Then("rows compute to exact 10-10-10-10-7 geometry across phone widths") {
                listOf(720, 1080, 1440, 1644).forEach { width ->
                    val layout =
                        KeyboardLayout.compute(
                            keyDefs = kb.keys,
                            allowedWidth = width,
                            keyHeight = 60,
                            keyboardHeight = 300,
                            keyboardKeyWidth = 10f,
                            maxColumns = kb.columns,
                            split = false,
                            splitRatio = 0f,
                            expandKeypressArea = false,
                        )
                    val countsByRow = layout.keys.groupingBy { it.row }.eachCount().toSortedMap()
                    countsByRow.values.toList() shouldBe listOf(10, 10, 10, 10, 7)
                }
            }

            Then("rows 1-4 align Bopomofo left and right columns with width 10 and keep bottom hints") {
                val row1 = kb.keys.subList(0, 10)
                val row2 = kb.keys.subList(10, 20)
                val row3 = kb.keys.subList(20, 30)
                val row4 = kb.keys.subList(30, 40)

                row1.map { it.label } shouldContainExactly
                    listOf("ㄅ", "ㄉ", "ˇ", "ˋ", "ㄓ", "ˊ", "˙", "ㄚ", "ㄞ", "ㄢ")
                row1.map { it.hint } shouldContainExactly
                    listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
                (row1 + row2 + row3 + row4).all { it.width == 10f } shouldBe true
                listOf(row1.first(), row2.first(), row3.first(), row4.first()).map { it.label } shouldContainExactly
                    listOf("ㄅ", "ㄆ", "ㄇ", "ㄈ")
                listOf(row1.last(), row2.last(), row3.last(), row4.last()).map { it.label } shouldContainExactly
                    listOf("ㄢ", "ㄣ", "ㄤ", "ㄥ")
            }

            Then("row 5 defines 7 balanced Gboard-ordered keys totaling width 100") {
                val row5 = kb.keys.subList(40, 47)
                row5.map { it.width } shouldContainExactly listOf(11f, 11f, 10f, 33f, 10f, 12f, 13f)
                row5.sumOf { it.width.toDouble() } shouldBe 100.0

                row5[0].label shouldBe "?!@"
                row5[0].labelSymbol shouldBe " "
                (row5[0].click as KeyActionToken.Plain).token shouldBe "Keyboard_symbols"
                (row5[0].longClick as KeyActionToken.Plain).token shouldBe "liquid_keyboard_emoji"

                row5[1].label shouldBe "ABC"
                (row5[1].click as KeyActionToken.Plain).token shouldBe "Keyboard_letter"

                row5[2].label shouldBe "，"
                row5[2].hint shouldBe "。"
                row5[2].labelSymbol shouldBe " "
                (row5[2].click as KeyActionToken.Inline).commit shouldBe "，"
                (row5[2].longClick as KeyActionToken.Inline).commit shouldBe "。"

                (row5[3].click as KeyActionToken.Plain).token shouldBe "space"

                row5[4].label shouldBe "ㄦ"
                row5[4].hint shouldBe "-"
                (row5[4].click as KeyActionToken.Plain).token shouldBe "-"

                (row5[5].click as KeyActionToken.Plain).token shouldBe "BackSpace"
                KeyAction(KeyActionToken.Plain("BackSpace"), theme.presetKeys).isRepeatable shouldBe true

                (row5[6].click as KeyActionToken.Plain).token shouldBe "Return"
            }

            Then("style metrics match Gboard-inspired proportions and keep functional keys centered") {
                theme.style.horizontalGap shouldBe 5
                theme.style.verticalGap shouldBe 6
                theme.style.roundCorner shouldBe 8f
                theme.style.candidateViewHeight shouldBe 36
                theme.style.commentHeight shouldBe 10
                theme.style.keyboardHeight shouldBe 300
                theme.style.keyHeight shouldBe 60
                theme.style.keyTextSize shouldBe 18f
                theme.style.symbolTextSize shouldBe 9.5f
                theme.style.keySymbolOffsetX shouldBe 0f
                theme.style.keySymbolOffsetY shouldBe 0f
                theme.style.keyTextOffsetY shouldBe 0f
                theme.style.keyHintOffsetX shouldBe 0f
                theme.style.keyHintOffsetY shouldBe -3.0f
                kb.height shouldBe 60f

                val shiftedKeys = kb.keys.subList(0, 40) + listOf(kb.keys[42], kb.keys[44])
                val centeredKeys = listOf(kb.keys[40], kb.keys[41], kb.keys[43], kb.keys[45], kb.keys[46])
                shiftedKeys.all { it.keyTextOffsetY == -6.5f } shouldBe true
                centeredKeys.all { it.keyTextOffsetY == 0f } shouldBe true
            }

            Then("all 41 Bopomofo keys preserve exact bottom hints and avoid long_click fallback") {
                val expectedHints =
                    listOf(
                        "1", "2", "3", "4", "5", "6", "7", "8", "9", "0",
                        "q", "w", "e", "r", "t", "y", "u", "i", "o", "p",
                        "a", "s", "d", "f", "g", "h", "j", "k", "l", ";",
                        "z", "x", "c", "v", "b", "n", "m", ",", ".", "/",
                        "-",
                    )
                val bopomofoKeys = kb.keys.subList(0, 40) + listOf(kb.keys[44])
                bopomofoKeys.map { it.hint } shouldContainExactly expectedHints
                bopomofoKeys.filter { it.longClick != null } shouldBe emptyList()
                kb.keys.filter { it.longClick != null && it.labelSymbol.isEmpty() } shouldBe emptyList()
            }

            Then("letter keyboard keeps shared height and anchors row 1 digits with bottom hints") {
                val letterKb = theme.presetKeyboards.getValue("letter")
                letterKb.keyboardHeight shouldBe 0
                val row1 = letterKb.keys.subList(0, 10)
                row1.map { it.hint } shouldContainExactly listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
                row1.all { it.keyTextOffsetY == -6.5f } shouldBe true
                row1.all { it.labelSymbol.isEmpty() } shouldBe true
                letterKb.keys.drop(10).all { it.keyTextOffsetY == 0f } shouldBe true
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
