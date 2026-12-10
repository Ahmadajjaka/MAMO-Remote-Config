package com.example.remoteconfig

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RemoteStoreConfig(
  @SerialName("config_version") val configVersion: Int = 1,
  @SerialName("min_app_version_code") val minAppVersionCode: Int = 1,
  @SerialName("updated_at") val updatedAt: String = "",
  val changelog: List<String> = emptyList(),
  val theme: RemoteThemeConfig = RemoteThemeConfig(),
  val branding: RemoteBrandingConfig = RemoteBrandingConfig(),
  val occasion: RemoteOccasionConfig = RemoteOccasionConfig(),
  val announcements: List<RemoteAnnouncement> = emptyList(),
  val sections: RemoteSectionsVisibility = RemoteSectionsVisibility(),
  val ui: RemoteUiSettings = RemoteUiSettings(),
)

@Serializable
data class RemoteThemeConfig(
  val mode: String = "default", // default, ramadan, eid, custom
  @SerialName("primary_hex") val primaryHex: String? = null,
  @SerialName("secondary_hex") val secondaryHex: String? = null,
  @SerialName("accent_hex") val accentHex: String? = null,
)

@Serializable
data class RemoteBrandingConfig(
  @SerialName("store_title") val storeTitle: String = "متجر خردوات المامو",
  @SerialName("manager_subtitle") val managerSubtitle: String = "إدارة أحمد نوار المامو",
  @SerialName("logo_url") val logoUrl: String? = null,
  @SerialName("logo_sha256") val logoSha256: String? = null,
  @SerialName("splash_url") val splashUrl: String? = null,
  @SerialName("splash_sha256") val splashSha256: String? = null,
  @SerialName("background_url") val backgroundUrl: String? = null,
  @SerialName("background_sha256") val backgroundSha256: String? = null,
)

@Serializable
data class RemoteOccasionConfig(
  val enabled: Boolean = false,
  val title: String = "",
  val message: String = "",
  @SerialName("badge_text") val badgeText: String = "",
  @SerialName("banner_url") val bannerUrl: String? = null,
  @SerialName("banner_sha256") val bannerSha256: String? = null,
)

@Serializable
data class RemoteAnnouncement(
  val id: String,
  val title: String,
  val body: String,
  @SerialName("image_url") val imageUrl: String? = null,
  @SerialName("image_sha256") val imageSha256: String? = null,
  val active: Boolean = true,
)

@Serializable
data class RemoteSectionsVisibility(
  @SerialName("show_dashboard_chart") val showDashboardChart: Boolean = true,
  @SerialName("show_promo_banner") val showPromoBanner: Boolean = true,
  @SerialName("show_quick_actions") val showQuickActions: Boolean = true,
  @SerialName("show_low_stock_strip") val showLowStockStrip: Boolean = true,
  @SerialName("show_exchange_rate_widget") val showExchangeRateWidget: Boolean = true,
  @SerialName("show_occasion_card") val showOccasionCard: Boolean = true,
)

@Serializable
data class RemoteUiSettings(
  @SerialName("compact_cards") val compactCards: Boolean = false,
  @SerialName("show_usd_equivalent") val showUsdEquivalent: Boolean = true,
)

enum class RemoteSyncConnectionState {
  IDLE_OFFLINE,
  CHECKING,
  UP_TO_DATE,
  UPDATED,
  ERROR_RETAINED_LOCAL,
}

data class AssetDownloadInfo(
  val key: String,
  val url: String,
  val localPath: String?,
  val status: String, // CACHED, DOWNLOADED, FAILED, SKIPPED
)

data class RemoteConfigState(
  val activeConfig: RemoteStoreConfig = RemoteStoreConfig(),
  val hasPreviousBackupConfig: Boolean = false,
  val connectionState: RemoteSyncConnectionState = RemoteSyncConnectionState.IDLE_OFFLINE,
  val configuredUrl: String = "",
  val etag: String? = null,
  val lastCheckAt: Long = 0L,
  val lastSuccessAt: Long = 0L,
  val lastError: String? = null,
  val assetStatuses: Map<String, AssetDownloadInfo> = emptyMap(),
  val localAssetPaths: Map<String, String> = emptyMap(),
)
