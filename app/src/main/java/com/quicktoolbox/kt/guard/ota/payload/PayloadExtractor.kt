package com.quicktoolbox.kt.guard.ota.payload

import chromeos_update_engine.UpdateMetadata.DeltaArchiveManifest
import chromeos_update_engine.UpdateMetadata.InstallOperation
import com.quicktoolbox.kt.guard.data.GuardSafety
import com.quicktoolbox.kt.guard.data.RootUtils
import com.quicktoolbox.kt.guard.ota.network.RangeHttpClient
import com.quicktoolbox.kt.guard.ota.resume.ExtractionState
import com.quicktoolbox.kt.guard.ota.utils.BsDiffApplier
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.brotli.BrotliCompressorInputStream
import org.tukaani.xz.XZInputStream
import java.io.ByteArrayInputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Interface for reading data from a source partition during delta OTA extraction.
 */
interface SourceReader {
    /**
     * Read data from the source partition into a [ByteArray].
     * [startBlock] and [numBlocks] are in [blockSize] units.
     */
    fun readBlocks(startBlock: Long, numBlocks: Long, blockSize: Long): ByteArray
}

/**
 * Ghi ảnh phân vùng theo đúng vị trí extent trong manifest và xác minh cuối:
 * - Khoảng trống giữa các extent và extent DISCARD được lấp zero (không nối
 *   đuôi lặng lẽ, không để file ngắn hơn kích thước manifest).
 * - Extent chồng/lùi thứ tự là lỗi manifest — dừng, không ghi đè âm thầm.
 * - Đầu ra cắt đúng [totalBytes] của manifest (op cuối có thể đệm tròn block).
 * - [finish] bắt buộc đủ [totalBytes] và khớp SHA-256 `new_partition_info.hash`
 *   khi manifest có hash (trừ khi resume dở, phần đầu không còn để băm lại).
 */
internal class VerifiedPartitionWriter(
    private val output: OutputStream,
    private val totalBytes: Long,
    private val expectedHash: ByteArray?,
    private val resumeBytes: Long = 0L
) {
    private val digest = MessageDigest.getInstance("SHA-256")
    private var logicalWritten: Long = resumeBytes
    private var emittedBytes: Long = resumeBytes
    private val zeroBuffer = ByteArray(64 * 1024)

    val bytesWritten: Long get() = logicalWritten

    private fun emit(bytes: ByteArray, offset: Int, length: Int) {
        if (length <= 0) return
        val room = (totalBytes - emittedBytes).coerceAtLeast(0L)
        val toEmit = minOf(length.toLong(), room).toInt()
        if (toEmit > 0) {
            output.write(bytes, offset, toEmit)
            if (resumeBytes == 0L) digest.update(bytes, offset, toEmit)
            emittedBytes += toEmit
        }
        logicalWritten += length
    }

    fun write(bytes: ByteArray) = emit(bytes, 0, bytes.size)

    fun writeZeros(count: Long) {
        require(count >= 0L) { "Negative zero fill: $count" }
        var remaining = count
        while (remaining > 0L) {
            val chunk = minOf(remaining, zeroBuffer.size.toLong()).toInt()
            emit(zeroBuffer, 0, chunk)
            remaining -= chunk
        }
    }

    /** Lấp zero tới [offset]; offset lùi/chồng lên dữ liệu đã ghi là lỗi. */
    fun padGapTo(offset: Long) {
        require(offset >= 0L) { "Negative extent offset: $offset" }
        if (offset < logicalWritten) {
            error(
                "Manifest có extent chồng/lùi thứ tự: extent bắt đầu ở $offset " +
                    "nhưng đã ghi $logicalWritten bytes. Dừng trích xuất để tránh file hỏng."
            )
        }
        if (offset > logicalWritten) writeZeros(offset - logicalWritten)
    }

    /**
     * Đặt [data] vào các dst extent theo thứ tự: mỗi extent nhận đúng
     * numBlocks*blockSize bytes (thiếu thì lấp zero, thừa là lỗi manifest),
     * khoảng trống giữa các extent lấp zero.
     */
    fun writePlaced(data: ByteArray, op: InstallOperation, blockSize: Long) {
        val extents = op.dstExtentsList
        require(extents.isNotEmpty()) { "Operation ${op.type} thiếu dst_extents trong manifest." }
        val dstBytes = extents.sumOf { it.numBlocks } * blockSize
        require(data.size.toLong() <= dstBytes) {
            "Dữ liệu operation (${data.size} bytes) lớn hơn dst_extents ($dstBytes bytes) trong manifest."
        }
        var dataOffset = 0
        for (extent in extents) {
            require(extent.startBlock >= 0L && extent.numBlocks >= 0L) {
                "Extent âm trong manifest: start=${extent.startBlock} num=${extent.numBlocks}"
            }
            padGapTo(extent.startBlock * blockSize)
            val extentBytes = extent.numBlocks * blockSize
            val available = (data.size - dataOffset).toLong()
            val fromData = minOf(available, extentBytes)
            if (fromData > 0L) {
                emit(data, dataOffset, fromData.toInt())
                dataOffset += fromData.toInt()
            }
            if (extentBytes > fromData) writeZeros(extentBytes - fromData)
        }
    }

    /** Đặt zero vào các dst extent (ZERO/DISCARD). */
    fun writeZeroExtents(op: InstallOperation, blockSize: Long) {
        val extents = op.dstExtentsList
        require(extents.isNotEmpty()) { "Operation ${op.type} thiếu dst_extents trong manifest." }
        for (extent in extents) {
            require(extent.startBlock >= 0L && extent.numBlocks >= 0L) {
                "Extent âm trong manifest: start=${extent.startBlock} num=${extent.numBlocks}"
            }
            padGapTo(extent.startBlock * blockSize)
            writeZeros(extent.numBlocks * blockSize)
        }
    }

    /**
     * Kết thúc: lấp zero tới đúng kích thước manifest, kiểm tra kích thước
     * và SHA-256 phân vùng. File hỏng/thiếu không bao giờ báo thành công.
     */
    fun finish(partitionName: String) {
        if (logicalWritten < totalBytes) writeZeros(totalBytes - logicalWritten)
        output.flush()
        check(emittedBytes == totalBytes) {
            "Trích xuất $partitionName thiếu dữ liệu: $emittedBytes/$totalBytes bytes."
        }
        val expected = expectedHash
        if (expected != null && expected.isNotEmpty()) {
            require(expected.size == 32) {
                "Hash phân vùng $partitionName trong manifest không phải SHA-256 (${expected.size} bytes)."
            }
            if (resumeBytes == 0L) {
                val actual = digest.digest()
                check(actual.contentEquals(expected)) {
                    "SHA-256 của $partitionName không khớp manifest OTA — file trích xuất hỏng, " +
                        "không dùng để flash. Hãy tải/trích xuất lại."
                }
            }
        }
    }
}

