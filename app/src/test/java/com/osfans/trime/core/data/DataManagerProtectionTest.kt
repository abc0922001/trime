/*
 * SPDX-FileCopyrightText: 2026 abc0922001
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.core.data

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File
import java.nio.file.Files

class DataManagerProtectionTest :
    FunSpec({
        fun tempDir(prefix: String): File = Files.createTempDirectory(prefix).toFile().apply { deleteOnExit() }

        test("protects rime user data dir and userdb files while allowing shared and staging files") {
            val root = tempDir("trime-root-")
            val userDir = File(root, "rime").apply { mkdirs() }
            val sharedDir = File(root, "shared").apply { mkdirs() }
            val userdbDir = File(userDir, "bopomofo_tw.userdb").apply { mkdirs() }
            val userdbFile = File(userdbDir, "000005.ldb").apply { writeText("freq-data") }
            val userYaml = File(userDir, "user.yaml").apply { writeText("var: {}") }
            val installYaml = File(userDir, "installation.yaml").apply { writeText("installation_id: test") }
            val syncDir = File(userDir, "sync/abc").apply { mkdirs() }
            val stagingFile = File(userDir, "build/bopomofo_tw.prism.bin").apply {
                parentFile?.mkdirs()
                writeText("old-prism")
            }
            val sharedFile = File(sharedDir, "old.yaml").apply { writeText("old") }

            isProtectedUserPath(userDir, root) shouldBe true
            isProtectedUserPath(userDir, userDir) shouldBe true
            isProtectedUserPath(userDir, userdbDir) shouldBe true
            isProtectedUserPath(userDir, userdbFile) shouldBe true
            isProtectedUserPath(userDir, userYaml) shouldBe true
            isProtectedUserPath(userDir, installYaml) shouldBe true
            isProtectedUserPath(userDir, syncDir) shouldBe true

            isProtectedUserPath(userDir, stagingFile) shouldBe false
            isProtectedUserPath(userDir, sharedFile) shouldBe false
            root.deleteRecursively()
        }

        test("syncPrebuiltToStaging updates build artifacts without modifying userdb or user.yaml") {
            val root = tempDir("trime-sync-")
            val prebuiltDir = File(root, "shared/build").apply { mkdirs() }
            val userDir = File(root, "rime").apply { mkdirs() }
            val stagingDir = File(userDir, "build").apply { mkdirs() }
            val userdbFile = File(userDir, "bopomofo_tw.userdb/000003.log").apply {
                parentFile?.mkdirs()
                writeText("personal-learning-bytes")
            }
            val userYaml = File(userDir, "user.yaml").apply { writeText("user-yaml-content") }
            val initialMtime = userdbFile.lastModified()

            File(prebuiltDir, "default.yaml").writeText("compiled-default-v2")
            File(prebuiltDir, "bopomofo_tw.prism.bin").writeText("compiled-prism-v2")
            File(prebuiltDir, "bopomofo_tw.extended.table.bin").writeText("compiled-table-v2")
            File(stagingDir, "bopomofo_tw.prism.bin").writeText("compiled-prism-v1")

            syncPrebuiltToStaging(prebuiltDir, stagingDir)

            File(stagingDir, "default.yaml").readText() shouldBe "compiled-default-v2"
            File(stagingDir, "bopomofo_tw.prism.bin").readText() shouldBe "compiled-prism-v2"
            File(stagingDir, "bopomofo_tw.extended.table.bin").readText() shouldBe "compiled-table-v2"
            userdbFile.exists() shouldBe true
            userdbFile.readText() shouldBe "personal-learning-bytes"
            userdbFile.lastModified() shouldBe initialMtime
            userYaml.exists() shouldBe true
            userYaml.readText() shouldBe "user-yaml-content"
            root.deleteRecursively()
        }
    })
