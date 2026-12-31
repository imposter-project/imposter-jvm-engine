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

package io.gatehill.imposter.config

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.File
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Files

/**
 * Verifies that S3 object keys cannot escape the local destination directory.
 *
 * Uses a stub HTTP server emulating the S3 API, so no Docker is required.
 */
class S3FileDownloaderPathTraversalTest {
    private lateinit var server: HttpServer
    private lateinit var destDir: File
    private var objectKeys: List<String> = emptyList()

    @BeforeEach
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange -> handle(exchange) }
        server.start()

        System.setProperty("aws.region", "us-east-1")
        System.setProperty("aws.accessKeyId", "test")
        System.setProperty("aws.secretAccessKey", "test")
        System.setProperty(S3FileDownloader.SYS_PROP_S3_API_ENDPOINT, "http://127.0.0.1:${server.address.port}")
        S3FileDownloader.destroyInstance()

        destDir = Files.createTempDirectory("s3-traversal").toFile()
    }

    @AfterEach
    fun tearDown() {
        server.stop(0)
        System.clearProperty(S3FileDownloader.SYS_PROP_S3_API_ENDPOINT)
        System.clearProperty("aws.accessKeyId")
        System.clearProperty("aws.secretAccessKey")
        System.clearProperty("aws.region")
        S3FileDownloader.destroyInstance()
    }

    private fun handle(exchange: HttpExchange) {
        val query = exchange.requestURI.rawQuery ?: ""
        val (contentType, response) = if (query.contains("list-type=2")) {
            "application/xml" to buildListResponse().toByteArray(StandardCharsets.UTF_8)
        } else {
            "application/octet-stream" to "downloaded-content".toByteArray(StandardCharsets.UTF_8)
        }
        exchange.responseHeaders.add("Content-Type", contentType)
        exchange.sendResponseHeaders(200, response.size.toLong())
        exchange.responseBody.use { it.write(response) }
    }

    private fun buildListResponse(): String {
        val contents = objectKeys.joinToString("\n") { key ->
            "  <Contents><Key>$key</Key><Size>17</Size></Contents>"
        }
        return """<?xml version="1.0" encoding="UTF-8"?>
<ListBucketResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/">
  <Name>test</Name>
  <Prefix></Prefix>
  <KeyCount>${objectKeys.size}</KeyCount>
  <MaxKeys>1000</MaxKeys>
  <IsTruncated>false</IsTruncated>
$contents
</ListBucketResult>"""
    }

    @Test
    fun `download stores object keys within the destination directory`() {
        objectKeys = listOf("config.yaml", "subdir/response.json")

        S3FileDownloader.getInstance().downloadAllFiles("s3://test", destDir)

        assertTrue(File(destDir, "config.yaml").isFile, "config.yaml should be downloaded")
        assertTrue(File(destDir, "subdir/response.json").isFile, "subdir/response.json should be downloaded")
    }

    @Test
    fun `download rejects object keys escaping the destination directory`() {
        objectKeys = listOf("config.yaml", "../escaped.txt")

        assertThrows<Exception> {
            S3FileDownloader.getInstance().downloadAllFiles("s3://test", destDir)
        }
        assertFalse(
            File(destDir.parentFile, "escaped.txt").exists(),
            "no file may be written outside the destination directory",
        )
    }
}
