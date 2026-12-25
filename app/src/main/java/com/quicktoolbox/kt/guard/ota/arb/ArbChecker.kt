package com.quicktoolbox.kt.guard.ota.arb

import android.util.Log
import com.quicktoolbox.kt.guard.ota.engine.OtaExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream

/**
 * Orchestrates the complete ARB extraction flow using the robust OtaExtractor engine.
 */
class ArbChecker constructor(
    private val otaExtractor: OtaExtractor
) {

    companion object {
        private const val TAG = "ArbChecker"
        private const val TIMEOUT_MS = 60_000L  // 60 seconds (generous for network/parsing)
        
        // Priority order for candidate partitions likely containing ARB metadata
        private val CANDIDATE_PARTITIONS = listOf("xbl_config", "xbl", "abl", "xbl_ramdump")
    }

    /**
     * Extract ARB status from an OTA download URL.
     *
     * @param otaDownloadUrl The URL to the OTA ZIP file
     * @return ArbResult with arb index + version, or null on failure
     */
    suspend fun checkArb(otaDownloadUrl: String): XblConfigParser.ArbResult? =
        withContext(Dispatchers.IO) {
            try {
                withTimeout(TIMEOUT_MS) {
                    doCheck(otaExtractor.open(otaDownloadUrl))
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (e is kotlinx.coroutines.TimeoutCancellationException) {
                    Log.w(TAG, "ARB check timed out")
                    null
                } else {
                    throw e
                }
            } catch (e: Exception) {
                Log.w(TAG, "ARB check failed: ${e.message}")
                null
            }
        }

    /**
     * Kiểm tra ARB trên phiên OTA đã mở sẵn (luồng quét phân vùng) — không mở
     * lại URL/file lần hai.
     */
    suspend fun checkArb(session: OtaExtractor.Session): XblConfigParser.ArbResult? =
        withContext(Dispatchers.IO) {
            try {
                withTimeout(TIMEOUT_MS) {
                    doCheck(session)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (e is kotlinx.coroutines.TimeoutCancellationException) {
                    Log.w(TAG, "ARB check timed out")
                    null
                } else {
                    throw e
                }
            } catch (e: Exception) {
                Log.w(TAG, "ARB check failed: ${e.message}")
                null
            }
        }

    private suspend fun doCheck(session: OtaExtractor.Session): XblConfigParser.ArbResult? {
        val manifestPartitions = session.manifest.partitionsList.map { it.partitionName }
        
        // 2. Iterate through candidate partitions until one is found and successfully parsed
        for (partitionName in CANDIDATE_PARTITIONS) {
            if (!manifestPartitions.contains(partitionName)) {
                Log.v(TAG, "Partition $partitionName not present in manifest, skipping...")
                continue
            }

            Log.d(TAG, "Attempting ARB extraction from partition: $partitionName")
            
            try {
                // Check partition size to prevent OOM (limit to 10 MB)
                val partitionInfo = session.manifest.partitionsList.first { it.partitionName == partitionName }
                val size = partitionInfo.newPartitionInfo.size
                if (size <= 0L || size > 10 * 1024 * 1024) {
                    Log.w(TAG, "Partition $partitionName is too large ($size bytes) for in-memory extraction, skipping...")
                    continue
                }

                // 3. Extract to memory
                val output = ByteArrayOutputStream()
                otaExtractor.extract(session, partitionName, output)
                
                val decompressedData = output.toByteArray()
                if (decompressedData.isEmpty()) {
                    Log.w(TAG, "Extracted $partitionName is empty, trying next candidate...")
                    continue
                }
                
                Log.d(TAG, "Successfully extracted $partitionName: ${decompressedData.size} bytes")

                // 4. Parse ELF64 and extract ARB
                val parser = XblConfigParser()
                val result = parser.parse(decompressedData)
                
                if (result != null) {
                    Log.i(TAG, "Obtained valid ARB result from $partitionName: $result")
                    return result
                } else {
                    Log.w(TAG, "Failed to parse ARB data from $partitionName, trying next candidate...")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error while processing partition $partitionName: ${e.message}")
            }
        }

        Log.w(TAG, "No valid ARB metadata found in candidate partitions: $CANDIDATE_PARTITIONS")
        return null
    }
}

