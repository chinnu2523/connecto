package com.example.connecto.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody


data class AuthResult(
    val id: String,
    val username: String,
    val displayName: String,
    val email: String,
    val token: String?,
    val avatarUrl: String?,
    val phoneNumber: String? = null,
    val twoFactorEnabled: Boolean = false,
    val twoFactorMethod: String? = "sms",
    val requires2Fa: Boolean = false,
    val maskedDestination: String? = null,
    val devOtp: String? = null,
    val isEmailVerified: Boolean = false,
    val isTemporarilyBlocked: Boolean = false,
    val verificationDaysLeft: Int? = null
)

data class EmailVerificationStatus(
    val isEmailVerified: Boolean = true,
    val isTemporarilyBlocked: Boolean = false,
    val verificationDaysLeft: Int? = null,
    val verificationDeadline: String? = null
)

data class OtpRequestResult(
    val status: String,
    val message: String,
    val method: String,
    val maskedDestination: String?,
    val identifier: String?,
    val devOtp: String? = null
)

data class OtpVerifyResult(
    val status: String,
    val verified: Boolean,
    val identifier: String?,
    val message: String
)

data class TwoFactorToggleResult(
    val status: String,
    val twoFactorEnabled: Boolean,
    val twoFactorMethod: String?,
    val phoneNumber: String?,
    val message: String
)

data class UserSessionDto(
    val id: String,
    val deviceName: String,
    val location: String,
    val ipAddress: String,
    val createdAt: String,
    val lastActiveAt: String,
    val isCurrent: Boolean,
    val phoneType: String? = null,
    val phoneVersion: String? = null,
    val osVersion: String? = null,
    val deviceType: String? = null
)

data class UserDto(
    val id: String,
    val username: String,
    val displayName: String,
    val email: String,
    val avatarUrl: String?
)

data class ChannelDto(
    val id: String,
    val name: String,
    val type: String
)

data class GroupDto(
    val id: String,
    val name: String,
    val type: String = "group",
    val description: String = "",
    val iconUrl: String? = null,
    val memberCount: Int = 0,
    val members: List<String> = emptyList(),
    val isCreatedByMe: Boolean = false,
    val admin: String = "",
    val creator: String = ""
)

data class PollOptionDto(
    val text: String,
    val votes: List<String> = emptyList()
)

data class PollDto(
    val id: String,
    val question: String,
    val options: List<PollOptionDto> = emptyList(),
    val author: String = "",
    val authorName: String = "",
    val channelId: String = "",
    val multiple: Boolean = false,
    val totalVotes: Int = 0,
    val closed: Boolean = false,
    val createdAt: String = "",
    val timestamp: String = ""
)

data class CloudWallpaperDto(
    val id: String = "",
    val userId: String = "",
    val conversationId: String? = null,
    val wallpaperType: String = "preset", // "preset" or "custom_image"
    val presetId: String? = null,
    val imageUrl: String? = null,
    val dim: Float = 0.50f,
    val blur: Float = 0.0f,
    val zoom: Float = 1.0f,
    val offsetX: Float = 0.0f,
    val offsetY: Float = 0.0f,
    val fitMode: String = "crop",
    val updatedAt: String? = null,
    val updatedByUserId: String? = null,
    val updatedByUsername: String? = null,
    val isShared: Boolean = false
)

data class WallpapersFetchResult(
    val privateWallpapers: List<CloudWallpaperDto> = emptyList(),
    val sharedWallpapers: List<CloudWallpaperDto> = emptyList()
)

data class MessageDto(
    val id: String,
    val channelId: String?,
    val authorId: String,
    val authorName: String,
    val content: String,
    val createdAt: String,
    val authorAvatar: String? = null,
    val type: String = "text",
    val pollId: String? = null,
    val poll: PollDto? = null,
    val timerSeconds: Int? = null,
    val expiresAt: String? = null,
    val replyToId: String? = null,
    val replyToContent: String? = null,
    val replyToAuthor: String? = null,
    val isRead: Boolean? = null,
    val reactions: Map<String, List<String>> = emptyMap(),
    val seenBy: List<String> = emptyList(),
    val readAt: String? = null,
    val replyToMessageId: String? = null,
    val replyToSenderName: String? = null,
    val replyToText: String? = null,
    val isOnline: Boolean = false,
    val lastSeen: String? = null,
    val isSilent: Boolean = false,
    val isWhisper: Boolean = false,
    val isVaultHidden: Boolean = false
)

data class MessagesPageDto(
    val messages: List<MessageDto> = emptyList(),
    val hasMore: Boolean = false,
    val nextCursor: String? = null
)

data class GuestRoomHostDto(
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null
)

data class GuestRoomDto(
    val roomCode: String,
    val roomUrl: String,
    val title: String,
    val hostUserId: String? = null,
    val hostUsername: String? = null,
    val hostDisplayName: String? = null,
    val allowVoice: Boolean = true,
    val expiresAt: String? = null,
    val host: GuestRoomHostDto? = null
) {
    val shareUrl: String get() = roomUrl
}

data class VaultSettingsDto(
    val hasSecretVault: Boolean,
    val secretVaultCodeHash: String?,
    val hideLockedChats: Boolean,
    val hideOnline: Boolean = false,
    val hideLastSeen: Boolean = false,
    val isStealth: Boolean = false
)

data class PinnedMessageDto(
    val messageId: String,
    val channelId: String,
    val authorName: String,
    val content: String,
    val pinnedBy: String,
    val pinnedAt: String
)

data class UserSearchResultDto(
    val id: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String?,
    val relationStatus: String
)

data class CloudMessageSearchResult(
    val id: String,
    val channelId: String,
    val content: String,
    val senderId: String,
    val authorName: String,
    val authorUsername: String,
    val createdAt: String
)

data class FriendRequestItemDto(
    val id: String,
    val senderId: String,
    val senderUsername: String,
    val senderDisplayName: String,
    val senderAvatarUrl: String?,
    val createdAt: String
)

data class FriendshipDto(
    val id: String,
    val userId: String,
    val friendId: String,
    val friendUsername: String,
    val friendDisplayName: String,
    val friendAvatarUrl: String?,
    val friendBannerUrl: String? = null,
    val status: String,
    val isOnline: Boolean = false,
    val isStealth: Boolean = false,
    val bio: String? = null,
    val lastMessage: String? = null,
    val lastMessageTimestamp: Long = 0L,
    val unreadCount: Int = 0,
    val lastSeen: String? = null,
    val seenBy: List<String> = emptyList(),
    val reactions: List<String> = emptyList(),
    val isAdmin: Boolean = false
)

data class NotificationDto(
    val id: String,
    val userId: String,
    val type: String,
    val title: String,
    val content: String,
    val senderUsername: String? = null,
    val senderAvatar: String? = null,
    val referenceId: String? = null,
    val isRead: Boolean = false,
    val createdAt: String = ""
)

data class LeaderboardUserDto(
    val username: String,
    val nickname: String,
    val avatar: String?,
    val rank: String,
    val xp: Int,
    val streak: Int,
    val badge: String
)

data class LeaderboardResponseDto(
    val totalShinobi: Int,
    val leaderboard: List<LeaderboardUserDto>
)

data class PlatformStatsDto(
    val activeShinobi: Int,
    val clansFormed: Int,
    val messagesSent: Int,
    val onlineUsers: Int
)

data class VoiceParticipantDto(
    val username: String,
    val nickname: String,
    val avatar: String?,
    val rank: String?,
    val muted: Boolean = false,
    val speaking: Boolean = false
)

data class VoiceRoomDto(
    val id: String,
    val name: String,
    val topic: String,
    val icon: String,
    val creator: String,
    val participantCount: Int,
    val participants: List<VoiceParticipantDto>,
    val code: String = ""
)

data class CallLogDto(
    val id: String,
    val username: String,
    val callerName: String,
    val callType: String,
    val roomName: String = "",
    val roomCode: String = "",
    val durationSeconds: Int = 0,
    val isMissed: Boolean = false,
    val isOutgoing: Boolean = true,
    val createdAt: String = "",
    val callerAvatar: String? = null
)

data class UsernameCheckResult(
    val available: Boolean = false,
    val valid: Boolean = false,
    val message: String = "",
    val username: String = ""
)

data class EmailCheckResult(
    val valid: Boolean = false,
    val available: Boolean = false,
    val message: String = "",
    val email: String = ""
)

data class ProfileDataDto(
    val id: String = "",
    val username: String = "",
    val displayName: String = "",
    val fullName: String = "",
    val bio: String = "",
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val email: String? = null,
    val phoneNumber: String? = null,
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val location: String? = null,
    val usernameChanged: Boolean = false,
    val twoFactorEnabled: Boolean = false,
    val twoFactorMethod: String? = "sms",
    val isStealth: Boolean = false,
    val isOnline: Boolean = false,
    val isEmailVerified: Boolean = true,
    val isTemporarilyBlocked: Boolean = false,
    val verificationDaysLeft: Int? = null,
    val verificationDeadline: String? = null,
    val lastSeen: String? = null,
    val seenBy: List<String> = emptyList(),
    val reactions: Map<String, List<String>> = emptyMap()
)

object ConnectoApiClient {
    fun getSessionPrefs(ctx: android.content.Context): android.content.SharedPreferences {
        return com.example.connecto.security.SecureStorageManager.getEncryptedPrefs(ctx)
    }

    fun getPersistentDeviceId(context: android.content.Context? = null): String {
        val ctx = context ?: applicationContext
        return if (ctx != null) {
            com.example.connecto.security.SecureStorageManager.getOrCreateDeviceId(ctx)
        } else {
            "dev_android_unknown"
        }
    }

    private val sessionFetchMutex = Mutex()
    @Volatile
    private var lastSessionFetchTime = 0L
    @Volatile
    private var cachedSessions: List<UserSessionDto> = emptyList()


    @Volatile
    var sessionToken: String? = null

    @Volatile
    var sessionCookie: String? = null

    @Volatile
    var currentUserId: String? = null

    @Volatile
    var currentUsername: String? = null

    @Volatile
    var currentUserEmail: String? = null

    @Volatile
    var currentUserDisplayName: String? = null

    @Volatile
    var onSessionExpired: ((String) -> Unit)? = null

    @Volatile
    var currentSessionId: String? = null

    @Volatile
    var cachedE2ESecret: String? = null