/** Kiểm tra chung đầu vào trích xuất một phân vùng từ manifest. */
internal fun validatePartitionForExtraction(
    partitionName: String,
    totalBytes: Long,
    blockSize: Long,
    opCount: Int
) {
    require(RootUtils.isValidPartitionName(partitionName)) {
        "Tên phân vùng trong manifest không hợp lệ: '$partitionName'"
    }
    require(totalBytes in 1L..GuardSafety.MAX_PARTITION_BYTES) {
        "Kích thước phân vùng $partitionName trong manifest bất thường: $totalBytes bytes."
    }
    require(blockSize in 512L..65536L) { "Block size trong manifest bất thường: $blockSize" }
    require(opCount in 1..200_000) { "Số operation của $partitionName bất thường: $opCount" }
}

/** Verify SHA-256 blob của một operation khi manifest có data_sha256_hash. */
internal fun verifyOpBlobHash(op: InstallOperation, opData: ByteArray, partitionName: String) {
    val expected = op.dataSha256Hash
    if (expected != null && !expected.isEmpty) {
        require(expected.size() == 32) {
            "data_sha256_hash của operation trong $partitionName không phải SHA-256."
        }
        val actual = MessageDigest.getInstance("SHA-256").digest(opData)
        check(actual.contentEquals(expected.toByteArray())) {
            "SHA-256 blob operation của $partitionName không khớp manifest — dữ liệu OTA hỏng/bị sửa."
        }
    }
}

/**
 * The core engine for decompressing and writing partition data.
 * Supports REPLACE, REPLACE_BZ, REPLACE_XZ, SOURCE_COPY, SOURCE_BSDIFF, and MOVE operations.
 * Mọi đầu ra qua [VerifiedPartitionWriter]: đủ kích thước + khớp hash manifest.
 */
