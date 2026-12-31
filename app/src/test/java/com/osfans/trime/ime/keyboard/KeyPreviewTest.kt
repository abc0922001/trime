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

                val keyPo = defaultKeys[11]
                val actionPo = KeyAction(keyPo.click!!, xperiaTheme.presetKeys)
                resolveKeyPreviewText(
                    action = actionPo,
                    useKeyFaceLabel = true,
                    keyFaceLabel = { keyPo.label },
                    actionLabel = { "q" },
                ) shouldBe "ㄆ"
            }

            Then("row 1 swipe_up, 26-key swipes, and row 5 punctuation swipes show committed characters") {
                val expectedDigits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-")
                defaultKeys.subList(0, 11).forEachIndexed { idx, key ->
                    val swipeUp = key.swipeUp as KeyActionToken.Inline
                    val action = KeyAction(swipeUp, xperiaTheme.presetKeys)
                    resolveKeyPreviewText(
                        action = action,
                        useKeyFaceLabel = false,
                        keyFaceLabel = { key.label },
                        actionLabel = { swipeUp.label ?: "" },
                    ) shouldBe expectedDigits[idx]
                }

                val letterMappedKeys = defaultKeys.filter { (it.click as? KeyActionToken.Plain)?.token in ('a'..'z').map(Char::toString) }
                letterMappedKeys.forEach { key ->
                    val upToken = key.swipeUp as KeyActionToken.Inline
                    val downToken = key.swipeDown as KeyActionToken.Inline
                    val ch = (key.click as KeyActionToken.Plain).token
                    resolveKeyPreviewText(
                        action = KeyAction(upToken, xperiaTheme.presetKeys),
                        useKeyFaceLabel = false,
                        keyFaceLabel = { key.label },
                        actionLabel = { upToken.label ?: "" },
                    ) shouldBe ch.uppercase()
                    resolveKeyPreviewText(
                        action = KeyAction(downToken, xperiaTheme.presetKeys),
                        useKeyFaceLabel = false,
                        keyFaceLabel = { key.label },
                        actionLabel = { downToken.label ?: "" },
                    ) shouldBe ch
                }

                val commaKey = defaultKeys[44]
                val commaUp = commaKey.swipeUp as KeyActionToken.Inline
                val commaDown = commaKey.swipeDown as KeyActionToken.Inline
                resolveKeyPreviewText(
                    action = KeyAction(commaUp, xperiaTheme.presetKeys),
                    useKeyFaceLabel = false,
                    keyFaceLabel = { commaKey.label },
                    actionLabel = { commaUp.label ?: "" },
                ) shouldBe "？"
                resolveKeyPreviewText(
                    action = KeyAction(commaDown, xperiaTheme.presetKeys),
                    useKeyFaceLabel = false,
                    keyFaceLabel = { commaKey.label },
                    actionLabel = { commaDown.label ?: "" },
                ) shouldBe ","
            }

            Then("English letter keyboard click follows shifted face label") {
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

        Given("AppPrefs.Keyboard defaults") {
            Then("popupOnKeyPress defaults to true") {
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
                AppPrefs.Keyboard(emptyPrefs).popupOnKeyPress.getValue() shouldBe true
            }
        }
    })
