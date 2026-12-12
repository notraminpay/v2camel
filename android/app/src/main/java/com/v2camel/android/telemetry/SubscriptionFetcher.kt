package com.v2camel.android.telemetry

import com.v2camel.android.core.parser.SubscriptionHeaderParser
import com.v2camel.android.core.parser.UriParser
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.data.model.SubscriptionItem
import com.v2camel.android.data.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object SubscriptionFetcher {

    data class UpdateResult(
        val success: Boolean,
        val importedCount: Int = 0,
        val error: String? = null,
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun updateSubscription(sub: SubscriptionItem): UpdateResult = withContext(Dispatchers.IO) {
        if (sub.url.isBlank()) return@withContext UpdateResult(false, error = "Empty subscription URL")
        runCatching {
            val req = Request.Builder()
                .url(sub.url.trim())
                .header("User-Agent", sub.userAgent?.ifBlank { null } ?: "V2Camel/1.0 v2rayNG/2.4.5")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateResult(false, error = "HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val usage = SubscriptionHeaderParser.parse(
                    userInfoHeader = resp.header("Subscription-Userinfo"),
                    profileTitleHeader = resp.header("Profile-Title"),
                    supportUrlHeader = resp.header("Support-Url"),
                    webPageUrlHeader = resp.header("Profile-Web-Page-Url"),
                    fallbackUrl = sub.url,
                )

                val parsed = UriParser.parseBatch(body, sub.id).profiles
                val filtered = applyFilter(parsed, sub.filter)

                // Replace old profiles belonging to this subscription while preserving others
                val others = StorageManager.getProfiles().filterNot { it.subscriptionId == sub.id }
                StorageManager.saveProfiles(filtered + others)

                val updatedSub = sub.copy(
                    remarks = sub.remarks.ifBlank { usage?.title ?: "Subscription" },
                    lastUpdatedMs = System.currentTimeMillis(),
                    usageInfo = usage ?: sub.usageInfo,
                )
                StorageManager.upsertSubscription(updatedSub)
                if (StorageManager.getSelectedProfileId().isNullOrBlank() && filtered.isNotEmpty()) {
                    StorageManager.setSelectedProfileId(filtered.first().id)
                }
                UpdateResult(true, importedCount = filtered.size)
            }
        }.getOrElse { e ->
            UpdateResult(false, error = e.message ?: e.javaClass.simpleName)
        }
    }

    private fun applyFilter(profiles: List<ProfileItem>, regex: String?): List<ProfileItem> {
        if (regex.isNullOrBlank()) return profiles
        val compiled = runCatching { Regex(regex, RegexOption.IGNORE_CASE) }.getOrNull() ?: return profiles
        return profiles.filter { compiled.containsMatchIn(it.remarks) }
    }
}