class PayloadExtractor(
    private val url: String,
    private val http: RangeHttpClient,
    private val header: PayloadHeader,
    private val blockSize: Long = 4096L,
    private val sourceReader: SourceReader? = null
) {
    suspend fun extract(
        partitionName: String,
        manifest: DeltaArchiveManifest,
        output: OutputStream,
        resumeState: ExtractionState? = null,
        onProgress: suspend (done: Long, total: Long, opIndex: Int) -> Unit = { _, _, _ -> }
    ): ExtractionState {
        val partition = manifest.partitionsList
            .firstOrNull { it.partitionName == partitionName }
            ?: error("Partition '$partitionName' not found in manifest.")

        val totalBytes = partition.newPartitionInfo.size
        val ops = partition.operationsList
        validatePartitionForExtraction(partitionName, totalBytes, blockSize, ops.size)

        val startOpIdx = resumeState?.lastCompletedOpIndex?.plus(1) ?: 0
        val resumeBytes = resumeState?.bytesWritten ?: 0L
        require(startOpIdx in 0..ops.size && resumeBytes in 0L..totalBytes) {
            "Trạng thái trích xuất dở không hợp lệ cho $partitionName."
        }
        val writer = VerifiedPartitionWriter(
            output = output,
            totalBytes = totalBytes,
            expectedHash = partition.newPartitionInfo.hash?.toByteArray(),
            resumeBytes = resumeBytes
        )

        var i = startOpIdx
        while (i < ops.size) {
            currentCoroutineContext().ensureActive()
            val op = ops[i]

            if (op.type == InstallOperation.Type.ZERO || op.type == InstallOperation.Type.DISCARD) {
                writer.writeZeroExtents(op, blockSize)
                onProgress(minOf(writer.bytesWritten, totalBytes), totalBytes, i)
                i++
                continue
            }

            if (op.type == InstallOperation.Type.SOURCE_COPY || op.type == InstallOperation.Type.MOVE) {
                val reader = sourceReader ?: error("${op.type} requires a source partition reader.")
                val combined = readSourceExtents(reader, op)
                writer.writePlaced(combined, op, blockSize)
                onProgress(minOf(writer.bytesWritten, totalBytes), totalBytes, i)
                i++
                continue
            }

            if (op.dataLength == 0L) {
                // Operation không có blob nhưng có dst extent: lấp zero đúng vị trí.
                if (op.dstExtentsList.isNotEmpty()) writer.writeZeroExtents(op, blockSize)
                onProgress(minOf(writer.bytesWritten, totalBytes), totalBytes, i)
                i++
                continue
            }

            // Blob-based operations (REPLACE*, SOURCE_BSDIFF): coalesce contiguous ops.
            val bundleOps = mutableListOf<InstallOperation>()
            bundleOps.add(op)

            require(op.dataOffset >= 0L) { "data_offset âm trong manifest: ${op.dataOffset}" }
            val bundleStart = header.blobOffset + op.dataOffset
            var bundleLength = op.dataLength
            val maxBundleSize = 4 * 1024 * 1024L // 4MB
            val maxSingleOpSize = 64 * 1024 * 1024L // 64MB hard cap for single uncoalesced op
            require(bundleLength in 1..maxSingleOpSize) {
                "Invalid operation dataLength: $bundleLength bytes"
            }

            var nextIdx = i + 1
            while (nextIdx < ops.size) {
                currentCoroutineContext().ensureActive()
                val nextOp = ops[nextIdx]
                val isContiguous = nextOp.dataOffset == (ops[nextIdx - 1].dataOffset + ops[nextIdx - 1].dataLength)
                val isBlobOp = nextOp.dataLength > 0 &&
                               nextOp.type != InstallOperation.Type.ZERO &&
                               nextOp.type != InstallOperation.Type.DISCARD &&
                               nextOp.type != InstallOperation.Type.MOVE &&
                               nextOp.type != InstallOperation.Type.SOURCE_COPY

                if (isContiguous && isBlobOp && (bundleLength + nextOp.dataLength <= maxBundleSize)) {
                    bundleOps.add(nextOp)
                    bundleLength += nextOp.dataLength
                    nextIdx++
                } else {
                    break
                }
            }

            val bundleEnd = bundleStart + bundleLength - 1
            val bundleData = http.fetchBytes(url, bundleStart, bundleEnd)
            check(bundleData.size.toLong() == bundleLength) {
                "Dữ liệu tải về thiếu: ${bundleData.size}/$bundleLength bytes."
            }

            var offsetInBundle = 0
            for ((index, bOp) in bundleOps.withIndex()) {
                currentCoroutineContext().ensureActive()
                val opData = bundleData.copyOfRange(offsetInBundle, offsetInBundle + bOp.dataLength.toInt())
                verifyOpBlobHash(bOp, opData, partitionName)
                val raw = processOperation(opData, bOp, partitionName)
                writer.writePlaced(raw, bOp, blockSize)
                offsetInBundle += bOp.dataLength.toInt()
                onProgress(minOf(writer.bytesWritten, totalBytes), totalBytes, i + index)
            }

            i += bundleOps.size
        }

        writer.finish(partitionName)
        return ExtractionState(
            partitionName        = partitionName,
            lastCompletedOpIndex = ops.size - 1,
            bytesWritten         = totalBytes,
            totalBytes           = totalBytes
        )
    }

    private fun readSourceExtents(reader: SourceReader, op: InstallOperation): ByteArray {
        val totalExtentBytes = op.srcExtentsList.sumOf { it.numBlocks } * blockSize
        require(totalExtentBytes in 0..128L * 1024 * 1024) {
            "Source extent size out of range: $totalExtentBytes"
        }
        val combined = ByteArray(totalExtentBytes.toInt())
        var writePos = 0
        for (extent in op.srcExtentsList) {
            require(extent.startBlock >= 0L && extent.numBlocks >= 0L) {
                "Source extent âm trong manifest."
            }
            val data = reader.readBlocks(extent.startBlock, extent.numBlocks, blockSize)
            require(writePos + data.size <= combined.size) { "Source data vượt dst_extents." }
            System.arraycopy(data, 0, combined, writePos, data.size)
            writePos += data.size
        }
        return if (writePos == combined.size) combined else combined.copyOf(writePos)
    }

    internal fun readBoundedBytes(input: java.io.InputStream, maxBytes: Long): ByteArray {
        val cap = maxBytes.coerceIn(1L, 128L * 1024 * 1024)
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16384)
        var total = 0L
        while (true) {
            val r = input.read(buf)
            if (r == -1) break
            if (total + r > cap) {
                error("Decompressed operation output exceeded maximum allowed size ($cap bytes)")
            }
            out.write(buf, 0, r)
            total += r
        }
        return out.toByteArray()
    }

    private fun processOperation(data: ByteArray, op: InstallOperation, partitionName: String): ByteArray {
        val stream = ByteArrayInputStream(data)
        val expectedDstBytes = op.dstExtentsList.sumOf { it.numBlocks } * blockSize
        val maxDecompressedBytes = maxOf(expectedDstBytes, 16L * 1024 * 1024)
        return when (op.type) {
            InstallOperation.Type.REPLACE ->
                data

            InstallOperation.Type.REPLACE_BZ ->
                BZip2CompressorInputStream(stream).use { readBoundedBytes(it, maxDecompressedBytes) }

            InstallOperation.Type.REPLACE_XZ ->
                XZInputStream(stream).use { readBoundedBytes(it, maxDecompressedBytes) }

            InstallOperation.Type.SOURCE_BSDIFF,
            InstallOperation.Type.BROTLI_BSDIFF -> {
                val reader = sourceReader ?: error("${op.type} requires a source partition reader.")
                val combined = readSourceExtents(reader, op)
                val oldData = if (op.srcLength in 1..combined.size.toLong()) {
                    combined.copyOfRange(0, op.srcLength.toInt())
                } else {
                    combined
                }
                val patch = if (op.type == InstallOperation.Type.BROTLI_BSDIFF) {
                    BrotliCompressorInputStream(stream).use { readBoundedBytes(it, maxDecompressedBytes) }
                } else {
                    data
                }
                val raw = BsDiffApplier.applyPatch(oldData, patch)
                require(raw.size.toLong() <= maxOf(expectedDstBytes, 128L * 1024 * 1024)) {
                    "Kết quả bsdiff vượt kích thước dst_extents."
                }
                raw
            }

            InstallOperation.Type.ZERO,
            InstallOperation.Type.DISCARD,
            InstallOperation.Type.MOVE,
            InstallOperation.Type.SOURCE_COPY ->
                ByteArray(0)

            else ->
                error(
                    "Operation type '${op.type}' in partition '$partitionName' is not supported. " +
                    "This usually means the OTA uses an advanced delta format (like PUFFDIFF or ZUCCHINI)."
                )
        }
    }
}
