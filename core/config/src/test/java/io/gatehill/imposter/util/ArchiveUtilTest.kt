/*
 * Copyright (c) 2026.
 *
 * This file is part of Imposter.
 *
 * "Commons Clause" License Condition v1.0
 *
 * The Software is provided to you by the Licensor under the License, as
 * defined below, subject to the following condition.
 *
 * Without limiting other conditions in the License, the grant of rights
 * under the License will not include, and the License does not grant to
 * you, the right to Sell the Software.
 *
 * For purposes of the foregoing, "Sell" means practicing any or all of
 * the rights granted to you under the License to provide to third parties,
 * for a fee or other consideration (including without limitation fees for
 * hosting or consulting/support services related to the Software), a
 * product or service whose value derives, entirely or substantially, from
 * the functionality of the Software. Any license notice or attribution
 * required by the License must also include this Commons Clause License
 * Condition notice.
 *
 * Software: Imposter
 *
 * License: GNU Lesser General Public License version 3
 *
 * Licensor: Peter Cornish
 *
 * Imposter is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Imposter is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Imposter.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.gatehill.imposter.util

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Tests for [ArchiveUtil].
 */
class ArchiveUtilTest {
    @Test
    fun `extracts entries within the destination directory`(@TempDir tempDir: Path) {
        val archive = createZip(tempDir, mapOf("normal.txt" to "ok", "subdir/nested.txt" to "nested"))
        val destDir = tempDir.resolve("dest").toFile()

        ArchiveUtil.extractZipFileToDir(archive, destDir)

        assertTrue(File(destDir, "normal.txt").isFile, "normal.txt should be extracted")
        assertTrue(File(destDir, "subdir/nested.txt").isFile, "subdir/nested.txt should be extracted")
    }

    @Test
    fun `refuses entries escaping the destination directory`(@TempDir tempDir: Path) {
        val archive = createZip(tempDir, mapOf("../escaped.txt" to "content"))
        val destDir = tempDir.resolve("dest").toFile()

        assertThrows<IOException> {
            ArchiveUtil.extractZipFileToDir(archive, destDir)
        }
        assertFalse(
            File(tempDir.toFile(), "escaped.txt").exists(),
            "no file may be written outside the destination directory",
        )
    }

    private fun createZip(dir: Path, entries: Map<String, String>): File {
        val archive = dir.resolve("archive.zip").toFile()
        ZipOutputStream(archive.outputStream()).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
        return archive
    }
}
