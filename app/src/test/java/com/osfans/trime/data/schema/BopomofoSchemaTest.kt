/*
 * SPDX-FileCopyrightText: 2026 abc0922001
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.schema

import com.charleskorn.kaml.YamlNode
import com.osfans.trime.data.theme.ThemeYaml
import com.osfans.trime.util.boolean
import com.osfans.trime.util.get
import com.osfans.trime.util.mapping
import com.osfans.trime.util.pairs
import com.osfans.trime.util.sequence
import com.osfans.trime.util.string
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import java.io.File

class BopomofoSchemaTest :
    BehaviorSpec({
        val kaml = ThemeYaml.parser

        fun loadYaml(relativePath: String): YamlNode {
            val file = File(relativePath)
            check(file.isFile) { "Schema fixture not found: $relativePath (cwd=${File(".").absolutePath})" }
            return kaml.parseToYamlNode(file.readText())
        }

        Given("custom-rime bopomofo_tw.schema.yaml") {
            val schema = loadYaml("../custom-rime/bopomofo_tw.schema.yaml")

            Then("uses express_editor instead of fluency_editor or fluid_editor while preserving prior processors") {
                val processors = schema["engine"]!!["processors"]!!.sequence!!.items.map { it.string }
                processors shouldContainExactly
                    listOf(
                        "ascii_composer",
                        "recognizer",
                        "key_binder",
                        "speller",
                        "punctuator",
                        "selector",
                        "navigator",
                        "express_editor",
                    )
                processors shouldContain "express_editor"
                processors shouldNotContain "fluency_editor"
                processors shouldNotContain "fluid_editor"
            }

            Then("binds Return to commit_composition and keeps space and Tab bindings") {
                val bindings = schema["editor"]!!["bindings"]!!.mapping!!.pairs.mapValues { it.value.string }
                bindings["Return"] shouldBe "commit_composition"
                bindings["space"] shouldBe "toggle_selection"
                bindings["Tab"] shouldBe "toggle_selection"
            }

            Then("preserves speller space handling for first tone") {
                val speller = schema["speller"]!!
                speller["use_space"]!!.boolean shouldBe true
                speller["finals"]!!.string shouldBe " 6347"
            }

            Then("does not intercept Return in schema key_binder bindings") {
                val keyBindings = schema["key_binder"]!!["bindings"]!!.sequence!!.items
                keyBindings.filter { it["accept"]?.string == "Return" } shouldBe emptyList()
            }
        }

        Given("bopomofo_tw.custom.yaml, default.yaml, and key_bindings.yaml") {
            val customPatch = loadYaml("../custom-rime/bopomofo_tw.custom.yaml")
            val defaultYaml = loadYaml("../custom-rime/default.yaml")
            val keyBindingsYaml = loadYaml("../custom-rime/key_bindings.yaml")

            Then("bopomofo_tw.custom.yaml does not override engine processors or editor bindings") {
                val patchPairs = customPatch["patch"]?.mapping?.pairs.orEmpty()
                patchPairs.keys.filter { key ->
                    key == "engine" ||
                        key.startsWith("engine/") ||
                        key == "editor" ||
                        key.startsWith("editor/")
                } shouldBe emptyList()
            }

            Then("default.yaml and key_bindings.yaml do not override processors, editor bindings, or intercept Return") {
                defaultYaml["engine"] shouldBe null
                defaultYaml["editor"] shouldBe null

                val bindingPresets = keyBindingsYaml.mapping!!.pairs.values
                bindingPresets.flatMap { preset ->
                    preset["__append"]?.sequence?.items.orEmpty()
                }.filter { it["accept"]?.string == "Return" } shouldBe emptyList()
            }
        }
    })
