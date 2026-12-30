/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.core.data

import android.content.res.AssetManager
import com.osfans.trime.TrimeApplication
import com.osfans.trime.util.FileUtils
import com.osfans.trime.util.appContext
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

object DataManager {
    private const val DATA_CHECKSUMS_NAME = "checksums.json"

    private val lock = ReentrantLock()

    private val json by lazy { Json }

    private fun deserializeDataChecksums(raw: String): DataChecksums = json.decodeFromString<DataChecksums>(raw)

    private fun serializeDataChecksums(checksums: DataChecksums): String = json.encodeToString(checksums)

    // The record describes one deployed tree, and the tree's directory changes with the
    // boot mode: the device-protected files dir before the first unlock, the external
    // files dir afterwards. Keep one record per mode in the internal files dir, or a
    // normal-mode run would overwrite the direct-boot record while deploying elsewhere,
    // and the next direct boot would trust it and skip deploying its own copy.
    private val filesDir get() = TrimeApplication.getInstance().directBootAwareContext.filesDir

    private fun AssetManager.dataChecksums(): DataChecksums = open(DATA_CHECKSUMS_NAME)
        .bufferedReader()
        .use { it.readText() }
        .let { deserializeDataChecksums(it) }

    private val externalFilesDir get() = TrimeApplication.getInstance().externalFilesDir

    val sharedDataDir = File(externalFilesDir, "shared").also { it.mkdirs() }
    val userDataDir = File(externalFilesDir, "rime").also { it.mkdirs() }

    val prebuiltDataDir = File(sharedDataDir, "build")
    val stagingDir = File(userDataDir, "build")

    /**
     * Return the absolute path of the compiled config file
     * based on given resource id.
     *
     * @param resourceId usually equals the config file name without the extension
     * @return the absolute path of the compiled config file
     */
    @JvmStatic
    fun resolveDeployedResourcePath(resourceId: String): String {
        val defaultPath = File(stagingDir, "$resourceId.yaml")
        if (!defaultPath.exists()) {
            val fallbackPath = File(prebuiltDataDir, "$resourceId.yaml")
            if (fallbackPath.exists()) return fallbackPath.absolutePath
        }
        return defaultPath.absolutePath
    }

    fun sync() = lock.withLock {
        val destChecksumsFile = File(filesDir, DATA_CHECKSUMS_NAME)
        val oldChecksums =
            destChecksumsFile
                .runCatching { deserializeDataChecksums(bufferedReader().use { it.readText() }) }
                .getOrElse { DataChecksums("", emptyMap()) }

        val newChecksums = appContext.assets.dataChecksums()
        val checksumChanged = oldChecksums.sha256 != newChecksums.sha256

        DataDiff.diff(oldChecksums, newChecksums).sortedByDescending { it.ordinal }.forEach {
            Timber.d("Diff: $it")
            when (it) {
                is DataDiff.CreateFile,
                is DataDiff.UpdateFile,
                -> appContext.assets.copyFile(it.path)

                is DataDiff.DeleteDir,
                is DataDiff.DeleteFile,
                -> removePath(it.path).getOrThrow()
            }
        }

        destChecksumsFile.bufferedWriter().use {
            it.write(serializeDataChecksums(newChecksums))
        }

        if (checksumChanged || !hasPrecompiledArtifacts(stagingDir)) {
            syncPrebuiltToStaging(prebuiltDataDir, stagingDir)
        }

        Timber.d("Synced!")
    }

    private fun AssetManager.copyFile(filename: String) {
        open(filename).use { i ->
            File(externalFilesDir, filename)
                .also { it.parentFile?.mkdirs() }
                .outputStream()
                .use { o -> i.copyTo(o) }
        }
    }

    private fun removePath(path: String): Result<Unit> {
        val target = externalFilesDir.resolve(path)
        if (isProtectedUserPath(userDataDir, target)) {
            Timber.w("Refusing to delete protected user path: ${target.path}")
            return Result.success(Unit)
        }
        return FileUtils.delete(target)
    }
}

internal fun hasPrecompiledArtifacts(staging: File): Boolean = File(staging, "default.yaml").isFile && File(staging, "bopomofo_tw.prism.bin").isFile

internal fun syncPrebuiltToStaging(
    prebuiltDir: File,
    staging: File,
) {
    if (!prebuiltDir.isDirectory) return
    staging.mkdirs()
    prebuiltDir.listFiles()?.forEach { entry ->
        if (entry.isFile) {
            entry.copyTo(File(staging, entry.name), overwrite = true)
        }
    }
}

internal fun isProtectedUserPath(
    protectedUserDataDir: File,
    target: File,
): Boolean {
    val userPath = runCatching { protectedUserDataDir.canonicalFile.toPath() }.getOrElse { return true }
    val targetPath = runCatching { target.canonicalFile.toPath() }.getOrElse { return true }
    if (userPath == targetPath || userPath.startsWith(targetPath)) return true
    if (!targetPath.startsWith(userPath)) return false
    val stagingPath = userPath.resolve("build")
    return !targetPath.startsWith(stagingPath)
}
