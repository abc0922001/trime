/*
 * SPDX-FileCopyrightText: 2026 abc0922001
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import android.content.SharedPreferences
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.theme.ThemeTestSupport
import com.osfans.trime.data.theme.model.KeyActionToken
import com.osfans.trime.data.theme.model.PresetKey
import com.osfans.trime.ime.core.InlinePreeditMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import java.lang.reflect.Proxy

class KeyPreviewTest :
    BehaviorSpec({
        val xperiaTheme = ThemeTestSupport.decodeThemeFile("../custom-rime/xperia_bopomofo.trime.yaml")
        val tongwenTheme = ThemeTestSupport.decodeBuiltinTheme("tongwenfeng.trime.yaml")

        Given("resolveKeyPreviewText on xperia_bopomofo.trime.yaml") {
            val defaultKeys = xperiaTheme.presetKeyboards.getValue("default").keys
            val letterKeys = xperiaTheme.presetKeyboards.getValue("letter").keys

            Then("Bopomofo click shows key face label and unset swipe keeps it") {
                val keyBo = defaultKeys[0]
                val actionBo = KeyAction(keyBo.click!!, xperiaTheme.presetKeys)
                resolveKeyPreviewText(
                    action = actionBo,
                    useKeyFaceLabel = true,
                    keyFaceLabel = { keyBo.label },
                    actionLabel = { "1" },
                ) shouldBe "ㄅ"

                val keyPo = defaultKeys[10]
                val actionPo = KeyAction(keyPo.click!!, xperiaTheme.presetKeys)
                resolveKeyPreviewText(
                    action = actionPo,
                    useKeyFaceLabel = true,
                    keyFaceLabel = { keyPo.label },
                    actionLabel = { "q" },
                ) shouldBe "ㄆ"
            }

            Then("row 5 click and long_click keys show expected preview characters") {
                val commaKey = defaultKeys[42]
                val commaClick = commaKey.click as KeyActionToken.Inline
                val commaLong = commaKey.longClick as KeyActionToken.Inline
                resolveKeyPreviewText(
                    action = KeyAction(commaClick, xperiaTheme.presetKeys),
                    useKeyFaceLabel = true,
                    keyFaceLabel = { commaKey.label },
                    actionLabel = { commaClick.label ?: "" },
                ) shouldBe "，"
                resolveKeyPreviewText(
                    action = KeyAction(commaLong, xperiaTheme.presetKeys),
                    useKeyFaceLabel = false,
                    keyFaceLabel = { commaKey.label },
                    actionLabel = { commaLong.label ?: "" },
                ) shouldBe "。"

                val erKey = defaultKeys[44]
                resolveKeyPreviewText(
                    action = KeyAction(erKey.click!!, xperiaTheme.presetKeys),
                    useKeyFaceLabel = true,
                    keyFaceLabel = { erKey.label },
                    actionLabel = { "-" },
                ) shouldBe "ㄦ"

                val symbolsKey = defaultKeys[40]
                resolveKeyPreviewText(
                    action = KeyAction(symbolsKey.click!!, xperiaTheme.presetKeys),
                    useKeyFaceLabel = true,
                    keyFaceLabel = { symbolsKey.label },
                    actionLabel = { symbolsKey.label },
                ) shouldBe ""
                resolveKeyPreviewText(
                    action = KeyAction(symbolsKey.longClick!!, xperiaTheme.presetKeys),
                    useKeyFaceLabel = false,
                    keyFaceLabel = { symbolsKey.label },
                    actionLabel = { "ic@emoticon_happy_outline" },
                ) shouldBe ""
            }

            Then("26 Bopomofo letter keys show Bopomofo on click and uppercase or lowercase on vertical swipe") {
                val letterIndices = (10..19) + (20..28) + (30..36)
                val expectedLetters = "qwertyuiopasdfghjklzxcvbnm"
                letterIndices.zip(expectedLetters.toList()).forEach { (index, ch) ->
                    val key = defaultKeys[index]
                    resolveKeyPreviewText(
                        action = KeyAction(key.click!!, xperiaTheme.presetKeys),
                        useKeyFaceLabel = true,
                        keyFaceLabel = { key.label },
                        actionLabel = { ch.toString() },
                    ) shouldBe key.label

                    val upToken = key.swipeUp as KeyActionToken.Inline
                    resolveKeyPreviewText(
                        action = KeyAction(upToken, xperiaTheme.presetKeys),
                        useKeyFaceLabel = false,
                        keyFaceLabel = { key.label },
                        actionLabel = { upToken.label ?: "" },
                    ) shouldBe ch.uppercase()

                    val downToken = key.swipeDown as KeyActionToken.Inline
                    resolveKeyPreviewText(
                        action = KeyAction(downToken, xperiaTheme.presetKeys),
                        useKeyFaceLabel = false,
                        keyFaceLabel = { key.label },
                        actionLabel = { downToken.label ?: "" },
                    ) shouldBe ch.toString()
                }
            }

            Then("English letter keyboard click follows shifted face label and row 1 swipe up shows digits") {
                val qKey = letterKeys.first()
                val action = KeyAction(qKey.click!!, xperiaTheme.presetKeys)
                resolveKeyPreviewText(
                    action = action,
                    useKeyFaceLabel = true,
                    keyFaceLabel = { "q" },
                    actionLabel = { "q" },
                ) shouldBe "q"
                resolveKeyPreviewText(
                    action = action,
                    useKeyFaceLabel = true,
                    keyFaceLabel = { "Q" },
                    actionLabel = { "Q" },
                ) shouldBe "Q"

                val expectedDigits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
                letterKeys.subList(0, 10).zip(expectedDigits).forEach { (key, digit) ->
                    val upToken = key.swipeUp as KeyActionToken.Inline
                    resolveKeyPreviewText(
                        action = KeyAction(upToken, xperiaTheme.presetKeys),
                        useKeyFaceLabel = false,
                        keyFaceLabel = { digit },
                        actionLabel = { upToken.label ?: "" },
                    ) shouldBe digit
                }
            }

            Then("space, modifier, and functional keys are suppressed") {
                val suppressedTokens =
                    listOf(
                        "space",
                        "space1",
                        "BackSpace",
                        "Return",
                        "Return1",
                        "Keyboard_letter",
                        "Keyboard_symbols",
                        "liquid_keyboard_emoji",
                        "Shift_L",
                        "Keyboard_default",
                        "Keyboard_number",
                        "Keyboard_editor",
                        "liquid_keyboard_exit",
                        "liquid_keyboard_switch",
                        "clipboard_window",
                    )
                suppressedTokens.forEach { token ->
                    val action = KeyAction(KeyActionToken.Plain(token), xperiaTheme.presetKeys)
                    resolveKeyPreviewText(
                        action = action,
                        useKeyFaceLabel = true,
                        keyFaceLabel = { "X" },
                        actionLabel = { "Y" },
                    ) shouldBe ""
                }

                // Pure modifier key with functional=false and no explicit preview
                val nonFunctionalShift =
                    KeyAction(
                        KeyActionToken.Plain("Shift_L"),
                        mapOf("Shift_L" to PresetKey(send = "Shift_L", functional = false)),
                    )
                resolveKeyPreviewText(
                    action = nonFunctionalShift,
                    useKeyFaceLabel = true,
                    keyFaceLabel = { "⇧" },
                    actionLabel = { "⇧" },
                ) shouldBe ""
            }
        }

        Given("explicit preview compatibility on tongwenfeng.trime.yaml") {
            Then("preset preview overrides suppression and face label") {
                val shift = KeyAction(KeyActionToken.Plain("Shift_L"), tongwenTheme.presetKeys)
                resolveKeyPreviewText(
                    action = shift,
                    useKeyFaceLabel = true,
                    keyFaceLabel = { "Shift" },
                    actionLabel = { "Shift" },
                ) shouldBe "⇪"

                val space = KeyAction(KeyActionToken.Plain("space"), tongwenTheme.presetKeys)
                resolveKeyPreviewText(
                    action = space,
                    useKeyFaceLabel = true,
                    keyFaceLabel = { "_______" },
                    actionLabel = { "_______" },
                ) shouldBe " "
            }
        }

        Given("AppPrefs defaults") {
            val emptyPrefs =
                Proxy.newProxyInstance(
                    SharedPreferences::class.java.classLoader,
                    arrayOf(SharedPreferences::class.java),
                ) { _, method, args ->
                    when (method.name) {
                        "getBoolean" -> args[1]
                        "getInt" -> args[1]
                        "getLong" -> args[1]
                        "getFloat" -> args[1]
                        "getString" -> args[1]
                        "contains" -> false
                        else -> null
                    }
                } as SharedPreferences

            Then("popupOnKeyPress defaults to true") {
                AppPrefs.Keyboard(emptyPrefs).popupOnKeyPress.getValue() shouldBe true
            }

            Then("inlinePreeditMode defaults to COMPOSING_TEXT") {
                AppPrefs.General(emptyPrefs).inlinePreeditMode.getValue() shouldBe InlinePreeditMode.COMPOSING_TEXT
            }

            Then("swipeTravel defaults to 40dp aligned with 10dp slider step") {
                AppPrefs.Keyboard(emptyPrefs).swipeTravel.getValue() shouldBe 40
            }
        }
    })
