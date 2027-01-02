/*
 * SPDX-FileCopyrightText: 2026 abc0922001
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class GestureFrameSwipeGateTest :
    BehaviorSpec({
        Given("swipeMask gating in GestureFrame") {
            Then("keys without swipe actions always resolve to CLICK") {
                resolveSwipeBehavior(
                    dx = 0f,
                    dy = -300f,
                    elapsedMs = 40L,
                    swipeTravelPx = 180f,
                    swipeVelocityPxPerSec = 500f,
                    swipeMask = swipeMaskOf(),
                ) shouldBe KeyBehavior.CLICK

                resolveSwipeBehavior(
                    dx = 300f,
                    dy = 0f,
                    elapsedMs = 40L,
                    swipeTravelPx = 180f,
                    swipeVelocityPxPerSec = 0f,
                    swipeMask = swipeMaskOf(),
                ) shouldBe KeyBehavior.CLICK
            }

            Then("partial swipeMask only triggers enabled directions") {
                val upOnly = swipeMaskOf(up = true)
                resolveSwipeBehavior(0f, -200f, 100L, 180f, 0f, upOnly) shouldBe KeyBehavior.SWIPE_UP
                resolveSwipeBehavior(0f, 200f, 100L, 180f, 0f, upOnly) shouldBe KeyBehavior.CLICK
                resolveSwipeBehavior(-200f, 0f, 100L, 180f, 0f, upOnly) shouldBe KeyBehavior.CLICK
                resolveSwipeBehavior(200f, 0f, 100L, 180f, 0f, upOnly) shouldBe KeyBehavior.CLICK
            }

            Then("dp-converted swipeTravelPx ignores small thumb drifts") {
                val allFour = swipeMaskOf(up = true, down = true, left = true, right = true)
                // 40dp at 3.0x density is 120px; a 60px (20dp) drift must stay a CLICK.
                resolveSwipeBehavior(0f, -60f, 100L, 120f, 0f, allFour) shouldBe KeyBehavior.CLICK
                resolveSwipeBehavior(0f, -120f, 100L, 120f, 0f, allFour) shouldBe KeyBehavior.SWIPE_UP
                resolveSwipeBehavior(0f, 120f, 100L, 120f, 0f, allFour) shouldBe KeyBehavior.SWIPE_DOWN
                // 60dp at 3.0x density is 180px; a 60px (20dp) drift must stay a CLICK.
                resolveSwipeBehavior(0f, -60f, 100L, 180f, 0f, allFour) shouldBe KeyBehavior.CLICK
                resolveSwipeBehavior(179f, 0f, 100L, 180f, 0f, allFour) shouldBe KeyBehavior.CLICK
                resolveSwipeBehavior(180f, 0f, 100L, 180f, 0f, allFour) shouldBe KeyBehavior.SWIPE_RIGHT
                resolveSwipeBehavior(-180f, 0f, 100L, 180f, 0f, allFour) shouldBe KeyBehavior.SWIPE_LEFT
                resolveSwipeBehavior(0f, 180f, 100L, 180f, 0f, allFour) shouldBe KeyBehavior.SWIPE_DOWN
            }

            Then("velocity trigger still works when enabled on a swipe-capable key") {
                val upDown = swipeMaskOf(up = true, down = true)
                resolveSwipeBehavior(0f, -80f, 50L, 180f, 1000f, upDown) shouldBe KeyBehavior.SWIPE_UP
                resolveSwipeBehavior(0f, -80f, 200L, 180f, 1000f, upDown) shouldBe KeyBehavior.CLICK
            }
        }
    })