    fun getE2ESecret(): String? {
        val memory = cachedE2ESecret
        if (!memory.isNullOrBlank()) return memory
        val ctx = applicationContext ?: return null
        return try {
            val prefs = getSessionPrefs(ctx)
            val s = prefs.getString("e2e_secret", null)?.takeIf { it.isNotBlank() }
            if (s != null) {
                cachedE2ESecret = s
            }
            s
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchE2ESecret(): String? = withContext(Dispatchers.IO) {
        try {
            val response = executeRequest(
                endpoint = "/api/v1/e2e/secret",
                method = "GET",
                body = null,
                token = sessionToken ?: getPersistedToken()
            )
            if (response.isSuccess) {
                val json = JSONObject(response.getOrThrow())
                val secret = json.optString("e2e_secret").takeIf { it.isNotBlank() }
                if (secret != null) {
                    cachedE2ESecret = secret
                    val ctx = applicationContext
                    if (ctx != null) {
                        try {
                            val prefs = getSessionPrefs(ctx)
                            prefs.edit().putString("e2e_secret", secret).apply()
                        } catch (_: Exception) {}
                    }
                }
                secret
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    @Volatile
    private var sessionRefreshGraceUntil: Long = 0L

    fun triggerSessionExpired(reason: String) {
        if (System.currentTimeMillis() < sessionRefreshGraceUntil) {
            android.util.Log.d("ConnectoApiClient", "Ignoring transient 401 during session token refresh grace window: $reason")
            return
        }
        if (currentUsername == "guest" || sessionToken == "guest_token_sandbox") {
            android.util.Log.d("ConnectoApiClient", "Ignoring session expired in guest mode: $reason")
            return
        }
        android.util.Log.w("ConnectoApiClient", "Session expired triggered: $reason")
        sessionToken = null
        currentUserId = null
        currentSessionId = null
        cachedE2ESecret = null
        val ctx = applicationContext
        if (ctx != null) {
            try {
                val prefs = getSessionPrefs(ctx)
                prefs.edit()
                    .putBoolean("is_logged_in", false)
                    .remove("token")
                    .remove("current_session_id")
                    .remove("e2e_secret")
                    .apply()
            } catch (_: Exception) {}
        }
        onSessionExpired?.invoke(reason)
    }

    fun getSessionTokenHash(): String {
        val token = sessionToken ?: getPersistedToken() ?: return ""
        return try {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            val bytes = md.digest(token.toByteArray(Charsets.UTF_8))
            bytes.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) { "" }
    }

    // Set by WebSocket typing events; null means no one is typing in the community channel
    @Volatile
    var activeTypingUser: String? = null

    @Volatile
    var currentUserAvatar: String? = null

    private val _currentUserAvatarState = MutableStateFlow<String?>(null)
    val currentUserAvatarState: StateFlow<String?> = _currentUserAvatarState.asStateFlow()

    val currentUserAvatarUrl: String?
        get() = currentUserAvatar ?: _currentUserAvatarState.value

    @Volatile
    var currentUserBanner: String? = null

    private val _currentUserBannerState = MutableStateFlow<String?>(null)
    val currentUserBannerState: StateFlow<String?> = _currentUserBannerState.asStateFlow()

    val currentUserBannerUrl: String?
        get() = currentUserBanner ?: _currentUserBannerState.value

    @Volatile
    var cachedVoiceRooms: List<VoiceRoomDto> = emptyList()

    @Volatile
    var cachedCallLogs: List<CallLogDto> = emptyList()

    @Volatile
    var cachedFriends: List<FriendshipDto> = emptyList()

    @Volatile
    var lastFriendsCacheTime: Long = 0L

    @Volatile
    var lastFriendsCacheUser: String? = null

    @Volatile
    var cachedGroups: List<GroupDto> = emptyList()

    @Volatile
    var lastGroupsCacheTime: Long = 0L

    object ConnectoTabSyncStore {
        private val lastSyncedTimestamps = java.util.concurrent.ConcurrentHashMap<String, Long>()
        private val staleFlags = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
        const val STALE_THRESHOLD_MS = 30_000L

        @Volatile var cachedFriendsList: List<FriendshipDto> = emptyList()
        @Volatile var cachedGroupsList: List<GroupDto> = emptyList()
        @Volatile var cachedChannelsList: List<ChannelDto> = emptyList()
        @Volatile var cachedCallLogsList: List<CallLogDto> = emptyList()
        @Volatile var cachedUserProfile: ProfileDataDto? = null

        fun isTabStale(tabName: String): Boolean {
            if (staleFlags[tabName] == true) return true
            val lastSync = lastSyncedTimestamps[tabName] ?: 0L
            return (System.currentTimeMillis() - lastSync) > STALE_THRESHOLD_MS
        }

        fun markTabSynced(tabName: String) {
            lastSyncedTimestamps[tabName] = System.currentTimeMillis()
            staleFlags[tabName] = false
        }

        fun markTabStale(tabName: String) {
            staleFlags[tabName] = true
        }

        fun getLastSynced(tabName: String): Long {
            return lastSyncedTimestamps[tabName] ?: 0L
        }
    }

    @Volatile
    var isStealthMode: Boolean = false

    private val _isStealthModeState = MutableStateFlow<Boolean>(false)
    val isStealthModeState: StateFlow<Boolean> = _isStealthModeState.asStateFlow()

    @Volatile
    var isHideOnline: Boolean = false
    private val _isHideOnlineState = MutableStateFlow<Boolean>(false)
    val isHideOnlineState: StateFlow<Boolean> = _isHideOnlineState.asStateFlow()

    @Volatile
    var isHideLastSeen: Boolean = false
    private val _isHideLastSeenState = MutableStateFlow<Boolean>(false)
    val isHideLastSeenState: StateFlow<Boolean> = _isHideLastSeenState.asStateFlow()

    fun updateStealthModeState(stealth: Boolean) {
        isStealthMode = stealth
        _isStealthModeState.value = stealth
    }

    fun updatePrivacySettings(hideOnline: Boolean, hideLastSeen: Boolean) {
        isHideOnline = hideOnline
        _isHideOnlineState.value = hideOnline
        isHideLastSeen = hideLastSeen
        _isHideLastSeenState.value = hideLastSeen
        val stealth = hideOnline || hideLastSeen
        isStealthMode = stealth
        _isStealthModeState.value = stealth
    }

    private val _emailVerificationState = MutableStateFlow<EmailVerificationStatus>(EmailVerificationStatus())
    val emailVerificationState: StateFlow<EmailVerificationStatus> = _emailVerificationState.asStateFlow()

    fun updateVerificationState(isVerified: Boolean, isBlocked: Boolean = false, daysLeft: Int? = null, deadline: String? = null) {
        _emailVerificationState.value = EmailVerificationStatus(
            isEmailVerified = isVerified,
            isTemporarilyBlocked = false,
            verificationDaysLeft = null,
            verificationDeadline = null
        )
    }

    @Volatile
    var currentUserIsAdmin: Boolean = false

    private val _currentUserIsAdminState = MutableStateFlow<Boolean>(false)
    val currentUserIsAdminState: StateFlow<Boolean> = _currentUserIsAdminState.asStateFlow()

    private val _activeServerTypeState = MutableStateFlow<String>(ConnectoNetworkConfig.activeServerType)
    val activeServerTypeState: StateFlow<String> = _activeServerTypeState.asStateFlow()

    fun updateAdminState(isAdmin: Boolean) {
        currentUserIsAdmin = isAdmin
        ConnectoNetworkConfig.isUserAdmin = isAdmin
        _currentUserIsAdminState.value = isAdmin
        try {
            com.example.connecto.security.ScreenSecurityManager.applySecurityPolicy()
        } catch (_: Exception) {}
    }

    fun updateServerType(serverType: String) {
        val type = if (serverType.equals("tailscale", ignoreCase = true) || serverType.equals("local_server", ignoreCase = true)) "Tailscale" else "Cloudflare"
        ConnectoNetworkConfig.activeServerType = type
        _activeServerTypeState.value = type
    }

    suspend fun setPresenceOffline(username: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val user = (username ?: currentUsername)?.trim()?.lowercase()?.removePrefix("@") ?: return@withContext Result.success(false)
            val jsonBody = org.json.JSONObject().apply {
                put("username", user)
            }
            val res = executeRequest(
                endpoint = "/api/presence/offline",
                method = "POST",
                body = jsonBody.toString(),
                token = sessionToken
            )
            Result.success(res.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setPresenceOnline(username: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val user = (username ?: currentUsername)?.trim()?.lowercase()?.removePrefix("@") ?: return@withContext Result.success(false)
            val jsonBody = org.json.JSONObject().apply {
                put("username", user)
            }
            val res = executeRequest(
                endpoint = "/api/presence/online",
                method = "POST",
                body = jsonBody.toString(),
                token = sessionToken
            )
            Result.success(res.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendHeartbeat(): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val res = executeRequest(
                endpoint = "/api/user/heartbeat",
                method = "POST",
                body = "{}",
                token = sessionToken
            )
            Result.success(res.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private var applicationContext: android.content.Context? = null

    fun updateAvatarState(avatarUrl: String?, context: android.content.Context? = null) {
        currentUserAvatar = avatarUrl
        _currentUserAvatarState.value = avatarUrl
        val ctx = context ?: applicationContext
        if (ctx != null && !avatarUrl.isNullOrBlank()) {
            try {
                val prefs = getSessionPrefs(ctx)
                prefs.edit().putString("avatar_url", avatarUrl).apply()
                val user = currentUsername
                if (!user.isNullOrBlank()) {
                    val pPrefs = ctx.getSharedPreferences("connecto_user_profile_prefs", android.content.Context.MODE_PRIVATE)
                    pPrefs.edit().putString("photo_uri_$user", avatarUrl).apply()
                }
            } catch (_: Exception) {}
        }
    }

    fun updateBannerState(bannerUrl: String?, context: android.content.Context? = null) {
        val cleanBanner = bannerUrl?.trim()?.takeIf { it.isNotBlank() && it.lowercase() != "null" }
        currentUserBanner = cleanBanner
        _currentUserBannerState.value = cleanBanner
        val ctx = context ?: applicationContext
        if (ctx != null) {
            try {
                val prefs = getSessionPrefs(ctx)
                if (cleanBanner == null) {
                    prefs.edit().remove("banner_url").apply()
                } else {
                    prefs.edit().putString("banner_url", cleanBanner).apply()
                }
                val user = currentUsername
                if (!user.isNullOrBlank()) {
                    val pPrefs = ctx.getSharedPreferences("connecto_user_profile_prefs", android.content.Context.MODE_PRIVATE)
                    if (cleanBanner == null) {
                        pPrefs.edit().remove("banner_uri_$user").apply()
                    } else {
                        pPrefs.edit().putString("banner_uri_$user", cleanBanner).apply()
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun initSessionFromPrefs(context: android.content.Context) {
        applicationContext = context.applicationContext
        try {
            val securePrefs = getSessionPrefs(context)
            val legacyPrefs = context.getSharedPreferences("connecto_session_prefs", android.content.Context.MODE_PRIVATE)

            val isLoggedIn = securePrefs.getBoolean("is_logged_in", false) || legacyPrefs.getBoolean("is_logged_in", false)
            val savedUsername = securePrefs.getString("username", null) ?: legacyPrefs.getString("username", null)
            val savedToken = securePrefs.getString("token", null) ?: legacyPrefs.getString("token", null)

            if (isLoggedIn && !savedUsername.isNullOrEmpty()) {
                sessionToken = savedToken
                currentUserId = securePrefs.getString("user_id", null) ?: legacyPrefs.getString("user_id", null)
                currentSessionId = securePrefs.getString("current_session_id", null) ?: legacyPrefs.getString("current_session_id", null)
                currentUsername = savedUsername
                currentUserEmail = securePrefs.getString("email", null) ?: legacyPrefs.getString("email", null)
                currentUserDisplayName = securePrefs.getString("display_name", null) ?: legacyPrefs.getString("display_name", null)
                val savedAvatar = securePrefs.getString("avatar_url", null) ?: legacyPrefs.getString("avatar_url", null)
                updateAvatarState(savedAvatar)
                val pPrefs = context.getSharedPreferences("connecto_user_profile_prefs", android.content.Context.MODE_PRIVATE)
                val savedBanner = securePrefs.getString("banner_url", null) ?: legacyPrefs.getString("banner_url", null) ?: pPrefs.getString("banner_uri_$savedUsername", null)
                updateBannerState(savedBanner)
                val cleanUser = savedUsername.trim().lowercase().removePrefix("@")
                val isAdmin = securePrefs.getBoolean("is_admin", false) || legacyPrefs.getBoolean("is_admin", false) || (cleanUser in listOf("chinnu14754x", "chinnu", "vivek551"))
                updateAdminState(isAdmin)
                if (isAdmin) {
                    try {
                        securePrefs.edit().putBoolean("is_admin", true).apply()
                        legacyPrefs.edit().putBoolean("is_admin", true).apply()
                    } catch (_: Exception) {}
                }
                cachedE2ESecret = securePrefs.getString("e2e_secret", null) ?: legacyPrefs.getString("e2e_secret", null)

                // Unify metadata in secure prefs and purge any plaintext secrets from legacy prefs
                try {
                    securePrefs.edit()
                        .putBoolean("is_logged_in", true)
                        .putString("username", savedUsername)
                        .putString("user_id", currentUserId)
                        .putString("display_name", currentUserDisplayName)
                        .apply()
                    legacyPrefs.edit()
                        .putBoolean("is_logged_in", true)
                        .putString("username", savedUsername)
                        .putString("user_id", currentUserId)
                        .putString("display_name", currentUserDisplayName)
                        .remove("token")
                        .remove("e2e_secret")
                        .remove("session_id")
                        .apply()
                    if (!savedToken.isNullOrBlank()) {
                        securePrefs.edit().putString("token", savedToken).apply()
                    }
                } catch (_: Exception) {}
            }
            if (cachedCallLogs.isEmpty()) {
                cachedCallLogs = loadCallLogsCache(context)
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    fun saveCallLogsCache(context: android.content.Context?, list: List<CallLogDto>) {
        val ctx = context ?: applicationContext ?: return
        try {
            val prefs = ctx.getSharedPreferences("connecto_call_logs_cache", android.content.Context.MODE_PRIVATE)
            val arr = JSONArray()
            for (item in list.take(60)) {
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("username", item.username)
                    put("caller_name", item.callerName)
                    put("call_type", item.callType)
                    put("room_name", item.roomName)
                    put("room_code", item.roomCode)
                    put("duration_seconds", item.durationSeconds)
                    put("is_missed", item.isMissed)
                    put("is_outgoing", item.isOutgoing)
                    put("created_at", item.createdAt)
                    put("caller_avatar", item.callerAvatar ?: "")
                }
                arr.put(obj)
            }
            prefs.edit().putString("call_logs_json", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun loadCallLogsCache(context: android.content.Context?): List<CallLogDto> {
        val ctx = context ?: applicationContext ?: return emptyList()
        try {
            val prefs = ctx.getSharedPreferences("connecto_call_logs_cache", android.content.Context.MODE_PRIVATE)
            val raw = prefs.getString("call_logs_json", null) ?: return emptyList()
            val arr = JSONArray(raw)
            val list = mutableListOf<CallLogDto>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                list.add(
                    CallLogDto(
                        id = item.optString("id"),
                        username = item.optString("username"),
                        callerName = item.optString("caller_name"),
                        callType = item.optString("call_type", "Voice Call"),
                        roomName = item.optString("room_name"),
                        roomCode = item.optString("room_code"),
                        durationSeconds = item.optInt("duration_seconds", 0),
                        isMissed = item.optBoolean("is_missed", false),
                        isOutgoing = item.optBoolean("is_outgoing", true),
                        createdAt = item.optString("created_at", "Recent"),
                        callerAvatar = item.optString("caller_avatar").takeIf { it.isNotBlank() }
                    )
                )
            }
            return list
        } catch (_: Exception) {
            return emptyList()
        }
    }

    fun getPersistedToken(): String? {
        val inMemory = sessionToken
        if (!inMemory.isNullOrBlank()) return inMemory
        val ctx = applicationContext ?: return null
        return try {
            val securePrefs = getSessionPrefs(ctx)
            var t = securePrefs.getString("token", null)?.takeIf { it.isNotBlank() }
            if (t.isNullOrBlank()) {
                val legacy = ctx.getSharedPreferences("connecto_session_prefs", android.content.Context.MODE_PRIVATE)
                t = legacy.getString("token", null)?.takeIf { it.isNotBlank() }
                if (t != null) {
                    try { securePrefs.edit().putString("token", t).apply() } catch (_: Exception) {}
                }
            }
            if (t != null) {
                sessionToken = t
            }
            t
        } catch (_: Exception) {
            null
        }
    }

    fun getPhoneModel(): String {
        val manufacturer = android.os.Build.MANUFACTURER.orEmpty().trim()
        val model = android.os.Build.MODEL.orEmpty().trim()
        return if (model.lowercase().startsWith(manufacturer.lowercase())) {
            model.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }
        } else if (manufacturer.isNotBlank()) {
            val formattedMan = manufacturer.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }
            "$formattedMan $model"
        } else {
            model.ifBlank { "Android Smartphone" }
        }
    }

    fun getPhoneVersion(): String {
        val release = android.os.Build.VERSION.RELEASE
        val sdk = android.os.Build.VERSION.SDK_INT
        return "Android $release (API $sdk)"
    }

    fun getDeviceType(context: android.content.Context? = null): String {
        val isEmulator = android.os.Build.FINGERPRINT.startsWith("generic") ||
                android.os.Build.MODEL.contains("google_sdk") ||
                android.os.Build.MODEL.contains("Emulator") ||
                android.os.Build.MODEL.contains("Android SDK") ||
                android.os.Build.HARDWARE.contains("goldfish") ||
                android.os.Build.HARDWARE.contains("ranchu") ||
                android.os.Build.PRODUCT.contains("sdk")
        val ctx = context ?: applicationContext
        if (ctx != null) {
            val screenLayout = ctx.resources.configuration.screenLayout
            val isTablet = (screenLayout and android.content.res.Configuration.SCREENLAYOUT_SIZE_MASK) >= android.content.res.Configuration.SCREENLAYOUT_SIZE_LARGE
            if (isTablet) return if (isEmulator) "Tablet (Emulator)" else "Tablet"
        }
        return if (isEmulator) "Smartphone (Emulator)" else "Smartphone"
    }

    fun getDynamicUserAgent(): String {
        val osVer = android.os.Build.VERSION.RELEASE
        val sdk = android.os.Build.VERSION.SDK_INT
        val model = getPhoneModel()
        return "Mozilla/5.0 (Linux; Android $osVer; API $sdk; $model) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36 Connecto/4.4"
    }

    val USER_AGENT: String get() = getDynamicUserAgent()

    suspend fun checkHealth(): Boolean = withContext(Dispatchers.IO) {
        val candidateUrls = ConnectoNetworkConfig.getCandidateBases()
        val healthEndpoints = listOf("/api/health", "/api/status", "/api/v1/health", "/api/members")
        for (base in candidateUrls) {
            for (path in healthEndpoints) {
                try {
                    android.util.Log.d("ConnectoSync", "checkHealth: connecting to $base$path")
                    val url = URL("$base$path")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 8000
                        readTimeout = 8000
                        setRequestProperty("User-Agent", USER_AGENT)
                        setRequestProperty("Accept", "application/json")
                    }
                    val code = conn.responseCode
                    android.util.Log.d("ConnectoSync", "checkHealth: $base$path returned $code")
                    if (code == 503) {
                        android.util.Log.w("ConnectoSync", "checkHealth: $base$path returned 503 Service Unavailable (Maintenance Mode)")
                        return@withContext false
                    }
                    if (code in 200..299) {
                        val body = try {
                            conn.inputStream.bufferedReader().use { it.readText() }
                        } catch (_: Exception) { "" }

                        val isMaintenance = try {
                            val json = JSONObject(body)
                            json.optBoolean("maintenance", false) ||
                            json.optString("status").equals("maintenance", ignoreCase = true) ||
                            json.optString("mode").equals("maintenance", ignoreCase = true) ||
                            json.optString("active_server").equals("maintenance", ignoreCase = true)
                        } catch (_: Exception) {
                            body.contains("\"maintenance\":true") || body.contains("\"status\":\"maintenance\"")
                        }

                        if (isMaintenance) {
                            android.util.Log.w("ConnectoSync", "checkHealth: Server response indicates MAINTENANCE mode: $body")
                            return@withContext false
                        }

                        ConnectoNetworkConfig.activeBaseUrl = base
                        return@withContext true
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ConnectoSync", "checkHealth failed for $base$path: ${e.javaClass.name}: ${e.message}", e)
                    // try next path
                }
            }
        }
        false
    }

    suspend fun fetchServerMode(): String = withContext(Dispatchers.IO) {
        try {
            val candidateUrls = ConnectoNetworkConfig.getCandidateBases()
            for (base in candidateUrls) {
                try {
                    val url = URL("$base/api/server-mode")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 4000
                        readTimeout = 4000
                        setRequestProperty("User-Agent", USER_AGENT)
                        setRequestProperty("Accept", "application/json")
                    }
                    if (conn.responseCode in 200..299) {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val json = JSONObject(body)
                        val sType = json.optString("server_type").ifEmpty { json.optString("network") }
                        val aServer = json.optString("active_server")
                        val isTailscale = sType.equals("tailscale", ignoreCase = true) || aServer.equals("local_server", ignoreCase = true)
                        val detected = if (isTailscale) "Tailscale" else "Cloudflare"
                        ConnectoNetworkConfig.activeServerMode = if (isTailscale) "local_server" else "cloud_server"
                        updateServerType(detected)
                        return@withContext detected
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}

        val fallback = if (ConnectoNetworkConfig.activeBaseUrl.contains("100.") ||
            ConnectoNetworkConfig.activeBaseUrl.contains("ts.net") ||
            ConnectoNetworkConfig.activeBaseUrl.contains("box-1") ||
            ConnectoNetworkConfig.activeServerMode == "local_server") {
            "Tailscale"
        } else {
            "Cloudflare"
        }
        updateServerType(fallback)
        fallback
    }

    suspend fun isServerInMaintenance(): Boolean = withContext(Dispatchers.IO) {
        val candidateUrls = ConnectoNetworkConfig.getCandidateBases()
        val healthEndpoints = listOf("/api/health", "/api/status", "/api/v1/health")
        for (base in candidateUrls) {
            for (path in healthEndpoints) {
                try {
                    val url = URL("$base$path")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5000
                        readTimeout = 5000
                        setRequestProperty("User-Agent", USER_AGENT)
                        setRequestProperty("Accept", "application/json")
                    }
                    val code = conn.responseCode
                    if (code == 503) {
                        return@withContext true
                    }
                    if (code in 200..299) {
                        val body = try {
                            conn.inputStream.bufferedReader().use { it.readText() }
                        } catch (_: Exception) { "" }

                        val isMaintenance = try {
                            val json = JSONObject(body)
                            json.optBoolean("maintenance", false) ||
                            json.optString("status").equals("maintenance", ignoreCase = true) ||
                            json.optString("mode").equals("maintenance", ignoreCase = true) ||
                            json.optString("active_server").equals("maintenance", ignoreCase = true)
                        } catch (_: Exception) {
                            body.contains("\"maintenance\":true") || body.contains("\"status\":\"maintenance\"")
                        }
                        if (isMaintenance) return@withContext true
                        return@withContext false
                    }
                } catch (_: Exception) {}
            }
        }
        false
    }

    suspend fun requestSignupOtp(email: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("email", email.trim().lowercase())
            }
            val response = executeRequest(
                endpoint = "/api/auth/signup/request-otp",
                method = "POST",
                body = body.toString(),
                token = null
            )
            if (response.isSuccess) {
                val json = JSONObject(response.getOrThrow())
                Result.success(json.optString("message", "Verification code sent to your email"))
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to send OTP"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifySignupOtp(email: String, otpCode: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("email", email.trim().lowercase())
                put("otp_code", otpCode.trim())
            }
            val response = executeRequest(
                endpoint = "/api/auth/signup/verify-otp",
                method = "POST",
                body = body.toString(),
                token = null
            )
            if (response.isSuccess) {
                val json = JSONObject(response.getOrThrow())
                Result.success(json.optBoolean("verified", true))
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Invalid verification code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun requestEmailVerificationOtp(): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = executeRequest(
                endpoint = "/api/v1/auth/verify-email/request-otp",
                method = "POST",
                body = "{}",
                token = sessionToken
            )
            if (response.isSuccess) {
                val json = JSONObject(response.getOrThrow())
                Result.success(json.optString("message", "Verification code sent to your email"))
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to send verification code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun confirmEmailVerification(otpCode: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("email", currentUserEmail ?: "")
                put("otp_code", otpCode.trim())
            }
            val response = executeRequest(
                endpoint = "/api/v1/auth/verify-email/confirm",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (response.isSuccess) {
                val json = JSONObject(response.getOrThrow())
                val verified = json.optBoolean("verified", true)
                if (verified) {
                    updateVerificationState(
                        isVerified = true,
                        isBlocked = false,
                        daysLeft = null,
                        deadline = null
                    )
                }
                Result.success(verified)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Invalid verification code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signup(
        email: String,
        username: String,
        displayName: String,
        password: String,
        dateOfBirth: String? = null,
        age: Int? = null,
        agreedToTerms: Boolean = true,
        otpCode: String? = null
    ): Result<AuthResult> = withContext(Dispatchers.IO) {
        try {
            val cleanUser = username.trim().lowercase()
            val cleanEmail = email.trim().lowercase()
            val cleanName = displayName.trim().ifEmpty { username.trim() }

            // Dual-compatible attempt — matches both production RegisterRequest and local UserSignup schemas
            val body = JSONObject().apply {
                put("username", cleanUser)
                put("nickname", cleanName)
                put("display_name", cleanName)
                put("email", cleanEmail)
                put("password", password)
                if (!dateOfBirth.isNullOrEmpty()) put("date_of_birth", dateOfBirth)
                if (age != null) put("age", age)
                put("agreed_to_terms", agreedToTerms)
                if (!otpCode.isNullOrEmpty()) put("otp_code", otpCode)
                put("device_id", getPersistentDeviceId())
                put("device_model", getPhoneModel())
                put("os_version", getPhoneVersion())
                put("app_type", "android")
            }

            var response = executeRequest(
                endpoint = "/api/auth/register",
                method = "POST",
                body = body.toString(),
                token = null
            )
            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/register",
                    method = "POST",
                    body = body.toString(),
                    token = null
                )
            }
            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/v1/auth/signup",
                    method = "POST",
                    body = body.toString(),
                    token = null
                )
            }

            if (response.isSuccess) {
                val jsonObj = JSONObject(response.getOrThrow())
                val userObj = jsonObj.optJSONObject("user") ?: jsonObj
                val tokenStr = jsonObj.optString("token").takeIf { it.isNotEmpty() }
                    ?: userObj.optString("token").takeIf { it.isNotEmpty() }

                val authResult = AuthResult(
                    id = userObj.optString("id").ifEmpty { userObj.optString("uid", UUID.randomUUID().toString()) },
                    username = userObj.optString("username", cleanUser),
                    displayName = userObj.optString("nickname").ifEmpty { userObj.optString("display_name", cleanName) },
                    email = userObj.optString("email", cleanEmail),
                    token = tokenStr,
                    avatarUrl = userObj.optString("avatar").ifEmpty { userObj.optString("avatar_url").takeIf { it.isNotEmpty() } }
                )

                sessionToken = authResult.token
                currentUserId = authResult.id
                currentUsername = authResult.username
                currentUserEmail = authResult.email
                currentUserDisplayName = authResult.displayName
                Result.success(authResult)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Sign up failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkUsernameAvailability(username: String): Result<UsernameCheckResult> = withContext(Dispatchers.IO) {
        try {
            val clean = username.trim()
            val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
            var resp = executeRequest(
                endpoint = "/api/auth/check-username?username=$encoded",
                method = "GET",
                body = null,
                token = null
            )
            if (!resp.isSuccess) {
                resp = executeRequest(
                    endpoint = "/api/users/check-username?username=$encoded",
                    method = "GET",
                    body = null,
                    token = null
                )
            }
            if (resp.isSuccess) {
                val json = JSONObject(resp.getOrThrow())
                val available = json.optBoolean("available", false)
                val valid = json.optBoolean("valid", false)
                val msg = json.optString("message", if (available) "Username available ✓" else "Username is already taken")
                val u = json.optString("username", clean)
                Result.success(UsernameCheckResult(available = available, valid = valid, message = msg, username = u))
            } else {
                Result.failure(resp.exceptionOrNull() ?: Exception("Failed to check username"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkEmailAvailability(email: String): Result<EmailCheckResult> = withContext(Dispatchers.IO) {
        try {
            val clean = email.trim()
            val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
            val resp = executeRequest(
                endpoint = "/api/auth/check-email?email=$encoded",
                method = "GET",
                body = null,
                token = null
            )
            if (resp.isSuccess) {
                val json = JSONObject(resp.getOrThrow())
                val valid = json.optBoolean("valid", false)
                val available = json.optBoolean("available", false)
                val msg = json.optString("message", if (valid && available) "Email is valid & verified ✓" else "Invalid email format")
                val e = json.optString("email", clean)
                Result.success(EmailCheckResult(valid = valid, available = available, message = msg, email = e))
            } else {
                Result.failure(resp.exceptionOrNull() ?: Exception("Failed to check email"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun login(
        loginIdentifier: String,
        password: String
    ): Result<AuthResult> = withContext(Dispatchers.IO) {
        try {
            val cleanIdentifier = loginIdentifier.trim().removePrefix("@")
            val cleanPassword = password.trim()

            // Dual-compatible attempt — supports both "username" (production) and "login" (local)
            val body = JSONObject().apply {
                put("username", cleanIdentifier)
                put("login", cleanIdentifier)
                put("password", cleanPassword)
                put("device_id", getPersistentDeviceId())
                put("device_model", getPhoneModel())
                put("os_version", getPhoneVersion())
                put("app_type", "android")
            }

            suspend fun attemptLogin(): Result<String> {
                var response = executeRequest(
                    endpoint = "/api/auth/login",
                    method = "POST",
                    body = body.toString(),
                    token = null
                )
                val err = response.exceptionOrNull()
                val is404 = err?.message?.contains("404") == true
                if (!response.isSuccess && is404) {
                    response = executeRequest(
                        endpoint = "/api/login",
                        method = "POST",
                        body = body.toString(),
                        token = null
                    )
                }
                if (!response.isSuccess && is404) {
                    response = executeRequest(
                        endpoint = "/api/v1/auth/login",
                        method = "POST",
                        body = body.toString(),
                        token = null
                    )
                }
                return response
            }

            var response = attemptLogin()

            // Retry once after 1s if endpoints failed with a network/IO error (cold-start recovery)
            if (!response.isSuccess) {
                val ex = response.exceptionOrNull()
                val isNetworkError = ex is IOException ||
                    ex is ConnectException ||
                    ex is SocketTimeoutException ||
                    ex?.message?.contains("connect", ignoreCase = true) == true ||
                    ex?.message?.contains("timeout", ignoreCase = true) == true ||
                    ex?.message?.contains("Network", ignoreCase = true) == true
                val isExplicitAuthFail = ex?.message?.contains("password", ignoreCase = true) == true ||
                    ex?.message?.contains("credential", ignoreCase = true) == true ||
                    ex?.message?.contains("user", ignoreCase = true) == true ||
                    ex?.message?.contains("invalid", ignoreCase = true) == true ||
                    ex?.message?.contains("blocked", ignoreCase = true) == true
                if (isNetworkError && !isExplicitAuthFail) {
                    android.util.Log.w("ConnectoSync", "Login: network error on first attempt, retrying in 1s — ${ex?.message}")
                    kotlinx.coroutines.delay(1000L)
                    response = attemptLogin()
                }
            }

            if (response.isSuccess) {
                val jsonObj = JSONObject(response.getOrThrow())
                val userObj = jsonObj.optJSONObject("user") ?: jsonObj
                val tokenStr = jsonObj.optString("token").takeIf { it.isNotEmpty() }
                    ?: userObj.optString("token").takeIf { it.isNotEmpty() }

                val rawAvatar = userObj.optString("avatar").ifEmpty {
                    userObj.optString("picture").ifEmpty {
                        userObj.optString("avatar_url")
                    }
                }.takeIf { it.isNotEmpty() }
                val parsedAvatar = if (rawAvatar != null && rawAvatar.startsWith("/")) {
                    "${ConnectoNetworkConfig.activeBaseUrl}$rawAvatar"
                } else {
                    rawAvatar
                }

                val req2Fa = jsonObj.optBoolean("requires_2fa", false) ||
                    userObj.optBoolean("requires_2fa", false) ||
                    jsonObj.optBoolean("two_factor_required", false) ||
                    userObj.optBoolean("two_factor_required", false) ||
                    jsonObj.optString("status") == "2fa_required"
                val twoFaEnabled = jsonObj.optBoolean("two_factor_enabled", false) ||
                    userObj.optBoolean("two_factor_enabled", false) ||
                    req2Fa
                val twoFaMethod = userObj.optString("two_factor_method", "").ifEmpty {
                    jsonObj.optString("two_factor_method", "email")
                }
                val maskedDest = userObj.optString("masked_destination").takeIf { it.isNotEmpty() }
                    ?: jsonObj.optString("masked_destination").takeIf { it.isNotEmpty() }
                    ?: jsonObj.optString("masked_phone").takeIf { it.isNotEmpty() }
                val phone = userObj.optString("phone_number").takeIf { it.isNotEmpty() }
                val isEmailVerified = jsonObj.optBoolean("is_email_verified", false) || userObj.optBoolean("is_email_verified", false)
                val authResult = AuthResult(
                    id = userObj.optString("id").ifEmpty { userObj.optString("uid", UUID.randomUUID().toString()) },
                    username = userObj.optString("username", cleanIdentifier),
                    displayName = userObj.optString("nickname").ifEmpty { userObj.optString("display_name", cleanIdentifier) },
                    email = userObj.optString("email", "$cleanIdentifier@connecto.fun"),
                    token = tokenStr,
                    avatarUrl = parsedAvatar,
                    phoneNumber = phone,
                    twoFactorEnabled = twoFaEnabled,
                    twoFactorMethod = twoFaMethod,
                    requires2Fa = req2Fa,
                    maskedDestination = maskedDest,
                    devOtp = null,
                    isEmailVerified = isEmailVerified,
                    isTemporarilyBlocked = false,
                    verificationDaysLeft = null
                )

                if (!req2Fa) {
                    if (tokenStr.isNullOrEmpty()) {
                        return@withContext Result.failure(Exception("Authentication token was not returned by the server."))
                    }
                    sessionToken = authResult.token
                    currentUserId = authResult.id
                    currentUsername = authResult.username
                    currentUserEmail = authResult.email
                    currentUserDisplayName = authResult.displayName
                    val isAdmin = userObj.optBoolean("is_admin", false) || (userObj.optInt("is_admin", 0) == 1) || jsonObj.optBoolean("is_admin", false) || (jsonObj.optInt("is_admin", 0) == 1) || (authResult.username.trim().lowercase().removePrefix("@") in listOf("chinnu14754x", "chinnu", "vivek551"))
                    updateAdminState(isAdmin)
                    try {
                        applicationContext?.let { getSessionPrefs(it) }?.edit()?.putBoolean("is_admin", isAdmin)?.apply()
                    } catch (_: Exception) {}
                    updateAvatarState(parsedAvatar)
                    updateVerificationState(
                        isVerified = isEmailVerified
                    )
                }
                Result.success(authResult)
            } else {
                val ex = response.exceptionOrNull()
                val isNetworkError = ex is IOException ||
                    ex is ConnectException ||
                    ex is SocketTimeoutException ||
                    ex?.message?.contains("connect", ignoreCase = true) == true ||
                    ex?.message?.contains("Network", ignoreCase = true) == true
                val friendlyMsg = if (isNetworkError) {
                    "Connection failed. Please check your internet connection and try again."
                } else {
                    ex?.message ?: "Login failed"
                }
                Result.failure(Exception(friendlyMsg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }


    suspend fun verifyLogin2Fa(
        loginIdentifier: String,
        otpCode: String
    ): Result<AuthResult> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("login", loginIdentifier.trim())
                put("username", loginIdentifier.trim())
                put("otp_code", otpCode.trim())
                put("otp", otpCode.trim())
                put("device_id", getPersistentDeviceId())
                put("device_model", getPhoneModel())
                put("os_version", getPhoneVersion())
                put("app_type", "android")
            }
            val response = executeRequest(
                endpoint = "/api/v1/auth/login/2fa-verify",
                method = "POST",
                body = body.toString(),
                token = null
            )
            if (response.isSuccess) {
                val jsonObj = JSONObject(response.getOrThrow())
                val userObj = jsonObj.optJSONObject("user") ?: jsonObj
                val tokenStr = jsonObj.optString("token").takeIf { it.isNotEmpty() }
                    ?: userObj.optString("token").takeIf { it.isNotEmpty() }

                val rawAvatar = userObj.optString("avatar_url").takeIf { it.isNotEmpty() }
                val parsedAvatar = if (rawAvatar != null && rawAvatar.startsWith("/")) {
                    "${ConnectoNetworkConfig.activeBaseUrl}$rawAvatar"
                } else {
                    rawAvatar
                }

                val authResult = AuthResult(
                    id = userObj.optString("id"),
                    username = userObj.optString("username"),
                    displayName = userObj.optString("display_name"),
                    email = userObj.optString("email"),
                    token = tokenStr,
                    avatarUrl = parsedAvatar,
                    phoneNumber = userObj.optString("phone_number").takeIf { it.isNotEmpty() },
                    twoFactorEnabled = userObj.optBoolean("two_factor_enabled", true),
                    twoFactorMethod = userObj.optString("two_factor_method", "sms"),
                    requires2Fa = false
                )
                sessionRefreshGraceUntil = System.currentTimeMillis() + 10_000L
                if (!authResult.token.isNullOrBlank()) {
                    sessionToken = authResult.token
                }
                currentUserId = authResult.id
                currentUsername = authResult.username
                currentUserEmail = authResult.email
                currentUserDisplayName = authResult.displayName
                val isAdmin = userObj.optBoolean("is_admin", false) || (userObj.optInt("is_admin", 0) == 1) || (authResult.username.trim().lowercase().removePrefix("@") in listOf("chinnu14754x", "chinnu", "vivek551"))
                updateAdminState(isAdmin)
                try {
                    applicationContext?.let { ctx ->
                        getSessionPrefs(ctx).edit().apply {
                            putBoolean("is_admin", isAdmin)
                            putBoolean("is_logged_in", true)
                            if (!authResult.token.isNullOrBlank()) {
                                putString("token", authResult.token)
                            }
                            apply()
                        }
                    }
                } catch (_: Exception) {}
                updateAvatarState(parsedAvatar)
                Result.success(authResult)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("2FA Verification failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun requestForgotPasswordOtp(
        identifier: String,
        method: String // "sms" or "email"
    ): Result<OtpRequestResult> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("identifier", identifier.trim())
                put("username", identifier.trim())
                put("method", method)
            }
            val response = executeRequest(
                endpoint = "/api/auth/forgot-password",
                method = "POST",
                body = body.toString(),
                token = null
            )
            if (response.isSuccess) {
                val jsonObj = JSONObject(response.getOrThrow())
                Result.success(
                    OtpRequestResult(
                        status = jsonObj.optString("status", "ok"),
                        message = jsonObj.optString("message", "Verification code sent"),
                        method = jsonObj.optString("method", method),
                        maskedDestination = jsonObj.optString("masked_destination").takeIf { it.isNotEmpty() },
                        identifier = jsonObj.optString("identifier", identifier),
                        devOtp = null
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to request OTP"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyForgotPasswordOtp(
        identifier: String,
        otpCode: String
    ): Result<OtpVerifyResult> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("username", identifier.trim())
                put("identifier", identifier.trim())
                put("otp", otpCode.trim())
                put("otp_code", otpCode.trim())
            }
            val response = executeRequest(
                endpoint = "/api/v1/auth/forgot-password/verify-otp",
                method = "POST",
                body = body.toString(),
                token = null
            )
            if (response.isSuccess) {
                val jsonObj = JSONObject(response.getOrThrow())
                Result.success(
                    OtpVerifyResult(
                        status = jsonObj.optString("status", "ok"),
                        verified = jsonObj.optBoolean("verified", true),
                        identifier = jsonObj.optString("identifier", identifier),
                        message = jsonObj.optString("message", "Verified successfully")
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Invalid verification code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resetPasswordWithOtp(
        identifier: String,
        otpCode: String,
        newPassword: String
    ): Result<AuthResult> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("username", identifier.trim())
                put("identifier", identifier.trim())
                put("otp", otpCode.trim())
                put("otp_code", otpCode.trim())
                put("new_password", newPassword)
            }
            val response = executeRequest(
                endpoint = "/api/auth/reset-password-with-otp",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (response.isSuccess) {
                val jsonObj = JSONObject(response.getOrThrow())
                val userObj = jsonObj.optJSONObject("user") ?: jsonObj
                val tokenStr = jsonObj.optString("token").takeIf { it.isNotEmpty() }
                    ?: userObj.optString("token").takeIf { it.isNotEmpty() }

                val rawAvatar = userObj.optString("avatar_url").takeIf { it.isNotEmpty() }
                val parsedAvatar = if (rawAvatar != null && rawAvatar.startsWith("/")) {
                    "${ConnectoNetworkConfig.activeBaseUrl}$rawAvatar"
                } else {
                    rawAvatar
                }

                val authResult = AuthResult(
                    id = userObj.optString("id"),
                    username = userObj.optString("username"),
                    displayName = userObj.optString("display_name"),
                    email = userObj.optString("email"),
                    token = tokenStr,
                    avatarUrl = parsedAvatar,
                    phoneNumber = userObj.optString("phone_number").takeIf { it.isNotEmpty() },
                    twoFactorEnabled = userObj.optBoolean("two_factor_enabled", false),
                    twoFactorMethod = userObj.optString("two_factor_method", "sms"),
                    requires2Fa = false
                )
                sessionRefreshGraceUntil = System.currentTimeMillis() + 10_000L
                if (!authResult.token.isNullOrBlank()) {
                    sessionToken = authResult.token
                }
                currentUserId = authResult.id
                currentUsername = authResult.username
                currentUserEmail = authResult.email
                currentUserDisplayName = authResult.displayName
                val isAdmin = userObj.optBoolean("is_admin", false) || (userObj.optInt("is_admin", 0) == 1) || (authResult.username.trim().lowercase().removePrefix("@") in listOf("chinnu14754x", "chinnu", "vivek551"))
                updateAdminState(isAdmin)
                try {
                    applicationContext?.let { ctx ->
                        getSessionPrefs(ctx).edit().apply {
                            putBoolean("is_admin", isAdmin)
                            putBoolean("is_logged_in", true)
                            if (!authResult.token.isNullOrBlank()) {
                                putString("token", authResult.token)
                            }
                            apply()
                        }
                    }
                } catch (_: Exception) {}
                updateAvatarState(parsedAvatar)
                Result.success(authResult)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to reset password"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyOldPassword(
        username: String,
        oldPassword: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("username", username.trim())
                put("old_password", oldPassword)
            }
            val response = executeRequest(
                endpoint = "/api/auth/verify-old-password",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (response.isSuccess) {
                val json = JSONObject(response.getOrThrow())
                if (json.optBoolean("valid", false) || json.optString("status") == "ok") {
                    Result.success(true)
                } else {
                    Result.failure(Exception(json.optString("detail", json.optString("error", "Incorrect old password."))))
                }
            } else {
                val rawMsg = response.exceptionOrNull()?.message ?: "Incorrect old password."
                // Clean HTTP error payload if wrapped in JSON
                val cleanMsg = try {
                    if (rawMsg.contains("{")) {
                        val parsed = JSONObject(rawMsg.substring(rawMsg.indexOf("{")))
                        parsed.optString("detail", parsed.optString("error", rawMsg))
                    } else rawMsg
                } catch (_: Exception) { rawMsg }
                Result.failure(Exception(cleanMsg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun changePassword(
        username: String,
        oldPassword: String,
        newPassword: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("username", username.trim())
                put("old_password", oldPassword)
                put("new_password", newPassword)
            }
            val response = executeRequest(
                endpoint = "/api/auth/change-password",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (response.isSuccess) {
                val json = JSONObject(response.getOrThrow())
                val newToken = json.optString("token").takeIf { it.isNotEmpty() }
                if (newToken != null) {
                    sessionToken = newToken
                }
                Result.success(json.optString("message", "Password changed successfully in the database."))
            } else {
                val rawMsg = response.exceptionOrNull()?.message ?: "Failed to change password."
                val cleanMsg = try {
                    if (rawMsg.contains("{")) {
                        val parsed = JSONObject(rawMsg.substring(rawMsg.indexOf("{")))
                        parsed.optString("detail", parsed.optString("error", rawMsg))
                    } else rawMsg
                } catch (_: Exception) { rawMsg }
                Result.failure(Exception(cleanMsg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUserSessions(forceRefresh: Boolean = false): Result<List<UserSessionDto>> = withContext(Dispatchers.IO) {
        sessionFetchMutex.withLock {
            val now = System.currentTimeMillis()
            if (!forceRefresh && cachedSessions.isNotEmpty() && (now - lastSessionFetchTime) < 3000L) {
                return@withContext Result.success(cachedSessions)
            }
            try {
                val tokenToUse = sessionToken ?: getPersistedToken()
                val response = executeRequest(
                    endpoint = "/api/auth/sessions",
                    method = "GET",
                    body = null,
                    token = tokenToUse
                )
                if (response.isSuccess) {
                    val json = JSONObject(response.getOrThrow())
                    val sessionsArray = json.optJSONArray("sessions") ?: JSONArray()
                    val list = mutableListOf<UserSessionDto>()
                    for (i in 0 until sessionsArray.length()) {
                        val item = sessionsArray.getJSONObject(i)
                        val isCurr = item.optBoolean("is_current", false)
                        val sId = item.optString("id", "")
                        if (isCurr && sId.isNotBlank()) {
                            currentSessionId = sId
                            try {
                                applicationContext?.let { getSessionPrefs(it) }
                                    ?.edit()?.putString("current_session_id", sId)?.apply()
                            } catch (_: Exception) {}
                        }
                        list.add(
                            UserSessionDto(
                                id = sId,
                                deviceName = item.optString("device_name", "Connected Device"),
                                location = item.optString("location", "Unknown Location"),
                                ipAddress = item.optString("ip_address", "Unknown IP"),
                                createdAt = item.optString("created_at", ""),
                                lastActiveAt = item.optString("last_active_at", ""),
                                isCurrent = item.optBoolean("is_current", false),
                                phoneType = item.optString("phone_type").takeIf { it.isNotBlank() },
                                phoneVersion = item.optString("phone_version").takeIf { it.isNotBlank() },
                                osVersion = item.optString("os_version").takeIf { it.isNotBlank() },
                                deviceType = item.optString("device_type").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                    cachedSessions = list
                    lastSessionFetchTime = System.currentTimeMillis()
                    Result.success(list)
                } else {
                    val rawMsg = response.exceptionOrNull()?.message ?: "Failed to fetch active sessions"
                    val cleanMsg = try {
                        if (rawMsg.contains("{")) {
                            val parsed = JSONObject(rawMsg.substring(rawMsg.indexOf("{")))
                            parsed.optString("detail", parsed.optString("error", rawMsg))
                        } else rawMsg
                    } catch (_: Exception) { rawMsg }
                    Result.failure(Exception(cleanMsg))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun terminateSession(sessionId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("session_id", sessionId)
            }
            val response = executeRequest(
                endpoint = "/api/auth/sessions/terminate",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (response.isSuccess) {
                cachedSessions = emptyList()
                lastSessionFetchTime = 0L
                Result.success(true)
            } else {
                val rawMsg = response.exceptionOrNull()?.message ?: "Failed to terminate session"
                val cleanMsg = try {
                    if (rawMsg.contains("{")) {
                        val parsed = JSONObject(rawMsg.substring(rawMsg.indexOf("{")))
                        parsed.optString("detail", parsed.optString("error", rawMsg))
                    } else rawMsg
                } catch (_: Exception) { rawMsg }
                Result.failure(Exception(cleanMsg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun terminateOtherSessions(): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val response = executeRequest(
                endpoint = "/api/auth/sessions/terminate-others",
                method = "POST",
                body = "{}",
                token = sessionToken
            )
            if (response.isSuccess) {
                cachedSessions = emptyList()
                lastSessionFetchTime = 0L
                val json = JSONObject(response.getOrThrow())
                val count = json.optInt("count", 0)
                Result.success(count)
            } else {
                val rawMsg = response.exceptionOrNull()?.message ?: "Failed to terminate other sessions"
                val cleanMsg = try {
                    if (rawMsg.contains("{")) {
                        val parsed = JSONObject(rawMsg.substring(rawMsg.indexOf("{")))
                        parsed.optString("detail", parsed.optString("error", rawMsg))
                    } else rawMsg
                } catch (_: Exception) { rawMsg }
                Result.failure(Exception(cleanMsg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun request2FaSetupOtp(
        method: String,
        phoneNumber: String? = null,
        purpose: String? = null,
        token: String? = null
    ): Result<OtpRequestResult> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("method", method.lowercase())
                if (!phoneNumber.isNullOrBlank()) {
                    val cleanPhone = phoneNumber.trim()
                    put("phone_number", cleanPhone)
                    put("destination", cleanPhone)
                    if (cleanPhone.contains("@")) {
                        put("email", cleanPhone)
                    }
                }
                if (!purpose.isNullOrBlank()) {
                    put("purpose", purpose.trim())
                }
            }
            val activeToken = token ?: getPersistedToken()
            val response = executeRequest(
                endpoint = "/api/v1/auth/2fa/request-otp",
                method = "POST",
                body = body.toString(),
                token = activeToken
            )
            if (response.isSuccess) {
                val jsonObj = JSONObject(response.getOrThrow())
                Result.success(
                    OtpRequestResult(
                        status = jsonObj.optString("status", "ok"),
                        message = jsonObj.optString("message", "2FA setup code sent"),
                        method = jsonObj.optString("method", method),
                        maskedDestination = jsonObj.optString("masked_destination").takeIf { it.isNotEmpty() },
                        identifier = jsonObj.optString("identifier").takeIf { it.isNotEmpty() } ?: phoneNumber,
                        devOtp = null
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to request 2FA OTP"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verify2FaSetupOtp(
        otpCode: String,
        method: String,
        phoneNumber: String? = null,
        token: String? = null
    ): Result<TwoFactorToggleResult> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("otp_code", otpCode.trim())
                put("method", method.lowercase())
                if (!phoneNumber.isNullOrBlank()) {
                    val cleanPhone = phoneNumber.trim()
                    put("phone_number", cleanPhone)
                    put("destination", cleanPhone)
                    if (cleanPhone.contains("@")) {
                        put("email", cleanPhone)
                    }
                }
            }
            val activeToken = token ?: getPersistedToken()
            val response = executeRequest(
                endpoint = "/api/v1/auth/2fa/verify",
                method = "POST",
                body = body.toString(),
                token = activeToken
            )
            if (response.isSuccess) {
                val jsonObj = JSONObject(response.getOrThrow())
                Result.success(
                    TwoFactorToggleResult(
                        status = jsonObj.optString("status", "ok"),
                        twoFactorEnabled = jsonObj.optBoolean("two_factor_enabled", true),
                        twoFactorMethod = jsonObj.optString("two_factor_method", method),
                        phoneNumber = jsonObj.optString("phone_number").takeIf { it.isNotEmpty() } ?: phoneNumber,
                        message = jsonObj.optString("message", "2FA enabled successfully")
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("2FA verification failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggle2Fa(
        enabled: Boolean,
        method: String? = null,
        phoneNumber: String? = null,
        otpCode: String? = null,
        token: String? = null
    ): Result<TwoFactorToggleResult> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("enabled", enabled)
                if (!method.isNullOrBlank()) {
                    put("method", method.lowercase())
                }
                if (!phoneNumber.isNullOrBlank()) {
                    put("phone_number", phoneNumber.trim())
                }
                if (!otpCode.isNullOrBlank()) {
                    put("otp_code", otpCode.trim())
                    put("otp", otpCode.trim())
                }
            }
            val activeToken = token ?: getPersistedToken()
            val response = executeRequest(
                endpoint = "/api/v1/auth/2fa/toggle",
                method = "POST",
                body = body.toString(),
                token = activeToken
            )
            if (response.isSuccess) {
                val jsonObj = JSONObject(response.getOrThrow())
                Result.success(
                    TwoFactorToggleResult(
                        status = jsonObj.optString("status", "ok"),
                        twoFactorEnabled = jsonObj.optBoolean("two_factor_enabled", enabled),
                        twoFactorMethod = jsonObj.optString("two_factor_method", method ?: "sms"),
                        phoneNumber = jsonObj.optString("phone_number").takeIf { it.isNotEmpty() } ?: phoneNumber,
                        message = jsonObj.optString("message", if (enabled) "Two-Factor Authentication enabled." else "Two-Factor Authentication disabled.")
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to update 2FA state"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Volatile
    var channelCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun resolveChannelId(channelName: String, token: String? = null): String? {
        val clean = channelName.trim().lowercase().removePrefix("#")
        val cached = channelCache[clean]
        if (cached != null) return cached

        val fetchRes = getChannels(token)
        if (fetchRes.isSuccess) {
            return channelCache[clean] ?: clean
        }
        return clean
    }

    suspend fun getChannels(token: String? = null, forceRefresh: Boolean = false): Result<List<ChannelDto>> = withContext(Dispatchers.IO) {
        if (!forceRefresh && ConnectoTabSyncStore.cachedChannelsList.isNotEmpty() && !ConnectoTabSyncStore.isTabStale("CHANNELS")) {
            return@withContext Result.success(ConnectoTabSyncStore.cachedChannelsList)
        }
        try {
            var response = executeRequest(
                endpoint = "/api/channels",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )

            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/v1/chat/channels",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                val respText = response.getOrThrow()
                val list = mutableListOf<ChannelDto>()

                if (respText.trim().startsWith("[")) {
                    val jsonArr = JSONArray(respText)
                    for (i in 0 until jsonArr.length()) {
                        val item = jsonArr.get(i)
                        if (item is JSONObject) {
                            val chId = item.optString("id").ifEmpty { item.optString("channel_id") }
                            val chName = item.optString("name").ifEmpty { chId }
                            val ch = ChannelDto(
                                id = chId,
                                name = chName,
                                type = item.optString("type", "text")
                            )
                            list.add(ch)
                            channelCache[ch.name.lowercase()] = ch.id
                        } else if (item is String) {
                            list.add(ChannelDto(id = item, name = item, type = "text"))
                            channelCache[item.lowercase()] = item
                        }
                    }
                } else if (respText.trim().startsWith("{")) {
                    val obj = JSONObject(respText)
                    val channelsArr = obj.optJSONArray("channels") ?: JSONArray()
                    for (i in 0 until channelsArr.length()) {
                        val chObj = channelsArr.getJSONObject(i)
                        val ch = ChannelDto(
                            id = chObj.optString("id"),
                            name = chObj.optString("name"),
                            type = chObj.optString("type", "text")
                        )
                        list.add(ch)
                        channelCache[ch.name.lowercase()] = ch.id
                    }
                }

                if (list.isEmpty()) {
                    list.add(ChannelDto("general", "general", "text"))
                    list.add(ChannelDto("announcements", "announcements", "text"))
                    list.add(ChannelDto("tournaments", "tournaments", "text"))
                }

                ConnectoTabSyncStore.cachedChannelsList = list
                ConnectoTabSyncStore.markTabSynced("CHANNELS")
                Result.success(list)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch channels"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createGroup(name: String, members: List<String>): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("name", name)
                put("members", org.json.JSONArray(members))
            }.toString()
            val response = executeRequest("/api/groups/create", "POST", body, sessionToken)
            if (response.isSuccess) {
                Result.success(JSONObject(response.getOrThrow()))
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to create group"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUserGroups(token: String? = null, forceRefresh: Boolean = false): Result<List<GroupDto>> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            if (!forceRefresh && cachedGroups.isNotEmpty() && (now - lastGroupsCacheTime) < 3500L) {
                return@withContext Result.success(cachedGroups)
            }
            var response = executeRequest(
                endpoint = "/api/groups",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )

            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/v1/chat/groups",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                val respText = response.getOrThrow()
                val list = mutableListOf<GroupDto>()
                val myUser = (currentUsername ?: "").trim().lowercase().removePrefix("@")

                if (respText.trim().startsWith("[")) {
                    val arr = JSONArray(respText)
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val gId = item.optString("id").ifEmpty { item.optString("group_id") }
                        val gName = item.optString("name").ifEmpty { gId }
                        val desc = item.optString("description", "")
                        val mArr = item.optJSONArray("members") ?: JSONArray()
                        val mList = mutableListOf<String>()
                        for (m in 0 until mArr.length()) {
                            mList.add(mArr.optString(m))
                        }
                        val gIcon = item.optString("icon_url").takeIf { it.isNotBlank() && it != "null" }
                        val gAdmin = item.optString("admin").ifEmpty { item.optString("creator") }
                        val isCreated = item.optBoolean("is_admin", false) ||
                            item.optBoolean("is_creator", false) ||
                            gAdmin.lowercase().removePrefix("@") == myUser ||
                            item.optString("owner_id") == currentUserId
                        val isMember = (myUser.isNotBlank() && mList.any { it.trim().lowercase().removePrefix("@") == myUser }) || (mList.isEmpty() && isCreated)
                        if (myUser.isNotBlank() && !isMember) {
                            continue
                        }
                        list.add(
                            GroupDto(
                                id = gId,
                                name = gName,
                                type = item.optString("type", "group"),
                                description = desc,
                                iconUrl = gIcon,
                                memberCount = item.optInt("member_count", mList.size),
                                members = mList,
                                isCreatedByMe = isCreated,
                                admin = gAdmin,
                                creator = gAdmin
                            )
                        )
                    }
                } else if (respText.trim().startsWith("{")) {
                    val obj = JSONObject(respText)
                    val arr = obj.optJSONArray("groups") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val gId = item.optString("id").ifEmpty { item.optString("group_id") }
                        val gName = item.optString("name").ifEmpty { gId }
                        val desc = item.optString("description", "")
                        val mArr = item.optJSONArray("members") ?: JSONArray()
                        val mList = mutableListOf<String>()
                        for (m in 0 until mArr.length()) {
                            mList.add(mArr.optString(m))
                        }
                        val gIcon = item.optString("icon_url").takeIf { it.isNotBlank() && it != "null" }
                        val gAdmin = item.optString("admin").ifEmpty { item.optString("creator") }
                        val isCreated = item.optBoolean("is_admin", false) ||
                            item.optBoolean("is_creator", false) ||
                            gAdmin.lowercase().removePrefix("@") == myUser ||
                            item.optString("owner_id") == currentUserId
                        val isMember = (myUser.isNotBlank() && mList.any { it.trim().lowercase().removePrefix("@") == myUser }) || (mList.isEmpty() && isCreated)
                        if (myUser.isNotBlank() && !isMember) {
                            continue
                        }
                        list.add(
                            GroupDto(
                                id = gId,
                                name = gName,
                                type = item.optString("type", "group"),
                                description = desc,
                                iconUrl = gIcon,
                                memberCount = item.optInt("member_count", mList.size),
                                members = mList,
                                isCreatedByMe = isCreated,
                                admin = gAdmin,
                                creator = gAdmin
                            )
                        )
                    }
                }
                cachedGroups = list
                lastGroupsCacheTime = System.currentTimeMillis()
                Result.success(list)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch groups"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateGroup(
        groupId: String,
        name: String? = null,
        iconUrl: String? = null
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                if (name != null) put("name", name)
                if (iconUrl != null) put("icon_url", iconUrl)
            }.toString()
            val response = executeRequest("/api/groups/$groupId/update", "POST", body, sessionToken)
            if (response.isSuccess) {
                Result.success(JSONObject(response.getOrThrow()))
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to update group"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addGroupMembers(
        groupId: String,
        members: List<String>
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("members", org.json.JSONArray(members))
            }.toString()
            val response = executeRequest("/api/groups/$groupId/members/add", "POST", body, sessionToken)
            if (response.isSuccess) {
                Result.success(JSONObject(response.getOrThrow()))
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to add group members"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteGroup(
        groupId: String
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val cleanId = groupId.trim()
            val myUser = (currentUsername ?: "").trim().lowercase().removePrefix("@")
            val delBody = JSONObject().apply {
                put("username", myUser)
                put("admin", myUser)
            }.toString()
            val response = executeRequest("/api/groups/$cleanId", "DELETE", delBody, sessionToken)
            if (response.isSuccess) {
                val raw = response.getOrThrow()
                Result.success(if (raw.isNotBlank()) JSONObject(raw) else JSONObject().put("status", "ok"))
            } else {
                // Also attempt POST /api/groups/$cleanId/delete fallback
                val fbResponse = executeRequest("/api/groups/$cleanId/delete", "POST", delBody, sessionToken)
                if (fbResponse.isSuccess) {
                    val raw = fbResponse.getOrThrow()
                    Result.success(if (raw.isNotBlank()) JSONObject(raw) else JSONObject().put("status", "ok"))
                } else {
                    Result.failure(response.exceptionOrNull() ?: Exception("Failed to delete group"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(
        groupId: String
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val cleanId = groupId.trim()
            val myUser = (currentUsername ?: "").trim().lowercase().removePrefix("@")
            val leaveBody = JSONObject().apply {
                put("username", myUser)
                put("member", myUser)
            }.toString()
            val response = executeRequest("/api/groups/$cleanId/leave", "POST", leaveBody, sessionToken)
            if (response.isSuccess) {
                val raw = response.getOrThrow()
                Result.success(if (raw.isNotBlank()) JSONObject(raw) else JSONObject().put("status", "ok"))
            } else {
                // Fallback route POST /api/groups/$cleanId/members/leave
                val fbResponse = executeRequest("/api/groups/$cleanId/members/leave", "POST", leaveBody, sessionToken)
                if (fbResponse.isSuccess) {
                    val raw = fbResponse.getOrThrow()
                    Result.success(if (raw.isNotBlank()) JSONObject(raw) else JSONObject().put("status", "ok"))
                } else {
                    Result.failure(response.exceptionOrNull() ?: Exception("Failed to exit group"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMessagesPaged(
        token: String? = null,
        channelId: String,
        limit: Int = 50,
        before: String? = null,
        after: String? = null,
        friendUsername: String? = null
    ): Result<MessagesPageDto> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId.trim().lowercase().removePrefix("#")
            val myUser = (currentUsername ?: "").trim().lowercase().removePrefix("@")
            val params = StringBuilder("limit=$limit")
            if (myUser.isNotEmpty()) {
                params.append("&username=${java.net.URLEncoder.encode(myUser, "UTF-8")}")
            }
            if (!before.isNullOrBlank()) {
                val encBefore = java.net.URLEncoder.encode(before, "UTF-8")
                params.append("&before=$encBefore")
            }
            if (!after.isNullOrBlank()) {
                val encAfter = java.net.URLEncoder.encode(after, "UTF-8")
                params.append("&after=$encAfter")
            }

            // Prioritize canonical FastAPI v1 chat endpoint (used by Web & Mobile)
            var response = executeRequest(
                endpoint = "/api/v1/chat/channels/$channelId/messages?$params",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )

            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/channels/$cleanChannel/messages?$params",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
            }

            // Direct fallback for 1:1 friend chat to /api/dms/{friendUsername}/messages
            if (!response.isSuccess && !friendUsername.isNullOrBlank()) {
                val encFriend = java.net.URLEncoder.encode(friendUsername.trim().lowercase().removePrefix("@"), "UTF-8")
                response = executeRequest(
                    endpoint = "/api/dms/$encFriend/messages?$params",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
            }

            if (!response.isSuccess) {
                val err = response.exceptionOrNull()?.message ?: ""
                if (err.contains("404") || err.contains("not found", ignoreCase = true) || err.contains("code 404")) {
                    return@withContext Result.success(MessagesPageDto())
                }
                return@withContext Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch messages"))
            }

            if (response.isSuccess) {
                val respText = response.getOrThrow()
                val list = mutableListOf<MessageDto>()
                var hasMore = false
                var nextCursor: String? = null

                var jsonArr = if (respText.trim().startsWith("[")) {
                    JSONArray(respText)
                } else {
                    val obj = JSONObject(respText)
                    hasMore = obj.optBoolean("hasMore", false)
                    nextCursor = if (obj.has("nextCursor") && !obj.isNull("nextCursor")) obj.optString("nextCursor") else null
                    obj.optJSONArray("messages") ?: JSONArray()
                }

                if (jsonArr.length() == 0 && !friendUsername.isNullOrBlank()) {
                    val encFriend = java.net.URLEncoder.encode(friendUsername.trim().lowercase().removePrefix("@"), "UTF-8")
                    val fallbackResp = executeRequest(
                        endpoint = "/api/dms/$encFriend/messages?$params",
                        method = "GET",
                        body = null,
                        token = token ?: sessionToken
                    )
                    if (fallbackResp.isSuccess) {
                        val fbText = fallbackResp.getOrThrow()
                        if (fbText.trim().startsWith("[")) {
                            jsonArr = JSONArray(fbText)
                        } else {
                            val fbObj = JSONObject(fbText)
                            hasMore = fbObj.optBoolean("hasMore", false)
                            nextCursor = if (fbObj.has("nextCursor") && !fbObj.isNull("nextCursor")) fbObj.optString("nextCursor") else null
                            val candidateArr = fbObj.optJSONArray("messages") ?: JSONArray()
                            if (candidateArr.length() > 0) {
                                jsonArr = candidateArr
                            }
                        }
                    }
                }

                for (i in 0 until jsonArr.length()) {
                    val obj = jsonArr.getJSONObject(i)
                    val authorId = when {
                        obj.has("sender_username") && obj.optString("sender_username").isNotBlank() -> obj.optString("sender_username")
                        obj.has("user") && obj.optString("user").isNotBlank() -> obj.optString("user")
                        obj.has("sender_id") && obj.optString("sender_id").isNotBlank() -> obj.optString("sender_id")
                        obj.has("author_id") && obj.optString("author_id").isNotBlank() -> obj.optString("author_id")
                        obj.has("authorId") && obj.optString("authorId").isNotBlank() -> obj.optString("authorId")
                        else -> "gamer"
                    }

                    val authorName = when {
                        obj.has("sender_display_name") && obj.optString("sender_display_name").isNotBlank() -> obj.optString("sender_display_name")
                        obj.has("nickname") && obj.optString("nickname").isNotBlank() -> obj.optString("nickname")
                        obj.has("sender_username") && obj.optString("sender_username").isNotBlank() -> obj.optString("sender_username")
                        obj.has("author_name") && obj.optString("author_name").isNotBlank() -> obj.optString("author_name")
                        obj.has("authorName") && obj.optString("authorName").isNotBlank() -> obj.optString("authorName")
                        obj.has("user") && obj.optString("user").isNotBlank() -> obj.optString("user")
                        else -> authorId
                    }

                    val timeStr = when {
                        obj.has("timestamp") && obj.optString("timestamp").isNotBlank() -> obj.optString("timestamp")
                        obj.has("created_at") && obj.optString("created_at").isNotBlank() -> obj.optString("created_at")
                        else -> "Just now"
                    }

                    val authorAvatar = when {
                        obj.has("avatar_url") && obj.optString("avatar_url").isNotBlank() -> obj.optString("avatar_url")
                        obj.has("sender_avatar_url") && obj.optString("sender_avatar_url").isNotBlank() -> obj.optString("sender_avatar_url")
                        obj.has("author_avatar") && obj.optString("author_avatar").isNotBlank() -> obj.optString("author_avatar")
                        obj.has("authorAvatar") && obj.optString("authorAvatar").isNotBlank() -> obj.optString("authorAvatar")
                        obj.has("avatar") && obj.optString("avatar").isNotBlank() -> obj.optString("avatar")
                        else -> null
                    }

                    val resolvedAvatar = if (authorAvatar.isNullOrBlank()) null
                        else if (authorAvatar.startsWith("http://") || authorAvatar.startsWith("https://") || authorAvatar.startsWith("data:") || authorAvatar.codePointCount(0, authorAvatar.length) <= 3) authorAvatar
                        else "${ConnectoNetworkConfig.activeBaseUrl.trimEnd('/')}/${authorAvatar.trimStart('/')}"

                    var msgType = obj.optString("type").ifEmpty { "text" }
                    var pollId = if (obj.has("poll_id") && !obj.isNull("poll_id")) obj.optString("poll_id") else null
                    var pollDto = if (obj.has("poll") && !obj.isNull("poll")) parsePollDto(obj.optJSONObject("poll")) else null

                    val attObj: JSONObject? = when {
                        obj.has("attachments") && !obj.isNull("attachments") -> {
                            val raw = obj.get("attachments")
                            when (raw) {
                                is JSONObject -> raw
                                is String -> try { if (raw.trim().startsWith("{")) JSONObject(raw) else null } catch (_: Exception) { null }
                                else -> null
                            }
                        }
                        else -> null
                    }

                    // If poll not populated at root, inspect nested attachments
                    if (pollDto == null || msgType == "text") {
                        if (attObj != null) {
                            if (attObj.optString("type") == "poll") {
                                msgType = "poll"
                            }
                            if (pollId.isNullOrBlank() && attObj.has("poll_id")) {
                                pollId = attObj.optString("poll_id")
                            }
                            if (pollDto == null && attObj.has("poll")) {
                                pollDto = parsePollDto(attObj.optJSONObject("poll"))
                            }
                        }
                    }

                    val timerSec = if (obj.has("timer_seconds") && !obj.isNull("timer_seconds")) obj.optInt("timer_seconds") else null
                    val expiresAt = if (obj.has("expires_at") && !obj.isNull("expires_at")) obj.optString("expires_at") else null
                    var replyToId = if (obj.has("reply_to_id") && !obj.isNull("reply_to_id")) obj.optString("reply_to_id") else null
                    var replyToContent = if (obj.has("reply_to_content") && !obj.isNull("reply_to_content")) obj.optString("reply_to_content") else null
                    var replyToAuthor = if (obj.has("reply_to_author") && !obj.isNull("reply_to_author")) obj.optString("reply_to_author") else null

                    if (replyToId.isNullOrBlank() && attObj != null) {
                        if (attObj.has("reply_to_id")) replyToId = attObj.optString("reply_to_id")
                        if (attObj.has("reply_to_content")) replyToContent = attObj.optString("reply_to_content")
                        if (attObj.has("reply_to_author")) replyToAuthor = attObj.optString("reply_to_author")
                    }

                    val serverChannel = if (obj.has("channel_id") && obj.optString("channel_id").isNotBlank()) obj.optString("channel_id") else cleanChannel

                    list.add(
                        MessageDto(
                            id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                            channelId = serverChannel,
                            authorId = authorId,
                            authorName = authorName,
                            content = obj.optString("content").ifEmpty { obj.optString("text") },
                            createdAt = timeStr,
                            authorAvatar = resolvedAvatar,
                            type = msgType,
                            pollId = pollId,
                            poll = pollDto,
                            timerSeconds = timerSec,
                            expiresAt = expiresAt,
                            replyToId = replyToId,
                            replyToContent = replyToContent,
                            replyToAuthor = replyToAuthor,
                            isRead = when {
                                obj.has("is_read") -> obj.optBoolean("is_read")
                                obj.has("isRead") -> obj.optBoolean("isRead")
                                obj.has("read_at") && !obj.isNull("read_at") -> true
                                obj.has("readAt") && !obj.isNull("readAt") -> true
                                else -> null
                            },
                            isSilent = obj.optBoolean("is_silent", obj.optBoolean("isSilent", false)),
                            isWhisper = obj.optBoolean("is_whisper", obj.optBoolean("isWhisper", false))
                        )
                    )
                }
                Result.success(
                    MessagesPageDto(
                        messages = list,
                        hasMore = hasMore,
                        nextCursor = nextCursor
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch messages"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMessages(
        token: String? = null,
        channelId: String,
        limit: Int = 50,
        before: String? = null,
        after: String? = null,
        friendUsername: String? = null
    ): Result<List<MessageDto>> {
        return getMessagesPaged(token, channelId, limit, before, after, friendUsername).map { it.messages }
    }

    fun parsePollDto(json: JSONObject?): PollDto? {
        if (json == null) return null
        val id = json.optString("id")
        val question = json.optString("question")
        val optionsArr = json.optJSONArray("options")
        val options = mutableListOf<PollOptionDto>()
        if (optionsArr != null) {
            for (i in 0 until optionsArr.length()) {
                val optObj = optionsArr.optJSONObject(i)
                if (optObj != null) {
                    val text = optObj.optString("text")
                    val votesArr = optObj.optJSONArray("votes")
                    val votes = mutableListOf<String>()
                    if (votesArr != null) {
                        for (v in 0 until votesArr.length()) {
                            votes.add(votesArr.optString(v))
                        }
                    }
                    options.add(PollOptionDto(text = text, votes = votes))
                }
            }
        }
        return PollDto(
            id = id,
            question = question,
            options = options,
            author = json.optString("author"),
            authorName = json.optString("author_name"),
            channelId = json.optString("channel_id"),
            multiple = json.optBoolean("multiple", false),
            totalVotes = json.optInt("total_votes", 0),
            closed = json.optBoolean("closed", false),
            createdAt = json.optString("created_at"),
            timestamp = json.optString("timestamp")
        )
    }

    suspend fun sendMessage(
        token: String? = null,
        channelId: String,
        content: String,
        timerSeconds: Int? = null,
        replyToId: String? = null,
        replyToContent: String? = null,
        replyToAuthor: String? = null,
        isSilent: Boolean = false,
        isWhisper: Boolean = false
    ): Result<MessageDto> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId.trim().lowercase().removePrefix("#")
            val myUsername = currentUsername ?: "guest"
            val myDisplayName = currentUserDisplayName ?: myUsername

            // 1. Prioritize canonical FastAPI v1 chat endpoint
            val v1Body = JSONObject().apply {
                put("content", content.trim())
                put("nonce", UUID.randomUUID().toString())
                if (timerSeconds != null && timerSeconds > 0) {
                    put("timer_seconds", timerSeconds)
                }
                if (isSilent) {
                    put("is_silent", true)
                    put("isSilent", true)
                }
                if (isWhisper) {
                    put("is_whisper", true)
                    put("isWhisper", true)
                }
                if (!replyToId.isNullOrBlank()) {
                    put("reply_to_id", replyToId)
                    put("replyToId", replyToId)
                    put("replyToMessageId", replyToId)
                }
                if (!replyToContent.isNullOrBlank()) {
                    put("reply_to_content", replyToContent)
                    put("replyToContent", replyToContent)
                    put("replyToText", replyToContent)
                }
                if (!replyToAuthor.isNullOrBlank()) {
                    put("reply_to_author", replyToAuthor)
                    put("replyToAuthor", replyToAuthor)
                    put("replyToSenderName", replyToAuthor)
                }
            }
            var response = executeRequest(
                endpoint = "/api/v1/chat/channels/$channelId/messages",
                method = "POST",
                body = v1Body.toString(),
                token = token ?: sessionToken
            )

            // 2. Fallbacks for server endpoints
            if (!response.isSuccess) {
                val prodBody = JSONObject().apply {
                    put("channel_id", cleanChannel)
                    put("content", content.trim())
                    put("username", myUsername)
                    put("author", myUsername)
                    put("avatar", "🎮")
                    if (isSilent) {
                        put("is_silent", true)
                        put("isSilent", true)
                    }
                    if (isWhisper) {
                        put("is_whisper", true)
                        put("isWhisper", true)
                    }
                    if (timerSeconds != null && timerSeconds > 0) {
                        put("timer_seconds", timerSeconds)
                    }
                    if (!replyToId.isNullOrBlank()) {
                        put("reply_to_id", replyToId)
                        put("replyToId", replyToId)
                        put("replyToMessageId", replyToId)
                    }
                    if (!replyToContent.isNullOrBlank()) {
                        put("reply_to_content", replyToContent)
                        put("replyToContent", replyToContent)
                        put("replyToText", replyToContent)
                    }
                    if (!replyToAuthor.isNullOrBlank()) {
                        put("reply_to_author", replyToAuthor)
                        put("replyToAuthor", replyToAuthor)
                        put("replyToSenderName", replyToAuthor)
                    }
                }
                response = executeRequest(
                    endpoint = "/api/channels/$cleanChannel/messages",
                    method = "POST",
                    body = prodBody.toString(),
                    token = token ?: sessionToken
                )
                if (!response.isSuccess) {
                    response = executeRequest(
                        endpoint = "/api/messages",
                        method = "POST",
                        body = prodBody.toString(),
                        token = token ?: sessionToken
                    )
                }
            }

            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                val timeStr = obj.optString("timestamp").ifEmpty { obj.optString("created_at", "Just now") }
                val respAvatar = obj.optString("avatar_url").ifEmpty { obj.optString("sender_avatar_url").ifEmpty { currentUserAvatarUrl } }
                val resolvedAvatar = if (respAvatar.isNullOrBlank()) null
                    else if (respAvatar.startsWith("http://") || respAvatar.startsWith("https://") || respAvatar.startsWith("data:")) respAvatar
                    else "${ConnectoNetworkConfig.activeBaseUrl.trimEnd('/')}/${respAvatar.trimStart('/')}"

                val msgType = obj.optString("type").ifEmpty { "text" }
                val pollId = if (obj.has("poll_id") && !obj.isNull("poll_id")) obj.optString("poll_id") else null
                val pollDto = if (obj.has("poll") && !obj.isNull("poll")) parsePollDto(obj.optJSONObject("poll")) else null
                val timerSec = if (obj.has("timer_seconds") && !obj.isNull("timer_seconds")) obj.optInt("timer_seconds") else timerSeconds
                val expAt = if (obj.has("expires_at") && !obj.isNull("expires_at")) obj.optString("expires_at") else null
                val rId = if (obj.has("reply_to_id") && !obj.isNull("reply_to_id")) obj.optString("reply_to_id") else replyToId
                val rContent = if (obj.has("reply_to_content") && !obj.isNull("reply_to_content")) obj.optString("reply_to_content") else replyToContent
                val rAuthor = if (obj.has("reply_to_author") && !obj.isNull("reply_to_author")) obj.optString("reply_to_author") else replyToAuthor

                val respChannelId = if (obj.has("channel_id") && obj.optString("channel_id").isNotBlank()) obj.optString("channel_id") else cleanChannel
                if (respChannelId.isNotEmpty() && respChannelId != cleanChannel) {
                    channelCache[cleanChannel] = respChannelId
                    channelCache[respChannelId.lowercase()] = cleanChannel
                }

                Result.success(
                    MessageDto(
                        id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                        channelId = respChannelId,
                        authorId = myUsername,
                        authorName = myDisplayName,
                        content = content.trim(),
                        createdAt = timeStr,
                        authorAvatar = resolvedAvatar,
                        type = msgType,
                        pollId = pollId,
                        poll = pollDto,
                        timerSeconds = timerSec,
                        expiresAt = expAt,
                        replyToId = rId,
                        replyToContent = rContent,
                        replyToAuthor = rAuthor,
                        isSilent = obj.optBoolean("is_silent", isSilent),
                        isWhisper = obj.optBoolean("is_whisper", isWhisper)
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to send message"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(
        messageId: String,
        channelId: String? = null,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId?.trim()?.lowercase()?.removePrefix("#")
            val query = if (!cleanChannel.isNullOrBlank()) "?channel_id=${java.net.URLEncoder.encode(cleanChannel, "UTF-8")}" else ""
            val res = executeRequest(
                endpoint = "/api/messages/$messageId$query",
                method = "DELETE",
                body = null,
                token = token ?: sessionToken
            )
            if (res.isSuccess) {
                Result.success(true)
            } else {
                Result.failure(res.exceptionOrNull() ?: Exception("Failed to delete message"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unsendMessage(
        messageId: String,
        channelId: String? = null,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId?.trim()?.lowercase()?.removePrefix("#")
            val query = if (!cleanChannel.isNullOrBlank()) "?channel_id=${java.net.URLEncoder.encode(cleanChannel, "UTF-8")}" else ""
            val res = executeRequest(
                endpoint = "/api/messages/$messageId/unsend$query",
                method = "DELETE",
                body = null,
                token = token ?: sessionToken
            )
            if (res.isSuccess) {
                Result.success(true)
            } else {
                Result.failure(res.exceptionOrNull() ?: Exception("Failed to unsend message"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun editMessage(
        messageId: String,
        newContent: String,
        channelId: String? = null,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId?.trim()?.lowercase()?.removePrefix("#")
            val query = if (!cleanChannel.isNullOrBlank()) "?channel_id=${java.net.URLEncoder.encode(cleanChannel, "UTF-8")}" else ""
            val body = JSONObject().apply {
                put("content", newContent.trim())
            }
            val res = executeRequest(
                endpoint = "/api/messages/$messageId$query",
                method = "PUT",
                body = body.toString(),
                token = token ?: sessionToken
            )
            Result.success(res.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reactToMessage(
        messageId: String,
        emoji: String,
        channelId: String? = null,
        username: String? = null,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId?.trim()?.lowercase()?.removePrefix("#")
            val query = if (!cleanChannel.isNullOrBlank()) "?channel_id=${java.net.URLEncoder.encode(cleanChannel, "UTF-8")}" else ""
            val body = JSONObject().apply {
                put("emoji", emoji)
                put("username", (username ?: currentUsername ?: "user").trim().removePrefix("@"))
            }
            val res = executeRequest(
                endpoint = "/api/messages/$messageId/react$query",
                method = "POST",
                body = body.toString(),
                token = token ?: sessionToken
            )
            Result.success(res.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForMe(
        messageId: String,
        username: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("message_id", messageId)
                put("username", username.trim().removePrefix("@"))
            }
            val res = executeRequest(
                endpoint = "/api/messages/$messageId/delete-for-me",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (res.isSuccess) {
                Result.success(true)
            } else {
                val fallbackRes = executeRequest(
                    endpoint = "/api/messages/delete-for-me",
                    method = "POST",
                    body = body.toString(),
                    token = sessionToken
                )
                if (fallbackRes.isSuccess) Result.success(true)
                else Result.failure(fallbackRes.exceptionOrNull() ?: Exception("Failed to delete message for me"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearConversation(
        conversationId: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val cleanConv = conversationId.trim().lowercase().removePrefix("#")
            val body = JSONObject().apply {
                put("conversation_id", cleanConv)
            }
            val res = executeRequest(
                endpoint = "/api/conversations/$cleanConv/clear",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (res.isSuccess) {
                Result.success(true)
            } else {
                val fallbackRes = executeRequest(
                    endpoint = "/api/conversations/clear",
                    method = "POST",
                    body = body.toString(),
                    token = sessionToken
                )
                if (fallbackRes.isSuccess) Result.success(true)
                else Result.failure(fallbackRes.exceptionOrNull() ?: Exception("Failed to clear conversation"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreConversation(
        conversationId: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val cleanConv = conversationId.trim().lowercase().removePrefix("#")
            val body = JSONObject().apply {
                put("conversation_id", cleanConv)
            }
            val res = executeRequest(
                endpoint = "/api/conversations/$cleanConv/restore",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (res.isSuccess) {
                Result.success(true)
            } else {
                val fallbackRes = executeRequest(
                    endpoint = "/api/conversations/restore",
                    method = "POST",
                    body = body.toString(),
                    token = sessionToken
                )
                if (fallbackRes.isSuccess) Result.success(true)
                else Result.failure(fallbackRes.exceptionOrNull() ?: Exception("Failed to restore conversation"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pinMessage(
        channelId: String,
        messageId: String,
        username: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId.trim().lowercase().removePrefix("#")
            val body = JSONObject().apply {
                put("channel_id", cleanChannel)
                put("message_id", messageId)
                put("username", username.trim().removePrefix("@"))
            }
            val res = executeRequest(
                endpoint = "/api/channels/$cleanChannel/pin",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            Result.success(res.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unpinMessage(
        channelId: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId.trim().lowercase().removePrefix("#")
            val res = executeRequest(
                endpoint = "/api/channels/$cleanChannel/unpin",
                method = "POST",
                body = "{}",
                token = sessionToken
            )
            Result.success(res.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPinnedMessage(
        channelId: String
    ): Result<PinnedMessageDto?> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId.trim().lowercase().removePrefix("#")
            val res = executeRequest(
                endpoint = "/api/channels/$cleanChannel/pin",
                method = "GET",
                body = null,
                token = sessionToken
            )
            if (res.isSuccess) {
                val text = res.getOrNull()
                if (text != null && text.isNotBlank() && text != "null") {
                    val obj = JSONObject(text)
                    if (obj.optBoolean("pinned", false) || (obj.has("message_id") && obj.getString("message_id").isNotBlank())) {
                        return@withContext Result.success(
                            PinnedMessageDto(
                                messageId = obj.optString("message_id"),
                                channelId = obj.optString("channel_id", cleanChannel),
                                authorName = obj.optString("author_name", "Shinobi"),
                                content = obj.optString("content", ""),
                                pinnedBy = obj.optString("pinned_by", ""),
                                pinnedAt = obj.optString("pinned_at", "")
                            )
                        )
                    }
                }
            }
            Result.success(null)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createPoll(
        channelId: String,
        question: String,
        options: List<String>,
        multiple: Boolean = false,
        token: String? = null
    ): Result<PollDto> = withContext(Dispatchers.IO) {
        try {
            val cleanChannel = channelId.trim().lowercase().removePrefix("#")
            val myUsername = currentUsername ?: "guest"
            val optionsJson = org.json.JSONArray().apply {
                options.forEach { opt ->
                    if (opt.isNotBlank()) put(opt.trim())
                }
            }
            val body = JSONObject().apply {
                put("question", question.trim())
                put("options", optionsJson)
                put("multiple", multiple)
                put("author", myUsername)
            }
            val res = executeRequest(
                endpoint = "/api/channels/$cleanChannel/polls",
                method = "POST",
                body = body.toString(),
                token = token ?: sessionToken
            )
            if (res.isSuccess) {
                val obj = JSONObject(res.getOrThrow())
                val pollObj = obj.optJSONObject("poll")
                val poll = parsePollDto(pollObj)
                if (poll != null) {
                    Result.success(poll)
                } else {
                    Result.failure(Exception("Failed to parse created poll"))
                }
            } else {
                Result.failure(res.exceptionOrNull() ?: Exception("Failed to create poll"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun votePoll(
        pollId: String,
        optionIndex: Int,
        voter: String? = null,
        token: String? = null
    ): Result<PollDto> = withContext(Dispatchers.IO) {
        try {
            val myUsername = voter ?: currentUsername ?: "guest"
            val body = JSONObject().apply {
                put("option_index", optionIndex)
                put("voter", myUsername)
            }
            val res = executeRequest(
                endpoint = "/api/polls/$pollId/vote",
                method = "POST",
                body = body.toString(),
                token = token ?: sessionToken
            )
            if (res.isSuccess) {
                val obj = JSONObject(res.getOrThrow())
                val pollObj = obj.optJSONObject("poll")
                val poll = parsePollDto(pollObj)
                if (poll != null) {
                    Result.success(poll)
                } else {
                    Result.failure(Exception("Failed to parse voted poll"))
                }
            } else {
                Result.failure(res.exceptionOrNull() ?: Exception("Failed to cast vote"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun closePoll(
        pollId: String,
        token: String? = null
    ): Result<PollDto> = withContext(Dispatchers.IO) {
        try {
            val myUsername = currentUsername ?: "guest"
            val body = JSONObject().apply {
                put("closed_by", myUsername)
            }
            val res = executeRequest(
                endpoint = "/api/polls/$pollId/close",
                method = "POST",
                body = body.toString(),
                token = token ?: sessionToken
            )
            if (res.isSuccess) {
                val obj = JSONObject(res.getOrThrow())
                val pollObj = obj.optJSONObject("poll")
                val poll = parsePollDto(pollObj)
                if (poll != null) {
                    Result.success(poll)
                } else {
                    Result.failure(Exception("Failed to parse closed poll"))
                }
            } else {
                Result.failure(res.exceptionOrNull() ?: Exception("Failed to close poll"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUsers(token: String? = null): Result<List<UserDto>> = withContext(Dispatchers.IO) {
        try {
            var response = executeRequest(
                endpoint = "/api/members",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )

            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/v1/users",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                val respText = response.getOrThrow()
                val list = mutableListOf<UserDto>()
                val jsonArr = if (respText.trim().startsWith("[")) {
                    JSONArray(respText)
                } else {
                    JSONObject(respText).optJSONArray("members") ?: JSONArray()
                }

                for (i in 0 until jsonArr.length()) {
                    val obj = jsonArr.getJSONObject(i)
                    list.add(
                        UserDto(
                            id = obj.optString("id").ifEmpty { obj.optString("uid", UUID.randomUUID().toString()) },
                            username = obj.optString("username"),
                            displayName = obj.optString("nickname").ifEmpty { obj.optString("display_name", obj.optString("username")) },
                            email = obj.optString("email"),
                            avatarUrl = obj.optString("avatar").ifEmpty { obj.optString("avatar_url").takeIf { it.isNotEmpty() } }
                        )
                    )
                }
                Result.success(list)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch users"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchUsers(query: String, token: String? = null, username: String? = null): Result<List<UserSearchResultDto>> = withContext(Dispatchers.IO) {
        try {
            val cleanQ = query.trim().removePrefix("@")
            val isBlankQuery = cleanQ.isBlank()
            val encodedQuery = if (!isBlankQuery) java.net.URLEncoder.encode(cleanQ, "UTF-8") else ""
            val myUsername = (username ?: currentUsername ?: "").trim().lowercase().removePrefix("@")
            val resultMap = linkedMapOf<String, UserSearchResultDto>()

            // 1. Fetch friend relationship sets so search results show accurate friend status
            val friendsSet = mutableSetOf<String>()
            val outgoingSet = mutableSetOf<String>()
            val incomingSet = mutableSetOf<String>()

            try {
                val friendsResp = executeRequest(
                    endpoint = "/api/friends?username=${myUsername.ifEmpty { "guest" }}",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
                if (friendsResp.isSuccess) {
                    val fText = friendsResp.getOrThrow().trim()
                    if (fText.startsWith("{")) {
                        val fObj = JSONObject(fText)
                        val fArr = fObj.optJSONArray("friends") ?: JSONArray()
                        for (i in 0 until fArr.length()) {
                            val item = fArr.optJSONObject(i)
                            val u = (item?.optString("username")?.ifEmpty { item.optString("friend_username") } ?: fArr.optString(i)).trim().removePrefix("@")
                            val d = item?.optString("nickname")?.ifEmpty { item.optString("display_name") }?.ifEmpty { u } ?: u
                            val av = item?.optString("avatar")?.ifEmpty { item.optString("avatar_url") }
                            val id = item?.optString("id")?.ifEmpty { item.optString("friend_id") }?.ifEmpty { u } ?: u

                            if (u.isNotBlank()) {
                                friendsSet.add(u.lowercase())
                                if (d.isNotBlank()) friendsSet.add(d.lowercase())

                                // Immediately match friend against search query so friend is guaranteed to appear
                                val matches = isBlankQuery ||
                                              u.contains(cleanQ, ignoreCase = true) ||
                                              d.contains(cleanQ, ignoreCase = true) ||
                                              cleanQ.contains(u, ignoreCase = true)
                                if (matches && !resultMap.containsKey(u.lowercase())) {
                                    resultMap[u.lowercase()] = UserSearchResultDto(
                                        id = id,
                                        username = u,
                                        displayName = d,
                                        avatarUrl = av,
                                        relationStatus = "friends"
                                    )
                                }
                            }
                        }
                        val outArr = fObj.optJSONArray("outgoing") ?: JSONArray()
                        for (i in 0 until outArr.length()) {
                            val item = outArr.optJSONObject(i)
                            val r = (item?.optString("recipient")?.ifEmpty { item.optString("username") } ?: outArr.optString(i)).trim().removePrefix("@")
                            val d = item?.optString("nickname")?.ifEmpty { item.optString("display_name") }?.ifEmpty { r } ?: r
                            val av = item?.optString("avatar")?.ifEmpty { item.optString("avatar_url") }
                            val id = item?.optString("id")?.ifEmpty { r } ?: r
                            if (r.isNotBlank()) {
                                outgoingSet.add(r.lowercase())
                                if (d.isNotBlank()) outgoingSet.add(d.lowercase())
                                val matches = isBlankQuery || r.contains(cleanQ, ignoreCase = true) || d.contains(cleanQ, ignoreCase = true)
                                if (matches && !resultMap.containsKey(r.lowercase())) {
                                    resultMap[r.lowercase()] = UserSearchResultDto(
                                        id = id,
                                        username = r,
                                        displayName = d,
                                        avatarUrl = av,
                                        relationStatus = "pending_sent"
                                    )
                                }
                            }
                        }
                        val inArr = fObj.optJSONArray("incoming") ?: JSONArray()
                        for (i in 0 until inArr.length()) {
                            val item = inArr.optJSONObject(i)
                            val s = (item?.optString("sender")?.ifEmpty { item.optString("sender_username") }?.ifEmpty { item.optString("username") } ?: inArr.optString(i)).trim().removePrefix("@")
                            val d = item?.optString("nickname")?.ifEmpty { item.optString("display_name") }?.ifEmpty { s } ?: s
                            val av = item?.optString("avatar")?.ifEmpty { item.optString("avatar_url") }
                            val id = item?.optString("id")?.ifEmpty { s } ?: s
                            if (s.isNotBlank()) {
                                incomingSet.add(s.lowercase())
                                if (d.isNotBlank()) incomingSet.add(d.lowercase())
                                val matches = isBlankQuery || s.contains(cleanQ, ignoreCase = true) || d.contains(cleanQ, ignoreCase = true)
                                if (matches && !resultMap.containsKey(s.lowercase())) {
                                    resultMap[s.lowercase()] = UserSearchResultDto(
                                        id = id,
                                        username = s,
                                        displayName = d,
                                        avatarUrl = av,
                                        relationStatus = "pending_received"
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Ignore relation prefetch failure
            }

            fun resolveRelation(uname: String, dName: String = "", uid: String = ""): String {
                val lower = uname.trim().lowercase().removePrefix("@")
                val lowerD = dName.trim().lowercase().removePrefix("@")
                val lowerUid = uid.trim().lowercase()

                fun checkMatches(set: Set<String>): Boolean {
                    if (set.contains(lower) || (lowerD.isNotBlank() && set.contains(lowerD)) || (lowerUid.isNotBlank() && set.contains(lowerUid))) {
                        return true
                    }
                    val stripped = lower.replace("_", "")
                    return set.any { s ->
                        s == lower || s.replace("_", "") == stripped || (lowerD.isNotBlank() && s == lowerD)
                    }
                }

                if (checkMatches(friendsSet)) return "friends"
                if (checkMatches(outgoingSet)) return "pending_sent"
                if (checkMatches(incomingSet)) return "pending_received"

                return "none"
            }

            // 2. Query /api/members (All registered members on connecto.fun server)
            try {
                val membersResp = executeRequest(
                    endpoint = "/api/members",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
                if (membersResp.isSuccess) {
                    val mText = membersResp.getOrThrow().trim()
                    if (mText.startsWith("{")) {
                        val mObj = JSONObject(mText)
                        val membersArr = mObj.optJSONArray("members") ?: JSONArray()
                        for (i in 0 until membersArr.length()) {
                            val member = membersArr.getJSONObject(i)
                            val uName = member.optString("username").trim().removePrefix("@")
                            val dName = member.optString("nickname").ifEmpty { uName }
                            val bio = member.optString("bio")
                            val avatar = member.optString("avatar").ifEmpty { member.optString("avatar_url").takeIf { it.isNotEmpty() } }
                            val id = member.optString("id").ifEmpty { uName }

                            if (uName.isBlank()) continue
                            if (myUsername.isNotBlank() && uName.equals(myUsername, ignoreCase = true)) continue

                            // Match query against username, nickname, or bio
                            val matches = isBlankQuery ||
                                          uName.contains(cleanQ, ignoreCase = true) ||
                                          dName.contains(cleanQ, ignoreCase = true) ||
                                          bio.contains(cleanQ, ignoreCase = true) ||
                                          cleanQ.contains(uName, ignoreCase = true)

                            if (matches && !resultMap.containsKey(uName.lowercase())) {
                                resultMap[uName.lowercase()] = UserSearchResultDto(
                                    id = id,
                                    username = uName,
                                    displayName = dName,
                                    avatarUrl = avatar,
                                    relationStatus = resolveRelation(uName, dName, id)
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Continue to next strategy
            }

            if (!isBlankQuery) {
                // 3. Check exact username in server database via /api/auth/check-username
                try {
                    val checkResp = executeRequest(
                        endpoint = "/api/auth/check-username?username=$encodedQuery",
                        method = "GET",
                        body = null,
                        token = token ?: sessionToken
                    )
                    if (checkResp.isSuccess) {
                        val cText = checkResp.getOrThrow().trim()
                        if (cText.startsWith("{")) {
                            val cObj = JSONObject(cText)
                            val isAvailable = cObj.optBoolean("available", true)
                            // If available == false, the user definitely EXISTS in the connecto database!
                            if (!isAvailable) {
                                val uName = cObj.optString("username", cleanQ).trim().removePrefix("@")
                                if (uName.isNotBlank() && (myUsername.isBlank() || !uName.equals(myUsername, ignoreCase = true)) && !resultMap.containsKey(uName.lowercase())) {
                                    resultMap[uName.lowercase()] = UserSearchResultDto(
                                        id = UUID.randomUUID().toString(),
                                        username = uName,
                                        displayName = uName,
                                        avatarUrl = null,
                                        relationStatus = resolveRelation(uName)
                                    )
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    // Continue
                }

                // 4. Fallback search endpoint
                for (searchEndpoint in listOf("/api/v1/users/search?q=$encodedQuery", "/api/users/search?q=$encodedQuery")) {
                try {
                    val searchResp = executeRequest(
                        endpoint = searchEndpoint,
                        method = "GET",
                        body = null,
                        token = token ?: sessionToken
                    )
                    if (searchResp.isSuccess) {
                        val sText = searchResp.getOrThrow().trim()
                        if (sText.startsWith("[")) {
                            val v1Arr = JSONArray(sText)
                            for (i in 0 until v1Arr.length()) {
                                val obj = v1Arr.getJSONObject(i)
                                val uName = obj.optString("username").trim().removePrefix("@")
                                if (uName.isBlank() || (myUsername.isNotBlank() && uName.equals(myUsername, ignoreCase = true))) continue
                                val dName = obj.optString("display_name").ifEmpty { obj.optString("nickname", uName) }
                                val avatar = obj.optString("avatar_url").ifEmpty { obj.optString("avatar").takeIf { it.isNotEmpty() } }
                                val id = obj.optString("id").ifEmpty { uName }

                                if (!resultMap.containsKey(uName.lowercase())) {
                                    resultMap[uName.lowercase()] = UserSearchResultDto(
                                        id = id,
                                        username = uName,
                                        displayName = dName,
                                        avatarUrl = avatar,
                                        relationStatus = resolveRelation(uName, dName, id)
                                    )
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    // Continue
                }
            }
            }

            // Sort results: Existing friends appear first, then incoming requests, then outgoing, then others
            val sortedList = resultMap.values.sortedWith(
                compareBy<UserSearchResultDto> { u ->
                    when (u.relationStatus) {
                        "friends" -> 0
                        "pending_received" -> 1
                        "pending_sent" -> 2
                        else -> 3
                    }
                }.thenBy { it.displayName.lowercase() }
            )

            Result.success(sortedList)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchMessagesCloud(
        query: String,
        channelId: String? = null,
        token: String? = null
    ): Result<List<CloudMessageSearchResult>> = withContext(Dispatchers.IO) {
        try {
            val cleanQ = query.trim()
            if (cleanQ.length < 2) return@withContext Result.success(emptyList())
            val encodedQuery = java.net.URLEncoder.encode(cleanQ, "UTF-8")
            val endpoint = if (!channelId.isNullOrBlank()) {
                val encodedCh = java.net.URLEncoder.encode(channelId, "UTF-8")
                "/api/messages/search?q=$encodedQuery&channel_id=$encodedCh"
            } else {
                "/api/messages/search?q=$encodedQuery"
            }
            val resp = executeRequest(
                endpoint = endpoint,
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )
            if (resp.isSuccess) {
                val text = resp.getOrThrow().trim()
                if (text.startsWith("[")) {
                    val arr = org.json.JSONArray(text)
                    val list = mutableListOf<CloudMessageSearchResult>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        list.add(
                            CloudMessageSearchResult(
                                id = obj.optString("id", ""),
                                channelId = obj.optString("channel_id", ""),
                                content = obj.optString("content", ""),
                                senderId = obj.optString("sender_id", ""),
                                authorName = obj.optString("author_name", obj.optString("author_username", "Member")),
                                authorUsername = obj.optString("author_username", ""),
                                createdAt = obj.optString("created_at", "")
                            )
                        )
                    }
                    Result.success(list)
                } else {
                    Result.success(emptyList())
                }
            } else {
                Result.success(emptyList())
            }
        } catch (e: Exception) {
            Result.success(emptyList())
        }
    }

    suspend fun sendFriendRequest(
        targetUsername: String,
        myUsernameOverride: String? = null,
        token: String? = null
    ): Result<FriendshipDto> = withContext(Dispatchers.IO) {
        try {
            val cleanUser = targetUsername.trim().lowercase().removePrefix("@")
            val myUsername = (myUsernameOverride ?: currentUsername ?: "").trim().lowercase().removePrefix("@").ifEmpty { "guest" }

            // 1. Try connecto.fun production friend request
            val prodBody = JSONObject().apply {
                put("sender", myUsername)
                put("recipient", cleanUser)
            }

            var response = executeRequest(
                endpoint = "/api/friends/request",
                method = "POST",
                body = prodBody.toString(),
                token = token ?: sessionToken
            )

            if (!response.isSuccess) {
                // Fallback to v1 schema
                val v1Body = JSONObject().apply {
                    put("friend_username", cleanUser)
                }
                response = executeRequest(
                    endpoint = "/api/v1/chat/friends/request",
                    method = "POST",
                    body = v1Body.toString(),
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                Result.success(
                    FriendshipDto(
                        id = UUID.randomUUID().toString(),
                        userId = myUsername,
                        friendId = cleanUser,
                        friendUsername = cleanUser,
                        friendDisplayName = cleanUser.replaceFirstChar { it.uppercase() },
                        friendAvatarUrl = null,
                        status = "pending"
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to send friend request"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getReceivedFriendRequests(token: String? = null, username: String? = null): Result<List<FriendRequestItemDto>> = withContext(Dispatchers.IO) {
        try {
            val myUsername = (username ?: currentUsername ?: "guest").trim().lowercase().removePrefix("@")

            var response = executeRequest(
                endpoint = "/api/friends?username=$myUsername",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )

            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/v1/chat/friends/requests/received",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                val respText = response.getOrThrow()
                val list = mutableListOf<FriendRequestItemDto>()

                if (respText.trim().startsWith("{")) {
                    val obj = JSONObject(respText)
                    val incoming = obj.optJSONArray("incoming") ?: obj.optJSONArray("requests") ?: JSONArray()
                    for (i in 0 until incoming.length()) {
                        val item = incoming.getJSONObject(i)
                        val sUser = item.optString("sender").ifEmpty {
                            item.optString("sender_username").ifEmpty {
                                item.optString("username").ifEmpty {
                                    item.optString("friend_username").ifEmpty {
                                        item.optString("friendUsername")
                                    }
                                }
                            }
                        }
                        if (sUser.isBlank()) continue

                        val dName = item.optString("nickname").ifEmpty {
                            item.optString("display_name").ifEmpty {
                                item.optString("sender_display_name").ifEmpty {
                                    item.optString("friend_display_name").ifEmpty {
                                        item.optString("sender_nickname", sUser)
                                    }
                                }
                            }
                        }
                        val reqId = item.optString("id").ifEmpty {
                            item.optString("request_id", sUser)
                        }
                        val avatar = item.optString("avatar").ifEmpty {
                            item.optString("avatar_url").ifEmpty {
                                item.optString("sender_avatar").ifEmpty {
                                    item.optString("sender_avatar_url").ifEmpty {
                                        item.optString("friend_avatar_url")
                                    }
                                }
                            }
                        }.takeIf { it.isNotEmpty() }
                        val time = item.optString("timestamp").ifEmpty {
                            item.optString("created_at", "Just now")
                        }

                        list.add(
                            FriendRequestItemDto(
                                id = reqId,
                                senderId = item.optString("sender_id").ifEmpty { item.optString("user_id", sUser) },
                                senderUsername = sUser,
                                senderDisplayName = dName,
                                senderAvatarUrl = avatar,
                                createdAt = time
                            )
                        )
                    }
                } else if (respText.trim().startsWith("[")) {
                    val arr = JSONArray(respText)
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        val sUser = item.optString("sender_username").ifEmpty {
                            item.optString("sender").ifEmpty {
                                item.optString("username").ifEmpty {
                                    item.optString("friend_username", "")
                                }
                            }
                        }
                        val dName = item.optString("sender_display_name").ifEmpty {
                            item.optString("display_name").ifEmpty {
                                item.optString("friend_display_name").ifEmpty {
                                    item.optString("nickname", sUser)
                                }
                            }
                        }
                        val avatar = item.optString("sender_avatar_url").ifEmpty {
                            item.optString("sender_avatar").ifEmpty {
                                item.optString("avatar_url").ifEmpty {
                                    item.optString("friend_avatar_url").ifEmpty {
                                        item.optString("avatar")
                                    }
                                }
                            }
                        }.takeIf { it.isNotEmpty() }
                        list.add(
                            FriendRequestItemDto(
                                id = item.optString("id").ifEmpty { item.optString("request_id") },
                                senderId = item.optString("sender_id").ifEmpty { item.optString("user_id", sUser) },
                                senderUsername = sUser,
                                senderDisplayName = dName,
                                senderAvatarUrl = avatar,
                                createdAt = item.optString("created_at").ifEmpty { item.optString("timestamp", "Just now") }
                            )
                        )
                    }
                }
                Result.success(list)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch friend requests"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun acceptFriendRequest(
        senderUsername: String,
        requestId: String? = null,
        myUsernameOverride: String? = null,
        token: String? = null
    ): Result<FriendshipDto> = withContext(Dispatchers.IO) {
        try {
            val myUsername = (myUsernameOverride ?: currentUsername ?: "").trim().lowercase().removePrefix("@").ifEmpty { "guest" }
            val cleanSender = senderUsername.trim().lowercase().removePrefix("@")

            val prodBody = JSONObject().apply {
                put("sender", cleanSender)
                put("recipient", myUsername)
                if (!requestId.isNullOrBlank()) {
                    put("request_id", requestId)
                }
            }

            var response = executeRequest(
                endpoint = "/api/friends/accept",
                method = "POST",
                body = prodBody.toString(),
                token = token ?: sessionToken
            )

            if (!response.isSuccess) {
                val targetId = requestId ?: cleanSender
                response = executeRequest(
                    endpoint = "/api/v1/chat/friends/requests/$targetId/accept",
                    method = "POST",
                    body = "",
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                Result.success(
                    FriendshipDto(
                        id = requestId ?: UUID.randomUUID().toString(),
                        userId = myUsername,
                        friendId = cleanSender,
                        friendUsername = cleanSender,
                        friendDisplayName = cleanSender.replaceFirstChar { it.uppercase() },
                        friendAvatarUrl = null,
                        status = "friends"
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to accept friend request"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun declineFriendRequest(
        senderUsername: String,
        requestId: String? = null,
        myUsernameOverride: String? = null,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val myUsername = (myUsernameOverride ?: currentUsername ?: "").trim().lowercase().removePrefix("@").ifEmpty { "guest" }
            val cleanSender = senderUsername.trim().lowercase().removePrefix("@")

            val prodBody = JSONObject().apply {
                put("sender", cleanSender)
                put("recipient", myUsername)
                if (!requestId.isNullOrBlank()) {
                    put("request_id", requestId)
                }
            }

            var response = executeRequest(
                endpoint = "/api/friends/decline",
                method = "POST",
                body = prodBody.toString(),
                token = token ?: sessionToken
            )

            if (!response.isSuccess) {
                val targetId = requestId ?: cleanSender
                response = executeRequest(
                    endpoint = "/api/v1/chat/friends/requests/$targetId/decline",
                    method = "POST",
                    body = "",
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                Result.success(true)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to decline friend request"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFriends(token: String? = null, username: String? = null, forceRefresh: Boolean = false): Result<List<FriendshipDto>> = withContext(Dispatchers.IO) {
        try {
            val myUsername = (username ?: currentUsername ?: "guest").trim().lowercase().removePrefix("@")
            val now = System.currentTimeMillis()
            if (!forceRefresh && myUsername == lastFriendsCacheUser && cachedFriends.isNotEmpty() && !ConnectoTabSyncStore.isTabStale("MESSAGES")) {
                return@withContext Result.success(cachedFriends)
            }

            var response = executeRequest(
                endpoint = "/api/friends?username=$myUsername",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )
            android.util.Log.i("ConnectoFriends", "getFriends(/api/friends) for $myUsername -> success=${response.isSuccess}, body=${response.getOrNull()}")

            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/v1/chat/friends",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
                android.util.Log.i("ConnectoFriends", "getFriends(/api/v1/chat/friends) -> success=${response.isSuccess}, body=${response.getOrNull()}")
            }

            if (response.isSuccess) {
                val respText = response.getOrThrow()
                val list = mutableListOf<FriendshipDto>()

                if (respText.trim().startsWith("{")) {
                    val obj = JSONObject(respText)
                    val friendsArr = obj.optJSONArray("friends") ?: JSONArray()
                    for (i in 0 until friendsArr.length()) {
                        val item = friendsArr.getJSONObject(i)
                        val uName = item.optString("friend_username").ifEmpty { item.optString("username").ifEmpty { item.optString("id") } }
                        val dName = item.optString("friend_display_name").ifEmpty { item.optString("nickname").ifEmpty { item.optString("display_name", uName) } }
                        val isStealth = item.optBoolean("is_stealth", false)
                        val statusStr = item.optString("status", "offline").lowercase()
                        val isOnline = !isStealth && (item.optBoolean("is_online", false) || statusStr == "online")
                        val rawAvatar = item.optString("avatar_url").ifEmpty { item.optString("friend_avatar_url").ifEmpty { item.optString("avatar") } }.takeIf { it.isNotBlank() }
                        val resolvedAvatar = if (rawAvatar.isNullOrBlank()) null
                            else if (rawAvatar.startsWith("http://") || rawAvatar.startsWith("https://") || rawAvatar.startsWith("data:") || rawAvatar.codePointCount(0, rawAvatar.length) <= 3) rawAvatar
                            else "${ConnectoNetworkConfig.activeBaseUrl.trimEnd('/')}/${rawAvatar.trimStart('/')}"
                        val rawBanner = item.optString("banner_url").ifEmpty { item.optString("friend_banner_url") }.takeIf { it.isNotBlank() }
                        val resolvedBanner = if (rawBanner.isNullOrBlank()) null
                            else if (rawBanner.startsWith("http://") || rawBanner.startsWith("https://") || rawBanner.startsWith("data:") || com.example.connecto.ui.designsystem.isCoverPreset(rawBanner)) rawBanner
                            else "${ConnectoNetworkConfig.activeBaseUrl.trimEnd('/')}/${rawBanner.trimStart('/')}"
                        val itemBio = item.optString("bio").takeIf { it.isNotBlank() }
                        val itemLastMsg = item.optString("last_message").takeIf { it.isNotBlank() }
                        val itemLastTs = item.optLong("last_message_timestamp", 0L)
                        val itemUnread = item.optInt("unread_count", 0)
                        val itemLastSeen = item.optString("last_seen").takeIf { it.isNotBlank() && it != "null" }
                            ?: item.optString("lastSeen").takeIf { it.isNotBlank() && it != "null" }
                        list.add(
                            FriendshipDto(
                                id = item.optString("id").ifEmpty { item.optString("friend_id").ifEmpty { uName } },
                                userId = myUsername,
                                friendId = item.optString("friend_id").ifEmpty { uName },
                                friendUsername = uName,
                                friendDisplayName = dName,
                                friendAvatarUrl = resolvedAvatar,
                                friendBannerUrl = resolvedBanner,
                                status = if (isOnline) "online" else "offline",
                                isOnline = isOnline,
                                lastSeen = itemLastSeen,
                                isStealth = isStealth,
                                bio = itemBio,
                                lastMessage = itemLastMsg,
                                lastMessageTimestamp = itemLastTs,
                                unreadCount = itemUnread,
                                isAdmin = item.optBoolean("is_admin", false)
                            )
                        )
                    }
                } else if (respText.trim().startsWith("[")) {
                    val arr = JSONArray(respText)
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        val uName = item.optString("friend_username").ifEmpty { item.optString("username").ifEmpty { item.optString("id") } }
                        val dName = item.optString("friend_display_name").ifEmpty { item.optString("nickname").ifEmpty { item.optString("display_name", uName) } }
                        val isStealth = item.optBoolean("is_stealth", false)
                        val statusStr = item.optString("status", "offline").lowercase()
                        val isOnline = !isStealth && (item.optBoolean("is_online", false) || statusStr == "online")
                        val rawAvatar = item.optString("avatar_url").ifEmpty { item.optString("friend_avatar_url").ifEmpty { item.optString("avatar") } }.takeIf { it.isNotBlank() }
                        val resolvedAvatar = if (rawAvatar.isNullOrBlank()) null
                            else if (rawAvatar.startsWith("http://") || rawAvatar.startsWith("https://") || rawAvatar.startsWith("data:") || rawAvatar.codePointCount(0, rawAvatar.length) <= 3) rawAvatar
                            else "${ConnectoNetworkConfig.activeBaseUrl.trimEnd('/')}/${rawAvatar.trimStart('/')}"
                        val rawBanner = item.optString("banner_url").ifEmpty { item.optString("friend_banner_url") }.takeIf { it.isNotBlank() }
                        val resolvedBanner = if (rawBanner.isNullOrBlank()) null
                            else if (rawBanner.startsWith("http://") || rawBanner.startsWith("https://") || rawBanner.startsWith("data:") || com.example.connecto.ui.designsystem.isCoverPreset(rawBanner)) rawBanner
                            else "${ConnectoNetworkConfig.activeBaseUrl.trimEnd('/')}/${rawBanner.trimStart('/')}"
                        val itemBio = item.optString("bio").takeIf { it.isNotBlank() }
                        val itemLastMsg = item.optString("last_message").takeIf { it.isNotBlank() }
                        val itemLastTs = item.optLong("last_message_timestamp", 0L)
                        val itemUnread = item.optInt("unread_count", 0)
                        val itemLastSeen = item.optString("last_seen").takeIf { it.isNotBlank() && it != "null" }
                            ?: item.optString("lastSeen").takeIf { it.isNotBlank() && it != "null" }
                        list.add(
                            FriendshipDto(
                                id = item.optString("id").ifEmpty { item.optString("friend_id").ifEmpty { uName } },
                                userId = item.optString("user_id").ifEmpty { myUsername },
                                friendId = item.optString("friend_id").ifEmpty { uName },
                                friendUsername = uName,
                                friendDisplayName = dName,
                                friendAvatarUrl = resolvedAvatar,
                                friendBannerUrl = resolvedBanner,
                                status = if (isOnline) "online" else "offline",
                                isOnline = isOnline,
                                lastSeen = itemLastSeen,
                                isStealth = isStealth,
                                bio = itemBio,
                                lastMessage = itemLastMsg,
                                lastMessageTimestamp = itemLastTs,
                                unreadCount = itemUnread,
                                isAdmin = item.optBoolean("is_admin", false)
                            )
                        )
                    }
                }
                cachedFriends = list
                lastFriendsCacheTime = System.currentTimeMillis()
                lastFriendsCacheUser = myUsername
                ConnectoTabSyncStore.cachedFriendsList = list
                ConnectoTabSyncStore.markTabSynced("MESSAGES")
                Result.success(list)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch friends"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unfriendUser(
        targetUsername: String,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val myUsername = (currentUsername ?: "guest").trim().lowercase().removePrefix("@")
            val cleanTarget = targetUsername.trim().lowercase().removePrefix("@")
            val payload = JSONObject().apply {
                put("sender", myUsername)
                put("recipient", cleanTarget)
                put("username", myUsername)
                put("friend_username", cleanTarget)
            }
            val response = executeRequest(
                endpoint = "/api/friends/remove",
                method = "POST",
                body = payload.toString(),
                token = token ?: sessionToken
            )
            val isOk = if (response.isSuccess) {
                true
            } else {
                val fallback = executeRequest(
                    endpoint = "/api/friends/unfriend",
                    method = "POST",
                    body = payload.toString(),
                    token = token ?: sessionToken
                )
                fallback.isSuccess
            }
            if (isOk) {
                cachedCallLogs = cachedCallLogs.filter { log ->
                    val user = log.username.trim().lowercase().removePrefix("@")
                    val caller = log.callerName.trim().lowercase().removePrefix("@")
                    user != cleanTarget && caller != cleanTarget
                }
            }
            Result.success(isOk)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startDM(targetUsername: String, token: String? = null): Result<ChannelDto> = withContext(Dispatchers.IO) {
        try {
            val cleanTarget = targetUsername.trim().lowercase().removePrefix("@")
            val myUser = (currentUsername ?: "guest").trim().lowercase().removePrefix("@")
            val encodedTarget = java.net.URLEncoder.encode(cleanTarget, "UTF-8")
            val encodedMy = java.net.URLEncoder.encode(myUser, "UTF-8")
            val bodyJson = JSONObject().apply {
                put("target_username", cleanTarget)
                put("my_username", myUser)
            }

            // 1. Try FastAPI v1 direct DM start endpoint
            var response = executeRequest(
                endpoint = "/api/v1/chat/dm/start?target_username=$encodedTarget&my_username=$encodedMy",
                method = "POST",
                body = bodyJson.toString(),
                token = token ?: sessionToken
            )

            // 2. Fallback to /api/dm/start or /api/chat/dm/start
            if (!response.isSuccess) {
                val bodyJson = JSONObject().apply {
                    put("target_username", cleanTarget)
                    put("my_username", myUser)
                }
                response = executeRequest(
                    endpoint = "/api/dm/start",
                    method = "POST",
                    body = bodyJson.toString(),
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                val respText = response.getOrThrow()
                val obj = JSONObject(respText)
                val rawId = obj.optString("id")
                val isGrp = rawId.startsWith("grp-") || rawId.startsWith("grp_") || rawId.startsWith("group-")
                val chId = if (rawId.isNotEmpty() && !isGrp) {
                    rawId
                } else if (myUser.isNotEmpty() && myUser != cleanTarget && myUser != "guest") {
                    "dm-${minOf(myUser, cleanTarget)}-${maxOf(myUser, cleanTarget)}"
                } else {
                    cleanTarget
                }
                val rawName = obj.optString("name", cleanTarget)
                val chName = if (rawName.startsWith("grp-") || rawName.startsWith("grp_") || rawName.startsWith("group-")) cleanTarget else rawName
                Result.success(ChannelDto(id = chId, name = chName, type = "dm"))
            } else {
                val canonicalName = if (myUser.isNotEmpty() && myUser != cleanTarget && myUser != "guest") {
                    "dm-${minOf(myUser, cleanTarget)}-${maxOf(myUser, cleanTarget)}"
                } else {
                    cleanTarget
                }
                Result.success(ChannelDto(id = canonicalName, name = cleanTarget, type = "dm"))
            }
        } catch (e: Exception) {
            val cleanTarget = targetUsername.trim().lowercase().removePrefix("@")
            val myUser = (currentUsername ?: "guest").trim().lowercase().removePrefix("@")
            val canonicalName = if (myUser.isNotEmpty() && myUser != cleanTarget && myUser != "guest") {
                "dm-${minOf(myUser, cleanTarget)}-${maxOf(myUser, cleanTarget)}"
            } else {
                cleanTarget
            }
            Result.success(ChannelDto(id = canonicalName, name = cleanTarget, type = "dm"))
        }
    }

    suspend fun getLeaderboard(token: String? = null): Result<LeaderboardResponseDto> = withContext(Dispatchers.IO) {
        try {
            val response = executeRequest(
                endpoint = "/api/leaderboard",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                val arr = obj.optJSONArray("leaderboard") ?: JSONArray()
                val total = obj.optInt("total_shinobi", arr.length())
                val list = mutableListOf<LeaderboardUserDto>()
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    list.add(
                        LeaderboardUserDto(
                            username = item.optString("username"),
                            nickname = item.optString("nickname").ifEmpty { item.optString("username") },
                            avatar = item.optString("avatar").takeIf { it.isNotEmpty() },
                            rank = item.optString("rank", "Member"),
                            xp = item.optInt("xp", 100),
                            streak = item.optInt("streak", 1),
                            badge = item.optString("badge", "🌱 Member")
                        )
                    )
                }
                Result.success(LeaderboardResponseDto(totalShinobi = total, leaderboard = list))
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch leaderboard"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getStats(token: String? = null): Result<PlatformStatsDto> = withContext(Dispatchers.IO) {
        try {
            val response = executeRequest(
                endpoint = "/api/stats",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                Result.success(
                    PlatformStatsDto(
                        activeShinobi = obj.optInt("active_shinobi", 10),
                        clansFormed = obj.optInt("clans_formed", 5),
                        messagesSent = obj.optInt("messages_sent", 42),
                        onlineUsers = obj.optInt("online_users", 1)
                    )
                )
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch stats"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getVoiceRooms(token: String? = null): Result<List<VoiceRoomDto>> = withContext(Dispatchers.IO) {
        try {
            val response = executeRequest(
                endpoint = "/api/voice/rooms",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                val arr = obj.optJSONArray("rooms") ?: JSONArray()
                val list = mutableListOf<VoiceRoomDto>()
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    val pArr = r.optJSONArray("participants") ?: JSONArray()
                    val pList = mutableListOf<VoiceParticipantDto>()
                    for (j in 0 until pArr.length()) {
                        val p = pArr.getJSONObject(j)
                        pList.add(
                            VoiceParticipantDto(
                                username = p.optString("username"),
                                nickname = p.optString("nickname").ifEmpty { p.optString("username") },
                                avatar = p.optString("avatar").takeIf { it.isNotEmpty() },
                                rank = p.optString("rank", "Member"),
                                muted = p.optBoolean("muted", false),
                                speaking = p.optBoolean("speaking", false)
                            )
                        )
                    }
                    val code = r.optString("code").ifEmpty { "VOX-${r.optString("id").takeLast(4).uppercase()}" }
                    list.add(
                        VoiceRoomDto(
                            id = r.optString("id"),
                            name = r.optString("name"),
                            topic = r.optString("topic"),
                            icon = r.optString("icon", "🛡️"),
                            creator = r.optString("creator"),
                            participantCount = r.optInt("participant_count", pList.size),
                            participants = pList,
                            code = code
                        )
                    )
                }
                cachedVoiceRooms = list
                Result.success(list)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch voice rooms"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createVoiceRoom(
        name: String,
        topic: String,
        icon: String = "⚔️",
        maxParticipants: Int = 8,
        token: String? = null
    ): Result<VoiceRoomDto> = withContext(Dispatchers.IO) {
        try {
            val myUsername = currentUsername ?: "Gamer"
            val payload = JSONObject().apply {
                put("name", name)
                put("topic", topic)
                put("icon", icon)
                put("creator", myUsername)
                put("max_participants", maxParticipants)
            }
            val response = executeRequest(
                endpoint = "/api/voice/rooms/create",
                method = "POST",
                body = payload.toString(),
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                val r = obj.optJSONObject("room") ?: obj
                val pArr = r.optJSONArray("participants") ?: JSONArray()
                val pList = mutableListOf<VoiceParticipantDto>()
                for (j in 0 until pArr.length()) {
                    val p = pArr.getJSONObject(j)
                    pList.add(
                        VoiceParticipantDto(
                            username = p.optString("username"),
                            nickname = p.optString("nickname").ifEmpty { p.optString("username") },
                            avatar = p.optString("avatar").takeIf { it.isNotEmpty() },
                            rank = p.optString("rank", "Host"),
                            muted = p.optBoolean("muted", false),
                            speaking = p.optBoolean("speaking", true)
                        )
                    )
                }
                val code = r.optString("code").ifEmpty { obj.optString("code", "VOX-8492") }
                val created = VoiceRoomDto(
                    id = r.optString("id"),
                    name = r.optString("name", name),
                    topic = r.optString("topic", topic),
                    icon = r.optString("icon", icon),
                    creator = r.optString("creator", myUsername),
                    participantCount = r.optInt("participant_count", 1),
                    participants = pList,
                    code = code
                )
                Result.success(created)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to create voice room"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getVoiceRoomByCode(code: String, token: String? = null): Result<VoiceRoomDto> = withContext(Dispatchers.IO) {
        try {
            val cleanCode = code.trim().uppercase()
            val response = executeRequest(
                endpoint = "/api/voice/rooms/code/$cleanCode",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                if (obj.optString("status") == "error") {
                    return@withContext Result.failure(Exception(obj.optString("message", "Voice room not found")))
                }
                val r = obj.optJSONObject("room") ?: obj
                val pArr = r.optJSONArray("participants") ?: JSONArray()
                val pList = mutableListOf<VoiceParticipantDto>()
                for (j in 0 until pArr.length()) {
                    val p = pArr.getJSONObject(j)
                    pList.add(
                        VoiceParticipantDto(
                            username = p.optString("username"),
                            nickname = p.optString("nickname").ifEmpty { p.optString("username") },
                            avatar = p.optString("avatar").takeIf { it.isNotEmpty() },
                            rank = p.optString("rank", "Member"),
                            muted = p.optBoolean("muted", false),
                            speaking = p.optBoolean("speaking", false)
                        )
                    )
                }
                val room = VoiceRoomDto(
                    id = r.optString("id"),
                    name = r.optString("name"),
                    topic = r.optString("topic"),
                    icon = r.optString("icon", "🛡️"),
                    creator = r.optString("creator"),
                    participantCount = r.optInt("participant_count", pList.size),
                    participants = pList,
                    code = r.optString("code", cleanCode)
                )
                Result.success(room)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to find voice room with code $code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendVoiceRoomInvite(
        roomCode: String,
        roomName: String,
        recipientUsername: String,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val myUsername = currentUsername ?: "Host"
            val payload = JSONObject().apply {
                put("room_code", roomCode)
                put("room_name", roomName)
                put("sender_username", myUsername)
                put("recipient_username", recipientUsername)
            }
            val response = executeRequest(
                endpoint = "/api/voice/rooms/invite",
                method = "POST",
                body = payload.toString(),
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                Result.success(true)
            } else {
                // Fallback: direct DM
                val dmRes = startDM(recipientUsername, token)
                if (dmRes.isSuccess) {
                    val dmId = dmRes.getOrThrow().id
                    val inviteMsg = "🎙️ [VOICE ROOM INVITE]\nJoin my voice room '$roomName'!\n🔑 Room Code: $roomCode\nOpen Voice Lobby & enter the code to join now!"
                    val msgRes = sendMessage(token, dmId, inviteMsg)
                    if (msgRes.isSuccess) {
                        return@withContext Result.success(true)
                    }
                }
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to send invite"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCallLogs(username: String? = null, token: String? = null, forceRefresh: Boolean = false): Result<List<CallLogDto>> = withContext(Dispatchers.IO) {
        if (!forceRefresh && cachedCallLogs.isNotEmpty() && !ConnectoTabSyncStore.isTabStale("CALLS")) {
            return@withContext Result.success(cachedCallLogs)
        }
        try {
            val user = username ?: currentUsername
            val query = if (!user.isNullOrBlank()) "?username=${java.net.URLEncoder.encode(user, "UTF-8")}" else ""
            val response = executeRequest(
                endpoint = "/api/voice/calls/logs$query",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                val raw = response.getOrThrow().trim()
                val arr = if (raw.startsWith("[")) {
                    JSONArray(raw)
                } else {
                    val obj = JSONObject(raw)
                    obj.optJSONArray("logs") ?: obj.optJSONArray("call_logs") ?: obj.optJSONArray("data") ?: JSONArray()
                }
                val list = mutableListOf<CallLogDto>()
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val dispName = item.optString("display_name", "")
                    val callerName = if (dispName.isNotBlank()) dispName else item.optString("caller_name")
                    val av = item.optString("caller_avatar").ifEmpty {
                        item.optString("avatar").ifEmpty {
                            item.optString("avatar_url")
                        }
                    }.takeIf { it.isNotBlank() }
                    list.add(
                        CallLogDto(
                            id = item.optString("id"),
                            username = item.optString("username"),
                            callerName = callerName,
                            callType = item.optString("call_type", "Voice Call"),
                            roomName = item.optString("room_name"),
                            roomCode = item.optString("room_code"),
                            durationSeconds = item.optInt("duration_seconds", 0),
                            isMissed = item.optBoolean("is_missed", false),
                            isOutgoing = item.optBoolean("is_outgoing", true),
                            createdAt = item.optString("created_at", "Recent"),
                            callerAvatar = av
                        )
                    )
                }
                cachedCallLogs = list
                ConnectoTabSyncStore.cachedCallLogsList = list
                ConnectoTabSyncStore.markTabSynced("CALLS")
                saveCallLogsCache(applicationContext, list)
                Result.success(list)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch call logs"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordCallLog(
        callerName: String,
        callType: String = "Voice Call",
        roomName: String = "",
        roomCode: String = "",
        durationSeconds: Int = 0,
        isMissed: Boolean = false,
        isOutgoing: Boolean = true,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val myUsername = currentUsername ?: "Gamer"
            val nowIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())
            val nowMs = System.currentTimeMillis()
            val cleanCaller = callerName
                .removePrefix("1:1 Voice Call with ")
                .removePrefix("Voice Call with ")
                .removePrefix("Call with ")
                .removePrefix("@")
                .trim()
            val payload = JSONObject().apply {
                put("username", myUsername)
                put("caller_name", cleanCaller)
                put("call_type", callType)
                put("room_name", roomName.ifBlank { cleanCaller })
                put("room_code", roomCode)
                put("duration_seconds", durationSeconds)
                put("is_missed", isMissed)
                put("is_outgoing", isOutgoing)
                put("created_at", nowIso)
                put("client_timestamp", nowMs)
            }
            val response = executeRequest(
                endpoint = "/api/voice/calls/log",
                method = "POST",
                body = payload.toString(),
                token = token ?: sessionToken
            )
            ConnectoTabSyncStore.markTabStale("CALLS")
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCallLog(logId: String, token: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = executeRequest(
                endpoint = "/api/voice/calls/logs/$logId",
                method = "DELETE",
                body = null,
                token = token ?: sessionToken
            )
            cachedCallLogs = cachedCallLogs.filter { it.id != logId }
            saveCallLogsCache(applicationContext, cachedCallLogs)
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            cachedCallLogs = cachedCallLogs.filter { it.id != logId }
            saveCallLogsCache(applicationContext, cachedCallLogs)
            Result.failure(e)
        }
    }

    suspend fun clearCallLogs(username: String? = null, token: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val user = username ?: currentUsername
            val query = if (!user.isNullOrBlank()) "?username=${java.net.URLEncoder.encode(user, "UTF-8")}" else ""
            val response = executeRequest(
                endpoint = "/api/voice/calls/logs$query",
                method = "DELETE",
                body = null,
                token = token ?: sessionToken
            )
            cachedCallLogs = emptyList()
            saveCallLogsCache(applicationContext, emptyList())
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            cachedCallLogs = emptyList()
            saveCallLogsCache(applicationContext, emptyList())
            Result.failure(e)
        }
    }

    suspend fun joinVoiceRoom(
        roomId: String,
        username: String = currentUsername ?: "Gamer",
        nickname: String? = null,
        avatar: String? = null,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("username", username)
                put("nickname", nickname ?: username)
                if (avatar != null) put("avatar", avatar)
            }
            val response = executeRequest(
                endpoint = "/api/voice/rooms/$roomId/join",
                method = "POST",
                body = payload.toString(),
                token = token ?: sessionToken
            )
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun leaveVoiceRoom(
        roomId: String,
        username: String = currentUsername ?: "Gamer",
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("username", username)
            }
            val response = executeRequest(
                endpoint = "/api/voice/rooms/$roomId/leave",
                method = "POST",
                body = payload.toString(),
                token = token ?: sessionToken
            )
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun inviteToVoiceCall(
        targetUser: String,
        roomId: String,
        callerAvatar: String? = null,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("caller_id", currentUserId ?: "")
                put("caller_username", currentUsername ?: "")
                put("caller_name", currentUserDisplayName ?: currentUsername ?: "")
                put("caller_avatar", callerAvatar ?: currentUserAvatar ?: "")
                put("target_user", targetUser)
                put("room_id", roomId)
            }
            val response = executeRequest(
                endpoint = "/api/voice/call/invite",
                method = "POST",
                body = payload.toString(),
                token = token ?: sessionToken
            )
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun respondToVoiceCall(
        roomId: String,
        action: String,
        targetUser: String? = null,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("room_id", roomId)
                put("call_id", roomId)
                put("user_id", currentUserId ?: currentUsername ?: "")
                put("username", currentUsername ?: "")
                put("action", action)
                if (!targetUser.isNullOrBlank()) {
                    put("target_user", targetUser)
                    put("target", targetUser)
                }
            }
            val response = executeRequest(
                endpoint = "/api/voice/call/respond",
                method = "POST",
                body = payload.toString(),
                token = token ?: sessionToken
            )
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun endVoiceCall(
        roomId: String,
        targetUser: String? = null,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("room_id", roomId)
                put("call_id", roomId)
                put("user_id", currentUserId ?: currentUsername ?: "")
                put("username", currentUsername ?: "")
                if (!targetUser.isNullOrBlank()) {
                    put("target_user", targetUser)
                    put("target", targetUser)
                }
            }
            val response = executeRequest(
                endpoint = "/api/voice/call/end",
                method = "POST",
                body = payload.toString(),
                token = token ?: sessionToken
            )
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkPendingVoiceCall(
        username: String? = currentUsername,
        token: String? = null
    ): Result<JSONObject?> = withContext(Dispatchers.IO) {
        try {
            val u = username ?: currentUsername ?: return@withContext Result.success(null)
            if (u.isBlank()) return@withContext Result.success(null)
            val encoded = java.net.URLEncoder.encode(u, "UTF-8")
            val response = executeRequest(
                endpoint = "/api/voice/call/pending?username=$encoded",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                val callObj = obj.optJSONObject("call")
                val hasPending = obj.optBoolean("has_pending", false) ||
                        obj.optString("room_id").isNotBlank() ||
                        obj.optString("call_id").isNotBlank() ||
                        (callObj != null && (callObj.optString("room_id").isNotBlank() || callObj.optString("call_id").isNotBlank()))
                if (hasPending) {
                    val merged = JSONObject(obj.toString())
                    if (callObj != null) {
                        val keys = callObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            if (!merged.has(k) || merged.optString(k).isBlank()) {
                                merged.put(k, callObj.get(k))
                            }
                        }
                    }
                    merged.put("has_pending", true)
                    Result.success(merged)
                } else {
                    Result.success(null)
                }
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads an avatar image file to the backend via multipart/form-data.
     * Uses production endpoint POST /api/upload and automatically binds the avatar
     * to the user account via POST /api/account/settings.
     * Returns the full avatar URL on success.
     */
    suspend fun uploadAvatar(
        context: android.content.Context,
        imageUri: android.net.Uri,
        token: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val imageBytes = if (imageUri.scheme == "file") {
                val f = java.io.File(imageUri.path ?: "")
                if (f.exists()) f.readBytes() else null
            } else {
                context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
            } ?: return@withContext Result.failure(Exception("Cannot read image from device"))

            val mimeType = if (imageUri.scheme == "file") {
                "image/webp"
            } else {
                context.contentResolver.getType(imageUri) ?: "image/jpeg"
            }
            uploadAvatarBytes(context, imageBytes, mimeType, token)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadAvatarBytes(
        context: android.content.Context,
        imageBytes: ByteArray,
        mimeType: String = "image/webp",
        token: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val activeToken = token ?: sessionToken
            val boundary = "ConnectoAvatarBoundary_${System.currentTimeMillis()}"
            val extension = when {
                mimeType.contains("png") -> "png"
                mimeType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val fileName = "avatar.$extension"
            val u = currentUsername

            val candidateBases = ConnectoNetworkConfig.getCandidateBases()
            var lastException: Exception? = null

            for (base in candidateBases) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    // Production upload endpoint is /api/upload
                    val uploadUrl = "$base/api/upload"
                    val url = java.net.URL(uploadUrl)
                    conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 20000
                        doOutput = true
                        setRequestProperty("User-Agent", USER_AGENT)
                        setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                        if (!activeToken.isNullOrEmpty()) {
                            setRequestProperty("Authorization", "Bearer $activeToken")
                        }
                        if (!sessionCookie.isNullOrEmpty()) {
                            setRequestProperty("Cookie", sessionCookie)
                        }
                        if (!u.isNullOrEmpty()) {
                            setRequestProperty("X-User-Username", u)
                            setRequestProperty("X-Username", u)
                        }
                    }

                    conn.outputStream.use { output ->
                        val writer = java.io.PrintWriter(java.io.OutputStreamWriter(output, "UTF-8"), true)
                        writer.append("--$boundary\r\n")
                        writer.append("Content-Disposition: form-data; name=\"purpose\"\r\n")
                        writer.append("\r\n")
                        writer.append("avatar\r\n")
                        if (!u.isNullOrEmpty()) {
                            writer.append("--$boundary\r\n")
                            writer.append("Content-Disposition: form-data; name=\"username\"\r\n")
                            writer.append("\r\n")
                            writer.append(u)
                            writer.append("\r\n")
                        }
                        writer.append("--$boundary\r\n")
                        writer.append("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n")
                        writer.append("Content-Type: $mimeType\r\n")
                        writer.append("\r\n")
                        writer.flush()
                        output.write(imageBytes)
                        output.flush()
                        writer.append("\r\n--$boundary--\r\n")
                        writer.flush()
                    }

                    val responseCode = conn.responseCode
                    val isSuccess = responseCode in 200..299

                    // Extract cookies
                    val cookieHeaders = conn.headerFields["Set-Cookie"]
                    if (!cookieHeaders.isNullOrEmpty()) {
                        sessionCookie = cookieHeaders.first().substringBefore(";")
                    }

                    val stream = if (isSuccess) conn.inputStream else conn.errorStream
                    val responseText = stream?.bufferedReader(Charsets.UTF_8)?.readText() ?: ""

                    if (isSuccess) {
                        ConnectoNetworkConfig.activeBaseUrl = base
                        val json = JSONObject(responseText)
                        val returnedPath = json.optString("url").ifEmpty {
                            json.optString("avatar_url").ifEmpty {
                                json.optJSONObject("user")?.optString("avatar_url") ?: ""
                            }
                        }
                        val fullAvatarUrl = if (returnedPath.startsWith("http://") || returnedPath.startsWith("https://") || returnedPath.startsWith("data:")) {
                            returnedPath
                        } else {
                            "$base$returnedPath"
                        }

                        // Persist to user's account settings on the server
                        if (!u.isNullOrBlank()) {
                            try {
                                updateProfile(
                                    username = u,
                                    avatarUrl = fullAvatarUrl,
                                    token = activeToken
                                )
                            } catch (e: Exception) {
                                android.util.Log.e("ConnectoSync", "Error persisting avatar to settings", e)
                            }
                        }

                        // Update local reactive avatar state and prefs
                        updateAvatarState(fullAvatarUrl)
                        try {
                            getSessionPrefs(context)
                                .edit()
                                .putString("avatar_url", fullAvatarUrl)
                                .apply()
                            if (!u.isNullOrBlank()) {
                                context.getSharedPreferences("connecto_user_profile_prefs", android.content.Context.MODE_PRIVATE)
                                    .edit()
                                    .putString("photo_uri_$u", fullAvatarUrl)
                                    .apply()
                            }
                        } catch (e: Exception) {
                            // ignore
                        }

                        return@withContext Result.success(fullAvatarUrl)
                    } else {
                        lastException = Exception("Avatar upload failed ($responseCode): $responseText")
                    }
                } catch (e: Exception) {
                    lastException = e
                } finally {
                    conn?.disconnect()
                }
            }
            Result.failure(lastException ?: Exception("Avatar upload failed — no reachable server"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadGroupAvatar(
        context: android.content.Context,
        imageUri: android.net.Uri,
        token: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val activeToken = token ?: sessionToken
            val boundary = "ConnectoGroupAvatarBoundary_${System.currentTimeMillis()}"

            val inputStream = context.contentResolver.openInputStream(imageUri)
                ?: return@withContext Result.failure(Exception("Cannot read image from device"))
            val imageBytes = inputStream.use { it.readBytes() }

            val mimeType = context.contentResolver.getType(imageUri) ?: "image/jpeg"
            val extension = when {
                mimeType.contains("png") -> "png"
                mimeType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val fileName = "group_avatar.$extension"

            val candidateBases = ConnectoNetworkConfig.getCandidateBases()
            var lastException: Exception? = null

            for (base in candidateBases) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    val uploadUrl = "$base/api/upload"
                    val url = java.net.URL(uploadUrl)
                    conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 20000
                        doOutput = true
                        setRequestProperty("User-Agent", USER_AGENT)
                        setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                        if (!activeToken.isNullOrEmpty()) {
                            setRequestProperty("Authorization", "Bearer $activeToken")
                        }
                        if (!sessionCookie.isNullOrEmpty()) {
                            setRequestProperty("Cookie", sessionCookie)
                        }
                    }

                    conn.outputStream.use { output ->
                        val writer = java.io.PrintWriter(java.io.OutputStreamWriter(output, "UTF-8"), true)
                        writer.append("--$boundary\r\n")
                        writer.append("Content-Disposition: form-data; name=\"purpose\"\r\n")
                        writer.append("\r\n")
                        writer.append("group_avatar\r\n")
                        writer.append("--$boundary\r\n")
                        writer.append("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n")
                        writer.append("Content-Type: $mimeType\r\n")
                        writer.append("\r\n")
                        writer.flush()
                        output.write(imageBytes)
                        output.flush()
                        writer.append("\r\n--$boundary--\r\n")
                        writer.flush()
                    }

                    val responseCode = conn.responseCode
                    val isSuccess = responseCode in 200..299

                    val cookieHeaders = conn.headerFields["Set-Cookie"]
                    if (!cookieHeaders.isNullOrEmpty()) {
                        sessionCookie = cookieHeaders.first().substringBefore(";")
                    }

                    val stream = if (isSuccess) conn.inputStream else conn.errorStream
                    val responseText = stream?.bufferedReader(Charsets.UTF_8)?.readText() ?: ""

                    if (isSuccess) {
                        ConnectoNetworkConfig.activeBaseUrl = base
                        val json = JSONObject(responseText)
                        val returnedPath = json.optString("url").ifEmpty {
                            json.optString("avatar_url").ifEmpty {
                                json.optJSONObject("user")?.optString("avatar_url") ?: ""
                            }
                        }
                        val fullAvatarUrl = if (returnedPath.startsWith("http://") || returnedPath.startsWith("https://") || returnedPath.startsWith("data:")) {
                            returnedPath
                        } else {
                            "$base$returnedPath"
                        }
                        return@withContext Result.success(fullAvatarUrl)
                    } else {
                        lastException = Exception("Group avatar upload failed ($responseCode): $responseText")
                    }
                } catch (e: Exception) {
                    lastException = e
                } finally {
                    conn?.disconnect()
                }
            }
            Result.failure(lastException ?: Exception("Group avatar upload failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads a direct-chat image for admin-to-admin messaging.
     * Scales down to max 1080px and compresses as JPEG (82%) before posting to /api/upload with purpose=chat_image.
     */
    suspend fun uploadChatImage(
        context: android.content.Context,
        imageUri: android.net.Uri,
        token: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val activeToken = token ?: sessionToken
            val boundary = "ConnectoChatImageBoundary_${System.currentTimeMillis()}"

            val originalBitmap = try {
                if (imageUri.scheme == "file") {
                    val file = java.io.File(imageUri.path ?: "")
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val source = android.graphics.ImageDecoder.createSource(file)
                        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    } else {
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                    }
                } else {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, imageUri)
                        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    } else {
                        context.contentResolver.openInputStream(imageUri)?.use {
                            android.graphics.BitmapFactory.decodeStream(it)
                        }
                    }
                }
            } catch (_: Throwable) { null }

            val imageBytes: ByteArray = if (originalBitmap != null) {
                val maxDim = 1080
                val w = originalBitmap.width
                val h = originalBitmap.height
                val scaled = if (w > maxDim || h > maxDim) {
                    val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
                    android.graphics.Bitmap.createScaledBitmap(
                        originalBitmap,
                        (w * ratio).toInt().coerceAtLeast(1),
                        (h * ratio).toInt().coerceAtLeast(1),
                        true
                    )
                } else originalBitmap
                val baos = java.io.ByteArrayOutputStream()
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, baos)
                if (scaled !== originalBitmap) scaled.recycle()
                originalBitmap.recycle()
                baos.toByteArray()
            } else {
                val inputStream = context.contentResolver.openInputStream(imageUri)
                    ?: return@withContext Result.failure(Exception("Cannot read image from device"))
                inputStream.use { it.readBytes() }
            }

            val candidateBases = ConnectoNetworkConfig.getCandidateBases()
            var lastException: Exception? = null

            for (base in candidateBases) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    val uploadUrl = "$base/api/upload"
                    val url = java.net.URL(uploadUrl)
                    conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 25000
                        doOutput = true
                        setRequestProperty("User-Agent", USER_AGENT)
                        setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                        if (!activeToken.isNullOrEmpty()) {
                            setRequestProperty("Authorization", "Bearer $activeToken")
                        }
                        if (!sessionCookie.isNullOrEmpty()) {
                            setRequestProperty("Cookie", sessionCookie)
                        }
                    }

                    conn.outputStream.use { output ->
                        val writer = java.io.PrintWriter(java.io.OutputStreamWriter(output, "UTF-8"), true)
                        writer.append("--$boundary\r\n")
                        writer.append("Content-Disposition: form-data; name=\"purpose\"\r\n")
                        writer.append("\r\n")
                        writer.append("chat_image\r\n")
                        writer.append("--$boundary\r\n")
                        writer.append("Content-Disposition: form-data; name=\"file\"; filename=\"chat_image.jpg\"\r\n")
                        writer.append("Content-Type: image/jpeg\r\n")
                        writer.append("\r\n")
                        writer.flush()
                        output.write(imageBytes)
                        output.flush()
                        writer.append("\r\n--$boundary--\r\n")
                        writer.flush()
                    }

                    val responseCode = conn.responseCode
                    val isSuccess = responseCode in 200..299
                    val stream = if (isSuccess) conn.inputStream else conn.errorStream
                    val responseText = stream?.bufferedReader(Charsets.UTF_8)?.readText() ?: ""

                    if (isSuccess) {
                        ConnectoNetworkConfig.activeBaseUrl = base
                        val json = JSONObject(responseText)
                        val returnedPath = json.optString("url").ifEmpty {
                            json.optString("file_url").ifEmpty { json.optString("secure_url") }
                        }
                        val fullUrl = if (returnedPath.startsWith("http://") || returnedPath.startsWith("https://") || returnedPath.startsWith("data:")) {
                            returnedPath
                        } else {
                            "$base$returnedPath"
                        }
                        return@withContext Result.success(fullUrl)
                    } else {
                        lastException = Exception("Chat image upload failed ($responseCode): $responseText")
                    }
                } catch (e: Exception) {
                    lastException = e
                } finally {
                    conn?.disconnect()
                }
            }
            Result.failure(lastException ?: Exception("Chat image upload failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads a cover banner image file to the backend via multipart/form-data.
     * Compresses/resizes to max 1200x400 on the device first,
     * uses endpoint POST /api/upload/banner (with fallback to /api/upload),
     * and automatically binds the banner to the user account via updateProfile.
     * Returns the full banner URL on success.
     */
    suspend fun uploadBanner(
        context: android.content.Context,
        imageUri: android.net.Uri,
        token: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val originalBitmap = try {
                if (imageUri.scheme == "file") {
                    val file = java.io.File(imageUri.path ?: "")
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val source = android.graphics.ImageDecoder.createSource(file)
                        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                            decoder.isMutableRequired = true
                        }
                    } else {
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                    }
                } else {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, imageUri)
                        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                            decoder.isMutableRequired = true
                        }
                    } else {
                        context.contentResolver.openInputStream(imageUri)?.use {
                            android.graphics.BitmapFactory.decodeStream(it)
                        }
                    }
                }
            } catch (e: Exception) {
                null
            }

            if (originalBitmap != null) {
                // Target aspect ratio is 3:1 (1200 x 400)
                val targetW = 1200
                val targetH = 400
                val srcW = originalBitmap.width
                val srcH = originalBitmap.height
                val targetRatio = targetW.toFloat() / targetH.toFloat()
                val srcRatio = srcW.toFloat() / srcH.toFloat()

                val croppedBitmap = if (srcRatio > targetRatio) {
                    val newW = (srcH * targetRatio).toInt().coerceAtMost(srcW)
                    val left = (srcW - newW) / 2
                    android.graphics.Bitmap.createBitmap(originalBitmap, left, 0, newW, srcH)
                } else {
                    val newH = (srcW / targetRatio).toInt().coerceAtMost(srcH)
                    val top = (srcH - newH) / 2
                    android.graphics.Bitmap.createBitmap(originalBitmap, 0, top, srcW, newH)
                }

                val finalBitmap = if (croppedBitmap.width > targetW || croppedBitmap.height > targetH) {
                    android.graphics.Bitmap.createScaledBitmap(croppedBitmap, targetW, targetH, true)
                } else {
                    croppedBitmap
                }

                val byteStream = java.io.ByteArrayOutputStream()
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    finalBitmap.compress(android.graphics.Bitmap.CompressFormat.WEBP_LOSSY, 85, byteStream)
                } else {
                    @Suppress("DEPRECATION")
                    finalBitmap.compress(android.graphics.Bitmap.CompressFormat.WEBP, 85, byteStream)
                }
                uploadBannerBytes(context, byteStream.toByteArray(), token)
            } else {
                // If decoding as bitmap failed, attempt raw stream byte read
                val rawBytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                    ?: return@withContext Result.failure(Exception("Failed to read image file"))
                uploadBannerBytes(context, rawBytes, token)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads raw banner image bytes directly via multipart/form-data.
     */
    suspend fun uploadBannerBytes(
        context: android.content.Context,
        imageBytes: ByteArray,
        token: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val activeToken = token ?: sessionToken
            val boundary = "ConnectoBannerBoundary_${System.currentTimeMillis()}"
            val fileName = "banner.webp"
            val mimeType = "image/webp"
            val u = currentUsername

            val candidateBases = ConnectoNetworkConfig.getCandidateBases()
            var lastException: Exception? = null

            for (base in candidateBases) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    val uploadUrl = "$base/api/upload/banner"
                    val url = java.net.URL(uploadUrl)
                    conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 20000
                        doOutput = true
                        setRequestProperty("User-Agent", USER_AGENT)
                        setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                        if (!activeToken.isNullOrEmpty()) {
                            setRequestProperty("Authorization", "Bearer $activeToken")
                        }
                        if (!sessionCookie.isNullOrEmpty()) {
                            setRequestProperty("Cookie", sessionCookie)
                        }
                        if (!u.isNullOrEmpty()) {
                            setRequestProperty("X-User-Username", u)
                            setRequestProperty("X-Username", u)
                        }
                    }

                    // Write multipart body
                    conn.outputStream.use { output ->
                        val writer = java.io.PrintWriter(java.io.OutputStreamWriter(output, "UTF-8"), true)
                        if (!u.isNullOrEmpty()) {
                            writer.append("--$boundary\r\n")
                            writer.append("Content-Disposition: form-data; name=\"username\"\r\n")
                            writer.append("\r\n")
                            writer.append(u)
                            writer.append("\r\n")
                        }
                        writer.append("--$boundary\r\n")
                        writer.append("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n")
                        writer.append("Content-Type: $mimeType\r\n")
                        writer.append("\r\n")
                        writer.flush()
                        output.write(imageBytes)
                        output.flush()
                        writer.append("\r\n--$boundary--\r\n")
                        writer.flush()
                    }

                    val responseCode = conn.responseCode
                    val isSuccess = responseCode in 200..299

                    val cookieHeaders = conn.headerFields["Set-Cookie"]
                    if (!cookieHeaders.isNullOrEmpty()) {
                        sessionCookie = cookieHeaders.first().substringBefore(";")
                    }

                    val stream = if (isSuccess) conn.inputStream else conn.errorStream
                    val responseText = stream?.bufferedReader(Charsets.UTF_8)?.readText() ?: ""

                    if (isSuccess) {
                        ConnectoNetworkConfig.activeBaseUrl = base
                        val json = JSONObject(responseText)
                        val returnedPath = json.optString("url").ifEmpty {
                            json.optString("banner_url").ifEmpty {
                                json.optJSONObject("user")?.optString("banner_url") ?: ""
                            }
                        }
                        val fullBannerUrl = if (returnedPath.startsWith("http://") || returnedPath.startsWith("https://") || returnedPath.startsWith("data:")) {
                            returnedPath
                        } else {
                            "$base$returnedPath"
                        }

                        // Persist to user's account settings on the server
                        if (!u.isNullOrBlank()) {
                            try {
                                updateProfile(
                                    username = u,
                                    bannerUrl = fullBannerUrl,
                                    token = activeToken
                                )
                            } catch (e: Exception) {
                                android.util.Log.e("ConnectoSync", "Error persisting banner to settings", e)
                            }
                        }

                        try {
                            if (!u.isNullOrBlank()) {
                                context.getSharedPreferences("connecto_user_profile_prefs", android.content.Context.MODE_PRIVATE)
                                    .edit()
                                    .putString("banner_uri_$u", fullBannerUrl)
                                    .apply()
                            }
                        } catch (e: Exception) {
                            // ignore
                        }

                        return@withContext Result.success(fullBannerUrl)
                    } else {
                        lastException = Exception("Banner upload failed ($responseCode): $responseText")
                    }
                } catch (e: Exception) {
                    lastException = e
                } finally {
                    conn?.disconnect()
                }
            }
            Result.failure(lastException ?: Exception("Banner upload failed — no reachable server"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads an already cropped/adjusted avatar bitmap directly in memory.
     */
    suspend fun uploadAvatarBitmap(
        context: android.content.Context,
        bitmap: android.graphics.Bitmap,
        token: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val byteStream = java.io.ByteArrayOutputStream()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.WEBP_LOSSY, 90, byteStream)
            } else {
                @Suppress("DEPRECATION")
                bitmap.compress(android.graphics.Bitmap.CompressFormat.WEBP, 90, byteStream)
            }
            uploadAvatarBytes(context, byteStream.toByteArray(), "image/webp", token)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads an already cropped/adjusted cover banner bitmap directly in memory.
     */
    suspend fun uploadBannerBitmap(
        context: android.content.Context,
        bitmap: android.graphics.Bitmap,
        token: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val byteStream = java.io.ByteArrayOutputStream()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.WEBP_LOSSY, 88, byteStream)
            } else {
                @Suppress("DEPRECATION")
                bitmap.compress(android.graphics.Bitmap.CompressFormat.WEBP, 88, byteStream)
            }
            uploadBannerBytes(context, byteStream.toByteArray(), token)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadWallpaperBytes(
        context: android.content.Context,
        imageBytes: ByteArray,
        mimeType: String = "image/webp",
        token: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val activeToken = token ?: sessionToken
            val boundary = "ConnectoWallpaperBoundary_${System.currentTimeMillis()}"
            val extension = when {
                mimeType.contains("png") -> "png"
                mimeType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val fileName = "wallpaper.$extension"
            val u = currentUsername

            val candidateBases = ConnectoNetworkConfig.getCandidateBases()
            var lastException: Exception? = null

            for (base in candidateBases) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    val uploadUrl = "$base/api/wallpapers/upload"
                    val url = java.net.URL(uploadUrl)
                    conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        if (this is javax.net.ssl.HttpsURLConnection) {
                            ConnectoNetworkHelper.patchedSslSocketFactory?.let { factory ->
                                sslSocketFactory = factory
                            }
                        }
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 20000
                        doOutput = true
                        setRequestProperty("User-Agent", USER_AGENT)
                        setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                        if (!activeToken.isNullOrEmpty()) {
                            setRequestProperty("Authorization", "Bearer $activeToken")
                        }
                        if (!sessionCookie.isNullOrEmpty()) {
                            setRequestProperty("Cookie", sessionCookie)
                        }
                        if (!u.isNullOrEmpty()) {
                            setRequestProperty("X-User-Username", u)
                            setRequestProperty("X-Username", u)
                        }
                    }

                    conn.outputStream.use { output ->
                        val writer = java.io.PrintWriter(java.io.OutputStreamWriter(output, "UTF-8"), true)
                        writer.append("--$boundary\r\n")
                        writer.append("Content-Disposition: form-data; name=\"purpose\"\r\n\r\n")
                        writer.append("wallpaper\r\n")
                        if (!u.isNullOrEmpty()) {
                            writer.append("--$boundary\r\n")
                            writer.append("Content-Disposition: form-data; name=\"username\"\r\n\r\n")
                            writer.append(u).append("\r\n")
                        }
                        writer.append("--$boundary\r\n")
                        writer.append("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n")
                        writer.append("Content-Type: $mimeType\r\n\r\n")
                        writer.flush()
                        output.write(imageBytes)
                        output.flush()
                        writer.append("\r\n--$boundary--\r\n")
                        writer.flush()
                    }

                    val responseCode = conn.responseCode
                    val isSuccess = responseCode in 200..299

                    val stream = if (isSuccess) conn.inputStream else conn.errorStream
                    val responseText = stream?.bufferedReader(Charsets.UTF_8)?.readText() ?: ""

                    if (isSuccess) {
                        ConnectoNetworkConfig.activeBaseUrl = base
                        val json = JSONObject(responseText)
                        val returnedUrl = json.optString("image_url").ifEmpty {
                            json.optString("url")
                        }
                        val fullUrl = if (returnedUrl.startsWith("http://") || returnedUrl.startsWith("https://")) {
                            returnedUrl
                        } else {
                            "$base$returnedUrl"
                        }
                        return@withContext Result.success(fullUrl)
                    } else {
                        lastException = Exception("Wallpaper upload failed ($responseCode): $responseText")
                    }
                } catch (e: Exception) {
                    lastException = e
                } finally {
                    conn?.disconnect()
                }
            }
            Result.failure(lastException ?: Exception("Wallpaper upload failed — no reachable server"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchWallpapers(token: String? = null): Result<List<CloudWallpaperDto>> = withContext(Dispatchers.IO) {
        val details = fetchWallpapersDetails(null, token)
        details.map { it.privateWallpapers }
    }

    suspend fun fetchWallpapersDetails(conversationId: String? = null, token: String? = null): Result<WallpapersFetchResult> = withContext(Dispatchers.IO) {
        val path = if (!conversationId.isNullOrBlank()) {
            "/api/wallpapers?conversation_id=${java.net.URLEncoder.encode(conversationId, "UTF-8")}"
        } else {
            "/api/wallpapers"
        }
        val result = executeRequest(path, "GET", null, token)
        result.mapCatching { responseText ->
            val json = JSONObject(responseText)
            val privateList = mutableListOf<CloudWallpaperDto>()
            val arr = json.optJSONArray("wallpapers") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                privateList.add(
                    CloudWallpaperDto(
                        id = item.optString("id"),
                        userId = item.optString("user_id"),
                        conversationId = if (item.isNull("conversation_id")) null else item.optString("conversation_id").ifEmpty { null },
                        wallpaperType = item.optString("wallpaper_type", "preset"),
                        presetId = if (item.isNull("preset_id")) null else item.optString("preset_id").ifEmpty { null },
                        imageUrl = if (item.isNull("image_url")) null else item.optString("image_url").ifEmpty { null },
                        dim = item.optDouble("dim", 0.50).toFloat(),
                        blur = item.optDouble("blur", 0.0).toFloat(),
                        zoom = item.optDouble("zoom", 1.0).toFloat(),
                        offsetX = item.optDouble("offset_x", 0.0).toFloat(),
                        offsetY = item.optDouble("offset_y", 0.0).toFloat(),
                        fitMode = item.optString("fit_mode", "crop"),
                        updatedAt = item.optString("updated_at"),
                        isShared = false
                    )
                )
            }

            val sharedList = mutableListOf<CloudWallpaperDto>()
            val sharedArr = json.optJSONArray("shared_wallpapers") ?: JSONArray()
            for (i in 0 until sharedArr.length()) {
                val item = sharedArr.getJSONObject(i)
                sharedList.add(
                    CloudWallpaperDto(
                        id = "shared_" + item.optString("conversation_id"),
                        conversationId = item.optString("conversation_id").ifEmpty { null },
                        wallpaperType = item.optString("wallpaper_type", "preset"),
                        presetId = if (item.isNull("preset_id")) null else item.optString("preset_id").ifEmpty { null },
                        imageUrl = if (item.isNull("image_url")) null else item.optString("image_url").ifEmpty { null },
                        dim = item.optDouble("dim", 0.50).toFloat(),
                        blur = item.optDouble("blur", 0.0).toFloat(),
                        zoom = item.optDouble("zoom", 1.0).toFloat(),
                        offsetX = item.optDouble("offset_x", 0.0).toFloat(),
                        offsetY = item.optDouble("offset_y", 0.0).toFloat(),
                        fitMode = item.optString("fit_mode", "crop"),
                        updatedAt = item.optString("updated_at"),
                        updatedByUserId = if (item.isNull("updated_by_user_id")) null else item.optString("updated_by_user_id").ifEmpty { null },
                        updatedByUsername = if (item.isNull("updated_by_username")) null else item.optString("updated_by_username").ifEmpty { null },
                        isShared = true
                    )
                )
            }

            WallpapersFetchResult(
                privateWallpapers = privateList,
                sharedWallpapers = sharedList
            )
        }
    }

    suspend fun saveWallpaperConfig(dto: CloudWallpaperDto, isShared: Boolean = false, token: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("conversation_id", dto.conversationId ?: JSONObject.NULL)
            put("wallpaper_type", dto.wallpaperType)
            put("preset_id", dto.presetId ?: JSONObject.NULL)
            put("image_url", dto.imageUrl ?: JSONObject.NULL)
            put("dim", dto.dim.toDouble())
            put("blur", dto.blur.toDouble())
            put("zoom", dto.zoom.toDouble())
            put("offset_x", dto.offsetX.toDouble())
            put("offset_y", dto.offsetY.toDouble())
            put("fit_mode", dto.fitMode)
            put("is_shared", isShared || dto.isShared)
        }
        val result = executeRequest("/api/wallpapers", "POST", bodyJson.toString(), token)
        result.map { true }
    }

    suspend fun deleteWallpaperConfig(conversationId: String?, resetAll: Boolean = false, isShared: Boolean = false, token: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        val path = when {
            resetAll -> "/api/wallpapers?reset_all=true"
            !conversationId.isNullOrBlank() -> {
                val enc = java.net.URLEncoder.encode(conversationId, "UTF-8")
                if (isShared) "/api/wallpapers?conversation_id=$enc&is_shared=true" else "/api/wallpapers?conversation_id=$enc"
            }
            else -> "/api/wallpapers?conversation_id=global"
        }
        val result = executeRequest(path, "DELETE", null, token)
        result.map { true }
    }

    private val apiOkHttpClient by lazy {
        ConnectoNetworkHelper.getCompatibleOkHttpClient(isWebSocket = false)
            .newBuilder()
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun executeRequest(
        endpoint: String,
        method: String,
        body: String?,
        token: String?
    ): Result<String> {
        val candidateBases = ConnectoNetworkConfig.getCandidateBases()

        val isAuthEndpoint = endpoint.contains("/auth/login") || endpoint.contains("/login") || endpoint.contains("/register")
        val activeToken = if (isAuthEndpoint) null else (token ?: getPersistedToken())
        var lastException: Exception? = null

        val devName = getPhoneModel()
        val devVersion = getPhoneVersion()
        val devType = getDeviceType()
        val devId = getPersistentDeviceId()
        val devOs = "Android ${android.os.Build.VERSION.RELEASE}"
        val cleanUser = currentUsername?.trim()?.lowercase()?.removePrefix("@")

        for (base in candidateBases) {
            val cleanEndpoint = if (endpoint.startsWith("/")) endpoint else "/$endpoint"
            val fullUrl = "$base$cleanEndpoint"

            try {
                val reqBuilder = Request.Builder()
                    .url(fullUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .header("X-Phone-Type", devName)
                    .header("X-Phone-Version", devVersion)
                    .header("X-Device-Model", devName)
                    .header("X-Device-Version", devVersion)
                    .header("X-Device-Type", devType)
                    .header("X-Device-Name", devName)
                    .header("X-Device-OS", devOs)
                    .header("X-Device-Id", devId)
                    .header("X-App-Type", "android")

                if (ConnectoNetworkConfig.activeServerMode == "cloud_only") {
                    reqBuilder.header("X-Force-Cloud", "1")
                }
                if (!activeToken.isNullOrEmpty()) {
                    reqBuilder.header("Authorization", "Bearer $activeToken")
                } else if (!sessionCookie.isNullOrEmpty()) {
                    reqBuilder.header("Cookie", sessionCookie!!)
                }
                if (!cleanUser.isNullOrBlank()) {
                    reqBuilder.header("X-User-Username", cleanUser)
                }

                val reqBody = if (method == "POST" || method == "PUT" || method == "PATCH") {
                    (body ?: "").toRequestBody(jsonMediaType)
                } else if (method == "DELETE" && body != null) {
                    body.toRequestBody(jsonMediaType)
                } else {
                    null
                }
                reqBuilder.method(method, reqBody)

                apiOkHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val responseCode = resp.code
                    val isSuccess = resp.isSuccessful

                    // Detect Cloudflare server mode & type
                    val serverTypeHeader = resp.header("X-Connecto-Server")
                    val serverMode = resp.header("X-Connecto-Mode")
                    if (!serverTypeHeader.isNullOrBlank()) {
                        updateServerType(serverTypeHeader)
                    } else if (!serverMode.isNullOrBlank()) {
                        val inferred = if (serverMode.equals("local_server", ignoreCase = true)) "Tailscale" else "Cloudflare"
                        updateServerType(inferred)
                    }
                    if (!serverMode.isNullOrBlank()) {
                        ConnectoNetworkConfig.activeServerMode = serverMode
                    }

                    // Extract any Set-Cookie headers
                    val cookieHeaders = resp.headers("Set-Cookie")
                    if (cookieHeaders.isNotEmpty()) {
                        val candidate = cookieHeaders.first().substringBefore(";")
                        if (candidate.startsWith("connecto_session=") && candidate.length > "connecto_session=".length) {
                            sessionCookie = candidate
                        }
                    }

                    val responseText = resp.body?.string() ?: ""

                    if (isSuccess) {
                        ConnectoNetworkConfig.activeBaseUrl = base
                        return Result.success(responseText)
                    } else if (responseCode == 401) {
                        ConnectoNetworkConfig.activeBaseUrl = base
                        val errorDetail = parseErrorMessage(responseText, responseCode)
                        android.util.Log.e("ConnectoSync", "HTTP 401 Unauthorized on $method $fullUrl: $errorDetail")
                        if (!isAuthEndpoint && !sessionToken.isNullOrBlank() && !token.isNullOrBlank() && currentUsername != "guest" && sessionToken != "guest_token_sandbox") {
                            triggerSessionExpired(errorDetail.ifBlank { "Session has expired or was terminated. Please log in again." })
                        }
                        return Result.failure(Exception(errorDetail))
                    } else if (responseCode in 400..499 && responseCode != 429) {
                        ConnectoNetworkConfig.activeBaseUrl = base
                        val errorDetail = parseErrorMessage(responseText, responseCode)
                        return Result.failure(Exception(errorDetail))
                    } else {
                        android.util.Log.w("ConnectoSync", "Server base $base returned $responseCode, trying next candidate server...")
                        val cleanErr = parseErrorMessage(responseText, responseCode)
                        lastException = Exception(cleanErr)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("ConnectoSync", "executeRequest: FAILED $method $fullUrl: ${e.javaClass.name}: ${e.message}", e)
                lastException = e
            }
        }

        return Result.failure(lastException ?: Exception("Network connection failed. Please ensure your internet or server is connected."))
    }

    private fun parseErrorMessage(responseText: String, responseCode: Int): String {
        if (responseText.isBlank()) return "Server error ($responseCode)"
        // If response is raw HTML (e.g. 502/503 Cloudflare gateway page), never leak raw HTML markup into user UI
        if (responseText.contains("<html", ignoreCase = true) || responseText.contains("<!DOCTYPE", ignoreCase = true)) {
            return when (responseCode) {
                502 -> "Server gateway is temporarily busy. Please try again."
                503 -> "Server maintenance in progress. Please try again shortly."
                504 -> "Server request timed out. Please try again."
                else -> "Temporary server error ($responseCode). Please try again."
            }
        }
        return try {
            val errorJson = JSONObject(responseText)
            when {
                errorJson.has("detail") -> {
                    val detailObj = errorJson.get("detail")
                    when (detailObj) {
                        is String -> detailObj
                        is JSONArray -> {
                            val messages = mutableListOf<String>()
                            for (i in 0 until detailObj.length()) {
                                val item = detailObj.optJSONObject(i)
                                if (item != null) {
                                    val msg = item.optString("msg", "")
                                    val loc = item.optJSONArray("loc")
                                    val field = if (loc != null && loc.length() > 1) {
                                        loc.optString(loc.length() - 1)
                                    } else null
                                    if (!field.isNullOrBlank() && msg.isNotBlank()) {
                                        val cleanField = field.replace("_", " ").replaceFirstChar { it.uppercase() }
                                        messages.add("$cleanField: $msg")
                                    } else if (msg.isNotBlank()) {
                                        messages.add(msg)
                                    }
                                } else {
                                    val strVal = detailObj.optString(i)
                                    if (strVal.isNotBlank()) messages.add(strVal)
                                }
                            }
                            messages.joinToString("\n").ifBlank { "Request validation error ($responseCode)" }
                        }
                        is JSONObject -> errorJson.optString("message", "Request validation failed")
                        else -> detailObj.toString()
                    }
                }
                errorJson.has("message") -> errorJson.optString("message", "Server error ($responseCode)")
                errorJson.has("error") -> errorJson.optString("error", "Server error ($responseCode)")
                else -> "Server error ($responseCode)"
            }
        } catch (e: Exception) {
            "Server error ($responseCode). Please try again."
        }
    }

    suspend fun getProfile(username: String? = null, token: String? = null, forceRefresh: Boolean = false): Result<ProfileDataDto> = withContext(Dispatchers.IO) {
        val u = username ?: currentUsername ?: "user_99"
        val isSelf = u.equals(currentUsername, ignoreCase = true)
        if (!forceRefresh && isSelf && ConnectoTabSyncStore.cachedUserProfile != null && !ConnectoTabSyncStore.isTabStale("PROFILE")) {
            return@withContext Result.success(ConnectoTabSyncStore.cachedUserProfile!!)
        }
        try {
            val encoded = java.net.URLEncoder.encode(u, "UTF-8")
            var response = executeRequest(
                endpoint = "/api/user/profile?username=$encoded",
                method = "GET",
                body = null,
                token = token ?: sessionToken
            )
            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/users/profile?username=$encoded",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
            }
            val isSpecificUser = !username.isNullOrBlank() && !username.equals(currentUsername, ignoreCase = true)
            if (!response.isSuccess && !isSpecificUser) {
                response = executeRequest(
                    endpoint = "/api/users/me",
                    method = "GET",
                    body = null,
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                val userObj = if (obj.has("user")) obj.optJSONObject("user") ?: obj else obj
                val isStealth = userObj.optBoolean("is_stealth", false)
                val isOnline = !isStealth && (userObj.optBoolean("is_online", false) || userObj.optString("status").equals("online", ignoreCase = true))

                var av = userObj.optString("avatar").ifEmpty {
                    userObj.optString("picture").ifEmpty {
                        userObj.optString("avatar_url")
                    }
                }.takeIf { it.isNotEmpty() }

                if (av != null && av.startsWith("/") && !av.startsWith("/data/") && !av.startsWith("/storage/")) {
                    av = "${ConnectoNetworkConfig.activeBaseUrl}$av"
                }

                var bUrl = userObj.optString("banner_url").takeIf { it.isNotEmpty() }
                if (bUrl != null && bUrl.startsWith("/") && !bUrl.startsWith("/data/") && !bUrl.startsWith("/storage/")) {
                    bUrl = "${ConnectoNetworkConfig.activeBaseUrl}$bUrl"
                }

                val isVerified = userObj.optBoolean("is_email_verified", true)
                val isBlocked = userObj.optBoolean("is_temporarily_blocked", false)
                val daysLeft = if (userObj.has("verification_days_left") && !userObj.isNull("verification_days_left")) userObj.optInt("verification_days_left") else null
                val deadlineStr = userObj.optString("verification_deadline").takeIf { it.isNotEmpty() }

                val prof = ProfileDataDto(
                    id = userObj.optString("id"),
                    username = userObj.optString("username", u),
                    displayName = userObj.optString("display_name").ifEmpty { userObj.optString("nickname", u) },
                    fullName = userObj.optString("full_name", ""),
                    bio = userObj.optString("bio", ""),
                    avatarUrl = av,
                    bannerUrl = bUrl,
                    email = userObj.optString("email").takeIf { it.isNotEmpty() },
                    phoneNumber = userObj.optString("phone_number").takeIf { it.isNotEmpty() },
                    dateOfBirth = userObj.optString("date_of_birth").takeIf { it.isNotEmpty() },
                    gender = userObj.optString("gender").takeIf { it.isNotEmpty() },
                    location = userObj.optString("location").takeIf { it.isNotEmpty() },
                    usernameChanged = userObj.optBoolean("username_changed", false),
                    twoFactorEnabled = userObj.optBoolean("two_factor_enabled", false),
                    twoFactorMethod = userObj.optString("two_factor_method", "sms"),
                    isStealth = isStealth,
                    isOnline = isOnline,
                    isEmailVerified = isVerified,
                    isTemporarilyBlocked = false,
                    verificationDaysLeft = null,
                    verificationDeadline = null
                )
                val isSelf = u.equals(currentUsername, ignoreCase = true)
                if (isSelf) {
                    if (prof.displayName.isNotBlank()) {
                        currentUserDisplayName = prof.displayName
                    }
                    if (!prof.avatarUrl.isNullOrBlank()) {
                        updateAvatarState(prof.avatarUrl)
                    }
                    updateBannerState(prof.bannerUrl)
                    updateStealthModeState(prof.isStealth)
                    updateVerificationState(isVerified, isBlocked, daysLeft, deadlineStr)
                    val isAdmin = userObj.optBoolean("is_admin", false) || (userObj.optInt("is_admin", 0) == 1) || (u.trim().lowercase().removePrefix("@") in listOf("chinnu14754x", "chinnu", "vivek551"))
                    updateAdminState(isAdmin)
                    try {
                        applicationContext?.let { getSessionPrefs(it) }
                            ?.edit()?.putBoolean("is_admin", isAdmin)?.apply()
                    } catch (_: Exception) {}
                    if (cachedE2ESecret.isNullOrBlank()) {
                        try {
                            fetchE2ESecret()
                        } catch (_: Exception) {}
                    }
                    ConnectoTabSyncStore.cachedUserProfile = prof
                    ConnectoTabSyncStore.markTabSynced("PROFILE")
                }
                Result.success(prof)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch profile"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setStealthMode(username: String? = null, enabled: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val u = username ?: currentUsername ?: "user_99"
            val body = JSONObject().apply {
                put("username", u)
                put("enabled", enabled)
                put("is_stealth", enabled)
                put("hide_online", enabled)
                put("hide_last_seen", enabled)
            }
            val response = executeRequest(
                endpoint = "/api/users/stealth",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (response.isSuccess) {
                updatePrivacySettings(enabled, enabled)
            }
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUserSettings(): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val response = executeRequest(
                endpoint = "/api/user/settings",
                method = "GET",
                body = null,
                token = sessionToken
            )
            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                val hideOnline = obj.optBoolean("hide_online", false)
                val hideLastSeen = obj.optBoolean("hide_last_seen", false)
                updatePrivacySettings(hideOnline, hideLastSeen)
                Result.success(obj)
            } else {
                Result.failure(Exception(response.exceptionOrNull()?.message ?: "Failed to get user settings"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateUserSettings(
        hideOnline: Boolean,
        hideLastSeen: Boolean,
        username: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val u = username ?: currentUsername ?: "user_99"
            val body = JSONObject().apply {
                put("username", u)
                put("hide_online", hideOnline)
                put("hide_last_seen", hideLastSeen)
                put("is_stealth", hideOnline || hideLastSeen)
            }
            val response = executeRequest(
                endpoint = "/api/user/settings",
                method = "POST",
                body = body.toString(),
                token = sessionToken
            )
            if (response.isSuccess) {
                updatePrivacySettings(hideOnline, hideLastSeen)
            }
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        username: String? = null,
        displayName: String? = null,
        fullName: String? = null,
        bio: String? = null,
        gender: String? = null,
        location: String? = null,
        dateOfBirth: String? = null,
        avatarUrl: String? = null,
        bannerUrl: String? = null,
        phoneNumber: String? = null,
        isStealth: Boolean? = null,
        token: String? = null
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val u = username ?: currentUsername ?: "user_99"
            val body = JSONObject().apply {
                put("username", u)
                displayName?.let {
                    put("nickname", it)
                    put("display_name", it)
                }
                fullName?.let { put("full_name", it) }
                bio?.let { put("bio", it) }
                gender?.let { put("gender", it) }
                location?.let { put("location", it) }
                dateOfBirth?.let { put("date_of_birth", it) }
                phoneNumber?.let { put("phone_number", it) }
                avatarUrl?.let {
                    put("avatar", it)
                    put("picture", it)
                    put("avatar_url", it)
                }
                bannerUrl?.let {
                    put("banner_url", it)
                }
                isStealth?.let { put("is_stealth", it) }
            }

            var response = executeRequest(
                endpoint = "/api/v1/users/me",
                method = "PATCH",
                body = body.toString(),
                token = token ?: sessionToken
            )
            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/account/settings",
                    method = "POST",
                    body = body.toString(),
                    token = token ?: sessionToken
                )
            }
            if (!response.isSuccess) {
                response = executeRequest(
                    endpoint = "/api/users/profile",
                    method = "POST",
                    body = body.toString(),
                    token = token ?: sessionToken
                )
            }

            if (response.isSuccess) {
                if (!displayName.isNullOrBlank()) {
                    currentUserDisplayName = displayName
                }
                if (!avatarUrl.isNullOrBlank()) {
                    updateAvatarState(avatarUrl)
                }
                if (bannerUrl != null) {
                    updateBannerState(bannerUrl)
                }
                Result.success(JSONObject(response.getOrThrow()))
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to update profile"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun requestContactChangeOtp(
        newContact: String,
        method: String = "email",
        token: String? = null
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("new_contact", newContact.trim())
                put("method", method.trim().lowercase())
            }
            val response = executeRequest(
                endpoint = "/api/v1/users/me/change-contact/request-otp",
                method = "POST",
                body = body.toString(),
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                Result.success(JSONObject(response.getOrThrow()))
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to request verification code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyContactChangeOtp(
        newContact: String,
        method: String = "email",
        otpCode: String,
        token: String? = null
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("new_contact", newContact.trim())
                put("method", method.trim().lowercase())
                put("otp_code", otpCode.trim())
            }
            val response = executeRequest(
                endpoint = "/api/v1/users/me/change-contact/verify",
                method = "POST",
                body = body.toString(),
                token = token ?: sessionToken
            )
            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                if (method.equals("email", ignoreCase = true)) {
                    currentUserEmail = newContact.trim()
                }
                Result.success(obj)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Verification code is invalid or expired"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private val _unreadNotificationCount = MutableStateFlow(0)
    val unreadNotificationCount: StateFlow<Int> = _unreadNotificationCount.asStateFlow()

    suspend fun getNotifications(
        unreadOnly: Boolean = false,
        limit: Int = 50,
        username: String? = currentUsername,
        token: String? = null
    ): Result<List<NotificationDto>> = withContext(Dispatchers.IO) {
        try {
            val u = (username ?: currentUsername)?.trim()?.takeIf { it.isNotBlank() && it != "user_99" }
                ?: return@withContext Result.success(emptyList())
            val effectiveToken = token ?: sessionToken ?: return@withContext Result.success(emptyList())
            val endpoint = "/api/v1/notifications?username=$u&unread_only=$unreadOnly&limit=$limit"
            val response = executeRequest(endpoint, "GET", null, effectiveToken)
            if (response.isSuccess) {
                val raw = response.getOrThrow().trim()
                val array = if (raw.startsWith("[")) {
                    JSONArray(raw)
                } else {
                    val obj = JSONObject(raw)
                    obj.optJSONArray("notifications") ?: obj.optJSONArray("data") ?: JSONArray()
                }
                val list = mutableListOf<NotificationDto>()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    list.add(
                        NotificationDto(
                            id = obj.optString("id"),
                            userId = obj.optString("user_id"),
                            type = obj.optString("type"),
                            title = obj.optString("title"),
                            content = obj.optString("content"),
                            senderUsername = obj.optString("sender_username").takeIf { it.isNotBlank() },
                            senderAvatar = obj.optString("sender_avatar").takeIf { it.isNotBlank() },
                            referenceId = obj.optString("reference_id").takeIf { it.isNotBlank() },
                            isRead = obj.optBoolean("is_read", false),
                            createdAt = obj.optString("created_at")
                        )
                    )
                }
                Result.success(list)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to get notifications"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUnreadNotificationCount(
        username: String? = currentUsername,
        token: String? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val u = (username ?: currentUsername)?.trim()?.takeIf { it.isNotBlank() && it != "user_99" }
                ?: return@withContext Result.success(0)
            val effectiveToken = token ?: sessionToken ?: return@withContext Result.success(0)
            val endpoint = "/api/v1/notifications/count?username=$u"
            val response = executeRequest(endpoint, "GET", null, effectiveToken)
            if (response.isSuccess) {
                val obj = JSONObject(response.getOrThrow())
                val count = if (obj.has("unread_count")) obj.optInt("unread_count", 0) else obj.optInt("unread", obj.optInt("count", 0))
                _unreadNotificationCount.value = count
                Result.success(count)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to get notification count"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(
        notificationId: String,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val endpoint = "/api/v1/notifications/$notificationId/read"
            val response = executeRequest(endpoint, "POST", "{}", token ?: sessionToken)
            if (response.isSuccess) {
                if (_unreadNotificationCount.value > 0) {
                    _unreadNotificationCount.value -= 1
                }
                Result.success(true)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to mark read"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(
        username: String? = currentUsername,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val u = username ?: currentUsername ?: "user_99"
            val endpoint = "/api/v1/notifications/read-all?username=$u"
            val response = executeRequest(endpoint, "POST", "{}", token ?: sessionToken)
            if (response.isSuccess) {
                _unreadNotificationCount.value = 0
                Result.success(true)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to mark all read"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearNotifications(
        username: String? = currentUsername,
        token: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val u = username ?: currentUsername ?: "user_99"
            val endpoint = "/api/v1/notifications?username=$u"
            val response = executeRequest(endpoint, "DELETE", null, token ?: sessionToken)
            if (response.isSuccess) {
                _unreadNotificationCount.value = 0
                Result.success(true)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to clear notifications"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches real server-side unread DM counts for the current user.
     * Returns Map<partnerUsername, unreadCount>. Own sent messages are excluded server-side.
     */
    suspend fun getDmUnreadCounts(): Result<Map<String, Int>> = withContext(Dispatchers.IO) {
        try {
            val myUname = (currentUsername ?: "").trim().lowercase().removePrefix("@")
            val endpoint = if (myUname.isNotBlank()) {
                val enc = java.net.URLEncoder.encode(myUname, "UTF-8")
                "/api/dm/unread-counts?username=$enc"
            } else {
                "/api/dm/unread-counts"
            }
            val response = executeRequest(endpoint, "GET", null, sessionToken)
            if (response.isSuccess) {
                val body = response.getOrThrow()
                val obj = JSONObject(body)
                val map = mutableMapOf<String, Int>()
                obj.keys().forEach { key -> map[key] = obj.optInt(key, 0) }
                Result.success(map)
            } else {
                Result.failure(response.exceptionOrNull() ?: Exception("Failed to fetch DM unread counts"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Registers (or refreshes) the FCM device token with the backend.
     * Call after login and whenever FirebaseMessagingService.onNewToken() fires.
     */
    suspend fun registerFcmToken(fcmToken: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (fcmToken.isBlank() || sessionToken.isNullOrBlank()) return@withContext Result.success(false)
            val body = JSONObject().apply { put("fcm_token", fcmToken) }.toString()
            val response = executeRequest("/api/push/register-token", "POST", body, sessionToken)
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Marks all messages in a DM conversation as read for the current user.
     * Call when the user opens a DM chat window.
     */
    suspend fun markDmRead(targetUsername: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (targetUsername.isBlank()) return@withContext Result.success(false)
            val cleanTarget = targetUsername.trim().removePrefix("@")
            val myUname = (currentUsername ?: "").trim().lowercase().removePrefix("@")
            val encodedTarget = java.net.URLEncoder.encode(cleanTarget, "UTF-8")
            val encodedMyUname = java.net.URLEncoder.encode(myUname, "UTF-8")
            val queryParam = if (myUname.isNotBlank()) "?username=$encodedMyUname" else ""
            
            val response = executeRequest("/api/dms/$encodedTarget/read$queryParam", "POST", "{}", sessionToken)
            executeRequest("/api/dm/$encodedTarget/mark-read$queryParam", "POST", "{}", sessionToken)
            Result.success(response.isSuccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Permanently deletes the current user's account, personal records, chat messages,
     * active sessions, and wipes all traces forever from the live database and all backups.
     */
    suspend fun deleteAccount(): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val token = sessionToken
            val uname = (currentUsername ?: "").trim().lowercase().removePrefix("@")
            val body = org.json.JSONObject().apply {
                put("username", uname)
                put("confirm", true)
            }.toString()

            val primaryResp = executeRequest("/api/v1/users/me/delete-account", "POST", body, token)
            if (primaryResp.isSuccess) {
                return@withContext Result.success(true)
            }

            val fallbackResp = executeRequest("/api/users/me/delete-account", "POST", body, token)
            if (fallbackResp.isSuccess) {
                return@withContext Result.success(true)
            }

            val deleteResp = executeRequest("/api/v1/users/me", "DELETE", body, token)
            if (deleteResp.isSuccess) {
                return@withContext Result.success(true)
            }

            val authDeleteResp = executeRequest("/api/auth/delete-account", "POST", body, token)
            if (authDeleteResp.isSuccess) {
                return@withContext Result.success(true)
            }

            val errorMessage = primaryResp.exceptionOrNull()?.message
                ?: fallbackResp.exceptionOrNull()?.message
                ?: deleteResp.exceptionOrNull()?.message
                ?: authDeleteResp.exceptionOrNull()?.message
                ?: "Failed to delete account"
            Result.failure(Exception(errorMessage))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =========================================================================
    // ZERO-INSTALL GUEST ROOMS
    // =========================================================================

    suspend fun createGuestRoom(title: String? = null, allowVoice: Boolean = true): Result<GuestRoomDto> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                if (!title.isNullOrBlank()) put("title", title.trim())
                put("allow_voice", allowVoice)
            }.toString()

            val resp = executeRequest("/api/guest-rooms", "POST", body, sessionToken)
            if (resp.isSuccess) {
                val json = JSONObject(resp.getOrThrow())
                val dto = GuestRoomDto(
                    roomCode = json.optString("room_code"),
                    roomUrl = json.optString("room_url", "https://connecto.fun/room/${json.optString("room_code")}"),
                    title = json.optString("title"),
                    hostUserId = json.optString("host_user_id"),
                    hostUsername = json.optString("host_username"),
                    hostDisplayName = json.optString("host_display_name"),
                    allowVoice = json.optBoolean("allow_voice", true),
                    expiresAt = json.optString("expires_at")
                )
                Result.success(dto)
            } else {
                Result.failure(resp.exceptionOrNull() ?: Exception("Failed to create guest room"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getGuestRoom(roomCode: String): Result<GuestRoomDto> = withContext(Dispatchers.IO) {
        try {
            val code = roomCode.trim().uppercase()
            val resp = executeRequest("/api/guest-rooms/$code", "GET", null, sessionToken)
            if (resp.isSuccess) {
                val json = JSONObject(resp.getOrThrow())
                val rObj = json.optJSONObject("room") ?: json
                val hostObj = rObj.optJSONObject("host")
                val hostDto = if (hostObj != null) {
                    GuestRoomHostDto(
                        username = hostObj.optString("username"),
                        displayName = hostObj.optString("display_name"),
                        avatarUrl = hostObj.optString("avatar_url").takeIf { it.isNotBlank() }
                    )
                } else null

                val dto = GuestRoomDto(
                    roomCode = rObj.optString("room_code", code),
                    roomUrl = rObj.optString("room_url", "https://connecto.fun/room/$code"),
                    title = rObj.optString("title"),
                    allowVoice = rObj.optBoolean("allow_voice", true),
                    expiresAt = rObj.optString("expires_at"),
                    host = hostDto
                )
                Result.success(dto)
            } else {
                Result.failure(resp.exceptionOrNull() ?: Exception("Guest room not found or closed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun endGuestRoom(roomCode: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val code = roomCode.trim().uppercase()
            val resp = executeRequest("/api/guest-rooms/$code/end", "POST", "{}", sessionToken)
            if (resp.isSuccess) {
                Result.success(true)
            } else {
                Result.failure(resp.exceptionOrNull() ?: Exception("Failed to end guest room"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =========================================================================
    // SECRET VAULT & PRIVACY SETTINGS
    // =========================================================================

    suspend fun getSecretVaultSettings(): Result<VaultSettingsDto> = withContext(Dispatchers.IO) {
        try {
            val resp = executeRequest("/api/user/settings", "GET", null, sessionToken)
            if (resp.isSuccess) {
                val json = JSONObject(resp.getOrThrow())
                val dto = VaultSettingsDto(
                    hasSecretVault = json.optBoolean("has_secret_vault", false),
                    secretVaultCodeHash = json.optString("secret_vault_code_hash").takeIf { it.isNotBlank() && it != "null" },
                    hideLockedChats = json.optBoolean("hide_locked_chats", false),
                    hideOnline = json.optBoolean("hide_online", false),
                    hideLastSeen = json.optBoolean("hide_last_seen", false),
                    isStealth = json.optBoolean("is_stealth", false)
                )
                Result.success(dto)
            } else {
                Result.failure(resp.exceptionOrNull() ?: Exception("Failed to load settings"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveSecretVaultSettings(codeHash: String?, hideLockedChats: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                if (codeHash != null) {
                    put("secret_vault_code_hash", codeHash)
                } else {
                    put("secret_vault_code_hash", JSONObject.NULL)
                }
                put("hide_locked_chats", hideLockedChats)
            }.toString()

            val resp = executeRequest("/api/user/settings", "POST", body, sessionToken)
            if (resp.isSuccess) {
                Result.success(true)
            } else {
                Result.failure(resp.exceptionOrNull() ?: Exception("Failed to save vault settings"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
