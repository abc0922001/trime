/*
 * SPDX-FileCopyrightText: 2026 abc0922001
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.bar

import android.content.SharedPreferences
import com.osfans.trime.data.prefs.AppPrefs
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import java.lang.reflect.Proxy

class ClipboardSuggestionTest :
    BehaviorSpec({
        Given("AppPrefs.Clipboard defaults") {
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
            val clipPrefs = AppPrefs.Clipboard(emptyPrefs)

            Then("clipboard listening, suggestion, and 30-minute timeout are enabled by default") {
                clipPrefs.clipboardListening.getValue() shouldBe true
                clipPrefs.clipboardSuggestion.getValue() shouldBe true
                clipPrefs.clipboardSuggestionTimeout.getValue() shouldBe 1800
                clipPrefs.clipboardReturnAfterPaste.getValue() shouldBe true
                clipPrefs.clipboardMaskSensitive.getValue() shouldBe true
            }
        }

        Given("remainingClipboardSuggestionMs monotonic elapsed-time calculation") {
            val shownAt = 100_000L
            val thirtyMinutesSeconds = 1800
            val thirtyMinutesMs = 1_800_000L

            Then("negative timeout never expires") {
                remainingClipboardSuggestionMs(shownAt, -1, shownAt + 10_000_000L) shouldBe null
            }

            Then("zero timeout expires immediately") {
                remainingClipboardSuggestionMs(shownAt, 0, shownAt) shouldBe 0L
            }

            Then("fresh and partially elapsed suggestions return exact remaining duration") {
                remainingClipboardSuggestionMs(shownAt, thirtyMinutesSeconds, shownAt) shouldBe thirtyMinutesMs
                remainingClipboardSuggestionMs(shownAt, thirtyMinutesSeconds, shownAt + 720_000L) shouldBe 1_080_000L
            }

            Then("suggestions at or past 30 minutes expire including deep-sleep gaps") {
                remainingClipboardSuggestionMs(shownAt, thirtyMinutesSeconds, shownAt + thirtyMinutesMs) shouldBe 0L
                remainingClipboardSuggestionMs(shownAt, thirtyMinutesSeconds, shownAt + 2_700_000L) shouldBe 0L
            }

            Then("backward clock jump and invalid shownAtMs are handled safely") {
                remainingClipboardSuggestionMs(shownAt, thirtyMinutesSeconds, shownAt - 5_000L) shouldBe thirtyMinutesMs
                remainingClipboardSuggestionMs(-1L, thirtyMinutesSeconds, 50_000L) shouldBe 0L
            }
        }
    })
