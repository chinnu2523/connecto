package com.example.connecto.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.connecto.network.ConnectoApiClient
import com.example.connecto.network.ConnectoNetworkConfig
import com.example.connecto.notifications.ConnectoNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import com.example.connecto.network.ConnectoNetworkHelper
import com.example.connecto.network.PollDto
import org.json.JSONArray
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.IdentityHashMap
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import com.example.connecto.data.ConnectoDatabaseHelper
import com.example.connecto.network.CloudWallpaperDto
import com.example.connecto.network.MessageDto
import com.example.connecto.data.WallpaperSyncManager
import org.webrtc.AudioSource
import org.webrtc.AudioTrack as RtcAudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import org.webrtc.audio.AudioDeviceModule
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

enum class CallState {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTED
}

enum class AudioRoute(val id: String, val displayName: String) {
    EARPIECE("earpiece", "Earpiece"),
    SPEAKER("speaker", "Speaker"),
    BLUETOOTH("bluetooth", "Bluetooth")
}

data class IncomingCallData(
    val roomId: String,
    val callerId: String,
    val callerUsername: String,
    val callerName: String,
    val callerAvatar: String? = null
)

data class CallStatsDto(
    val roundTripTimeMs: Double,
    val jitterMs: Double,
    val packetsLost: Int,
    val packetsReceived: Int = 0,
    val packetLossPct: Double = 0.0,
    val candidateType: String, // "host", "srflx", "relay"
    val iceConnectionState: String = "checking",
    val packetsSent: Int = 0,
    val bytesReceived: Long = 0L,
    val micActive: Boolean = true,
    val protocol: String = "udp",
    val jitterBufferMs: Double = 0.0
)

data class CallParticipant(
    val userId: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val isSpeaking: Boolean = false,
    val audioLevel: Float = 0f,
    val isMuted: Boolean = false,
    val isRinging: Boolean = false,
    val isReconnecting: Boolean = false
)

data class IncomingGroupCallData(
    val callId: String,
    val groupId: String,
    val groupName: String,
    val initiatorName: String,
    val initiatorAvatar: String? = null,
    val activeParticipants: List<CallParticipant> = emptyList()
)

@SuppressLint("StaticFieldLeak")
object VoiceCallManager {
    private const val TAG = "VoiceCallManager"
    private const val SAMPLE_RATE = 16000
    private const val CHUNK_SIZE_BYTES = 640 // 20ms at 16kHz 16-bit mono (low-latency VoIP standard)

    private var appContext: Context? = null
    private var audioManager: AudioManager? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    // Call States
    private val _callState = MutableStateFlow(CallState.IDLE)
    val callState: StateFlow<CallState> = _callState.asStateFlow()

    private val _activeRoomId = MutableStateFlow<String?>(null)
    val activeRoomId: StateFlow<String?> = _activeRoomId.asStateFlow()

    private val _activeCallTitle = MutableStateFlow("Voice Call")
    val activeCallTitle: StateFlow<String> = _activeCallTitle.asStateFlow()

    private val _activeCallPartner = MutableStateFlow<String?>(null)
    val activeCallPartner: StateFlow<String?> = _activeCallPartner.asStateFlow()

    private val _activeCallPartnerUsername = MutableStateFlow<String?>(null)
    val activeCallPartnerUsername: StateFlow<String?> = _activeCallPartnerUsername.asStateFlow()

    private val notifiedMessageIds = java.util.Collections.synchronizedSet(java.util.LinkedHashSet<String>())

    private val _activeCallAvatar = MutableStateFlow<String?>(null)
    val activeCallAvatar: StateFlow<String?> = _activeCallAvatar.asStateFlow()

    private val _activeCallRoomCode = MutableStateFlow<String?>(null)
    val activeCallRoomCode: StateFlow<String?> = _activeCallRoomCode.asStateFlow()

    private val _isRemoteRinging = MutableStateFlow(false)
    val isRemoteRinging: StateFlow<Boolean> = _isRemoteRinging.asStateFlow()

    private val _incomingCall = MutableStateFlow<IncomingCallData?>(null)
    val incomingCall: StateFlow<IncomingCallData?> = _incomingCall.asStateFlow()

    private val _incomingGroupCall = MutableStateFlow<IncomingGroupCallData?>(null)
    val incomingGroupCall: StateFlow<IncomingGroupCallData?> = _incomingGroupCall.asStateFlow()

    private val _isGroupCall = MutableStateFlow(false)
    val isGroupCall: StateFlow<Boolean> = _isGroupCall.asStateFlow()

    private val _groupParticipants = MutableStateFlow<List<CallParticipant>>(emptyList())
    val groupParticipants: StateFlow<List<CallParticipant>> = _groupParticipants.asStateFlow()

    private val _activeSpeakerName = MutableStateFlow<String?>("Vivek")
    val activeSpeakerName: StateFlow<String?> = _activeSpeakerName.asStateFlow()

    private val _reconnectingPeers = MutableStateFlow<Set<String>>(emptySet())
    val reconnectingPeers: StateFlow<Set<String>> = _reconnectingPeers.asStateFlow()

    private val _activeGroupCalls = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val activeGroupCalls: StateFlow<Map<String, Boolean>> = _activeGroupCalls.asStateFlow()

    private val iceDisconnectJobs = ConcurrentHashMap<String, Job>()
    private var incomingCallTimeoutJob: Job? = null
    private var outgoingCallTimeoutJob: Job? = null
    private var wsReconnectAttempt = 0

    fun isGroupVoiceActive(groupId: String): Boolean {
        return _activeGroupCalls.value[groupId] == true || (_activeRoomId.value != null && _activeRoomId.value!!.contains(groupId))
    }

    fun markGroupVoiceActive(groupId: String, active: Boolean) {
        val cur = _activeGroupCalls.value.toMutableMap()
        if (active) cur[groupId] = true else cur.remove(groupId)
        _activeGroupCalls.value = cur
    }

    fun updateParticipantReconnectingState(peerId: String, isReconnecting: Boolean) {
        val currentList = _groupParticipants.value
        val updated = currentList.map { p ->
            if (p.userId.equals(peerId, ignoreCase = true) || p.username.equals(peerId, ignoreCase = true)) {
                p.copy(isReconnecting = isReconnecting)
            } else p
        }
        _groupParticipants.value = updated
    }

    fun updateParticipantSpeakingState(userId: String, isSpeaking: Boolean, audioLevel: Float) {
        val currentList = _groupParticipants.value
        var foundSpeakerName: String? = null
        val updated = currentList.map { p ->
            if (p.userId.equals(userId, ignoreCase = true) || p.username.equals(userId, ignoreCase = true)) {
                if (isSpeaking) foundSpeakerName = p.displayName
                p.copy(isSpeaking = isSpeaking, audioLevel = audioLevel)
            } else p
        }
        _groupParticipants.value = updated
        if (foundSpeakerName != null) {
            _activeSpeakerName.value = foundSpeakerName
        }
    }

    private val _participantCount = MutableStateFlow(1)
    val participantCount: StateFlow<Int> = _participantCount.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _currentAudioRoute = MutableStateFlow(AudioRoute.EARPIECE)
    val currentAudioRoute: StateFlow<AudioRoute> = _currentAudioRoute.asStateFlow()

    private val _isBluetoothConnected = MutableStateFlow(false)
    val isBluetoothConnected: StateFlow<Boolean> = _isBluetoothConnected.asStateFlow()

    private val _bluetoothDeviceName = MutableStateFlow<String?>("Bluetooth Audio")
    val bluetoothDeviceName: StateFlow<String?> = _bluetoothDeviceName.asStateFlow()

    private val _availableAudioRoutes = MutableStateFlow<List<AudioRoute>>(listOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER))
    val availableAudioRoutes: StateFlow<List<AudioRoute>> = _availableAudioRoutes.asStateFlow()

    // Realtime Voice Isolation (Adaptive Noise Cancellation & Vocal EQ)
    private val _isVoiceIsolationEnabled = MutableStateFlow(true)
    val isVoiceIsolationEnabled: StateFlow<Boolean> = _isVoiceIsolationEnabled.asStateFlow()

    data class VoiceIsolationCapabilities(
        val hasHardwareNoiseSuppressor: Boolean = false,
        val hasHardwareEchoCanceler: Boolean = false,
        val hasHardwareGainControl: Boolean = false,
        val hasHardwareMicBeamforming: Boolean = false,
        val multiMicCount: Int = 1,
        val isHardwareSupported: Boolean = false,
        val statusSummary: String = "AI Studio Noise Filter"
    )

    private val _voiceIsolationCapabilities = MutableStateFlow(VoiceIsolationCapabilities())
    val voiceIsolationCapabilities: StateFlow<VoiceIsolationCapabilities> = _voiceIsolationCapabilities.asStateFlow()

    private var hardwareNoiseSuppressor: NoiseSuppressor? = null
    private var hardwareEchoCanceler: AcousticEchoCanceler? = null
    private var hardwareGainControl: AutomaticGainControl? = null

    private var audioDeviceCallback: android.media.AudioDeviceCallback? = null

    private val _liveAudioAmplitude = MutableStateFlow(0f)
    val liveAudioAmplitude: StateFlow<Float> = _liveAudioAmplitude.asStateFlow()

    @Volatile
    var activeChatRoomOrFriend: String? = null

    private val _callDurationSeconds = MutableStateFlow(0)
    val callDurationSeconds: StateFlow<Int> = _callDurationSeconds.asStateFlow()

    private var isCallCaller = false
    private val recordedCallSessions = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    // Audio Hardware Instances
    @Volatile
    private var isRecordingActive = false
    private val audioHardwareLock = Any()
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    @Volatile
    private var currentAudioSessionId: Int = AudioManager.AUDIO_SESSION_ID_GENERATE
    private var recordingJob: Job? = null
    private var durationJob: Job? = null
    private var pingJob: Job? = null
    private var statsJob: Job? = null

    // WebRTC call stats (RTT, jitter, etc.) — updated every 2s during a connected call
    private val _callStats = MutableStateFlow<CallStatsDto?>(null)
    val callStats: StateFlow<CallStatsDto?> = _callStats.asStateFlow()

    // Admin-to-Admin Video Call State & Tracks
    private val _isVideoCall = MutableStateFlow(false)
    val isVideoCall: StateFlow<Boolean> = _isVideoCall.asStateFlow()

    private val _isLocalVideoEnabled = MutableStateFlow(false)
    val isLocalVideoEnabled: StateFlow<Boolean> = _isLocalVideoEnabled.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private var eglBase: EglBase? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localVideoSource: VideoSource? = null
    private var localVideoTrackInstance: VideoTrack? = null
    private val pcsWithLocalVideoTrack = Collections.newSetFromMap(ConcurrentHashMap<PeerConnection, Boolean>())

    fun getEglBaseContext(): EglBase.Context? {
        if (eglBase == null) {
            try {
                eglBase = EglBase.create()
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to create EglBase: ${t.message}")
            }
        }
        return eglBase?.eglBaseContext
    }

    // WebSocket
    private val okHttpClient by lazy {
        ConnectoNetworkHelper.getCompatibleOkHttpClient(isWebSocket = true)
    }
    private var webSocket: WebSocket? = null
    private var isWsConnected = false
    private val _isWsConnectedFlow = MutableStateFlow(false)
    val isWsConnectedFlow: StateFlow<Boolean> = _isWsConnectedFlow.asStateFlow()
    private val pendingWsMessages = java.util.concurrent.ConcurrentLinkedQueue<String>()

    // Real-time Channel Subscriptions & Incoming Message Bus
    private val subscribedChannels = java.util.concurrent.CopyOnWriteArraySet<String>()
    private val _incomingChannelMessages = MutableSharedFlow<MessageDto>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val incomingChannelMessages: SharedFlow<MessageDto> = _incomingChannelMessages.asSharedFlow()

    fun handleIncomingPushMessage(msgDto: MessageDto) {
        val cleanSender = msgDto.authorId.trim().removePrefix("@").lowercase()
        val content = msgDto.content.trim()
        val bareId = msgDto.id.removePrefix("notif_ws_").removePrefix("notif_")
        val dedupKey = if (bareId.isNotBlank()) bareId else "${cleanSender}_${content.hashCode()}"
        if (notifiedMessageIds.add(dedupKey)) {
            if (notifiedMessageIds.size > 500) {
                val first = notifiedMessageIds.firstOrNull()
                if (first != null) notifiedMessageIds.remove(first)
            }
        }
        appContext?.let { ctx ->
            if (ConnectoDatabaseHelper.getInstance(ctx).hasMessage(bareId)) {
                return
            }
        }
        com.example.connecto.network.ConnectoApiClient.ConnectoTabSyncStore.markTabStale("MESSAGES")
        com.example.connecto.network.ConnectoApiClient.ConnectoTabSyncStore.markTabStale("HOME")
        _incomingChannelMessages.tryEmit(msgDto)
    }

    private val _incomingPollUpdates = MutableSharedFlow<PollDto>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val incomingPollUpdates: SharedFlow<PollDto> = _incomingPollUpdates.asSharedFlow()

    private val _deletedMessageIds = MutableSharedFlow<String>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val deletedMessageIds: SharedFlow<String> = _deletedMessageIds.asSharedFlow()

    data class MessageEditEvent(val messageId: String, val newContent: String)
    private val _editedMessages = MutableSharedFlow<MessageEditEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val editedMessages: SharedFlow<MessageEditEvent> = _editedMessages.asSharedFlow()

    // Real-time emoji reaction toggle events
    data class MessageReactionEvent(
        val messageId: String,
        val emoji: String,
        val userId: String,
        val channelId: String? = null
    )
    private val _reactionEvents = MutableSharedFlow<MessageReactionEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val reactionEvents: SharedFlow<MessageReactionEvent> = _reactionEvents.asSharedFlow()

    fun sendReactionToggled(
        messageId: String,
        emoji: String,
        userId: String,
        channelId: String? = null,
        recipientUsername: String? = null
    ) {
        try {
            val payload = JSONObject().apply {
                put("type", "MESSAGE_REACTION_TOGGLED")
                put("action", "message:react")
                put("message_id", messageId)
                put("messageId", messageId)
                put("emoji", emoji)
                put("user_id", userId)
                put("userId", userId)
                if (!channelId.isNullOrBlank()) {
                    put("channel_id", channelId)
                    put("channel", channelId)
                }
                if (!recipientUsername.isNullOrBlank()) {
                    val targetU = recipientUsername.trim().removePrefix("@")
                    put("recipient", targetU)
                    put("target", targetU)
                }
            }
            sendWsMessage(payload)
        } catch (e: Exception) {
            Log.e(TAG, "Error sending reaction toggled WS event: ${e.message}")
        }
    }

    // Typing indicator events: Pair(username, isTyping)
    data class TypingEvent(val username: String, val displayName: String, val channelId: String, val isTyping: Boolean)
    private val _typingEvents = MutableSharedFlow<TypingEvent>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val typingEvents: SharedFlow<TypingEvent> = _typingEvents.asSharedFlow()

    // Real-time user presence updates: Pair(username, isOnline)
    private val _userPresenceUpdates = MutableSharedFlow<Pair<String, Boolean>>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val userPresenceUpdates: SharedFlow<Pair<String, Boolean>> = _userPresenceUpdates.asSharedFlow()

    // Centralized real-time presence map: username/user_id -> Pair(isOnline, lastSeenTimestampMillis)
    val userPresenceMap = java.util.concurrent.ConcurrentHashMap<String, Pair<Boolean, Long>>()
    private val _presenceState = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val presenceState: kotlinx.coroutines.flow.StateFlow<Map<String, Boolean>> = _presenceState.asStateFlow()

    @Volatile
    var isAppInForeground: Boolean = true

    fun setUserPresence(usernameOrId: String, isOnline: Boolean, lastSeen: Long = System.currentTimeMillis()) {
        val clean = usernameOrId.trim().lowercase().removePrefix("@")
        if (clean.isBlank()) return
        userPresenceMap[clean] = Pair(isOnline, lastSeen)
        _userPresenceUpdates.tryEmit(clean to isOnline)
        scope.launch(Dispatchers.Main) {
            try {
                val current = _presenceState.value
                if (current[clean] != isOnline) {
                    _presenceState.value = current.toMutableMap().apply { put(clean, isOnline) }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Error updating presence state on Main thread: ${t.message}")
            }
        }
    }

    fun getUserLastSeen(usernameOrId: String?): Long? {
        if (usernameOrId.isNullOrBlank()) return null
        val clean = usernameOrId.trim().lowercase().removePrefix("@")
        return userPresenceMap[clean]?.second
    }

    fun isUserOnline(usernameOrId: String?): Boolean {
        if (usernameOrId.isNullOrBlank()) return false
        val clean = usernameOrId.trim().lowercase().removePrefix("@")
        val entry = userPresenceMap[clean] ?: return false
        val (online, timestamp) = entry
        if (!online) return false
        // Client-side strict 45-second stale threshold:
        val isFresh = (System.currentTimeMillis() - timestamp) <= 45_000L
        return isFresh
    }

    fun onAppForegrounded() {
        try {
            isAppInForeground = true
            Log.d(TAG, "onAppForegrounded: Emitting PRESENCE_UPDATE online and starting 25s heartbeats")
            val user = (ConnectoApiClient.currentUsername ?: "").trim().lowercase().removePrefix("@")
            val token = ConnectoApiClient.sessionToken ?: ""
            if (user.isNotBlank() && user != "user" && user != "guest" && token.isNotBlank()) {
                setUserPresence(user, true)
                if (isWsConnected && webSocket != null) {
                    try {
                        val presenceJson = JSONObject().apply {
                            put("type", "presence_update")
                            put("action", "presence_update")
                            put("username", user)
                            put("status", "online")
                            put("is_online", true)
                            put("foreground", true)
                            put("timestamp", System.currentTimeMillis())
                        }
                        webSocket?.send(presenceJson.toString())
                    } catch (e: Throwable) {
                        Log.e(TAG, "Error sending online presence over WS: ${e.message}")
                    }
                }
                scope.launch(Dispatchers.IO) {
                    try {
                        ConnectoApiClient.setPresenceOnline(user)
                    } catch (_: Throwable) {}
                }
                startForegroundHeartbeat()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "onAppForegrounded error: ${t.message}")
        }
    }

    fun onAppBackgrounded() {
        try {
            isAppInForeground = false
            if (_callState.value != CallState.IDLE) {
                Log.d(TAG, "onAppBackgrounded: Call is active (${_callState.value}), preserving foreground heartbeat and online presence")
                return
            }
            Log.d(TAG, "onAppBackgrounded: Emitting PRESENCE_UPDATE offline and pausing heartbeats")
            stopForegroundHeartbeat()
            val user = (ConnectoApiClient.currentUsername ?: "").trim().lowercase().removePrefix("@")
            val token = ConnectoApiClient.sessionToken ?: ""
            if (user.isNotBlank() && user != "user" && user != "guest" && token.isNotBlank()) {
                val now = System.currentTimeMillis()
                setUserPresence(user, false, now)
                if (isWsConnected && webSocket != null) {
                    try {
                        val presenceJson = JSONObject().apply {
                            put("type", "presence_update")
                            put("action", "presence_update")
                            put("username", user)
                            put("status", "offline")
                            put("is_online", false)
                            put("foreground", false)
                            put("last_seen", now)
                            put("timestamp", now)
                        }
                        webSocket?.send(presenceJson.toString())
                    } catch (e: Throwable) {
                        Log.e(TAG, "Error sending offline presence over WS: ${e.message}")
                    }
                }
                scope.launch(Dispatchers.IO) {
                    try {
                        ConnectoApiClient.setPresenceOffline(user)
                    } catch (_: Throwable) {}
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "onAppBackgrounded error: ${t.message}")
        }
    }

    // @mention notification events
    data class MentionEvent(val fromUser: String, val channelId: String, val channelName: String, val messageId: String, val content: String)
    private val _mentionEvents = MutableSharedFlow<MentionEvent>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val mentionEvents: SharedFlow<MentionEvent> = _mentionEvents.asSharedFlow()

    // Message read receipt events
    data class ReadReceiptEvent(val messageId: String, val channelId: String, val readerUsername: String)
    private val _readReceiptEvents = MutableSharedFlow<ReadReceiptEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val readReceiptEvents: SharedFlow<ReadReceiptEvent> = _readReceiptEvents.asSharedFlow()

    // Real-time Shared Wallpaper sync events
    data class SharedWallpaperEvent(
        val conversationId: String,
        val updatedByUserId: String,
        val updatedByUsername: String,
        val wallpaper: CloudWallpaperDto,
        val action: String, // "updated" or "reset"
        val systemMessage: MessageDto? = null
    )
    private val _sharedWallpaperEvents = MutableSharedFlow<SharedWallpaperEvent>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val sharedWallpaperEvents: SharedFlow<SharedWallpaperEvent> = _sharedWallpaperEvents.asSharedFlow()

    fun subscribeChannel(channelNameOrId: String) {
        val clean = channelNameOrId.trim().lowercase().removePrefix("#")
        if (clean.isEmpty()) return
        subscribedChannels.add(clean)
        if (isWsConnected && webSocket != null) {
            try {
                // connecto.fun single-channel action format
                val subAction = JSONObject().apply {
                    put("action", "subscribe")
                    put("channel_id", clean)
                }
                sendWsMessage(subAction)

                // Standard channels array format
                val subMsg = JSONObject().apply {
                    put("type", "subscribe")
                    put("channels", JSONArray().put(clean))
                }
                sendWsMessage(subMsg)
                Log.d(TAG, "Subscribed to channel over WebSocket: $clean")
            } catch (e: Exception) {
                Log.e(TAG, "Error subscribing to channel: ${e.message}")
            }
        }
    }

    /** Send a typing_start event to the server for the given channel. */
    fun sendTypingStart(channelId: String, recipientUsername: String? = null) {
        val clean = channelId.trim().lowercase().removePrefix("#")
        val currentU = (ConnectoApiClient.currentUsername ?: "").trim().lowercase().removePrefix("@")
        val token = ConnectoApiClient.sessionToken ?: ""
        if (!isWsConnected || webSocket == null || clean.isEmpty() || currentU.isEmpty() || currentU == "user" || currentU == "guest" || token.isEmpty()) return
        val targetU = recipientUsername?.trim()?.lowercase()?.removePrefix("@") ?: ""
        try {
            Log.d(TAG, "sendTypingStart: channel=$clean, recipient=$targetU, sender=$currentU")
            val json = JSONObject().apply {
                put("type", "typing_start")
                put("action", "typing:start")
                put("channel_id", clean)
                put("channel", clean)
                if (currentU.isNotEmpty()) {
                    put("user", currentU)
                    put("username", currentU)
                }
                if (targetU.isNotEmpty()) {
                    put("target_user", targetU)
                    put("recipient", targetU)
                    put("target", targetU)
                }
            }
            webSocket?.send(json.toString())
        } catch (_: Throwable) {}
    }

    /** Send a typing_stop event to the server for the given channel. */
    fun sendTypingStop(channelId: String, recipientUsername: String? = null) {
        val clean = channelId.trim().lowercase().removePrefix("#")
        val currentU = (ConnectoApiClient.currentUsername ?: "").trim().lowercase().removePrefix("@")
        val token = ConnectoApiClient.sessionToken ?: ""
        if (!isWsConnected || webSocket == null || clean.isEmpty() || currentU.isEmpty() || currentU == "user" || currentU == "guest" || token.isEmpty()) return
        val targetU = recipientUsername?.trim()?.lowercase()?.removePrefix("@") ?: ""
        try {
            Log.d(TAG, "sendTypingStop: channel=$clean, recipient=$targetU, sender=$currentU")
            val json = JSONObject().apply {
                put("type", "typing_stop")
                put("action", "typing:stop")
                put("channel_id", clean)
                put("channel", clean)
                if (currentU.isNotEmpty()) {
                    put("user", currentU)
                    put("username", currentU)
                }
                if (targetU.isNotEmpty()) {
                    put("target_user", targetU)
                    put("recipient", targetU)
                    put("target", targetU)
                }
            }
            webSocket?.send(json.toString())
        } catch (_: Throwable) {}
    }

    // WebRTC Engine & Concurrency Controls
    private val webRtcTeardownLock = Any()
    private val isTeardownInProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    private val disposedPcs: MutableSet<PeerConnection> = Collections.synchronizedSet(Collections.newSetFromMap(IdentityHashMap<PeerConnection, Boolean>()))
    private val remoteDescriptionReadyPcs: MutableSet<PeerConnection> = Collections.synchronizedSet(Collections.newSetFromMap(IdentityHashMap<PeerConnection, Boolean>()))
    private val relayFallbackTriggered = ConcurrentHashMap<String, Boolean>()
    private fun isRemoteDescriptionReady(pc: PeerConnection): Boolean {
        return try {
            !disposedPcs.contains(pc) && remoteDescriptionReadyPcs.contains(pc) && pc.remoteDescription != null
        } catch (_: Throwable) {
            false
        }
    }
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: RtcAudioTrack? = null
    private val peerConnections = ConcurrentHashMap<String, PeerConnection>()

    // Dedicated single-threaded executor for all WebRTC PeerConnection & RtpSender calls
    private val webrtcExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "connecto-webrtc").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY + 1
        }
    }
    private val webrtcDispatcher: CoroutineDispatcher = webrtcExecutor.asCoroutineDispatcher()

    @Volatile
    private var currentSessionToken: Long = 0L
    @Volatile
    private var isWebRtcDisposed: Boolean = false
    private val pcsWithLocalTrack = Collections.newSetFromMap(ConcurrentHashMap<PeerConnection, Boolean>())

    private fun startNewWebRtcSession(): Long {
        return synchronized(webRtcTeardownLock) {
            currentSessionToken++
            isWebRtcDisposed = false
            Log.d(TAG, "Started new WebRTC session: token=$currentSessionToken")
            currentSessionToken
        }
    }

    // Caller-side dial lock & debounce (1.5s lock)
    @Volatile
    private var lastDialTimestampMs: Long = 0L
    @Volatile
    private var isDialLocked: Boolean = false
    private val _isDialLockedFlow = MutableStateFlow(false)
    val isDialLockedFlow: StateFlow<Boolean> = _isDialLockedFlow.asStateFlow()

    // Single WebSocket listener generation tracking
    @Volatile
    private var activeWsGeneration: Long = 0L

    // Strict callee-side deduplication gate
    @Volatile
    private var activeCallId: String? = null
    private val seenCallIds = Collections.synchronizedMap(object : LinkedHashMap<String, Long>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
            val now = SystemClock.elapsedRealtime()
            values.removeIf { now - it > 60_000L }
            return size > 100
        }
    })

    private fun checkAndGateIncomingCall(callId: String, callerUsername: String? = null): Boolean {
        if (callId.isBlank()) return false
        val cleanCallId = callId.trim()
        val now = SystemClock.elapsedRealtime()
        seenCallIds.entries.removeIf { now - it.value > 60_000L }

        if (isCallTerminated(cleanCallId)) {
            Log.d(TAG, "Deduplication Gate: call $cleanCallId was already terminated recently")
            return false
        }

        if (cleanCallId == activeCallId || seenCallIds.containsKey(cleanCallId)) {
            Log.w(TAG, "Deduplication Gate BLOCKED duplicate call: $cleanCallId (activeCallId=$activeCallId)")
            return false
        }

        val currentState = _callState.value
        if (currentState == CallState.INCOMING_RINGING ||
            currentState == CallState.OUTGOING_RINGING ||
            currentState == CallState.CONNECTED) {
            Log.i(TAG, "Deduplication Gate: user busy in state $currentState when call $cleanCallId arrived. Auto-replying CALL_BUSY")
            val busyMsg = JSONObject().apply {
                put("type", "call:decline")
                put("action", "call:decline")
                put("call_id", cleanCallId)
                put("room_id", cleanCallId)
                put("target", callerUsername ?: "")
                put("target_user", callerUsername ?: "")
                put("reason", "busy")
            }
            sendWsMessage(busyMsg)
            seenCallIds[cleanCallId] = now
            return false
        }

        activeCallId = cleanCallId
        seenCallIds[cleanCallId] = now
        return true
    }

    // Audio relay batching & playback thread for zero-latency, lossless audio
    private val audioRelayLock = Any()
    private val audioRelayBuffer = java.io.ByteArrayOutputStream()
    private var lastRelaySendTimeMs = 0L
    private val audioPlayExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val audioDecodeExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "ConnectoVoiceDecode").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY + 1
        }
    }
    private val pendingAudioChunksCount = java.util.concurrent.atomic.AtomicInteger(0)
    private val jitterAudioQueue = java.util.concurrent.ConcurrentLinkedQueue<ByteArray>()
    private val audioPacketQueue = java.util.concurrent.LinkedBlockingQueue<ByteArray>(32)
    private val voiceTxSeq = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile
    private var lastRxVoiceSeq = -1L
    @Volatile
    private var lastRxVoiceTs = 0L
    @Volatile
    private var lastPlayedPcmFrame: ByteArray? = null
    @Volatile
    private var isPlayoutThreadRunning = false
    private var playoutThread: Thread? = null
    @Volatile
    private var wasLastFrameUnderrun = true

    // Thread-safe queue for remote ICE candidates that arrive before setRemoteDescription completes
    private val queuedIceCandidates = ConcurrentHashMap<String, MutableList<IceCandidate>>()

    private fun drainQueuedCandidates(peerId: String, pc: PeerConnection, username: String? = null) {
        val candidatesToDrain = mutableListOf<IceCandidate>()
        val cleanId = peerId.trim().lowercase().removePrefix("@")

        queuedIceCandidates.remove(peerId)?.let { candidatesToDrain.addAll(it) }
        if (cleanId.isNotBlank() && cleanId != peerId) {
            queuedIceCandidates.remove(cleanId)?.let { candidatesToDrain.addAll(it) }
        }
        if (!username.isNullOrBlank()) {
            val cleanU = username.trim().lowercase().removePrefix("@")
            queuedIceCandidates.remove(username)?.let { candidatesToDrain.addAll(it) }
            if (cleanU != username) {
                queuedIceCandidates.remove(cleanU)?.let { candidatesToDrain.addAll(it) }
            }
        }
        _activeCallPartner.value?.trim()?.lowercase()?.removePrefix("@")?.let { partner ->
            if (partner.isNotBlank()) queuedIceCandidates.remove(partner)?.let { candidatesToDrain.addAll(it) }
        }
        _activeCallPartnerUsername.value?.trim()?.lowercase()?.removePrefix("@")?.let { partnerU ->
            if (partnerU.isNotBlank()) queuedIceCandidates.remove(partnerU)?.let { candidatesToDrain.addAll(it) }
        }

        // Drain any partial matching keys
        val otherKeys = queuedIceCandidates.keys().toList().filter { key ->
            key.contains(cleanId) || cleanId.contains(key)
        }
        for (k in otherKeys) {
            queuedIceCandidates.remove(k)?.let { candidatesToDrain.addAll(it) }
        }

        if (candidatesToDrain.isNotEmpty()) {
            Log.d(TAG, "Draining ${candidatesToDrain.size} queued ICE candidates for peer: $peerId ($username)")
            for (cand in candidatesToDrain) {
                try {
                    pc.addIceCandidate(cand)
                    Log.d(TAG, "WebRTC successfully added drained ICE candidate: ${cand.sdpMid}")
                } catch (e: Exception) {
                    Log.e(TAG, "Error adding drained ICE candidate for peer $peerId: ${e.message}")
                }
            }
        }
    }

    // Dynamic ICE Servers fetched from Cloudflare Calls TURN (/api/turn-credentials)
    @Volatile
    private var dynamicIceServers: List<PeerConnection.IceServer>? = null
    @Volatile
    private var lastTurnFetchTimestampMs: Long = 0L

    // ICE servers: Resilient public STUN servers and Cloudflare Anycast TURN servers (UDP prioritized first, TCP fallback)
    private val fallbackIceServers by lazy {
        listOf(
            // STUN Servers
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer(),

            // OpenRelay Public TURN Relay Servers (UDP prioritized first, TCP fallback)
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:80")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443?transport=tcp")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turns:openrelay.metered.ca:443?transport=tcp")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer()
        )
    }

    private fun parseIceServersFromJson(jsonStr: String): List<PeerConnection.IceServer> {
        val result = mutableListOf<PeerConnection.IceServer>()
        try {
            val root = JSONObject(jsonStr)
            val arr = root.optJSONArray("iceServers") ?: root.optJSONArray("ice_servers") ?: return emptyList()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val username = obj.optString("username").takeIf { it.isNotBlank() }
                val credential = obj.optString("credential").takeIf { it.isNotBlank() }
                    ?: obj.optString("password").takeIf { it.isNotBlank() }

                val urlList = mutableListOf<String>()
                val urlsObj = obj.opt("urls")
                if (urlsObj is JSONArray) {
                    for (u in 0 until urlsObj.length()) {
                        val uStr = urlsObj.optString(u)
                        if (uStr.isNotBlank()) urlList.add(uStr)
                    }
                } else if (urlsObj is String && urlsObj.isNotBlank()) {
                    urlList.add(urlsObj)
                } else {
                    val singleUrl = obj.optString("url")
                    if (singleUrl.isNotBlank()) urlList.add(singleUrl)
                }

                for (url in urlList) {
                    try {
                        val builder = PeerConnection.IceServer.builder(url)
                        if (!username.isNullOrBlank()) {
                            builder.setUsername(username)
                        }
                        if (!credential.isNullOrBlank()) {
                            builder.setPassword(credential)
                        }
                        result.add(builder.createIceServer())
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipping invalid ICE server url '$url': ${e.message}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing ICE servers: ${e.message}")
        }
        // Only drop openrelay fallback if a dedicated primary TURN server (e.g. Cloudflare TURN) is available
        val hasPrimaryTurn = result.any { srv ->
            srv.urls.any { u -> (u.startsWith("turn:") || u.startsWith("turns:")) && !u.contains("openrelay.metered.ca", ignoreCase = true) }
        }
        val filtered = if (hasPrimaryTurn) {
            result.filterNot { srv -> srv.urls.any { u -> u.contains("openrelay.metered.ca", ignoreCase = true) } }
        } else {
            result
        }
        // Prioritize STUN / UDP candidates first, then TURN UDP, then TURN TCP/TLS
        return filtered.sortedByDescending { server ->
            val isOpenRelay = server.urls.any { it.contains("openrelay.metered.ca", ignoreCase = true) }
            val isUdp = server.urls.any { u -> u.contains("transport=udp", ignoreCase = true) || (!u.contains("transport=tcp") && !u.startsWith("turns:")) }
            (if (!isOpenRelay) 2 else 0) + (if (isUdp) 1 else 0)
        }
    }

    suspend fun fetchTurnCredentials(): List<PeerConnection.IceServer> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val currentCached = dynamicIceServers
        if (currentCached != null && (now - lastTurnFetchTimestampMs) < 120_000L) {
            return@withContext currentCached
        }

        val candidateBases = try {
            ConnectoNetworkConfig.getCandidateBases()
        } catch (_: Throwable) {
            listOf(ConnectoNetworkConfig.activeBaseUrl)
        }

        for (base in candidateBases) {
            val urlStr = "${base.trimEnd('/')}/api/turn-credentials"
            var conn: java.net.HttpURLConnection? = null
            try {
                val url = java.net.URL(urlStr)
                conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                    if (this is javax.net.ssl.HttpsURLConnection) {
                        ConnectoNetworkHelper.patchedSslSocketFactory?.let { factory ->
                            sslSocketFactory = factory
                        }
                    }
                    requestMethod = "POST"
                    connectTimeout = 3000
                    readTimeout = 3000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { os ->
                    os.write("{}".toByteArray(Charsets.UTF_8))
                }
                val code = conn.responseCode
                if (code in 200..299) {
                    val respBody = conn.inputStream.bufferedReader().use { it.readText() }
                    if (respBody.isNotBlank()) {
                        val parsed = parseIceServersFromJson(respBody)
                        if (parsed.isNotEmpty()) {
                            Log.d(TAG, "Successfully fetched ${parsed.size} dynamic Cloudflare TURN ICE servers from $urlStr")
                            dynamicIceServers = parsed
                            lastTurnFetchTimestampMs = now
                            return@withContext parsed
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed fetching TURN credentials from $urlStr: ${e.message}")
            } finally {
                conn?.disconnect()
            }
        }

        return@withContext dynamicIceServers ?: fallbackIceServers
    }

    private fun getRtcConfig(): PeerConnection.RTCConfiguration {
        val activeServers = dynamicIceServers?.takeIf { it.isNotEmpty() } ?: fallbackIceServers
        return PeerConnection.RTCConfiguration(activeServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            iceCandidatePoolSize = 4
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            iceTransportsType = PeerConnection.IceTransportsType.ALL
        }
    }

    /** Mangle SDP to enforce low-latency, crystal-clear Opus parameters with Forward Error Correction. */
    private fun mangleSdpForLowLatency(sdp: String): String {
        val lines = sdp.lines().toMutableList()
        var opusPayload: String? = null
        for (line in lines) {
            val m = Regex("""a=rtpmap:(\d+) opus/48000""").find(line)
            if (m != null) { opusPayload = m.groupValues[1]; break }
        }
        val targetPayload = opusPayload ?: "111"
        val fmtpPrefix = "a=fmtp:$targetPayload"
        val opusParams = "minptime=10; ptime=20; useinbandfec=1; usedtx=0; maxaveragebitrate=64000; stereo=0; cbr=1"
        val hasFmtp = lines.any { it.startsWith(fmtpPrefix) }
        val result = mutableListOf<String>()
        for (line in lines) {
            when {
                line.startsWith(fmtpPrefix) ->
                    result.add("$fmtpPrefix $opusParams")
                !hasFmtp && line.startsWith("a=rtpmap:$targetPayload") -> {
                    result.add(line)
                    result.add("$fmtpPrefix $opusParams")
                }
                else -> result.add(line)
            }
        }
        if (!hasFmtp && !lines.any { it.startsWith("a=rtpmap:$targetPayload") }) {
            result.add("a=rtpmap:111 opus/48000/2")
            result.add("a=fmtp:111 $opusParams")
        }
        return result.joinToString("\r\n") + "\r\n"
    }

    @Volatile
    private var isWebRtcInitialized = false

    private fun initWebRtcFactory(context: Context) {
        if (peerConnectionFactory != null) return
        synchronized(this) {
            if (peerConnectionFactory != null) return
            try {
                if (!isWebRtcInitialized) {
                    val initOptions = PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                    PeerConnectionFactory.initialize(initOptions)
                    isWebRtcInitialized = true
                }

            val hasAec = try { JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported() } catch (_: Throwable) { false }
            val hasNs = try { JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported() } catch (_: Throwable) { false }

            val admBuilder = JavaAudioDeviceModule.builder(context.applicationContext)
                .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)

            admBuilder.setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                    Log.e(TAG, "WebRTC AudioRecord Init Error: $errorMessage")
                }
                override fun onWebRtcAudioRecordStartError(errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?, errorMessage: String?) {
                    Log.e(TAG, "WebRTC AudioRecord Start Error: $errorCode - $errorMessage")
                }
                override fun onWebRtcAudioRecordError(errorMessage: String?) {
                    Log.e(TAG, "WebRTC AudioRecord Error: $errorMessage")
                }
            })

            admBuilder.setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                    Log.e(TAG, "WebRTC AudioTrack Init Error: $errorMessage")
                }
                override fun onWebRtcAudioTrackStartError(errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?, errorMessage: String?) {
                    Log.e(TAG, "WebRTC AudioTrack Start Error: $errorCode - $errorMessage")
                }
                override fun onWebRtcAudioTrackError(errorMessage: String?) {
                    Log.e(TAG, "WebRTC AudioTrack Error: $errorMessage")
                }
            })

            try {
                admBuilder.setSamplesReadyCallback { samples ->
                    try {
                        val data = samples.data
                        if (data.isNotEmpty() && !_isMuted.value) {
                            if (_isVoiceIsolationEnabled.value) {
                                applyVoiceIsolationDsp(data, data.size)
                            }
                            var sum = 0.0
                            val shortsCount = data.size / 2
                            for (i in 0 until shortsCount) {
                                val low = data[i * 2].toInt() and 0xFF
                                val high = data[i * 2 + 1].toInt()
                                val sample = (high shl 8) or low
                                sum += sample * sample
                            }
                            val rms = if (shortsCount > 0) Math.sqrt(sum / shortsCount) else 0.0
                            val rawAmp = (rms / 16000.0).toFloat()
                            val normalized = if (rawAmp.isNaN() || rawAmp.isInfinite()) 0f else rawAmp.coerceIn(0f, 1f)
                            _liveAudioAmplitude.value = normalized
                            // Zero local audio loopback: Never route mic data directly to local speakers/audioTrack
                        } else {
                            _liveAudioAmplitude.value = 0f
                        }
                    } catch (_: Throwable) {}
                }
            } catch (t: Throwable) {
                Log.w(TAG, "SamplesReadyCallback not supported: ${t.message}")
            }

            val adm = admBuilder.createAudioDeviceModule()
            val eglCtx = getEglBaseContext()
            val options = PeerConnectionFactory.Options()
            val factoryBuilder = PeerConnectionFactory.builder()
                .setOptions(options)
                .setAudioDeviceModule(adm)
            if (eglCtx != null) {
                factoryBuilder
                    .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglCtx, true, true))
                    .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglCtx))
            }
            peerConnectionFactory = factoryBuilder.createPeerConnectionFactory()
            Log.d(TAG, "PeerConnectionFactory initialized successfully with JavaAudioDeviceModule (AEC=$hasAec, NS=$hasNs)")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize PeerConnectionFactory: ${t.message}", t)
        }
        }
    }

    private fun createAudioConstraints(voiceIsolationEnabled: Boolean = true): MediaConstraints {
        return MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("echoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("noiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("autoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("channelCount", "1"))
            mandatory.add(MediaConstraints.KeyValuePair("sampleRate", "48000"))
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation2", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl2", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression2", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googTypingNoiseDetection", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAudioMirroring", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("highpassFilter", "true"))
        }
    }

    fun preWarmAudio() {
        startNewWebRtcSession()
        val ctx = appContext ?: return
        scope.launch(webrtcDispatcher) {
            try {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    applyAudioSettingsForCall()
                    initWebRtcFactory(ctx)
                    startLocalAudio()
                    Log.d(TAG, "Audio pre-warmed asynchronously: AudioDeviceModule and local audio track ready")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "preWarmAudio error: ${t.message}")
            }
        }
    }

    private fun startLocalAudio() {
        val context = appContext ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Cannot start local WebRTC audio: RECORD_AUDIO permission missing")
            return
        }

        // Critical Android Timing Order: Switch AudioManager.mode = MODE_IN_COMMUNICATION and request voice focus
        // strictly before initializing WebRTC mic capture (createAudioSource / createAudioTrack)
        applyAudioSettingsForCall()

        if (peerConnectionFactory == null) {
            initWebRtcFactory(context)
        }
        val factory = peerConnectionFactory ?: return
        if (localAudioTrack != null) return

        try {
            val audioConstraints = createAudioConstraints(_isVoiceIsolationEnabled.value)
            val source = factory.createAudioSource(audioConstraints)
            localAudioSource = source
            val track = factory.createAudioTrack("ARDAMSa0", source)
            track.setEnabled(!_isMuted.value)
            localAudioTrack = track
            Log.d(TAG, "WebRTC local audio track created (enabled=${!_isMuted.value}, voiceIsolation=${_isVoiceIsolationEnabled.value})")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to create local WebRTC audio track: ${t.message}", t)
        }
    }

    private fun ensureLocalAudioTrackAttached(pc: PeerConnection) {
        if (pcsWithLocalTrack.contains(pc)) {
            localAudioTrack?.setEnabled(!_isMuted.value)
            return
        }
        if (localAudioTrack == null) {
            startLocalAudio()
        }
        localAudioTrack?.let { track ->
            track.setEnabled(!_isMuted.value)
            try {
                pc.addTrack(track, listOf("ARDAMS"))
                pcsWithLocalTrack.add(pc)
                Log.d(TAG, "Attached local audio track (${track.id()}) to PeerConnection (enabled=${track.enabled()})")
            } catch (e: IllegalStateException) {
                Log.w(TAG, "RtpSender disposed during addTrack: ${e.message}")
            } catch (e: Exception) {
                Log.e(TAG, "Failed adding local audio track: ${e.message}")
            }
        }
        if (_isLocalVideoEnabled.value && isAdminVideoAllowedForActiveCall()) {
            ensureLocalVideoTrackAttached(pc)
        }
    }

    private fun isAdminVideoAllowedForActiveCall(): Boolean {
        val partner = _activeCallPartnerUsername.value ?: _incomingCall.value?.callerUsername ?: return false
        return com.example.connecto.security.ScreenSecurityManager.isAdminPair(partner, appContext)
    }

    private fun startLocalVideo() {
        if (!isAdminVideoAllowedForActiveCall()) return
        val ctx = appContext ?: return
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "startLocalVideo skipped: CAMERA permission not granted")
            return
        }
        if (localVideoTrackInstance != null) {
            localVideoTrackInstance?.setEnabled(true)
            _localVideoTrack.value = localVideoTrackInstance
            return
        }
        try {
            initWebRtcFactory(ctx)
            val factory = peerConnectionFactory ?: return
            val eglCtx = getEglBaseContext() ?: return
            val enumerator = Camera2Enumerator(ctx)
            val deviceNames = enumerator.deviceNames
            val frontCam = deviceNames.firstOrNull { enumerator.isFrontFacing(it) } ?: deviceNames.firstOrNull() ?: return
            val capturer = enumerator.createCapturer(frontCam, null) ?: return
            videoCapturer = capturer
            val texHelper = SurfaceTextureHelper.create("ConnectoVideoCapture", eglCtx)
            surfaceTextureHelper = texHelper
            val vSource = factory.createVideoSource(capturer.isScreencast)
            localVideoSource = vSource
            capturer.initialize(texHelper, ctx, vSource.capturerObserver)
            capturer.startCapture(720, 1280, 30)
            val vTrack = factory.createVideoTrack("ARDAMSv0", vSource)
            vTrack.setEnabled(true)
            localVideoTrackInstance = vTrack
            _localVideoTrack.value = vTrack
            Log.d(TAG, "WebRTC local video track started ($frontCam)")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start local video: ${t.message}", t)
        }
    }

    private fun ensureLocalVideoTrackAttached(pc: PeerConnection) {
        if (!isAdminVideoAllowedForActiveCall()) return
        if (pcsWithLocalVideoTrack.contains(pc)) {
            localVideoTrackInstance?.setEnabled(_isLocalVideoEnabled.value)
            return
        }
        if (localVideoTrackInstance == null && _isLocalVideoEnabled.value) {
            startLocalVideo()
        }
        localVideoTrackInstance?.let { vTrack ->
            vTrack.setEnabled(_isLocalVideoEnabled.value)
            try {
                pc.addTrack(vTrack, listOf("ARDAMS"))
                pcsWithLocalVideoTrack.add(pc)
                Log.d(TAG, "Attached local video track (${vTrack.id()}) to PeerConnection")
            } catch (t: Throwable) {
                Log.w(TAG, "Failed adding local video track: ${t.message}")
            }
        }
    }

    fun toggleVideo() {
        if (!isAdminVideoAllowedForActiveCall()) {
            _isVideoCall.value = false
            _isLocalVideoEnabled.value = false
            return
        }
        val next = !_isLocalVideoEnabled.value
        _isLocalVideoEnabled.value = next
        if (next) _isVideoCall.value = true
        scope.launch(webrtcDispatcher) {
            try {
                if (next) {
                    startLocalVideo()
                    for ((peerId, pc) in peerConnections) {
                        if (!disposedPcs.contains(pc) && !pcsWithLocalVideoTrack.contains(pc)) {
                            ensureLocalVideoTrackAttached(pc)
                            initiateWebRtcOffer(peerId)
                        }
                    }
                } else {
                    localVideoTrackInstance?.setEnabled(false)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "toggleVideo error: ${t.message}")
            }
        }
    }

    fun switchCamera() {
        if (!isAdminVideoAllowedForActiveCall()) return
        try {
            videoCapturer?.switchCamera(null)
        } catch (t: Throwable) {
            Log.w(TAG, "switchCamera error: ${t.message}")
        }
    }

    private fun getOrCreatePeerConnection(peerId: String): PeerConnection? {
        synchronized(webRtcTeardownLock) {
            val existing = peerConnections[peerId]
            if (existing != null) {
                if (!disposedPcs.contains(existing)) {
                    val sig = try { existing.signalingState() } catch (_: Throwable) { null }
                    if (sig != null && sig != PeerConnection.SignalingState.CLOSED) {
                        return existing
                    }
                }
                try {
                    disposedPcs.add(existing)
                    peerConnections.remove(peerId)
                    pcsWithLocalTrack.remove(existing)
                    existing.close()
                    existing.dispose()
                } catch (_: Throwable) {}
            }
            val ctx = appContext ?: return null
            if (peerConnectionFactory == null) {
                initWebRtcFactory(ctx)
            }
            val factory = peerConnectionFactory ?: return null
            startLocalAudio()

            val rtcConfig = getRtcConfig()
            var pcRef: PeerConnection? = null
            val sessionToken = currentSessionToken
            val observer = object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    if (sessionToken != currentSessionToken || isWebRtcDisposed) return
                    val currentPc = pcRef
                    if (currentPc != null && disposedPcs.contains(currentPc)) return
                    val roomId = _activeRoomId.value ?: return
                    Log.d(TAG, "WebRTC ICE candidate generated for peer: $peerId (${candidate.sdpMid})")
                    try {
                        val candObj = JSONObject().apply {
                            put("candidate", candidate.sdp)
                            put("sdpMid", candidate.sdpMid)
                            put("sdpMLineIndex", candidate.sdpMLineIndex)
                        }
                        val msg = JSONObject().apply {
                            put("type", "voice_ice_candidate")
                            put("action", "call:ice-candidate")
                            put("channel_id", roomId)
                            put("room_id", roomId)
                            put("call_id", roomId)
                            put("target_user_id", peerId)
                            put("target", peerId)
                            put("target_user", peerId)
                            put("candidate", candObj)
                        }
                        sendWsMessage(msg)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed sending ICE candidate: ${e.message}")
                    }
                }

                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                    if (sessionToken != currentSessionToken || isWebRtcDisposed) return
                    val currentPc = pcRef
                    if (currentPc != null && disposedPcs.contains(currentPc)) return
                    Log.d(TAG, "WebRTC ICE connection state for peer $peerId: $newState")
                    when (newState) {
                        PeerConnection.IceConnectionState.CONNECTED, PeerConnection.IceConnectionState.COMPLETED -> {
                            iceDisconnectJobs.remove(peerId)?.cancel()
                            _reconnectingPeers.value = _reconnectingPeers.value - peerId
                            updateParticipantReconnectingState(peerId, false)
                            _callState.value = CallState.CONNECTED
                            startStatsPolling(peerId)
                            // Keep fallback AudioRecord running until WebRTC RTP audio is verified flowing in stats polling
                            Log.d(TAG, "WebRTC connected; monitoring stats to verify RTP audio flow before transferring mic")
                        }
                        PeerConnection.IceConnectionState.DISCONNECTED -> {
                            iceDisconnectJobs.remove(peerId)?.cancel()
                            val disconnectJob = scope.launch(webrtcDispatcher) {
                                delay(1500L)
                                val livePc = peerConnections[peerId]
                                if (livePc != null && livePc.iceConnectionState() == PeerConnection.IceConnectionState.DISCONNECTED) {
                                    Log.w(TAG, "Peer $peerId disconnected > 1500ms; automatically triggering ICE restart")
                                    _reconnectingPeers.value = _reconnectingPeers.value + peerId
                                    updateParticipantReconnectingState(peerId, true)
                                    triggerIceRestart(peerId, livePc)
                                }
                            }
                            iceDisconnectJobs[peerId] = disconnectJob
                        }
                        PeerConnection.IceConnectionState.FAILED -> {
                            iceDisconnectJobs.remove(peerId)?.cancel()
                            Log.w(TAG, "Peer $peerId ICE failed; triggering automatic ICE restart and activating audio fallback")
                            _reconnectingPeers.value = _reconnectingPeers.value + peerId
                            if (_callState.value == CallState.CONNECTED) {
                                startAudioHardware()
                            }
                            val livePc = peerConnections[peerId]
                            if (livePc != null) {
                                updateParticipantReconnectingState(peerId, true)
                                triggerIceRestart(peerId, livePc)
                            }
                        }
                        PeerConnection.IceConnectionState.CLOSED -> {
                            iceDisconnectJobs.remove(peerId)?.cancel()
                            _reconnectingPeers.value = _reconnectingPeers.value - peerId
                            updateParticipantReconnectingState(peerId, false)
                            Log.d(TAG, "WebRTC ICE connection closed for peer $peerId")
                        }
                        else -> {}
                    }
                }

                override fun onIceConnectionReceivingChange(receiving: Boolean) {}

                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState) {
                    Log.d(TAG, "WebRTC ICE gathering state for peer $peerId: $newState")
                }

                override fun onSignalingChange(newState: PeerConnection.SignalingState) {
                    Log.d(TAG, "WebRTC signaling state for peer $peerId: $newState")
                }

                override fun onAddStream(stream: MediaStream) {
                    if (sessionToken != currentSessionToken || isWebRtcDisposed) return
                    val currentPc = pcRef
                    if (currentPc != null && disposedPcs.contains(currentPc)) return
                    applyAudioSettingsForCall()
                    Log.d(TAG, "WebRTC onAddStream from peer $peerId: ${stream.audioTracks.size} audio tracks")
                    for (audioTrack in stream.audioTracks) {
                        try {
                            audioTrack.setEnabled(true)
                            audioTrack.setVolume(1.0)
                        } catch (_: Throwable) {}
                    }
                }

                override fun onRemoveStream(stream: MediaStream) {
                    Log.d(TAG, "WebRTC onRemoveStream from peer $peerId")
                }

                override fun onDataChannel(dataChannel: DataChannel) {}

                override fun onRenegotiationNeeded() {
                    Log.d(TAG, "WebRTC renegotiation needed for peer $peerId")
                }

                override fun onAddTrack(receiver: RtpReceiver, mediaStreams: Array<out MediaStream>) {
                    if (sessionToken != currentSessionToken || isWebRtcDisposed) return
                    val currentPc = pcRef
                    if (currentPc != null && disposedPcs.contains(currentPc)) return
                    applyAudioSettingsForCall()
                    try {
                        val track = receiver.track()
                        Log.d(TAG, "WebRTC onAddTrack from peer $peerId, kind=${track?.kind()}")
                        if (track is RtcAudioTrack) {
                            try {
                                track.setEnabled(true)
                                track.setVolume(1.0)
                            } catch (_: Throwable) {}
                        } else if (track is VideoTrack && isAdminVideoAllowedForActiveCall()) {
                            try {
                                track.setEnabled(true)
                                _remoteVideoTrack.value = track
                                _isVideoCall.value = true
                            } catch (_: Throwable) {}
                        }
                    } catch (e: IllegalStateException) {
                        Log.w(TAG, "RtpReceiver disposed in onAddTrack: ${e.message}")
                    } catch (t: Throwable) {
                        Log.e(TAG, "Error in onAddTrack: ${t.message}")
                    }
                    for (stream in mediaStreams) {
                        for (audioTrack in stream.audioTracks) {
                            try {
                                audioTrack.setEnabled(true)
                                audioTrack.setVolume(1.0)
                            } catch (_: Throwable) {}
                        }
                    }
                }
            }

            val pc = factory.createPeerConnection(rtcConfig, observer) ?: return null
            pcRef = pc
            ensureLocalAudioTrackAttached(pc)
            peerConnections[peerId] = pc
            Log.d(TAG, "WebRTC PeerConnection registered for peer: $peerId")
            return pc
        }
    }

    fun initiateWebRtcOffer(peerId: String) {
        val sessionToken = currentSessionToken
        scope.launch(webrtcDispatcher) {
            if (sessionToken != currentSessionToken || isWebRtcDisposed) return@launch
            try {
                val pc = getOrCreatePeerConnection(peerId) ?: return@launch
                ensureLocalAudioTrackAttached(pc)
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (_isVideoCall.value || isAdminVideoAllowedForActiveCall()) "true" else "false"))
                }
                pc.createOffer(object : SdpObserver {
                    override fun onCreateSuccess(sessionDescription: SessionDescription) {
                        if (sessionToken != currentSessionToken || isWebRtcDisposed || disposedPcs.contains(pc)) return
                        try {
                            val mangledSdp = mangleSdpForLowLatency(sessionDescription.description)
                            val mangledDesc = SessionDescription(sessionDescription.type, mangledSdp)
                            pc.setLocalDescription(object : SdpObserver {
                                override fun onSetSuccess() {
                                    if (sessionToken != currentSessionToken || isWebRtcDisposed) return
                                    val roomId = _activeRoomId.value ?: return
                                    Log.d(TAG, "WebRTC Offer created and local description set for peer: $peerId")
                                    val offerMsg = JSONObject().apply {
                                        put("type", "voice_offer")
                                        put("action", "call:offer")
                                        put("channel_id", roomId)
                                        put("room_id", roomId)
                                        put("call_id", roomId)
                                        put("target_user_id", peerId)
                                        put("target", peerId)
                                        put("target_user", peerId)
                                        put("sdp", mangledSdp)
                                    }
                                    sendWsMessage(offerMsg)
                                }

                                override fun onSetFailure(s: String?) {
                                    Log.e(TAG, "WebRTC setLocalDescription failure: $s")
                                }

                                override fun onCreateSuccess(p0: SessionDescription?) {}
                                override fun onCreateFailure(p0: String?) {}
                            }, mangledDesc)
                        } catch (e: IllegalStateException) {
                            Log.w(TAG, "PeerConnection/RtpSender disposed in createOffer: ${e.message}")
                        } catch (t: Throwable) {
                            Log.e(TAG, "Error in setLocalDescription: ${t.message}")
                        }
                    }

                    override fun onSetSuccess() {}

                    override fun onCreateFailure(s: String?) {
                        Log.e(TAG, "WebRTC createOffer failure: $s")
                    }

                    override fun onSetFailure(p0: String?) {}
                }, constraints)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "PeerConnection disposed in initiateWebRtcOffer: ${e.message}")
            } catch (t: Throwable) {
                Log.e(TAG, "Error in initiateWebRtcOffer: ${t.message}", t)
            }
        }
    }

    fun triggerIceRestartWithRelay(peerId: String, pc: PeerConnection) {
        val sessionToken = currentSessionToken
        scope.launch(webrtcDispatcher) {
            if (sessionToken != currentSessionToken || isWebRtcDisposed) return@launch
            try {
                if (disposedPcs.contains(pc) || pc.signalingState() == PeerConnection.SignalingState.CLOSED) return@launch
                val relayConfig = getRtcConfig().apply {
                    iceTransportsType = PeerConnection.IceTransportsType.RELAY
                }
                try {
                    pc.setConfiguration(relayConfig)
                    Log.d(TAG, "Reconfigured PeerConnection for $peerId with IceTransportsType.RELAY")
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to setConfiguration to RELAY: ${t.message}")
                }
                triggerIceRestart(peerId, pc)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "PeerConnection disposed in triggerIceRestartWithRelay: ${e.message}")
            } catch (t: Throwable) {
                Log.e(TAG, "Error in triggerIceRestartWithRelay: ${t.message}", t)
            }
        }
    }

    fun triggerIceRestart(peerId: String, pc: PeerConnection) {
        val sessionToken = currentSessionToken
        scope.launch(webrtcDispatcher) {
            if (sessionToken != currentSessionToken || isWebRtcDisposed) return@launch
            try {
                if (disposedPcs.contains(pc) || pc.signalingState() == PeerConnection.SignalingState.CLOSED) return@launch
                ensureLocalAudioTrackAttached(pc)
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (_isVideoCall.value || isAdminVideoAllowedForActiveCall()) "true" else "false"))
                    mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
                }
                pc.createOffer(object : SdpObserver {
                    override fun onCreateSuccess(sessionDescription: SessionDescription) {
                        if (sessionToken != currentSessionToken || isWebRtcDisposed || disposedPcs.contains(pc)) return
                        try {
                            val mangledSdp = mangleSdpForLowLatency(sessionDescription.description)
                            val mangledDesc = SessionDescription(sessionDescription.type, mangledSdp)
                            pc.setLocalDescription(object : SdpObserver {
                                override fun onSetSuccess() {
                                    if (sessionToken != currentSessionToken || isWebRtcDisposed) return
                                    val roomId = _activeRoomId.value ?: return
                                    Log.d(TAG, "Zero-Drop WebRTC ICE restart offer dispatched for peer: $peerId")
                                    val offerMsg = JSONObject().apply {
                                        put("type", "voice_offer")
                                        put("action", "call:offer")
                                        put("channel_id", roomId)
                                        put("room_id", roomId)
                                        put("call_id", roomId)
                                        put("target_user_id", peerId)
                                        put("target", peerId)
                                        put("target_user", peerId)
                                        put("ice_restart", true)
                                        put("sdp", mangledSdp)
                                    }
                                    sendWsMessage(offerMsg)
                                }
                                override fun onSetFailure(s: String?) {
                                    Log.e(TAG, "WebRTC setLocalDescription for ICE restart failed: $s")
                                }
                                override fun onCreateSuccess(p0: SessionDescription?) {}
                                override fun onCreateFailure(p0: String?) {}
                            }, mangledDesc)
                        } catch (e: IllegalStateException) {
                            Log.w(TAG, "PeerConnection disposed calling setLocalDescription for ICE restart: ${e.message}")
                        } catch (t: Throwable) {
                            Log.e(TAG, "Exception calling setLocalDescription for ICE restart: ${t.message}")
                        }
                    }
                    override fun onCreateFailure(s: String?) {
                        Log.e(TAG, "WebRTC createOffer for ICE restart failed: $s")
                    }
                    override fun onSetSuccess() {}
                    override fun onSetFailure(p0: String?) {}
                }, constraints)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "PeerConnection disposed in triggerIceRestart: ${e.message}")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to execute triggerIceRestart for peer $peerId: ${t.message}", t)
            }
        }
    }

    fun handleWebRtcOffer(senderPeerId: String, sdpDescription: String) {
        val sessionToken = currentSessionToken
        scope.launch(webrtcDispatcher) {
            if (sessionToken != currentSessionToken || isWebRtcDisposed) return@launch
            try {
                val pc = getOrCreatePeerConnection(senderPeerId) ?: return@launch
                if (disposedPcs.contains(pc)) return@launch
                val sigState = try { pc.signalingState() } catch (_: IllegalStateException) { null } ?: return@launch
                if (sigState == PeerConnection.SignalingState.CLOSED) return@launch
                if (sigState != PeerConnection.SignalingState.STABLE && sigState != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) {
                    Log.w(TAG, "handleWebRtcOffer: ignoring offer from $senderPeerId in signalingState: $sigState")
                    return@launch
                }
                ensureLocalAudioTrackAttached(pc)
                val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdpDescription)
                pc.setRemoteDescription(object : SdpObserver {
                    override fun onSetSuccess() {
                        if (sessionToken != currentSessionToken || isWebRtcDisposed || disposedPcs.contains(pc)) return
                        remoteDescriptionReadyPcs.add(pc)
                        drainQueuedCandidates(senderPeerId, pc)
                        val constraints = MediaConstraints().apply {
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (_isVideoCall.value || isAdminVideoAllowedForActiveCall()) "true" else "false"))
                        }
                        try {
                            pc.createAnswer(object : SdpObserver {
                                override fun onCreateSuccess(sessionDescription: SessionDescription) {
                                    if (sessionToken != currentSessionToken || isWebRtcDisposed || disposedPcs.contains(pc)) return
                                    try {
                                        val mangledSdp = mangleSdpForLowLatency(sessionDescription.description)
                                        val mangledDesc = SessionDescription(sessionDescription.type, mangledSdp)
                                        pc.setLocalDescription(object : SdpObserver {
                                            override fun onSetSuccess() {
                                                if (sessionToken != currentSessionToken || isWebRtcDisposed) return
                                                val roomId = _activeRoomId.value ?: return
                                                Log.d(TAG, "WebRTC Answer created and local description set for peer: $senderPeerId")
                                                val answerMsg = JSONObject().apply {
                                                    put("type", "voice_answer")
                                                    put("action", "call:answer")
                                                    put("channel_id", roomId)
                                                    put("room_id", roomId)
                                                    put("call_id", roomId)
                                                    put("target_user_id", senderPeerId)
                                                    put("target", senderPeerId)
                                                    put("target_user", senderPeerId)
                                                    put("sdp", mangledSdp)
                                                }
                                                sendWsMessage(answerMsg)
                                            }

                                            override fun onSetFailure(s: String?) {
                                                Log.e(TAG, "WebRTC setLocalDescription for answer failure: $s")
                                            }

                                            override fun onCreateSuccess(p0: SessionDescription?) {}
                                            override fun onCreateFailure(p0: String?) {}
                                        }, mangledDesc)
                                    } catch (e: IllegalStateException) {
                                        Log.w(TAG, "PeerConnection/RtpSender disposed calling setLocalDescription for answer: ${e.message}")
                                    } catch (t: Throwable) {
                                        Log.e(TAG, "Exception calling setLocalDescription for answer: ${t.message}")
                                    }
                                }

                                override fun onCreateFailure(s: String?) {
                                    Log.e(TAG, "WebRTC createAnswer failure: $s")
                                }

                                override fun onSetSuccess() {}
                                override fun onSetFailure(p0: String?) {}
                            }, constraints)
                        } catch (e: IllegalStateException) {
                            Log.w(TAG, "PeerConnection disposed calling createAnswer: ${e.message}")
                        } catch (t: Throwable) {
                            Log.e(TAG, "Exception calling createAnswer: ${t.message}")
                        }
                    }

                    override fun onSetFailure(s: String?) {
                        Log.e(TAG, "WebRTC setRemoteDescription for offer failure: $s")
                    }

                    override fun onCreateSuccess(p0: SessionDescription?) {}
                    override fun onCreateFailure(p0: String?) {}
                }, remoteDesc)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "PeerConnection disposed in handleWebRtcOffer: ${e.message}")
            } catch (t: Throwable) {
                Log.e(TAG, "handleWebRtcOffer error: ${t.message}", t)
            }
        }
    }

    fun getPeerConnectionForPeer(peerId: String, senderUsername: String? = null): PeerConnection? {
        // 1. Direct exact key match
        peerConnections[peerId]?.let { if (!disposedPcs.contains(it)) return it }

        // 2. Exact match on senderUsername if provided
        if (!senderUsername.isNullOrBlank()) {
            peerConnections[senderUsername]?.let { if (!disposedPcs.contains(it)) return it }
            val cleanU = senderUsername.trim().lowercase().removePrefix("@")
            peerConnections[cleanU]?.let { if (!disposedPcs.contains(it)) return it }
        }

        // 3. Clean handle / case-insensitive search
        val cleanId = peerId.trim().lowercase().removePrefix("@")
        for ((key, pc) in peerConnections) {
            if (disposedPcs.contains(pc)) continue
            val cleanKey = key.trim().lowercase().removePrefix("@")
            if (cleanKey == cleanId || cleanKey.contains(cleanId) || cleanId.contains(cleanKey)) {
                return pc
            }
        }

        // 4. If 1:1 call partner matches
        val partner = _activeCallPartner.value?.trim()?.lowercase()?.removePrefix("@")
        if (partner != null && (partner == cleanId || (senderUsername != null && partner == senderUsername.trim().lowercase().removePrefix("@")))) {
            peerConnections[partner]?.let { if (!disposedPcs.contains(it)) return it }
            for ((key, pc) in peerConnections) {
                if (disposedPcs.contains(pc)) continue
                val cleanKey = key.trim().lowercase().removePrefix("@")
                if (cleanKey == partner) return pc
            }
        }

        // 5. In any 1:1 call, if there is exactly 1 valid non-disposed PeerConnection, it MUST be the remote party!
        val activePcs = peerConnections.values.filter { !disposedPcs.contains(it) }.distinct()
        if (activePcs.size == 1) {
            val singlePc = activePcs.firstOrNull()
            if (singlePc != null) {
                // Register alias for future instant O(1) lookups
                peerConnections[peerId] = singlePc
                if (!senderUsername.isNullOrBlank()) {
                    peerConnections[senderUsername] = singlePc
                }
                return singlePc
            }
        }

        return null
    }

    fun handleWebRtcAnswer(senderPeerId: String, sdpDescription: String, senderUsername: String? = null) {
        val sessionToken = currentSessionToken
        scope.launch(webrtcDispatcher) {
            if (sessionToken != currentSessionToken || isWebRtcDisposed) return@launch
            try {
                val pc = getPeerConnectionForPeer(senderPeerId, senderUsername) ?: run {
                    Log.w(TAG, "handleWebRtcAnswer: No PeerConnection found for $senderPeerId / $senderUsername (existing: ${peerConnections.keys()})")
                    return@launch
                }
                if (disposedPcs.contains(pc)) return@launch
                val sigState = try { pc.signalingState() } catch (_: IllegalStateException) { null } ?: return@launch
                if (sigState == PeerConnection.SignalingState.STABLE) {
                    Log.w(TAG, "handleWebRtcAnswer: Ignoring redundant answer for $senderPeerId: connection is already STABLE")
                    return@launch
                }
                if (sigState != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) {
                    Log.w(TAG, "handleWebRtcAnswer: Cannot set remote answer in state: $sigState")
                    return@launch
                }
                val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sdpDescription)
                pc.setRemoteDescription(object : SdpObserver {
                    override fun onSetSuccess() {
                        if (sessionToken != currentSessionToken || isWebRtcDisposed || disposedPcs.contains(pc)) return
                        Log.d(TAG, "WebRTC setRemoteDescription for answer succeeded from: $senderPeerId ($senderUsername)")
                        remoteDescriptionReadyPcs.add(pc)
                        drainQueuedCandidates(senderPeerId, pc, senderUsername)
                    }

                    override fun onSetFailure(s: String?) {
                        Log.e(TAG, "WebRTC setRemoteDescription for answer failed: $s")
                    }

                    override fun onCreateSuccess(p0: SessionDescription?) {}
                    override fun onCreateFailure(p0: String?) {}
                }, remoteDesc)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "PeerConnection disposed in handleWebRtcAnswer: ${e.message}")
            } catch (t: Throwable) {
                Log.e(TAG, "handleWebRtcAnswer error: ${t.message}", t)
            }
        }
    }

    fun handleWebRtcIceCandidate(senderPeerId: String, candObj: JSONObject, senderUsername: String? = null) {
        val sessionToken = currentSessionToken
        scope.launch(webrtcDispatcher) {
            if (sessionToken != currentSessionToken || isWebRtcDisposed) return@launch
            try {
                val sdpMid = candObj.optString("sdpMid", "0")
                val sdpMLineIndex = candObj.optInt("sdpMLineIndex", 0)
                val candidateSdp = candObj.optString("candidate")
                if (candidateSdp.isBlank()) return@launch
                val iceCandidate = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)

                val pc = getPeerConnectionForPeer(senderPeerId, senderUsername)
                if (pc != null && isRemoteDescriptionReady(pc)) {
                    drainQueuedCandidates(senderPeerId, pc, senderUsername)
                    try {
                        pc.addIceCandidate(iceCandidate)
                        Log.d(TAG, "WebRTC added live ICE candidate from: $senderPeerId ($senderUsername)")
                    } catch (e: IllegalStateException) {
                        Log.w(TAG, "PeerConnection disposed in addIceCandidate: ${e.message}")
                    } catch (t: Throwable) {
                        Log.w(TAG, "Failed adding live ICE candidate: ${t.message}")
                    }
                } else {
                    val key = (senderUsername?.ifBlank { null } ?: senderPeerId).trim().lowercase().removePrefix("@")
                    val list = queuedIceCandidates.getOrPut(key) { java.util.Collections.synchronizedList(mutableListOf()) }
                    list.add(iceCandidate)
                    Log.d(TAG, "WebRTC queued ICE candidate for $key (remoteDesc pending, total queued=${list.size})")
                }
            } catch (e: Exception) {
                Log.e(TAG, "WebRTC error processing ICE candidate: ${e.message}")
            }
        }
    }

    private fun startStatsPolling(peerId: String) {
        val sessionToken = currentSessionToken
        statsJob?.cancel()
        statsJob = scope.launch(webrtcDispatcher) {
            val connectedSinceMs = System.currentTimeMillis()
            while (isActive && sessionToken == currentSessionToken && !isWebRtcDisposed) {
                delay(2000)
                if (sessionToken != currentSessionToken || isWebRtcDisposed) break
                val pc = peerConnections[peerId] ?: break
                if (disposedPcs.contains(pc)) break
                try {
                    val sig = try { pc.signalingState() } catch (_: IllegalStateException) { null }
                    if (sig == null || sig == PeerConnection.SignalingState.CLOSED) break
                    pc.getStats { report ->
                        if (!isActive || sessionToken != currentSessionToken || isWebRtcDisposed || disposedPcs.contains(pc)) return@getStats
                        try {
                            val innerSig = try { pc.signalingState() } catch (_: IllegalStateException) { null }
                            if (innerSig == null || innerSig == PeerConnection.SignalingState.CLOSED) return@getStats
                            var rttMs = 0.0
                            var jitterMs = 0.0
                            var packetsLost = 0
                            var packetsReceived = 0
                            var packetsSent = 0
                            var bytesReceived = 0L
                            var candidateType = "unknown"
                            var protocol = "udp"
                            var jbDelaySec = 0.0
                            var jbEmittedCount = 0L

                            for (stats in report.statsMap.values) {
                                when (stats.type) {
                                    "outbound-rtp" -> {
                                        val tx = (stats.members["packetsSent"] as? Long)?.toInt()
                                            ?: (stats.members["packetsSent"] as? Int)
                                        if (tx != null) packetsSent = tx
                                    }
                                    "remote-inbound-rtp" -> {
                                        (stats.members["roundTripTime"] as? Double)?.let { if (rttMs == 0.0) rttMs = it * 1000 }
                                        (stats.members["jitter"] as? Double)?.let { jitterMs = it * 1000 }
                                        (stats.members["packetsLost"] as? Int)?.let { packetsLost = it }
                                    }
                                    "inbound-rtp" -> {
                                        val rx = (stats.members["packetsReceived"] as? Long)?.toInt()
                                            ?: (stats.members["packetsReceived"] as? Int)
                                        if (rx != null) packetsReceived = rx
                                        val bytesRx = (stats.members["bytesReceived"] as? Long)
                                            ?: (stats.members["bytesReceived"] as? Int)?.toLong()
                                            ?: (stats.members["bytesReceived"] as? Double)?.toLong()
                                            ?: 0L
                                        bytesReceived += bytesRx
                                        if (packetsLost == 0) {
                                            (stats.members["packetsLost"] as? Int)?.let { packetsLost = it }
                                        }
                                        if (jitterMs == 0.0) {
                                            (stats.members["jitter"] as? Double)?.let { jitterMs = it * 1000 }
                                        }
                                        (stats.members["jitterBufferDelay"] as? Double)?.let {
                                            jbDelaySec = it
                                        }
                                        val emitted = (stats.members["jitterBufferEmittedCount"] as? Long)
                                            ?: (stats.members["jitterBufferEmittedCount"] as? Int)?.toLong()
                                            ?: (stats.members["jitterBufferEmittedCount"] as? Double)?.toLong()
                                        if (emitted != null && emitted > 0) {
                                            jbEmittedCount = emitted
                                        }
                                    }
                                    "candidate-pair" -> {
                                        val nominated = stats.members["nominated"] as? Boolean ?: false
                                        val state = stats.members["state"] as? String
                                        if (nominated || state == "succeeded" || (state == "in-progress" && candidateType == "unknown")) {
                                            val currentRtt = (stats.members["currentRoundTripTime"] as? Double)
                                                ?: (stats.members["roundTripTime"] as? Double)
                                            if (currentRtt != null) {
                                                rttMs = currentRtt * 1000
                                            }
                                            val localId = stats.members["localCandidateId"] as? String
                                            if (localId != null) {
                                                val localStats = report.statsMap[localId]
                                                candidateType = (localStats?.members?.get("candidateType") as? String) ?: candidateType
                                                val proto = (localStats?.members?.get("protocol") as? String)
                                                    ?: (localStats?.members?.get("relayProtocol") as? String)
                                                if (!proto.isNullOrBlank()) {
                                                    protocol = proto.lowercase()
                                                }
                                            }
                                        }
                                    }
                                    "local-candidate" -> {
                                        val proto = (stats.members["protocol"] as? String)
                                        if (!proto.isNullOrBlank() && protocol == "udp") {
                                            protocol = proto.lowercase()
                                        }
                                    }
                                }
                            }
                            val calculatedJitterBufMs = if (jbEmittedCount > 0L && jbDelaySec > 0.0) {
                                (jbDelaySec / jbEmittedCount) * 1000.0
                            } else {
                                jitterMs
                            }
                            val totalPackets = packetsReceived + packetsLost
                            val lossPct = if (totalPackets > 0) (packetsLost.toDouble() / totalPackets) * 100.0 else (if (packetsLost > 0) 5.0 else 0.0)
                            val iceState = pc.iceConnectionState()
                            val iceStr = when (iceState) {
                                PeerConnection.IceConnectionState.CONNECTED -> "connected"
                                PeerConnection.IceConnectionState.COMPLETED -> "completed"
                                PeerConnection.IceConnectionState.CHECKING -> "checking"
                                PeerConnection.IceConnectionState.FAILED -> "failed"
                                PeerConnection.IceConnectionState.DISCONNECTED -> "disconnected"
                                PeerConnection.IceConnectionState.CLOSED -> "closed"
                                else -> "checking"
                            }
                            val dto = CallStatsDto(
                                roundTripTimeMs = rttMs,
                                jitterMs = jitterMs,
                                packetsLost = packetsLost,
                                packetsReceived = packetsReceived,
                                packetLossPct = lossPct,
                                candidateType = candidateType,
                                iceConnectionState = iceStr,
                                packetsSent = packetsSent,
                                bytesReceived = bytesReceived,
                                micActive = !_isMuted.value,
                                protocol = protocol,
                                jitterBufferMs = calculatedJitterBufMs
                            )
                            _callStats.value = dto
                            Log.d(TAG, "WebRTC stats: proto=$protocol RTT=${rttMs.toInt()}ms jitterBuf=${calculatedJitterBufMs.toInt()}ms loss=$packetsLost lossPct=${String.format(Locale.US, "%.1f", lossPct)}% candidate=$candidateType bytesRx=$bytesReceived")

                            // Smooth mic & playout handover: stop BOTH fallback AudioRecord and fallback AudioTrack once WebRTC RTP audio is verified flowing
                            if (!_activeCallTitle.value.contains("Echo", ignoreCase = true) && bytesReceived > 3000L && packetsReceived > 15) {
                                if (isRecordingActive) {
                                    Log.i(TAG, "WebRTC audio media verified active (bytesRx=$bytesReceived, packetsRx=$packetsReceived); cleanly transferring mic & playout to WebRTC P2P")
                                    stopFallbackAudioRecordOnly()
                                }
                                if (isPlayoutThreadRunning || audioTrack != null) {
                                    stopFallbackAudioTrackOnly()
                                }
                            }

                            // Auto-Recovery Diagnostic Fallback:
                            // If connected for >= 3 seconds (iceConnectionState == CONNECTED) but bytesReceived == 0,
                            // automatically trigger a single restartIce() with IceTransportsType.RELAY
                            val connectedDuration = System.currentTimeMillis() - connectedSinceMs
                            if ((iceState == PeerConnection.IceConnectionState.CONNECTED || iceState == PeerConnection.IceConnectionState.COMPLETED) &&
                                connectedDuration >= 3000L && bytesReceived == 0L && relayFallbackTriggered[peerId] != true) {
                                relayFallbackTriggered[peerId] = true
                                Log.w(TAG, "Audio silence detected for peer $peerId (connected for ${connectedDuration}ms with 0 bytesReceived). Forcing TURN Relay ICE restart...")
                                triggerIceRestartWithRelay(peerId, pc)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Error parsing WebRTC stats: ${e.message}")
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to getStats: ${t.message}")
                    break
                }
            }
        }
    }

    private fun stopStatsPolling() {
        statsJob?.cancel()
        statsJob = null
        _callStats.value = null
    }

    private fun closeAndDisposePeer(peerId: String) {
        scope.launch(webrtcDispatcher) {
            val pc: PeerConnection?
            synchronized(webRtcTeardownLock) {
                pc = peerConnections.remove(peerId)
                if (pc != null) {
                    remoteDescriptionReadyPcs.remove(pc)
                    relayFallbackTriggered.remove(peerId)
                    val aliasKeys = peerConnections.entries.filter { it.value === pc }.map { it.key }
                    aliasKeys.forEach { peerConnections.remove(it) }
                    disposedPcs.add(pc)
                    pcsWithLocalTrack.remove(pc)
                }
            }
            if (pc != null) {
                try {
                    pc.close()
                } catch (t: Throwable) {
                    Log.w(TAG, "Error closing left peer PC: ${t.message}")
                }
                try {
                    pc.dispose()
                    Log.d(TAG, "Disposed PeerConnection for left peer: $peerId")
                } catch (e: Throwable) {
                    Log.e(TAG, "Error disposing left peer PC: ${e.message}")
                }
            }
        }
    }

    private fun stopWebRtc() {
        webrtcExecutor.execute {
            try {
                // 1. set isDisposed = true
                isWebRtcDisposed = true

                // 2. stop stats/ring timers
                stopStatsPolling()
                queuedIceCandidates.clear()
                remoteDescriptionReadyPcs.clear()
                relayFallbackTriggered.clear()
                pcsWithLocalTrack.clear()

                // 3. disable local AudioTrack and stop local VideoCapturer
                try {
                    localAudioTrack?.setEnabled(false)
                } catch (t: Throwable) {
                    Log.w(TAG, "Error disabling localAudioTrack: ${t.message}")
                }
                pcsWithLocalVideoTrack.clear()
                _localVideoTrack.value = null
                _remoteVideoTrack.value = null
                _isVideoCall.value = false
                _isLocalVideoEnabled.value = false
                try { videoCapturer?.stopCapture() } catch (_: Throwable) {}
                try { videoCapturer?.dispose() } catch (_: Throwable) {}
                videoCapturer = null
                try { localVideoTrackInstance?.setEnabled(false) } catch (_: Throwable) {}
                try { localVideoTrackInstance?.dispose() } catch (_: Throwable) {}
                localVideoTrackInstance = null
                try { localVideoSource?.dispose() } catch (_: Throwable) {}
                localVideoSource = null
                try { surfaceTextureHelper?.dispose() } catch (_: Throwable) {}
                surfaceTextureHelper = null

                // 4. peerConnection.close()
                val uniquePcs = synchronized(webRtcTeardownLock) {
                    val pcs = peerConnections.values.filterNotNull().toSet()
                    peerConnections.clear()
                    disposedPcs.addAll(pcs)
                    pcs
                }
                for (pc in uniquePcs) {
                    try {
                        pc.close()
                    } catch (t: Throwable) {
                        Log.w(TAG, "Error closing PeerConnection: ${t.message}")
                    }
                }

                // 5. peerConnection.dispose() (Never call rtpSender.dispose() manually — pc.dispose() owns and disposes wrappers)
                for (pc in uniquePcs) {
                    try {
                        pc.dispose()
                        Log.d(TAG, "PeerConnection successfully disposed on webrtcExecutor")
                    } catch (t: Throwable) {
                        Log.e(TAG, "Error disposing PeerConnection: ${t.message}")
                    }
                }

                // 6. dispose local AudioTrack and AudioSource
                val trackToDispose = localAudioTrack
                val sourceToDispose = localAudioSource
                localAudioTrack = null
                localAudioSource = null

                try {
                    trackToDispose?.dispose()
                } catch (t: Throwable) {
                    Log.e(TAG, "Error disposing localAudioTrack: ${t.message}")
                }

                try {
                    sourceToDispose?.dispose()
                } catch (t: Throwable) {
                    Log.e(TAG, "Error disposing localAudioSource: ${t.message}")
                }

                // 7. reset AudioManager.mode = MODE_NORMAL
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        try {
                            audioManager?.clearCommunicationDevice()
                        } catch (_: Throwable) {}
                    }
                    val am = audioManager
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activeAudioFocusRequest is AudioFocusRequest) {
                        am?.abandonAudioFocusRequest(activeAudioFocusRequest as AudioFocusRequest)
                        activeAudioFocusRequest = null
                    } else {
                        @Suppress("DEPRECATION")
                        am?.abandonAudioFocus(null)
                    }
                    audioManager?.mode = AudioManager.MODE_NORMAL
                } catch (t: Throwable) {
                    Log.e(TAG, "Error resetting AudioManager mode: ${t.message}")
                }

                Log.d(TAG, "WebRTC teardown completed in exact safe order on webrtcExecutor")
            } catch (t: Throwable) {
                Log.e(TAG, "Error in stopWebRtc on webrtcExecutor: ${t.message}", t)
            }
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        audioManager = appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val savedVoiceIso = context.getSharedPreferences("connecto_audio_prefs", Context.MODE_PRIVATE)
            .getBoolean("connecto_voice_isolation_enabled", true)
        _isVoiceIsolationEnabled.value = savedVoiceIso
        // Defer WebRTC factory, AudioDeviceModule, and AudioRecord/AudioTrack setup until an actual call starts
        ProximityScreenLockManager.init(context)
        scope.launch {
            _callState.collect {
                syncProximityMonitoring()
            }
        }
        connectWebSocket()
        startPeriodicPing()
    }

    fun updateCredentialsAndConnect(
        username: String?,
        userId: String?,
        token: String? = null,
        displayName: String? = null
    ) {
        if (!username.isNullOrBlank()) {
            ConnectoApiClient.currentUsername = username
        }
        if (!userId.isNullOrBlank()) {
            ConnectoApiClient.currentUserId = userId
        }
        if (!token.isNullOrBlank()) {
            ConnectoApiClient.sessionToken = token
        }
        if (!displayName.isNullOrBlank()) {
            ConnectoApiClient.currentUserDisplayName = displayName
        }
        Log.d(TAG, "Updating credentials and reconnecting voice signaling WebSocket: $username ($userId)")
        try {
            webSocket?.close(1000, "Credential update")
        } catch (e: Exception) {
            // ignore
        }
        webSocket = null
        isWsConnected = false
        connectWebSocket(force = true)
    }

    // ----------------------------------------------------
    // WebSocket Lifecycle & Messaging
    // ----------------------------------------------------

    @Volatile
    private var isExplicitlyDisconnected = false
    @Volatile
    private var isWsConnecting = false
    private val wsConnectLock = Any()

    private val recentlyTerminatedCalls = java.util.Collections.synchronizedMap(object : java.util.LinkedHashMap<String, Long>(50, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
            return size > 100
        }
    })

    fun markCallTerminated(roomId: String?) {
        if (!roomId.isNullOrBlank()) {
            val clean = roomId.trim()
            recentlyTerminatedCalls[clean] = System.currentTimeMillis()
            Log.d(TAG, "Marked call as terminated: $clean")
        }
    }

    fun isCallTerminated(roomId: String?): Boolean {
        if (roomId.isNullOrBlank()) return false
        val clean = roomId.trim()
        val timestamp = recentlyTerminatedCalls[clean] ?: return false
        if (System.currentTimeMillis() - timestamp < 5 * 60 * 1000L) {
            return true
        }
        recentlyTerminatedCalls.remove(clean)
        return false
    }

    fun connectWebSocket(force: Boolean = false) {
        synchronized(wsConnectLock) {
            isExplicitlyDisconnected = false
            if (!force && (isWsConnected || isWsConnecting) && webSocket != null) return

            try {
                webSocket?.cancel()
            } catch (e: Exception) {
                // ignore
            }
            webSocket = null
            isWsConnected = false
            isWsConnecting = true
            val currentGeneration = ++activeWsGeneration

        val username = ConnectoApiClient.currentUsername?.ifEmpty { "" } ?: ""
        val cleanUser = username.trim().lowercase().removePrefix("@")
        val token = ConnectoApiClient.sessionToken ?: ""

        if (cleanUser.isBlank() || cleanUser == "user" || token.isBlank()) {
            Log.d(TAG, "connectWebSocket skipped: unauthenticated state (username='$cleanUser', hasToken=${token.isNotBlank()})")
            isWsConnecting = false
            return
        }

        val userId = ConnectoApiClient.currentUserId?.ifEmpty { cleanUser } ?: cleanUser

        val encodedUser = try { URLEncoder.encode(cleanUser, "UTF-8") } catch (_: Exception) { cleanUser }
        val encodedId = try { URLEncoder.encode(userId, "UTF-8") } catch (_: Exception) { userId }
        val encodedToken = try { URLEncoder.encode(token, "UTF-8") } catch (_: Exception) { token }

        val deviceId = ConnectoApiClient.getPersistentDeviceId(appContext)
        val devModel = ConnectoApiClient.getPhoneModel()
        val devOs = ConnectoApiClient.getPhoneVersion()
        val encodedDeviceId = try { URLEncoder.encode(deviceId, "UTF-8") } catch (_: Exception) { deviceId }

        val wsPath = "/api/v1/ws?user_id=$encodedId&username=$encodedUser&device_id=$encodedDeviceId"
        val url = ConnectoNetworkConfig.getWsUrl(wsPath)

        // SEC-A04 FIX: Do not log bearer tokens to Logcat in cleartext; supply Authorization header
        val sanitizedLogUrl = ConnectoNetworkConfig.getWsUrl("/api/v1/ws?user_id=$encodedId&username=$encodedUser")
        Log.d(TAG, "Connecting voice signaling WebSocket to: $sanitizedLogUrl")
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("X-Device-Id", deviceId)
            .addHeader("X-Device-Model", devModel)
            .addHeader("X-Device-OS", devOs)
            .addHeader("X-App-Type", "android")
            .build()

            webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    if (currentGeneration != activeWsGeneration || ws != webSocket) return
                    Log.d(TAG, "Voice WebSocket connected successfully to $url")
                    isWsConnecting = false
                    isWsConnected = true
                    _isWsConnectedFlow.value = true
                    wsReconnectAttempt = 0

                    val serverHdr = response.header("X-Connecto-Server")
                    val modeHdr = response.header("X-Connecto-Mode")
                    if (!serverHdr.isNullOrBlank()) {
                        ConnectoApiClient.updateServerType(serverHdr)
                    } else if (!modeHdr.isNullOrBlank()) {
                        val inferred = if (modeHdr.equals("local_server", ignoreCase = true)) "Tailscale" else "Cloudflare"
                        ConnectoApiClient.updateServerType(inferred)
                    }

                    // Re-sync active call state immediately upon socket reconnect
                    val currentRoom = _activeRoomId.value
                    if (!currentRoom.isNullOrBlank() && _callState.value == CallState.CONNECTED) {
                        try {
                            val subAction = JSONObject().apply {
                                put("action", "subscribe")
                                put("channel_id", "voice_room:$currentRoom")
                            }
                            ws.send(subAction.toString())
                            val joinMsg = JSONObject().apply {
                                put("action", "voice:join")
                                put("type", "voice_join")
                                put("channel_id", currentRoom)
                                put("room_id", currentRoom)
                            }
                            ws.send(joinMsg.toString())
                            Log.d(TAG, "Re-synced active call state to room $currentRoom on socket reconnect")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error re-syncing voice room on socket reconnect: ${e.message}")
                        }
                    }

                    // Auto-resubscribe to all active channels
                    if (subscribedChannels.isNotEmpty()) {
                        try {
                            for (ch in subscribedChannels) {
                                val subAction = JSONObject().apply {
                                    put("action", "subscribe")
                                    put("channel_id", ch)
                                }
                                ws.send(subAction.toString())
                            }
                            val arr = JSONArray()
                            subscribedChannels.forEach { arr.put(it) }
                            val subMsg = JSONObject().apply {
                                put("type", "subscribe")
                                put("channels", arr)
                            }
                            ws.send(subMsg.toString())
                            Log.d(TAG, "Resubscribed to channels on WebSocket open: $subscribedChannels")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error resubscribing to channels: ${e.message}")
                        }
                    }

                    // Ensure continuous keepalive pinging
                    startPeriodicPing()

                    // Drain and send all queued signaling messages immediately
                    while (true) {
                        val queued = pendingWsMessages.poll() ?: break
                        try {
                            val sent = ws.send(queued)
                            Log.d(TAG, "Flushed queued WS message on open (sent=$sent): $queued")
                        } catch (t: Throwable) {
                            Log.e(TAG, "Failed to send queued WS message: ${t.message}", t)
                        }
                    }
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    if (currentGeneration != activeWsGeneration || ws != webSocket) return
                    handleWebSocketMessage(text)
                }

                override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                    if (currentGeneration != activeWsGeneration) return
                    Log.d(TAG, "Voice WebSocket closing: $code / $reason")
                    isWsConnecting = false
                    isWsConnected = false
                    _isWsConnectedFlow.value = false
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    if (currentGeneration != activeWsGeneration) return
                    Log.d(TAG, "Voice WebSocket closed: code=$code, reason=$reason")
                    isWsConnecting = false
                    isWsConnected = false
                    _isWsConnectedFlow.value = false
                    if ((code == 4001 || code == 1008 || reason.contains("Session terminated", ignoreCase = true) || reason.contains("Unauthorized", ignoreCase = true)) &&
                        !token.isNullOrBlank() && !ConnectoApiClient.sessionToken.isNullOrBlank()) {
                        Log.w(TAG, "Voice WebSocket permanently closed due to session revocation (code=$code, reason=$reason)")
                        ConnectoApiClient.triggerSessionExpired("Your session was logged out.")
                        return
                    }
                    if (code != 1000 && !isExplicitlyDisconnected) {
                        reconnectWebSocketAfterDelay()
                    }
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    if (currentGeneration != activeWsGeneration) return
                    Log.e(TAG, "Voice WebSocket failure: ${t.message}")
                    isWsConnecting = false
                    isWsConnected = false
                    _isWsConnectedFlow.value = false
                    val respCode = response?.code
                    if ((respCode == 401 || respCode == 4001 || respCode == 1008 || (response?.message?.contains("Session terminated", ignoreCase = true) == true)) &&
                        !token.isNullOrBlank() && !ConnectoApiClient.sessionToken.isNullOrBlank()) {
                        Log.w(TAG, "Voice WebSocket handshake rejected: HTTP $respCode Unauthorized")
                        ConnectoApiClient.triggerSessionExpired("Your session has expired or was terminated.")
                        return
                    }
                    if (!isExplicitlyDisconnected) {
                        reconnectWebSocketAfterDelay()
                    }
                }
            })
        }
    }

    fun disconnectWebSocket() {
        isExplicitlyDisconnected = true
        isWsConnecting = false
        activeWsGeneration++
        pingJob?.cancel()
        try {
            webSocket?.close(1000, "App paused or disconnected")
        } catch (_: Exception) {}
        webSocket = null
        isWsConnected = false
        _isWsConnectedFlow.value = false
    }

    private fun reconnectWebSocketAfterDelay() {
        if (isExplicitlyDisconnected) return
        val isCallActive = (_callState.value == CallState.CONNECTED || _callState.value == CallState.OUTGOING_RINGING)
        val backoffDelay = if (isCallActive) {
            when (wsReconnectAttempt) {
                0 -> 500L
                1 -> 1000L
                else -> 2000L
            }
        } else {
            3000L
        }
        scope.launch {
            delay(backoffDelay)
            if (!isWsConnected && !isExplicitlyDisconnected) {
                wsReconnectAttempt++
                Log.d(TAG, "Reconnecting WebSocket (attempt=$wsReconnectAttempt, delay=${backoffDelay}ms, callActive=$isCallActive)")
                connectWebSocket()
            }
        }
    }

    fun startForegroundHeartbeat() {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (isActive) {
                delay(25_000L) // Exactly 25-second heartbeat interval while actively in foreground
                if (!isAppInForeground) {
                    Log.d(TAG, "Heartbeat paused: App is backgrounded")
                    break
                }
                if (isWsConnected && webSocket != null) {
                    try {
                        val ping = JSONObject().apply {
                            put("type", "ping")
                            put("action", "heartbeat")
                            put("username", ConnectoApiClient.currentUsername)
                            put("foreground", true)
                            put("timestamp", System.currentTimeMillis())
                        }
                        webSocket?.send(ping.toString())
                        scope.launch(Dispatchers.IO) {
                            ConnectoApiClient.sendHeartbeat()
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Ping heartbeat error: ${e.message}")
                    }
                }
            }
        }
    }

    fun stopForegroundHeartbeat() {
        pingJob?.cancel()
        pingJob = null
    }

    private fun startPeriodicPing() {
        if (isAppInForeground) {
            startForegroundHeartbeat()
        }
    }

    fun sendWsMessage(json: JSONObject) {
        val type = json.optString("type").ifEmpty { json.optString("action") }
        val isVoicePacket = (type == "voice_data" || type == "voice:data")
        val ws = webSocket
        if (isWsConnected && ws != null) {
            // Prevent multi-second TCP latency buildup: drop real-time voice frames when OkHttp's outgoing TCP buffer exceeds ~16KB (~300ms)
            if (isVoicePacket && ws.queueSize() > 16_384L) {
                return
            }
            val msg = json.toString()
            val sent = try { ws.send(msg) } catch (_: Throwable) { false }
            if (sent) return
            if (isVoicePacket) return
            Log.w(TAG, "WS send failed; queueing signaling message: $msg")
            if (pendingWsMessages.size < 100) {
                pendingWsMessages.offer(msg)
            }
            connectWebSocket()
            return
        }
        if (isVoicePacket) {
            // Drop stale real-time audio frames when WS is temporarily disconnected to strictly prevent latency backlog
            return
        }
        val msg = json.toString()
        Log.w(TAG, "WS not ready or send failed; queueing signaling message: $msg")
        if (pendingWsMessages.size < 100) {
            pendingWsMessages.offer(msg)
        }
        connectWebSocket()
    }

    fun inviteToVoiceGroup(roomId: String, groupTitle: String, targetUser: String) {
        val inviteMsg = JSONObject().apply {
            put("action", "call:initiate")
            put("type", "call:initiate")
            put("target", targetUser)
            put("target_user", targetUser)
            put("call_id", roomId)
            put("room_id", roomId)
            put("is_group", true)
            put("group_title", groupTitle)
            put("avatar", "🔊")
        }
        sendWsMessage(inviteMsg)
    }

    private fun handleWebSocketMessage(rawText: String) {
        try {
            val json = JSONObject(rawText)
            val msgType = json.optString("type").ifEmpty { json.optString("action") }

            when (msgType) {
                "ping" -> {
                    try {
                        val pong = JSONObject().apply { put("type", "pong") }
                        webSocket?.send(pong.toString())
                    } catch (_: Exception) {}
                }
                "pong" -> {
                    // Keepalive pong received
                }
                "connected", "welcome", "init" -> {
                    val sType = json.optString("server_type").ifEmpty { json.optString("server").ifEmpty { json.optString("network") } }
                    val sMode = json.optString("mode")
                    val detected = if (sType.equals("tailscale", ignoreCase = true) || sMode.equals("local_server", ignoreCase = true)) "Tailscale" else "Cloudflare"
                    ConnectoApiClient.updateServerType(detected)
                }
                "session_terminated", "session_revoked", "force_logout" -> {
                    val initiatorHash = json.optString("initiator_token_hash").ifEmpty { json.optString("current_hash") }
                    val myHash = ConnectoApiClient.getSessionTokenHash()
                    val mySessionId = ConnectoApiClient.currentSessionId ?: ""
                    val targetSessionId = json.optString("session_id")
                    val termHashes = mutableListOf<String>()
                    val arr = json.optJSONArray("terminated_hashes")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val h = arr.optString(i)
                            if (h.isNotBlank()) termHashes.add(h)
                        }
                    }
                    val singleHash = json.optString("session_token_hash")
                    if (singleHash.isNotBlank()) termHashes.add(singleHash)

                    val isTargetedByHash = myHash.isNotBlank() && termHashes.any { it.equals(myHash, ignoreCase = true) }
                    val isTargetedBySessionId = mySessionId.isNotBlank() && targetSessionId.isNotBlank() && mySessionId.equals(targetSessionId, ignoreCase = true)
                    val isTargetedByOtherSessionsRevocation = initiatorHash.isNotBlank() && myHash.isNotBlank() && !initiatorHash.equals(myHash, ignoreCase = true)
                    val isBroadcastLogout = initiatorHash.isBlank() && termHashes.isEmpty() && targetSessionId.isBlank()

                    val isTerminated = isTargetedByHash || isTargetedBySessionId || isTargetedByOtherSessionsRevocation || isBroadcastLogout

                    if (isTerminated) {
                        Log.w(TAG, "This session has been terminated by another device/session! Initiating sign out.")
                        disconnectWebSocket()
                        val reason = json.optString("message").ifEmpty { "Your session was logged out from another device." }
                        ConnectoApiClient.triggerSessionExpired(reason)
                    } else {
                        Log.d(TAG, "Received session_terminated event, but current session is the initiator or not targeted.")
                    }
                }
                "message_deleted", "delete_message", "message_unsent", "unsend_message", "MESSAGE_UNSENT" -> {
                    val data = json.optJSONObject("data") ?: json.optJSONObject("payload") ?: json
                    val msgId = data.optString("message_id").ifEmpty { json.optString("message_id").ifEmpty { data.optString("id") } }
                    if (msgId.isNotBlank()) {
                        appContext?.let { ctx ->
                            try {
                                ConnectoDatabaseHelper.getInstance(ctx).deleteMessage(msgId)
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to delete message locally: ${e.message}")
                            }
                        }
                        _deletedMessageIds.tryEmit(msgId)
                        com.example.connecto.notifications.ConnectoNotificationManager.onMessageDeleted(msgId)
                        Log.d(TAG, "Real-time message deleted event received via WebSocket: $msgId")
                    }
                }
                "message_edited", "edit_message", "message_updated" -> {
                    val data = json.optJSONObject("data") ?: json.optJSONObject("payload") ?: json
                    val msgObj = data.optJSONObject("message") ?: data
                    val msgId = msgObj.optString("id").ifEmpty { json.optString("message_id") }
                    val newContent = msgObj.optString("content").ifEmpty { msgObj.optString("text") }
                    if (msgId.isNotBlank() && newContent.isNotBlank()) {
                        appContext?.let { ctx ->
                            try {
                                ConnectoDatabaseHelper.getInstance(ctx).updateMessageContent(msgId, newContent)
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to update message locally: ${e.message}")
                            }
                        }
                        _editedMessages.tryEmit(MessageEditEvent(msgId, newContent))
                        com.example.connecto.notifications.ConnectoNotificationManager.onMessageUpdated(msgId, newContent)
                        Log.d(TAG, "Real-time message edited event received via WebSocket: $msgId -> $newContent")
                    }
                }
                "MESSAGE_REACTION_TOGGLED", "message_reaction_toggled", "reaction_toggled", "message_reaction", "react_message" -> {
                    val data = json.optJSONObject("data") ?: json.optJSONObject("payload") ?: json
                    val msgId = data.optString("message_id").ifEmpty { data.optString("messageId").ifEmpty { json.optString("message_id").ifEmpty { json.optString("messageId") } } }
                    val emoji = data.optString("emoji").ifEmpty { json.optString("emoji") }
                    val userId = data.optString("user_id").ifEmpty { data.optString("userId").ifEmpty { data.optString("username").ifEmpty { json.optString("user_id").ifEmpty { json.optString("userId") } } } }
                    val channelId = data.optString("channel_id").ifEmpty { json.optString("channel_id") }
                    if (msgId.isNotBlank() && emoji.isNotBlank() && userId.isNotBlank()) {
                        _reactionEvents.tryEmit(MessageReactionEvent(msgId, emoji, userId, channelId.ifBlank { null }))
                        Log.d(TAG, "Real-time message reaction toggled received via WebSocket: $msgId -> $emoji by $userId")
                    }
                }
                "chat_wallpaper_changed", "CHAT_WALLPAPER_CHANGED" -> {
                    val convId = json.optString("conversation_id").ifEmpty { json.optString("conversationId") }
                    val updatedBy = json.optString("updated_by_username").ifEmpty { json.optString("sender") }
                    val updatedById = json.optString("updated_by_user_id")
                    val action = json.optString("action").ifEmpty { "updated" }
                    val wpObj = json.optJSONObject("wallpaper")
                    val sysObj = json.optJSONObject("system_message")

                    val wpDto = if (wpObj != null) {
                        CloudWallpaperDto(
                            id = wpObj.optString("id").ifEmpty { "shared_$convId" },
                            conversationId = convId,
                            wallpaperType = wpObj.optString("wallpaper_type").ifEmpty { wpObj.optString("type", "preset") },
                            presetId = wpObj.optString("preset_id").ifEmpty { wpObj.optString("presetId", "default") },
                            imageUrl = wpObj.optString("image_url").ifEmpty { wpObj.optString("imageUrl") }.ifEmpty { null },
                            dim = wpObj.optDouble("dim", 0.50).toFloat(),
                            blur = wpObj.optDouble("blur", 0.0).toFloat(),
                            zoom = wpObj.optDouble("zoom", 1.0).toFloat(),
                            offsetX = wpObj.optDouble("offset_x", 0.0).toFloat(),
                            offsetY = wpObj.optDouble("offset_y", 0.0).toFloat(),
                            fitMode = wpObj.optString("fit_mode").ifEmpty { wpObj.optString("fitMode", "crop") },
                            updatedByUserId = updatedById,
                            updatedByUsername = updatedBy,
                            isShared = true
                        )
                    } else {
                        CloudWallpaperDto(conversationId = convId, wallpaperType = "preset", presetId = "default", isShared = true)
                    }

                    val sysMsg = if (sysObj != null) {
                        MessageDto(
                            id = sysObj.optString("id"),
                            channelId = sysObj.optString("channel_id").ifEmpty { convId },
                            authorId = sysObj.optString("sender_id").ifEmpty { updatedById },
                            authorName = sysObj.optString("sender_username").ifEmpty { updatedBy },
                            content = sysObj.optString("content"),
                            createdAt = sysObj.optString("created_at")
                        )
                    } else null

                    _sharedWallpaperEvents.tryEmit(
                        SharedWallpaperEvent(
                            conversationId = convId,
                            updatedByUserId = updatedById,
                            updatedByUsername = updatedBy,
                            wallpaper = wpDto,
                            action = action,
                            systemMessage = sysMsg
                        )
                    )

                    if (sysMsg != null) {
                        _incomingChannelMessages.tryEmit(sysMsg)
                        appContext?.let { ctx ->
                            try {
                                ConnectoDatabaseHelper.getInstance(ctx).saveMessage(sysMsg)
                            } catch (_: Exception) {}
                        }
                    }

                    appContext?.let { ctx ->
                        WallpaperSyncManager.handleIncomingSharedWallpaper(ctx, convId, wpDto, action)
                    }
                    Log.d(TAG, "Real-time shared wallpaper event received: conv=$convId action=$action by=$updatedBy")
                }
                "message_created", "new_message", "dm_message", "new_dm_alert", "channel_message", "chat_message", "message" -> {
                    val data = json.optJSONObject("data") ?: json.optJSONObject("message") ?: json.optJSONObject("payload") ?: json
                    val rawChId = json.optString("channel_id").ifEmpty { json.optString("channel").ifEmpty { data.optString("channel_id").ifEmpty { data.optString("channel") } } }
                    val rawChName = json.optString("channel_name").ifEmpty { data.optString("channel_name") }
                    if (rawChName.isNotBlank() && rawChId.isNotBlank()) {
                        ConnectoApiClient.channelCache[rawChName.lowercase()] = rawChId
                        ConnectoApiClient.channelCache[rawChId.lowercase()] = rawChName.lowercase()
                    }
                    val chId = if (rawChName.isNotBlank() && !rawChName.startsWith("dm-") && !rawChName.startsWith("dm_")) {
                        rawChName.lowercase()
                    } else if (rawChId.isNotBlank()) {
                        rawChId
                    } else {
                        rawChName.lowercase()
                    }
                    val senderUsername = data.optString("sender_username").ifEmpty { data.optString("user").ifEmpty { data.optString("sender").ifEmpty { json.optString("sender") } } }
                    val senderDisplay = data.optString("sender_display_name").ifEmpty { data.optString("nickname").ifEmpty { senderUsername } }
                    val content = data.optString("content").ifEmpty { data.optString("text") }
                    val msgId = data.optString("id").ifEmpty { json.optString("message_id") }
                    val createdAt = data.optString("created_at").ifEmpty { data.optString("timestamp") }
                    var authorAvatar = data.optString("avatar_url").ifEmpty { data.optString("sender_avatar_url").ifEmpty { data.optString("author_avatar").ifEmpty { data.optString("authorAvatar").ifEmpty { data.optString("avatar").ifEmpty { json.optString("sender_avatar").ifEmpty { null } } } } } }
                    val isAuthorAvatarEmoji = authorAvatar != null && !authorAvatar.contains("/") && !authorAvatar.contains(".") && !authorAvatar.startsWith("data:")
                    if (authorAvatar.isNullOrBlank() || isAuthorAvatarEmoji) {
                        val dbAvatar = appContext?.let { ctx ->
                            ConnectoDatabaseHelper.getInstance(ctx).getFriendByUsernameOrHandle(senderUsername)?.avatarUrl
                        }
                        if (!dbAvatar.isNullOrBlank() && (dbAvatar.contains("/") || dbAvatar.contains(".") || dbAvatar.startsWith("data:"))) {
                            authorAvatar = dbAvatar
                        }
                    }
                    var poll = if (data.has("poll") && !data.isNull("poll")) ConnectoApiClient.parsePollDto(data.optJSONObject("poll")) else null
                    var pollId = data.optString("poll_id").ifEmpty { poll?.id }
                    var type = data.optString("type").ifEmpty { if (poll != null) "poll" else "text" }

                    if (poll == null) {
                        val att = data.opt("attachments")
                        val attObj = when (att) {
                            is org.json.JSONObject -> att
                            is String -> try { if (att.trim().startsWith("{")) org.json.JSONObject(att) else null } catch (_: Exception) { null }
                            else -> null
                        }
                        if (attObj != null) {
                            if (attObj.optString("type") == "poll") type = "poll"
                            if (pollId.isNullOrBlank() && attObj.has("poll_id")) pollId = attObj.optString("poll_id")
                            if (attObj.has("poll")) poll = ConnectoApiClient.parsePollDto(attObj.optJSONObject("poll"))
                        }
                    }

                    val timerSeconds = if (data.has("timer_seconds")) data.optInt("timer_seconds", 0).let { if (it > 0) it else null } else null
                    val expiresAt = data.optString("expires_at").ifEmpty { null }
                    val replyToId = (data.optString("replyToMessageId").ifEmpty { data.optString("replyToId").ifEmpty { data.optString("reply_to_id") } }).ifEmpty { null }
                    val replyToContent = (data.optString("replyToText").ifEmpty { data.optString("replyToContent").ifEmpty { data.optString("reply_to_content") } }).ifEmpty { null }
                    val replyToAuthor = (data.optString("replyToSenderName").ifEmpty { data.optString("replyToAuthor").ifEmpty { data.optString("reply_to_author") } }).ifEmpty { null }

                    if (chId.isNotBlank() && content.isNotBlank()) {
                        val msgDto = MessageDto(
                            id = msgId.ifEmpty { "ws_${System.currentTimeMillis()}" },
                            channelId = chId,
                            authorId = senderUsername,
                            authorName = senderDisplay,
                            content = content,
                            createdAt = createdAt.ifEmpty { SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date()) },
                            authorAvatar = authorAvatar,
                            type = type,
                            pollId = pollId,
                            poll = poll,
                            timerSeconds = timerSeconds,
                            expiresAt = expiresAt,
                            replyToId = replyToId,
                            replyToContent = replyToContent,
                            replyToAuthor = replyToAuthor
                        )
                        appContext?.let { ctx ->
                            try {
                                ConnectoDatabaseHelper.getInstance(ctx).saveMessage(msgDto)
                                if (rawChId.isNotBlank() && rawChId != chId) {
                                    ConnectoDatabaseHelper.getInstance(ctx).saveMessage(msgDto.copy(channelId = rawChId))
                                }
                                if (rawChName.isNotBlank() && rawChName != chId && rawChName != rawChId) {
                                    ConnectoDatabaseHelper.getInstance(ctx).saveMessage(msgDto.copy(channelId = rawChName))
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to cache message locally: ${e.message}")
                            }
                        }
                        _incomingChannelMessages.tryEmit(msgDto)
                        Log.d(TAG, "Real-time message received via WebSocket for channel $chId: $content")
                    }

                    val myUser = (ConnectoApiClient.currentUsername ?: "").trim().removePrefix("@").lowercase()
                    val myDisplay = (ConnectoApiClient.currentUserDisplayName ?: "").trim().lowercase()
                    val myUserId = (ConnectoApiClient.currentUserId ?: "").trim().lowercase()

                    val cleanSender = senderUsername.trim().removePrefix("@").lowercase()
                    val cleanSenderId = (data.optString("sender_id").ifEmpty { data.optString("author_id").ifEmpty { json.optString("sender_id") } }).trim().lowercase()
                    val cleanSenderDisplay = senderDisplay.trim().removePrefix("@").lowercase()

                    val isFromMe = (myUser.isNotBlank() && (cleanSender == myUser || cleanSenderDisplay == myUser || cleanSenderId == myUser)) ||
                                   (myDisplay.isNotBlank() && (cleanSender == myDisplay || cleanSenderDisplay == myDisplay)) ||
                                   (myUserId.isNotBlank() && (cleanSender == myUserId || cleanSenderId == myUserId))

                    if (!isFromMe && cleanSender.isNotBlank() && content.isNotBlank()) {
                        val cleanMsgId = msgId.removePrefix("notif_ws_").removePrefix("notif_")
                        val dedupKey = if (cleanMsgId.isNotBlank()) cleanMsgId else "${cleanSender}_${chId}_${content.trim().hashCode()}"
                        if (notifiedMessageIds.add(dedupKey)) {
                            if (notifiedMessageIds.size > 500) {
                                val first = notifiedMessageIds.firstOrNull()
                                if (first != null) notifiedMessageIds.remove(first)
                            }
                            val displayTitle = senderDisplay.ifEmpty { senderUsername }
                            val navRef = if (chId.startsWith("dm-") || chId.startsWith("dm_") || rawChName.startsWith("dm-") || rawChName.startsWith("dm_")) {
                                senderUsername
                            } else {
                                chId.ifEmpty { senderUsername }
                            }

                            val activeTarget = activeChatRoomOrFriend?.lowercase()
                            val isCurrentlyViewingThisChat = activeTarget != null && (
                                activeTarget == cleanSender ||
                                (cleanSenderId.isNotBlank() && activeTarget == cleanSenderId) ||
                                (chId.isNotBlank() && activeTarget == chId.lowercase()) ||
                                (rawChName.isNotBlank() && activeTarget == rawChName.lowercase()) ||
                                (chId.startsWith("dm-") && chId.lowercase().contains(activeTarget)) ||
                                (rawChName.startsWith("dm-") && rawChName.lowercase().contains(activeTarget))
                            )

                            // Deliver Android system notification for ALL messages (even when app is not in the background)
                            ConnectoNotificationManager.showMessageNotification(
                                senderName = displayTitle,
                                messageText = content,
                                channelOrDmId = navRef,
                                senderAvatar = authorAvatar,
                                senderUsername = senderUsername
                            )

                            // In-app notification popup banner suppressed: only native Android system notification is posted
                            if (!isCurrentlyViewingThisChat) {
                                appContext?.let { ctx ->
                                    try {
                                        val isGrp = chId.startsWith("grp-") || chId.startsWith("grp_") || chId.startsWith("group-") ||
                                            rawChName.startsWith("grp-") || rawChName.startsWith("grp_") || rawChName.startsWith("group-") ||
                                            chId in listOf("general", "announcements", "random", "voice")
                                        val isDm = chId.startsWith("dm-") || chId.startsWith("dm_") ||
                                            rawChName.startsWith("dm-") || rawChName.startsWith("dm_")

                                        val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
                                        val nowMs = System.currentTimeMillis()

                                        if (isGrp) {
                                            val targetGId = if (rawChId.isNotBlank()) rawChId else chId
                                            ConnectoDatabaseHelper.getInstance(ctx).updateGroupLastMessage(targetGId, content, timeStr, nowMs)
                                            for (prefName in listOf("connecto_chat_read_prefs", "connecto_chat_prefs")) {
                                                val rPrefs = ctx.getSharedPreferences(prefName, Context.MODE_PRIVATE)
                                                val curUnread = rPrefs.getInt("unread_$targetGId", 0) + 1
                                                rPrefs.edit()
                                                    .putString("last_msg_$targetGId", content)
                                                    .putString("last_time_$targetGId", timeStr)
                                                    .putInt("unread_$targetGId", curUnread)
                                                    .putLong("last_timestamp_$targetGId", nowMs)
                                                    .apply()
                                            }
                                        } else if (isDm) {
                                            val friendObj = ConnectoDatabaseHelper.getInstance(ctx).getFriendByUsernameOrHandle(cleanSender)
                                            if (friendObj != null) {
                                                ConnectoDatabaseHelper.getInstance(ctx).incrementFriendUnreadCount(
                                                    friendIdOrHandle = cleanSender,
                                                    lastMessage = content,
                                                    timeAgo = timeStr,
                                                    lastMessageTimestamp = nowMs
                                                )
                                                val fid = friendObj.id
                                                val fHandle = friendObj.handle.removePrefix("@").lowercase()
                                                for (prefName in listOf("connecto_chat_read_prefs", "connecto_chat_prefs")) {
                                                    val rPrefs = ctx.getSharedPreferences(prefName, Context.MODE_PRIVATE)
                                                    val curUnread = maxOf(rPrefs.getInt("unread_$fid", 0), rPrefs.getInt("unread_$cleanSender", 0)) + 1
                                                    val editor = rPrefs.edit()
                                                        .putString("last_msg_$fid", content)
                                                        .putString("last_time_$fid", timeStr)
                                                        .putInt("unread_$fid", curUnread)
                                                        .putLong("last_timestamp_$fid", nowMs)
                                                        .putString("last_msg_$cleanSender", content)
                                                        .putString("last_time_$cleanSender", timeStr)
                                                        .putInt("unread_$cleanSender", curUnread)
                                                        .putLong("last_timestamp_$cleanSender", nowMs)
                                                    if (fHandle != cleanSender && fHandle.isNotBlank()) {
                                                        editor.putString("last_msg_$fHandle", content)
                                                            .putString("last_time_$fHandle", timeStr)
                                                            .putInt("unread_$fHandle", curUnread)
                                                            .putLong("last_timestamp_$fHandle", nowMs)
                                                    }
                                                    editor.apply()
                                                }
                                            }
                                        }
                                    } catch (_: Exception) {}
                                }
                            }
                        }
                    }
                }

                "poll:voted", "poll_updated", "poll:updated" -> {
                    val pollObj = json.optJSONObject("poll")
                    val poll = ConnectoApiClient.parsePollDto(pollObj)
                    if (poll != null) {
                        _incomingPollUpdates.tryEmit(poll)
                        appContext?.let { ctx ->
                            try {
                                val dbHelper = ConnectoDatabaseHelper.getInstance(ctx)
                                val messages = dbHelper.getMessagesForChannel(poll.channelId)
                                for (msg in messages) {
                                    if (msg.poll?.id == poll.id || msg.pollId == poll.id) {
                                        dbHelper.saveMessage(msg.copy(poll = poll))
                                    }
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to update cached poll: ${e.message}")
                            }
                        }
                        Log.d(TAG, "Real-time poll update received via WebSocket for poll ${poll.id}")
                    }
                }
                "user_updated", "profile_updated", "user:updated" -> {
                    val u = json.optString("username").ifEmpty { json.optJSONObject("data")?.optString("username") ?: "" }
                    val myUser = ConnectoApiClient.currentUsername ?: ""
                    if (u.isNotBlank() && u.equals(myUser, ignoreCase = true)) {
                        val newAvatar = json.optString("avatar_url").ifEmpty {
                            json.optString("avatar").ifEmpty {
                                json.optJSONObject("data")?.optString("avatar_url") ?: json.optJSONObject("data")?.optString("avatar") ?: ""
                            }
                        }
                        if (newAvatar.isNotBlank()) {
                            ConnectoApiClient.updateAvatarState(newAvatar, appContext)
                        }
                        val newBanner = json.optString("banner_url").ifEmpty {
                            json.optJSONObject("data")?.optString("banner_url") ?: ""
                        }
                        if (newBanner.isNotBlank()) {
                            ConnectoApiClient.updateBannerState(newBanner, appContext)
                        }
                        val newDisplay = json.optString("display_name").ifEmpty {
                            json.optJSONObject("data")?.optString("display_name") ?: ""
                        }
                        if (newDisplay.isNotBlank()) {
                            ConnectoApiClient.currentUserDisplayName = newDisplay
                        }
                        Log.d(TAG, "Real-time user avatar/banner/profile updated: avatar=$newAvatar, banner=$newBanner, display=$newDisplay")
                    }
                }

                "presence_update", "presence:update", "user:presence", "user_presence", "user_online" -> {
                    val pUser = json.optString("username").ifEmpty { json.optString("user_id") }
                    val isOnline = json.optBoolean("is_online", json.optString("status").equals("online", ignoreCase = true))
                    val rawLastSeen = json.optString("last_seen").ifEmpty { json.optString("lastSeen") }
                    val cleanPUser = pUser.lowercase().removePrefix("@")
                    val lastSeenTs = try {
                        if (rawLastSeen.isNotBlank() && rawLastSeen != "null") {
                            val s = rawLastSeen.trim()
                            val cleanStr = if (s.contains(".")) s.substringBefore(".") else s.removeSuffix("Z")
                            val pattern = if (cleanStr.contains("T")) "yyyy-MM-dd'T'HH:mm:ss" else "yyyy-MM-dd HH:mm:ss"
                            val parsed = java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply {
                                timeZone = java.util.TimeZone.getTimeZone("UTC")
                            }.parse(cleanStr)
                            parsed?.time ?: if (isOnline) System.currentTimeMillis() else (getUserLastSeen(cleanPUser) ?: System.currentTimeMillis())
                        } else if (json.has("timestamp")) {
                            json.optLong("timestamp", System.currentTimeMillis())
                        } else {
                            if (isOnline) System.currentTimeMillis() else (getUserLastSeen(cleanPUser) ?: System.currentTimeMillis())
                        }
                    } catch (_: Exception) {
                        if (isOnline) System.currentTimeMillis() else (getUserLastSeen(cleanPUser) ?: System.currentTimeMillis())
                    }
                    Log.d(TAG, "Presence update received: user=$pUser, is_online=$isOnline, lastSeen=$lastSeenTs")
                    if (pUser.isNotBlank()) {
                        val clean = pUser.lowercase().removePrefix("@")
                        setUserPresence(clean, isOnline, lastSeenTs)
                        appContext?.let { ctx ->
                            try {
                                ConnectoDatabaseHelper.getInstance(ctx).updateFriendOnlineStatus(clean, isOnline)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error updating friend online status in db: ${e.message}", e)
                            }
                        }
                    }
                }

                // --- TYPING INDICATORS ---
                "typing_start", "typing:start" -> {
                    val chId = json.optString("channel_id").ifEmpty { json.optString("channel").ifEmpty { "general" } }
                    val username = json.optString("username").ifEmpty { json.optString("user") }
                    val displayName = json.optString("display_name").ifEmpty { json.optString("displayName").ifEmpty { username } }
                    val isStealth = json.optBoolean("is_stealth", false)
                    if (username.isNotBlank()) {
                        if (!isStealth) {
                            setUserPresence(username, true)
                        }
                        _typingEvents.tryEmit(TypingEvent(username, displayName, chId, isTyping = true))
                        // Update legacy activeTypingUser for backward compat
                        ConnectoApiClient.activeTypingUser = displayName
                    }
                }

                "typing_stop", "typing:stop" -> {
                    val chId = json.optString("channel_id").ifEmpty { json.optString("channel").ifEmpty { "general" } }
                    val username = json.optString("username").ifEmpty { json.optString("user") }
                    if (username.isNotBlank()) {
                        _typingEvents.tryEmit(TypingEvent(username, username, chId, isTyping = false))
                        if (ConnectoApiClient.activeTypingUser == username) {
                            ConnectoApiClient.activeTypingUser = null
                        }
                    }
                }

                // --- @MENTION NOTIFICATIONS ---
                "mention" -> {
                    val chId = json.optString("channel_id").ifEmpty { "" }
                    val chName = json.optString("channel_name").ifEmpty { chId }
                    val fromUser = json.optString("from_user").ifEmpty { json.optString("from_display_name") }
                    val msgId = json.optString("message_id").ifEmpty { "" }
                    val content = json.optString("content").ifEmpty { "" }
                    if (fromUser.isNotBlank()) {
                        _mentionEvents.tryEmit(MentionEvent(fromUser, chId, chName, msgId, content))
                        Log.d(TAG, "Mention received from $fromUser in #$chName")
                    }
                }

                // --- READ RECEIPTS ---
                "message_read", "dm_read", "MESSAGE_READ" -> {
                    val msgId = json.optString("message_id").ifEmpty { "" }
                    val chId = json.optString("channel_id").ifEmpty { json.optString("channel") }
                    val readerUsername = json.optString("reader_username").ifEmpty { json.optString("user").ifEmpty { json.optString("target") } }
                    _readReceiptEvents.tryEmit(ReadReceiptEvent(msgId, chId, readerUsername))
                    Log.d(TAG, "Read receipt received via WebSocket from $readerUsername for channel $chId")
                }


                "incoming_group_call", "call:incoming_group", "INCOMING_GROUP_CALL", "group_call:incoming", "group_call_invite" -> {
                    val callId = json.optString("call_id").ifEmpty { json.optString("callId").ifEmpty { json.optString("room_id") } }
                    val initiatorName = json.optString("initiator_name").ifEmpty { json.optString("initiatorName").ifEmpty { "Member" } }
                    if (!checkAndGateIncomingCall(callId, initiatorName)) {
                        return
                    }
                    val groupId = json.optString("group_id").ifEmpty { json.optString("groupId") }
                    val groupName = json.optString("group_name").ifEmpty { json.optString("groupName").ifEmpty { "Group Voice Call" } }
                    val initiatorAvatar = json.optString("initiator_avatar").ifEmpty { json.optString("initiatorAvatar") }

                    val activeParticipantsList = mutableListOf<CallParticipant>()
                    val partsArray = json.optJSONArray("active_participants") ?: json.optJSONArray("activeParticipants") ?: json.optJSONArray("participants")
                    if (partsArray != null) {
                        for (i in 0 until partsArray.length()) {
                            val pObj = partsArray.optJSONObject(i)
                            if (pObj != null) {
                                val pUser = pObj.optString("username").ifEmpty { pObj.optString("user_id") }
                                val pName = pObj.optString("name").ifEmpty { pObj.optString("display_name").ifEmpty { pUser } }
                                val pAvatar = pObj.optString("avatar_url").ifEmpty { pObj.optString("avatar") }
                                activeParticipantsList.add(
                                    CallParticipant(
                                        userId = pObj.optString("user_id").ifEmpty { pUser },
                                        username = pUser,
                                        displayName = pName,
                                        avatarUrl = pAvatar
                                    )
                                )
                            } else {
                                val pName = partsArray.optString(i)
                                if (pName.isNotBlank()) {
                                    activeParticipantsList.add(
                                        CallParticipant(
                                            userId = pName,
                                            username = pName,
                                            displayName = pName
                                        )
                                    )
                                }
                            }
                        }
                    }

                    Log.d(TAG, "Incoming group voice call received: $groupName ($callId) with ${activeParticipantsList.size} participants")
                    val incomingGroupData = IncomingGroupCallData(
                        callId = callId,
                        groupId = groupId,
                        groupName = groupName,
                        initiatorName = initiatorName,
                        initiatorAvatar = initiatorAvatar,
                        activeParticipants = activeParticipantsList
                    )

                    _incomingGroupCall.value = incomingGroupData
                    _isGroupCall.value = true
                    _incomingCall.value = IncomingCallData(
                        roomId = callId,
                        callerId = groupId,
                        callerUsername = initiatorName,
                        callerName = groupName,
                        callerAvatar = initiatorAvatar
                    )
                    _callState.value = CallState.INCOMING_RINGING

                    // Pre-warm local audio pipeline and pre-fetch Cloudflare Realtime TURN credentials
                    scope.launch(Dispatchers.IO) { fetchTurnCredentials() }
                    preWarmAudio()

                    // Start synchronized ringing and vibration with initiator/group priority
                    appContext?.let { CallRingtoneManager.startRingtoneAndVibration(it, callerUserId = groupId.ifBlank { initiatorName }) }

                    // Start 45s timeout safeguard
                    startIncomingCallTimeout(callId, groupName, groupId)

                    // Mode A: In-App Floating Heads-Up Banner
                    val subtitleText = if (activeParticipantsList.isNotEmpty()) {
                        "${activeParticipantsList.first().displayName} & ${activeParticipantsList.size} others talking..."
                    } else {
                        "Group Voice Call • Invited by $initiatorName"
                    }
                    com.example.connecto.ui.components.InAppNotificationController.show(
                        com.example.connecto.ui.components.InAppNotificationData(
                            title = groupName,
                            message = subtitleText,
                            avatarUrl = initiatorAvatar,
                            username = initiatorName,
                            actionType = "group_call",
                            referenceId = callId
                        )
                    )

                    // Also post notification
                    ConnectoNotificationManager.showIncomingCallNotification(
                        callerName = groupName,
                        roomId = callId,
                        callerUsername = initiatorName,
                        callerAvatar = initiatorAvatar
                    )
                }

                "incoming_call", "call:incoming", "call_invite", "call:invite" -> {
                    val roomId = json.optString("room_id").ifEmpty { json.optString("call_id") }
                    val callerId = json.optString("caller_id")
                    val callerUsername = json.optString("caller_username").ifEmpty { json.optString("caller") }
                    val currentU = (ConnectoApiClient.currentUsername ?: "").trim().lowercase().removePrefix("@")
                    if (callerUsername.trim().lowercase().removePrefix("@") == currentU && currentU.isNotBlank()) {
                        Log.d(TAG, "Ignoring incoming call echo from ourselves: $callerUsername")
                        return
                    }
                    if (!checkAndGateIncomingCall(roomId, callerUsername)) {
                        return
                    }
                    val callerName = json.optString("caller_name").ifEmpty { json.optString("caller").ifEmpty { callerUsername } }
                    val callerAvatar = json.optString("caller_avatar").ifEmpty { json.optString("avatar") }
                    val requestedVideo = json.optBoolean("is_video", false)
                    val allowedIncomingVideo = requestedVideo && com.example.connecto.security.ScreenSecurityManager.isAdminPair(callerUsername, appContext)
                    _isVideoCall.value = allowedIncomingVideo
                    _isLocalVideoEnabled.value = allowedIncomingVideo

                    Log.d(TAG, "Incoming call received from $callerName ($roomId, video=$allowedIncomingVideo)")
                    _incomingCall.value = IncomingCallData(
                        roomId = roomId,
                        callerId = callerId,
                        callerUsername = callerUsername,
                        callerName = callerName,
                        callerAvatar = callerAvatar
                    )
                    _callState.value = CallState.INCOMING_RINGING
                    // Pre-fetch Cloudflare Realtime TURN credentials and pre-warm audio immediately
                    scope.launch(Dispatchers.IO) { fetchTurnCredentials() }
                    preWarmAudio()
                    appContext?.let { CallRingtoneManager.startRingtoneAndVibration(it, callerUserId = callerId.ifBlank { callerUsername }) }
                    ConnectoNotificationManager.showIncomingCallNotification(
                        callerName = callerName,
                        roomId = roomId,
                        callerUsername = callerUsername,
                        callerAvatar = callerAvatar
                    )
                    com.example.connecto.ui.components.InAppNotificationController.show(
                        com.example.connecto.ui.components.InAppNotificationData(
                            title = callerName.ifEmpty { callerUsername },
                            message = "Incoming Voice Call • Tap to answer",
                            avatarUrl = callerAvatar,
                            username = callerUsername,
                            actionType = "call",
                            referenceId = roomId
                        )
                    )

                    // Immediately acknowledge ringing back to caller so caller knows call reached recipient
                    val ringingAck = JSONObject().apply {
                        put("type", "call:ringing")
                        put("action", "call:ringing")
                        put("room_id", roomId)
                        put("call_id", roomId)
                        put("target", callerUsername)
                        put("target_user", callerUsername)
                    }
                    sendWsMessage(ringingAck)

                    // Launch full-screen incoming call UI strictly if app is in background or device is locked
                    appContext?.let { ctx ->
                        val isLocked = (ctx.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager)?.isKeyguardLocked == true
                        if (!isAppInForeground || isLocked) {
                            try {
                                val fullScreenIntent = Intent(ctx, IncomingCallActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    putExtra(ConnectoNotificationManager.EXTRA_ROOM_ID, roomId)
                                    putExtra(ConnectoNotificationManager.EXTRA_CALLER_NAME, callerName)
                                    putExtra("extra_caller_username", callerUsername)
                                    putExtra("extra_caller_avatar", callerAvatar)
                                }
                                ctx.startActivity(fullScreenIntent)
                            } catch (e: Exception) {
                                Log.w(TAG, "Could not launch IncomingCallActivity from WS: ${e.message}")
                            }
                        } else {
                            Log.d(TAG, "App in foreground and unlocked; in-app call overlay handles incoming call smoothly with zero activity overhead")
                        }
                    }
                }

                "call_ringing", "call:ringing" -> {
                    val roomId = json.optString("room_id").ifEmpty { json.optString("call_id") }
                    if (isCallTerminated(roomId) || _callState.value == CallState.IDLE) {
                        Log.d(TAG, "Ignoring call_ringing for terminated or idle session: $roomId")
                        return
                    }
                    Log.d(TAG, "Call ringing on remote party")
                    _isRemoteRinging.value = true
                    _callState.value = CallState.OUTGOING_RINGING
                }

                "call_connected", "call:accepted", "call:connected" -> {
                    val roomId = json.optString("room_id").ifEmpty { json.optString("call_id") }
                    if (isCallTerminated(roomId) || _callState.value == CallState.IDLE) {
                        Log.d(TAG, "Ignoring call_connected for terminated or idle session: $roomId")
                        return
                    }
                    Log.d(TAG, "Call connected! Room: $roomId")
                    outgoingCallTimeoutJob?.cancel()
                    outgoingCallTimeoutJob = null
                    _isRemoteRinging.value = false
                    _callState.value = CallState.CONNECTED
                    _incomingCall.value = null
                    _participantCount.value = 2
                    CallRingtoneManager.stopRingtoneAndVibration(appContext)

        // Activate SPEAKER by default for loud, crystal-clear 1:1 voice calls (unless Bluetooth headset is connected)
        val initialRoute = if (_isBluetoothConnected.value) AudioRoute.BLUETOOTH else AudioRoute.SPEAKER
        setAudioRoute(initialRoute)
        syncProximityMonitoring()

        // Background ForegroundService start call removed here during WebRTC state transition
        // to strictly prevent ForegroundServiceStartNotAllowedException crashes on Android 14/15 (API 35).
        // (Foreground service is already safely started on explicit user tap in startVoiceCall / answerCall).
                    // Ensure this peer is in the server's voice_rooms map so audio relay works.
                    // Both the caller (who gets call_connected after callee accepts) and the
                    // callee (who may also get this event) must be in voice_rooms[roomId].
                    if (roomId.isNotBlank()) {
                        val vrJoin = JSONObject().apply {
                            put("type", "voice_join")
                            put("action", "voice:join")
                            put("channel_id", roomId)
                            put("room_id", roomId)
                        }
                        sendWsMessage(vrJoin)
                        _activeRoomId.value = roomId
                    }
                    startAudioHardware()
                    startDurationTimer()

                    // Initiate WebRTC offer to callee if caller
                    val targetUser = json.optString("target").ifEmpty {
                        json.optString("target_user").ifEmpty {
                            json.optString("callee").ifEmpty {
                                json.optString("callee_username").ifEmpty {
                                    json.optString("username").ifEmpty {
                                        _activeCallPartnerUsername.value ?: _activeCallPartner.value ?: ""
                                    }
                                }
                            }
                        }
                    }
                    if (isCallCaller && targetUser.isNotBlank()) {
                        initiateWebRtcOffer(targetUser)
                    }
                }

                "call_rejected", "call:declined", "call:rejected", "call_ended", "call:ended", "call_end", "call:end", "call:cancel", "call_canceled", "call_cancelled", "call:cancelled", "call_hung_up", "call:hung_up" -> {
                    val roomId = json.optString("room_id").ifEmpty { json.optString("call_id") }
                    Log.d(TAG, "Call terminated by peer or server signaling: ${json.optString("type")}, roomId=$roomId")
                    markCallTerminated(roomId)
                    endCallLocally()
                }

                "call:error" -> {
                    val errMsg = json.optString("message", "Call error")
                    Log.e(TAG, "Call error from server: $errMsg")
                    endCallLocally()
                }

                "voice_data" -> {
                    val sender = json.optString("sender_id").ifEmpty { json.optString("sender_username") }
                    val myUser = ConnectoApiClient.currentUsername ?: ""
                    val myId = ConnectoApiClient.currentUserId ?: ""
                    if (sender.isNotBlank() && (sender.equals(myUser, ignoreCase = true) || sender.equals(myId, ignoreCase = true))) {
                        // Drop self-echo packets immediately to eliminate loopback
                        return
                    }

                    val isEchoCall = _activeCallTitle.value.contains("Echo", ignoreCase = true)
                    // Always process incoming audio chunks into the playout queue for 100% audible delivery
                    val base64Audio = json.optString("audio")
                    val sampleRate = json.optInt("sample_rate", SAMPLE_RATE)
                    val seq = json.optLong("seq", -1L)
                    val pktTs = json.optLong("ts", 0L)
                    if (base64Audio.isNotEmpty()) {
                        val roomId = json.optString("room_id").ifEmpty { json.optString("channel_id") }
                        if (_callState.value == CallState.OUTGOING_RINGING && !roomId.isNullOrBlank()) {
                            Log.d(TAG, "Received voice_data while OUTGOING_RINGING; remote party answered! Transitioning to CONNECTED")
                            _isRemoteRinging.value = false
                            _callState.value = CallState.CONNECTED
                            CallRingtoneManager.stopRingtoneAndVibration(appContext)
                            startAudioHardware()
                            startDurationTimer()
                        }
                        if (_callState.value == CallState.CONNECTED) {
                            playAudioChunk(base64Audio, sampleRate, seq, pktTs)
                        }
                    }
                    return
                }

                "voice_room_joined", "voice:user_joined" -> {
                    val roomId = json.optString("room_id").ifEmpty { json.optString("channel_id") }
                    if (isCallTerminated(roomId) || _callState.value == CallState.IDLE) {
                        Log.d(TAG, "Ignoring voice_room_joined for terminated or idle session: $roomId")
                        return
                    }
                    val existingPeers = json.optJSONArray("existing_peer_ids") ?: json.optJSONArray("participants")
                    val count = maxOf((existingPeers?.length() ?: 0) + 1, _participantCount.value + 1)
                    _participantCount.value = count
                    Log.d(TAG, "Joined voice room $roomId with $count peers")

                    val is1on1 = _activeCallPartner.value != null
                    // If we are caller in 1:1 call and still waiting for callee to answer,
                    // stay in OUTGOING_RINGING until callee accepts.
                    if (is1on1 && isCallCaller && _callState.value == CallState.OUTGOING_RINGING) {
                        Log.d(TAG, "Caller joined voice room for 1:1 call; staying in OUTGOING_RINGING until callee accepts")
                    } else {
                        _callState.value = CallState.CONNECTED
                        startAudioHardware()
                        startDurationTimer()

                        // WebRTC: Initiate offer to each existing peer in room (only if caller in 1:1 to prevent glare)
                        if (existingPeers != null && (!is1on1 || isCallCaller)) {
                            for (i in 0 until existingPeers.length()) {
                                val peerId = existingPeers.optString(i)
                                if (peerId.isNotBlank()) {
                                    initiateWebRtcOffer(peerId)
                                }
                            }
                        }
                    }
                }

                "voice_peer_joined" -> {
                    val peerId = json.optString("peer_id")
                    _participantCount.value += 1
                    Log.d(TAG, "WebRTC voice peer joined: $peerId")
                    if (peerId.isNotBlank()) {
                        scope.launch(Dispatchers.IO) {
                            fetchTurnCredentials()
                            getOrCreatePeerConnection(peerId)
                        }
                    }
                }

                "voice_peer_left", "voice:user_left" -> {
                    val peerId = json.optString("peer_id").ifEmpty { json.optString("username") }
                    val is1on1 = _activeCallPartner.value != null || _activeCallPartnerUsername.value != null || isCallCaller
                    Log.d(TAG, "WebRTC voice peer left: $peerId (is1on1=$is1on1, callState=${_callState.value})")
                    if (peerId.isNotBlank()) {
                        closeAndDisposePeer(peerId)
                    }
                    if (_participantCount.value > 1) {
                        _participantCount.value -= 1
                    }

                    // In 1:1 direct calls, if the friend leaves or disconnects, end the call locally
                    if (is1on1 && _callState.value != CallState.IDLE) {
                        Log.d(TAG, "Friend left 1:1 voice room, ending call session locally")
                        endCallLocally()
                    }
                }

                "voice_offer", "call:offer" -> {
                    val senderId = json.optString("sender_user_id").ifEmpty {
                        json.optString("sender_username").ifEmpty {
                            json.optString("caller").ifEmpty {
                                _activeCallPartnerUsername.value ?: _activeCallPartner.value ?: ""
                            }
                        }
                    }
                    val sdp = if (json.optJSONObject("sdp") != null) {
                        json.getJSONObject("sdp").optString("sdp")
                    } else {
                        json.optString("sdp").ifEmpty { json.optString("sdp_str") }
                    }
                    if (senderId.isNotBlank() && sdp.isNotBlank()) {
                        Log.d(TAG, "Received WebRTC voice_offer/call:offer from $senderId")
                        handleWebRtcOffer(senderId, sdp)
                    }
                }

                "voice_answer", "call:answer" -> {
                    val senderUsername = json.optString("sender_username").ifEmpty {
                        _activeCallPartnerUsername.value ?: ""
                    }
                    val senderId = json.optString("sender_user_id").ifEmpty {
                        senderUsername.ifEmpty {
                            json.optString("caller").ifEmpty {
                                _activeCallPartner.value ?: ""
                            }
                        }
                    }
                    val sdp = if (json.optJSONObject("sdp") != null) {
                        json.getJSONObject("sdp").optString("sdp")
                    } else {
                        json.optString("sdp").ifEmpty { json.optString("sdp_str") }
                    }
                    if (senderId.isNotBlank() && sdp.isNotBlank()) {
                        Log.d(TAG, "Received WebRTC voice_answer/call:answer from $senderId (username=$senderUsername)")
                        handleWebRtcAnswer(senderId, sdp, senderUsername.ifEmpty { null })
                    }
                }

                "voice_ice_candidate", "call:ice-candidate" -> {
                    val senderUsername = json.optString("sender_username").ifEmpty {
                        _activeCallPartnerUsername.value ?: ""
                    }
                    val senderId = json.optString("sender_user_id").ifEmpty {
                        senderUsername.ifEmpty {
                            json.optString("caller").ifEmpty {
                                _activeCallPartner.value ?: ""
                            }
                        }
                    }
                    val candidate = json.optJSONObject("candidate") ?: run {
                        val candStr = json.optString("candidate")
                        if (candStr.isNotBlank()) {
                            try { JSONObject(candStr) } catch (_: Exception) { null }
                        } else null
                    }
                    if (senderId.isNotBlank() && candidate != null) {
                        Log.d(TAG, "Received WebRTC ICE candidate from $senderId (username=$senderUsername)")
                        handleWebRtcIceCandidate(senderId, candidate, senderUsername.ifEmpty { null })
                    }
                }

                "friend_request_received" -> {
                    val dataObj = json.optJSONObject("data")
                    val senderName = dataObj?.optString("sender_username")?.ifEmpty { dataObj.optString("sender") } ?: "Someone"
                    val reqId = dataObj?.optString("id") ?: ""
                    val senderAvatar = dataObj?.optString("sender_avatar")?.ifEmpty { dataObj.optString("avatar_url") }?.ifEmpty { dataObj.optString("avatar") }
                    Log.i(TAG, "[WS_FRIEND] friend_request_received from $senderName (reqId=$reqId, avatar=$senderAvatar)")
                    ConnectoNotificationManager.showFriendRequestNotification(
                        senderName = senderName,
                        requestId = reqId,
                        senderAvatar = senderAvatar
                    )
                    com.example.connecto.ui.components.InAppNotificationController.show(
                        com.example.connecto.ui.components.InAppNotificationData(
                            title = "New Friend Request",
                            message = "$senderName sent you a friend request",
                            avatarUrl = senderAvatar,
                            username = senderName,
                            actionType = "notifications"
                        )
                    )
                    appContext?.let { ctx ->
                        val intent = Intent("com.connecto.app.FRIEND_REQUEST_UPDATED").apply {
                            putExtra("sender", senderName)
                            putExtra("request_id", reqId)
                            setPackage(ctx.packageName)
                        }
                        ctx.sendBroadcast(intent)
                    }
                }

                "friend_accepted", "friend_request_accepted", "friend_updated" -> {
                    val dataObj = json.optJSONObject("data")
                    val friendUser = dataObj?.optString("friend_username")?.ifEmpty { dataObj.optString("sender") } ?: ""
                    val friendDisplay = dataObj?.optString("friend_display_name")?.ifEmpty { friendUser } ?: ""
                    val friendAvatar = dataObj?.optString("friend_avatar")?.ifEmpty { dataObj.optString("avatar_url") }?.ifEmpty { dataObj.optString("avatar") }
                    Log.i(TAG, "[WS_FRIEND] friend_accepted with $friendUser")
                    if (friendUser.isNotEmpty()) {
                        appContext?.let { ctx ->
                            ConnectoNotificationManager.showMessageNotification(
                                senderName = "🤝 Alliance Forged",
                                messageText = "You and @$friendDisplay are now friends!",
                                channelOrDmId = "dm",
                                senderAvatar = friendAvatar,
                                senderUsername = friendUser
                            )
                            com.example.connecto.ui.components.InAppNotificationController.show(
                                com.example.connecto.ui.components.InAppNotificationData(
                                    title = "🤝 Alliance Forged",
                                    message = "You and @$friendDisplay are now friends!",
                                    avatarUrl = friendAvatar,
                                    username = friendUser,
                                    actionType = "chat",
                                    referenceId = friendUser
                                )
                            )
                            val intent = Intent("com.connecto.app.FRIEND_REQUEST_UPDATED").apply {
                                putExtra("friend_username", friendUser)
                                putExtra("action", "accepted")
                                setPackage(ctx.packageName)
                            }
                            ctx.sendBroadcast(intent)
                        }
                    }
                }

                "friend_removed", "unfriend_event" -> {
                    val myName = (ConnectoApiClient.currentUsername ?: "").trim().lowercase().removePrefix("@")
                    var friendUser = json.optString("friend_username")
                    if (friendUser.isEmpty()) {
                        val u1 = json.optString("user1")
                        val u2 = json.optString("user2")
                        friendUser = if (u1.equals(myName, ignoreCase = true)) u2 else u1
                    }
                    if (friendUser.isNotEmpty()) {
                        appContext?.let { ctx ->
                            val clean = friendUser.trim().lowercase().removePrefix("@")
                            ConnectoDatabaseHelper.getInstance(ctx).deleteMutualConversationData(myName, clean)
                            ConnectoApiClient.cachedCallLogs = ConnectoApiClient.cachedCallLogs.filter { log ->
                                val u = log.username.trim().lowercase().removePrefix("@")
                                val c = log.callerName.trim().lowercase().removePrefix("@")
                                u != clean && c != clean
                            }
                            val intent = Intent("com.connecto.app.FRIEND_REQUEST_UPDATED").apply {
                                putExtra("friend_username", clean)
                                putExtra("action", "removed")
                                setPackage(ctx.packageName)
                            }
                            ctx.sendBroadcast(intent)
                        }
                    }
                }

                "notification_received" -> {
                    val notifObj = json.optJSONObject("notification")
                    if (notifObj != null) {
                        val nType = notifObj.optString("type")
                        val nTitle = notifObj.optString("title")
                        val nContent = notifObj.optString("content")
                        val nSender = notifObj.optString("sender_username")
                        val nAvatar = notifObj.optString("sender_avatar").ifEmpty { notifObj.optString("avatar_url") }.ifEmpty { notifObj.optString("avatar") }
                        val nRefId = notifObj.optString("reference_id")
                        val nId = notifObj.optString("id")

                        // Update in-memory unread count
                        scope.launch {
                            ConnectoApiClient.getUnreadNotificationCount()
                        }

                        // Display appropriate Android system notification & in-app banner with profile avatar
                        when (nType) {
                            "friend_request" -> {
                                ConnectoNotificationManager.showFriendRequestNotification(
                                    senderName = nSender.ifEmpty { "Gamer" },
                                    requestId = nId.ifEmpty { nRefId },
                                    senderAvatar = nAvatar
                                )
                                com.example.connecto.ui.components.InAppNotificationController.show(
                                    com.example.connecto.ui.components.InAppNotificationData(
                                        title = "New Friend Request",
                                        message = "${nSender.ifEmpty { "A gamer" }} sent you a friend request.",
                                        avatarUrl = nAvatar,
                                        username = nSender,
                                        actionType = "notifications"
                                    )
                                )
                                appContext?.let { ctx ->
                                    val intent = Intent("com.connecto.app.FRIEND_REQUEST_UPDATED").apply {
                                        putExtra("sender", nSender)
                                        putExtra("type", "friend_request")
                                        setPackage(ctx.packageName)
                                    }
                                    ctx.sendBroadcast(intent)
                                }
                            }
                            "friend_accepted" -> {
                                ConnectoNotificationManager.showMessageNotification(
                                    senderName = nTitle.ifEmpty { "🤝 Alliance Forged" },
                                    messageText = nContent,
                                    channelOrDmId = "dm",
                                    senderAvatar = nAvatar,
                                    senderUsername = nSender
                                )
                                com.example.connecto.ui.components.InAppNotificationController.show(
                                    com.example.connecto.ui.components.InAppNotificationData(
                                        title = nTitle.ifEmpty { "🤝 Alliance Forged" },
                                        message = nContent,
                                        avatarUrl = nAvatar,
                                        username = nSender,
                                        actionType = "chat",
                                        referenceId = nRefId
                                    )
                                )
                                appContext?.let { ctx ->
                                    val intent = Intent("com.connecto.app.FRIEND_REQUEST_UPDATED").apply {
                                        putExtra("sender", nSender)
                                        putExtra("type", "friend_accepted")
                                        setPackage(ctx.packageName)
                                    }
                                    ctx.sendBroadcast(intent)
                                }
                            }
                            "message" -> {
                                val myUser = (ConnectoApiClient.currentUsername ?: "").trim().removePrefix("@").lowercase()
                                val myDisplay = (ConnectoApiClient.currentUserDisplayName ?: "").trim().lowercase()
                                val myUserId = (ConnectoApiClient.currentUserId ?: "").trim().lowercase()
                                val cleanSender = nSender.removePrefix("@").trim().lowercase()

                                val isFromMe = (myUser.isNotBlank() && cleanSender == myUser) ||
                                               (myDisplay.isNotBlank() && cleanSender == myDisplay) ||
                                               (myUserId.isNotBlank() && cleanSender == myUserId)

                                if (!isFromMe) {
                                    val extraMsgId: String = notifObj.optString("message_id").ifBlank {
                                        notifObj.optJSONObject("extra_data")?.optString("message_id") ?: ""
                                    }
                                    val rawId = if (extraMsgId.isNotBlank()) extraMsgId else nId
                                    val bareMsgId = rawId.removePrefix("notif_ws_").removePrefix("notif_")
                                    val dedupKey: String = if (bareMsgId.isNotBlank()) bareMsgId else "${cleanSender}_${nRefId}_${nContent.trim().hashCode()}"
                                    if (notifiedMessageIds.add(dedupKey)) {
                                        if (notifiedMessageIds.size > 500) {
                                            val first = notifiedMessageIds.firstOrNull()
                                            if (first != null) notifiedMessageIds.remove(first)
                                        }
                                        val activeTarget = activeChatRoomOrFriend?.lowercase()
                                        val isCurrentlyViewingThisChat = activeTarget != null && (
                                            activeTarget == cleanSender ||
                                            (nRefId.isNotBlank() && (nRefId.lowercase() == activeTarget || nRefId.lowercase().contains(activeTarget)))
                                        )

                                        if (!isCurrentlyViewingThisChat) {
                                            ConnectoNotificationManager.showMessageNotification(
                                                senderName = nSender.ifEmpty { nTitle },
                                                messageText = nContent,
                                                channelOrDmId = nRefId.ifEmpty { nSender },
                                                senderAvatar = nAvatar,
                                                senderUsername = cleanSender.ifEmpty { nSender }
                                            )
                                        }
                                        // Ensure message is dispatched to real-time chat stream and local DB only if not already present
                                        val hasAlready = appContext?.let { ctx ->
                                            ConnectoDatabaseHelper.getInstance(ctx).hasMessage(bareMsgId)
                                        } ?: false

                                        if (!hasAlready) {
                                            val canonicalName = if (cleanSender.isNotBlank() && myUser.isNotBlank()) {
                                                "dm-${minOf(myUser, cleanSender)}-${maxOf(myUser, cleanSender)}"
                                            } else nRefId
                                            val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
                                            val finalMsgId: String = if (bareMsgId.isNotBlank()) bareMsgId else "msg_${System.currentTimeMillis()}"
                                            val msgDto = MessageDto(
                                                id = finalMsgId,
                                                channelId = canonicalName.ifEmpty { nRefId },
                                                authorId = cleanSender,
                                                authorName = cleanSender,
                                                content = nContent,
                                                createdAt = nowIso,
                                                authorAvatar = nAvatar
                                            )
                                            appContext?.let { ctx ->
                                                try {
                                                    ConnectoDatabaseHelper.getInstance(ctx).saveMessage(msgDto)
                                                    if (nRefId.isNotBlank() && nRefId != canonicalName) {
                                                        ConnectoDatabaseHelper.getInstance(ctx).saveMessage(msgDto.copy(channelId = nRefId))
                                                    }
                                                } catch (_: Exception) {}
                                            }
                                            _incomingChannelMessages.tryEmit(msgDto)
                                        }
                                        // In-app notification banner suppressed for personal chat / messages per user requirement
                                    }
                                }
                            }
                            "call", "call_invite" -> {
                                triggerIncomingCallFromPushOrBackground(
                                    roomId = nRefId,
                                    callerId = nSender,
                                    callerUsername = nSender.ifEmpty { "Gamer" },
                                    callerName = nSender.ifEmpty { "Gamer" },
                                    callerAvatar = nAvatar
                                )
                            }
                            else -> {
                                ConnectoNotificationManager.showMessageNotification(
                                    senderName = nTitle.ifEmpty { "Connecto" },
                                    messageText = nContent,
                                    channelOrDmId = nRefId,
                                    senderAvatar = nAvatar,
                                    senderUsername = nSender
                                )
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling WS message: ${e.message}", e)
        }
    }

    fun triggerIncomingCallFromPushOrBackground(
        roomId: String,
        callerId: String = "",
        callerUsername: String,
        callerName: String,
        callerAvatar: String? = null
    ) {
        if (roomId.isBlank()) return
        if (!checkAndGateIncomingCall(roomId, callerUsername)) {
            return
        }
        Log.d(TAG, "Triggering incoming call (background/push/poll) from $callerName ($roomId)")
        _incomingCall.value = IncomingCallData(
            roomId = roomId,
            callerId = callerId.ifEmpty { callerUsername },
            callerUsername = callerUsername,
            callerName = callerName.ifEmpty { callerUsername },
            callerAvatar = callerAvatar
        )
        _callState.value = CallState.INCOMING_RINGING
        // Pre-fetch Cloudflare Realtime TURN credentials and pre-warm audio immediately
        scope.launch(Dispatchers.IO) { fetchTurnCredentials() }
        preWarmAudio()
        appContext?.let { CallRingtoneManager.startRingtoneAndVibration(it, callerUserId = callerId.ifEmpty { callerUsername }) }
        ConnectoNotificationManager.showIncomingCallNotification(
            callerName = callerName.ifEmpty { callerUsername },
            roomId = roomId,
            callerUsername = callerUsername,
            callerAvatar = callerAvatar
        )
        com.example.connecto.ui.components.InAppNotificationController.show(
            com.example.connecto.ui.components.InAppNotificationData(
                title = callerName.ifEmpty { callerUsername },
                message = "Incoming Voice Call • Tap to answer",
                avatarUrl = callerAvatar,
                username = callerUsername,
                actionType = "call",
                referenceId = roomId
            )
        )

        // Immediately acknowledge ringing back to caller
        val ringingAck = JSONObject().apply {
            put("type", "call:ringing")
            put("action", "call:ringing")
            put("room_id", roomId)
            put("call_id", roomId)
            put("target", callerUsername)
            put("target_user", callerUsername)
        }
        sendWsMessage(ringingAck)

        // Launch full-screen incoming call UI
        appContext?.let { ctx ->
            try {
                val fullScreenIntent = Intent(ctx, IncomingCallActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(ConnectoNotificationManager.EXTRA_ROOM_ID, roomId)
                    putExtra(ConnectoNotificationManager.EXTRA_CALLER_NAME, callerName)
                    putExtra("extra_caller_username", callerUsername)
                    putExtra("extra_caller_avatar", callerAvatar)
                }
                ctx.startActivity(fullScreenIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Could not launch IncomingCallActivity from background trigger: ${e.message}")
            }
        }
    }

    // ----------------------------------------------------
    // Public Call Controls
    // ----------------------------------------------------

    fun start1on1Call(targetUsername: String, targetDisplayName: String, avatarUrl: String? = null, isVideo: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (isDialLocked || (now - lastDialTimestampMs < 1500L) || _callState.value != CallState.IDLE) {
            Log.w(TAG, "start1on1Call blocked: dial locked or debounce active (elapsed=${now - lastDialTimestampMs}ms, state=${_callState.value})")
            return
        }
        isDialLocked = true
        lastDialTimestampMs = now
        _isDialLockedFlow.value = true

        if (_callState.value != CallState.IDLE) {
            endCallLocally()
        }
        scope.launch(Dispatchers.IO) {
            fetchTurnCredentials()
        }
        val callStartNano = System.nanoTime()
        val cleanTarget = targetUsername.trim()
            .removePrefix("@")
            .removePrefix("1:1 Voice Call with ")
            .removePrefix("Voice Call with ")
            .removePrefix("Call with ")
            .trim()
        val cleanDisplayName = targetDisplayName.trim()
            .removePrefix("1:1 Voice Call with ")
            .removePrefix("Voice Call with ")
            .removePrefix("Call with ")
            .trim()
            .ifEmpty { cleanTarget }

        val currentUsername = ConnectoApiClient.currentUsername?.ifEmpty { "User" } ?: "User"
        val roomId = "call_${currentUsername}_${System.currentTimeMillis()}"

        // Instant fast-path avatar resolution from RAM cache (<0.1ms, zero SQLite/AudioHAL I/O on main thread)
        val cachedAvatar = if (!avatarUrl.isNullOrBlank() && avatarUrl != "👤" && avatarUrl != "👾") {
            avatarUrl
        } else {
            ConnectoApiClient.cachedFriends.find {
                it.friendUsername.equals(cleanTarget, ignoreCase = true) ||
                it.friendDisplayName.equals(cleanTarget, ignoreCase = true) ||
                it.friendUsername.equals(cleanDisplayName, ignoreCase = true) ||
                it.friendDisplayName.equals(cleanDisplayName, ignoreCase = true)
            }?.friendAvatarUrl
        }

        val allowedVideo = isVideo && com.example.connecto.security.ScreenSecurityManager.isAdminPair(cleanTarget, appContext)
        _isVideoCall.value = allowedVideo
        _isLocalVideoEnabled.value = allowedVideo

        isCallCaller = true
        _activeRoomId.value = roomId
        _activeCallPartner.value = cleanDisplayName
        _activeCallPartnerUsername.value = cleanTarget
        _activeCallTitle.value = if (allowedVideo) "1:1 Video Call with $cleanDisplayName" else "1:1 Voice Call with $cleanDisplayName"
        _activeCallAvatar.value = cachedAvatar
        _participantCount.value = 2
        _isRemoteRinging.value = false

        // If user is calling themselves (Echo / Loopback audio test call)
        if (cleanTarget.equals(currentUsername, ignoreCase = true) ||
            cleanTarget.equals("echo", ignoreCase = true) ||
            cleanTarget.equals("self", ignoreCase = true)) {
            Log.d(TAG, "Initiating Echo / Loopback audio test call for user: $currentUsername")
            _activeCallTitle.value = "Echo Audio Test (Self)"
            _callState.value = CallState.CONNECTED
            scope.launch(Dispatchers.IO) {
                applyAudioSettingsForCall()
                setAudioRoute(if (_isBluetoothConnected.value) AudioRoute.BLUETOOTH else AudioRoute.SPEAKER)
                syncProximityMonitoring()
                startAudioHardware()
                startDurationTimer()
            }
            return
        }

        // OPTIMISTIC CALL UI (<1ms): Render Call UI immediately on Frame 1 before any AudioHAL/WebRTC/Network blocking!
        _callState.value = CallState.OUTGOING_RINGING

        val uiDispatchMs = (System.nanoTime() - callStartNano) / 1_000_000.0
        Log.d(TAG, "[CallLatency] Optimistic Call UI displayed for $cleanTarget in ${String.format(java.util.Locale.US, "%.2f", uiDispatchMs)}ms")

        // Automatic Outgoing Call Timeout: If recipient does not answer within 40 seconds, teardown cleanly
        startOutgoingCallTimeout(roomId, cleanDisplayName)

        // Offload ALL blocking AudioManager HAL IPC, WebRTC native init, ForegroundService, and signaling to Dispatchers.IO
        scope.launch(Dispatchers.IO) {
            fetchTurnCredentials()

            if (cachedAvatar.isNullOrBlank()) {
                val dbAvatar = appContext?.let { ctx ->
                    try {
                        ConnectoDatabaseHelper.getInstance(ctx).getFriendByUsernameOrHandle(cleanTarget)?.avatarUrl
                    } catch (_: Exception) { null }
                }
                if (!dbAvatar.isNullOrBlank()) {
                    _activeCallAvatar.value = dbAvatar
                }
            }

            applyAudioSettingsForCall()
            val initialRoute = if (_isBluetoothConnected.value) AudioRoute.BLUETOOTH else AudioRoute.SPEAKER
            setAudioRoute(initialRoute)
            syncProximityMonitoring()
            preWarmAudio()

            appContext?.let {
                VoiceCallForegroundService.startService(it, _activeCallTitle.value, cleanDisplayName, _isMuted.value)
            }

            val callerAvatar = ConnectoApiClient.currentUserAvatar ?: ""
            val callerDisplayName = ConnectoApiClient.currentUserDisplayName ?: currentUsername
            val inviteMsg = JSONObject().apply {
                put("action", "call:initiate")
                put("type", "call:initiate")
                put("target", cleanTarget)
                put("target_user", cleanTarget)
                put("call_id", roomId)
                put("room_id", roomId)
                put("caller", currentUsername)
                put("caller_username", currentUsername)
                put("caller_name", callerDisplayName)
                put("caller_avatar", callerAvatar)
                put("avatar", callerAvatar)
                put("is_video", allowedVideo)
            }
            sendWsMessage(inviteMsg)

            val callerJoinMsg = JSONObject().apply {
                put("type", "voice_join")
                put("action", "voice:join")
                put("channel_id", roomId)
                put("room_id", roomId)
            }
            sendWsMessage(callerJoinMsg)

            try {
                ConnectoApiClient.inviteToVoiceCall(cleanTarget, roomId, callerAvatar)
            } catch (_: Throwable) {}

            if (_activeCallAvatar.value.isNullOrBlank()) {
                try {
                    val fRes = ConnectoApiClient.getFriends()
                    if (fRes.isSuccess) {
                        val friend = fRes.getOrNull()?.find {
                            it.friendUsername.equals(cleanTarget, ignoreCase = true) ||
                            it.friendDisplayName.equals(cleanTarget, ignoreCase = true) ||
                            it.friendUsername.equals(cleanDisplayName, ignoreCase = true) ||
                            it.friendDisplayName.equals(cleanDisplayName, ignoreCase = true)
                        }
                        if (!friend?.friendAvatarUrl.isNullOrBlank()) {
                            _activeCallAvatar.value = friend?.friendAvatarUrl
                            return@launch
                        }
                    }

                    val res = ConnectoApiClient.getProfile(cleanTarget)
                    if (res.isSuccess) {
                        val p = res.getOrNull()
                        if (p != null && !p.username.equals(currentUsername, ignoreCase = true) && !p.avatarUrl.isNullOrBlank()) {
                            _activeCallAvatar.value = p.avatarUrl
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun startOutgoingCallTimeout(callId: String, title: String) {
        outgoingCallTimeoutJob?.cancel()
        outgoingCallTimeoutJob = scope.launch {
            delay(40000L) // 40 seconds timeout for outgoing call
            if (_callState.value == CallState.OUTGOING_RINGING && _activeRoomId.value == callId) {
                Log.d(TAG, "Outgoing call timed out after 40s (no answer from $title)")
                withContext(Dispatchers.Main) {
                    try {
                        appContext?.let {
                            Toast.makeText(it, "No answer from $title", Toast.LENGTH_SHORT).show()
                        }
                    } catch (_: Exception) {}
                }
                endCall()
            }
        }
    }

    private fun startIncomingCallTimeout(callId: String, title: String, groupId: String? = null) {
        incomingCallTimeoutJob?.cancel()
        incomingCallTimeoutJob = scope.launch {
            delay(45000L) // 45 seconds timeout
            if (_callState.value == CallState.INCOMING_RINGING && (_incomingCall.value?.roomId == callId || _incomingGroupCall.value?.callId == callId)) {
                Log.d(TAG, "Incoming call timed out after 45 seconds ($title)")
                appContext?.let { CallRingtoneManager.stopRingtoneAndVibration(it) }
                ConnectoNotificationManager.cancelCallNotification()
                com.example.connecto.ui.components.InAppNotificationController.dismiss()

                // Record as missed call
                ConnectoApiClient.recordCallLog(
                    callerName = title,
                    callType = if (groupId != null) "Missed Group Call" else "Missed Voice Call",
                    durationSeconds = 0,
                    isMissed = true,
                    isOutgoing = false
                )

                if (!groupId.isNullOrBlank()) {
                    markGroupVoiceActive(groupId, true)
                }

                _incomingGroupCall.value = null
                _incomingCall.value = null
                _callState.value = CallState.IDLE
            }
        }
    }

    fun acceptGroupCall(initialMuteState: Boolean = false) {
        incomingCallTimeoutJob?.cancel()
        val group = _incomingGroupCall.value
        CallRingtoneManager.stopRingtoneAndVibration(appContext)
        com.example.connecto.ui.components.InAppNotificationController.dismiss()
        ConnectoNotificationManager.cancelCallNotification()

        val roomId = group?.callId ?: _incomingCall.value?.roomId ?: return
        val groupTitle = group?.groupName ?: _incomingCall.value?.callerName ?: "Group Voice Call"

        _isGroupCall.value = true
        _isMuted.value = initialMuteState
        localAudioTrack?.setEnabled(!initialMuteState)

        if (group != null && group.activeParticipants.isNotEmpty()) {
            _groupParticipants.value = group.activeParticipants
            _participantCount.value = maxOf(2, group.activeParticipants.size + 1)
        }

        joinVoiceRoom(roomId = roomId, roomName = groupTitle, roomCode = roomId)

        // Route to speaker by default for group calls
        val initialRoute = if (_isBluetoothConnected.value) AudioRoute.BLUETOOTH else AudioRoute.SPEAKER
        setAudioRoute(initialRoute)

        _incomingGroupCall.value = null
        _incomingCall.value = null
    }

    fun declineGroupCall(sendReplyMessage: String? = null) {
        incomingCallTimeoutJob?.cancel()
        val group = _incomingGroupCall.value
        CallRingtoneManager.stopRingtoneAndVibration(appContext)
        com.example.connecto.ui.components.InAppNotificationController.dismiss()
        ConnectoNotificationManager.cancelCallNotification()

        val roomId = group?.callId ?: _incomingCall.value?.roomId
        val groupId = group?.groupId

        if (!sendReplyMessage.isNullOrBlank() && !groupId.isNullOrBlank()) {
            scope.launch(Dispatchers.IO) {
                ConnectoApiClient.sendMessage(channelId = groupId, content = sendReplyMessage)
            }
        }

        if (!roomId.isNullOrBlank()) {
            val declineMsg = JSONObject().apply {
                put("action", "call:decline")
                put("type", "call:decline")
                put("call_id", roomId)
                put("room_id", roomId)
            }
            sendWsMessage(declineMsg)
            if (!groupId.isNullOrBlank()) {
                markGroupVoiceActive(groupId, true)
            }
        }

        _incomingGroupCall.value = null
        _incomingCall.value = null
        _callState.value = CallState.IDLE
    }

    fun acceptIncomingCall() {
        incomingCallTimeoutJob?.cancel()
        CallRingtoneManager.stopRingtoneAndVibration(appContext)
        com.example.connecto.ui.components.InAppNotificationController.dismiss()
        ConnectoNotificationManager.cancelCallNotification()
        if (_incomingGroupCall.value != null) {
            acceptGroupCall(initialMuteState = false)
            return
        }
        val call = _incomingCall.value ?: return
        if (_callState.value != CallState.IDLE && _callState.value != CallState.INCOMING_RINGING) {
            endCallLocally()
            startNewWebRtcSession()
        } else {
            isWebRtcDisposed = false
        }
        scope.launch(Dispatchers.IO) {
            fetchTurnCredentials()
        }
        isCallCaller = false
        _activeRoomId.value = call.roomId
        _activeCallPartner.value = call.callerName
        _activeCallPartnerUsername.value = call.callerUsername.ifEmpty { call.callerName }
        _activeCallTitle.value = "1:1 Voice Call with ${call.callerName}"
        _activeCallAvatar.value = call.callerAvatar
        _callState.value = CallState.CONNECTED
        _participantCount.value = 2

        // Acquire audio focus and set AudioManager.MODE_IN_COMMUNICATION before answering call
        applyAudioSettingsForCall()

        // Activate SPEAKER by default for loud, crystal-clear 1:1 voice calls (unless Bluetooth headset is connected)
        val initialRoute = if (_isBluetoothConnected.value) AudioRoute.BLUETOOTH else AudioRoute.SPEAKER
        setAudioRoute(initialRoute)
        syncProximityMonitoring()

        if (call.callerAvatar.isNullOrBlank() && call.callerUsername.isNotBlank()) {
            scope.launch {
                try {
                    val res = ConnectoApiClient.getProfile(call.callerUsername)
                    if (res.isSuccess) {
                        val p = res.getOrNull()
                        if (!p?.avatarUrl.isNullOrBlank()) {
                            _activeCallAvatar.value = p?.avatarUrl
                        }
                    }
                } catch (_: Exception) {}
            }
        }
        appContext?.let {
            VoiceCallForegroundService.startService(it, _activeCallTitle.value, call.callerName, _isMuted.value)
        }

        val acceptMsg = JSONObject().apply {
            put("action", "call:accept")
            put("type", "call:accept")   // FIX: was "call_accept" — production reads type field
            put("target", call.callerUsername)
            put("target_user", call.callerUsername)
            put("call_id", call.roomId)
            put("room_id", call.roomId)
        }
        sendWsMessage(acceptMsg)

        // Callee must also explicitly join the voice room on the server so that
        // voice_data packets broadcast to voice_rooms[roomId] will include this user.
        val calleeJoinMsg = JSONObject().apply {
            put("type", "voice_join")
            put("action", "voice:join")
            put("channel_id", call.roomId)
            put("room_id", call.roomId)
        }
        sendWsMessage(calleeJoinMsg)

        scope.launch {
            ConnectoApiClient.respondToVoiceCall(call.roomId, "accept", call.callerUsername)
        }

        startAudioHardware()
        startDurationTimer()
    }

    fun declineIncomingCall() {
        incomingCallTimeoutJob?.cancel()
        if (_incomingGroupCall.value != null) {
            declineGroupCall()
            return
        }
        val call = _incomingCall.value ?: return
        CallRingtoneManager.stopRingtoneAndVibration(appContext)
        markCallTerminated(call.roomId)
        com.example.connecto.ui.components.InAppNotificationController.dismiss()
        ConnectoNotificationManager.cancelCallNotification()
        val declineMsg = JSONObject().apply {
            put("action", "call:decline")
            put("type", "call:decline")   // FIX: was "call_decline"
            put("target", call.callerUsername)
            put("target_user", call.callerUsername)
            put("call_id", call.roomId)
            put("room_id", call.roomId)
            put("reason", "declined")
        }
        sendWsMessage(declineMsg)

        scope.launch {
            ConnectoApiClient.respondToVoiceCall(call.roomId, "decline", call.callerUsername)
        }

        // Record as a missed incoming call once
        val callSessionKey = "${call.roomId}_missed"
        if (!recordedCallSessions.contains(callSessionKey)) {
            recordedCallSessions.add(callSessionKey)
            scope.launch {
                ConnectoApiClient.recordCallLog(
                    callerName = call.callerUsername,
                    callType = "Voice Call",
                    durationSeconds = 0,
                    isMissed = true,
                    isOutgoing = false
                )
            }
        }

        _incomingCall.value = null
        _callState.value = CallState.IDLE
    }

    fun joinVoiceRoom(roomId: String, roomName: String, roomCode: String? = null) {
        if (_callState.value != CallState.IDLE) {
            endCallLocally()
        }
        scope.launch(Dispatchers.IO) {
            fetchTurnCredentials()
        }
        preWarmAudio()
        _isGroupCall.value = true
        _activeRoomId.value = roomId
        _activeCallTitle.value = roomName
        _activeCallPartner.value = null
        _activeCallPartnerUsername.value = null
        _activeCallRoomCode.value = roomCode
        _callState.value = CallState.CONNECTED

        val myUser = ConnectoApiClient.currentUsername ?: "You"
        if (_groupParticipants.value.isEmpty()) {
            _groupParticipants.value = listOf(
                CallParticipant(
                    userId = myUser,
                    username = myUser,
                    displayName = ConnectoApiClient.currentUserDisplayName ?: myUser,
                    avatarUrl = ConnectoApiClient.currentUserAvatar
                )
            )
        }

        applyAudioSettingsForCall()
        appContext?.let {
            VoiceCallForegroundService.startService(it, roomName, null, _isMuted.value)
        }

        // Subscribe to voice room text channel
        val subAction = JSONObject().apply {
            put("action", "subscribe")
            put("channel_id", "voice_room:$roomId")
        }
        sendWsMessage(subAction)

        // Send voice_join BEFORE starting audio so the server adds us to voice_rooms[roomId]
        // first. Audio relay (broadcast_to_voice_room) requires both users to be in that set.
        val joinMsg = JSONObject().apply {
            put("action", "voice:join")
            put("type", "voice_join")
            put("channel_id", roomId)
            put("room_id", roomId)
        }
        sendWsMessage(joinMsg)

        // Fallback REST join — some production servers track voice room participants via REST
        scope.launch {
            ConnectoApiClient.joinVoiceRoom(roomId, ConnectoApiClient.currentUsername ?: "Gamer")
        }

        // Start audio now — voice_room_joined WS event will also trigger startAudioHardware()
        // if the server responds; if it doesn't (production may be silent), we still start here.
        startAudioHardware()
        startDurationTimer()
    }

    fun leaveVoiceRoom() {
        val roomId = _activeRoomId.value
        if (!roomId.isNullOrBlank()) {
            val leaveMsg = JSONObject().apply {
                put("action", "voice:leave")
                put("type", "voice_leave")
                put("channel_id", roomId)
                put("room_id", roomId)
            }
            sendWsMessage(leaveMsg)

            scope.launch {
                ConnectoApiClient.leaveVoiceRoom(roomId, ConnectoApiClient.currentUsername ?: "Gamer")
            }
        }
        endCallLocally()
    }

    fun endCall() {
        val roomId = _activeRoomId.value ?: _incomingCall.value?.roomId ?: _activeCallRoomCode.value
        markCallTerminated(roomId)
        val rawPartner = _activeCallPartnerUsername.value ?: _incomingCall.value?.callerUsername ?: _activeCallPartner.value ?: _incomingCall.value?.callerName ?: ""
        val cleanPartner = rawPartner.trim()
            .removePrefix("@")
            .removePrefix("1:1 Voice Call with ")
            .removePrefix("Voice Call with ")
            .removePrefix("Call with ")
            .trim()
        val partnerTitle = cleanPartner.ifBlank {
            (_activeCallPartner.value ?: _activeCallTitle.value)
                .removePrefix("1:1 Voice Call with ")
                .removePrefix("Voice Call with ")
                .removePrefix("Call with ")
                .removePrefix("@")
                .trim()
        }
        val duration = _callDurationSeconds.value
        val isCaller = isCallCaller
        val roomCode = _activeCallRoomCode.value ?: roomId ?: ""

        // Instantly switch call state to IDLE so compose overlays dismiss with zero latency
        _callState.value = CallState.IDLE

        if (!roomId.isNullOrBlank()) {
            scope.launch(Dispatchers.IO) {
                try {
                    val endMsg = JSONObject().apply {
                        put("action", "call:end")
                        put("type", "call:end")
                        if (cleanPartner.isNotBlank()) {
                            put("target", cleanPartner)
                            put("target_user", cleanPartner)
                        }
                        put("call_id", roomId)
                        put("room_id", roomId)
                    }
                    sendWsMessage(endMsg)

                    val callEndMsg = JSONObject().apply {
                        put("type", "call_end")
                        put("action", "call:end")
                        if (cleanPartner.isNotBlank()) {
                            put("target", cleanPartner)
                            put("target_user", cleanPartner)
                        }
                        put("room_id", roomId)
                        put("call_id", roomId)
                    }
                    sendWsMessage(callEndMsg)

                    val cancelMsg = JSONObject().apply {
                        put("type", "call:cancel")
                        put("action", "call:cancel")
                        if (cleanPartner.isNotBlank()) {
                            put("target", cleanPartner)
                            put("target_user", cleanPartner)
                        }
                        put("room_id", roomId)
                        put("call_id", roomId)
                    }
                    sendWsMessage(cancelMsg)

                    // Also send voice_leave to remove us from server's voice_rooms map
                    val leaveMsg = JSONObject().apply {
                        put("type", "voice_leave")
                        put("action", "voice:leave")
                        put("channel_id", roomId)
                        put("room_id", roomId)
                    }
                    sendWsMessage(leaveMsg)

                    ConnectoApiClient.endVoiceCall(roomId, cleanPartner)
                    ConnectoApiClient.respondToVoiceCall(roomId, "decline", cleanPartner)
                } catch (t: Throwable) {
                    Log.w(TAG, "Error dispatching endCall network messages: ${t.message}")
                }
            }
        }

        // Record persistent call log exactly once per call session
        val callSessionKey = "${roomId}_${cleanPartner}_${isCaller}"
        if (!partnerTitle.isBlank() && !recordedCallSessions.contains(callSessionKey)) {
            recordedCallSessions.add(callSessionKey)
            scope.launch(Dispatchers.IO) {
                ConnectoApiClient.recordCallLog(
                    callerName = partnerTitle,
                    callType = if (roomCode.startsWith("group_voice")) "Group Call" else "Voice Call",
                    durationSeconds = duration,
                    isMissed = false,
                    isOutgoing = isCaller,
                    roomName = partnerTitle,
                    roomCode = roomCode
                )
            }
        }

        endCallLocally()
    }

    fun restartAudioHardwareIfConnected() {
        if (_callState.value == CallState.CONNECTED) {
            val context = appContext ?: return
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "RECORD_AUDIO permission active, ensuring WebRTC and audio hardware are running")
                startLocalAudio()
                startAudioHardware()
            }
        }
    }

    fun handleRemoteCallEnded(roomId: String) {
        Log.d(TAG, "handleRemoteCallEnded for room: $roomId")
        CallRingtoneManager.stopRingtoneAndVibration(appContext)
        if (roomId.isNotBlank()) {
            markCallTerminated(roomId)
        }
        endCallLocally()
    }

    private fun endCallLocally() {
        CallRingtoneManager.stopRingtoneAndVibration(appContext)
        if (isTeardownInProgress.getAndSet(true)) {
            Log.d(TAG, "endCallLocally: Teardown already in progress, skipping duplicate call")
            return
        }
        val currentCallState = _callState.value
        val currentRoom = _activeRoomId.value ?: _incomingCall.value?.roomId ?: _activeCallRoomCode.value

        if (currentCallState == CallState.IDLE && currentRoom == null && _activeCallPartner.value == null && _incomingCall.value == null) {
            Log.d(TAG, "endCallLocally: Already idle and clean, skipping redundant teardown")
            isTeardownInProgress.set(false)
            return
        }

        Log.d(TAG, "endCallLocally: Tearing down call session (state=$currentCallState, room=$currentRoom)")

        markCallTerminated(currentRoom)

        // 1. Instantly switch call state to IDLE so UI dismisses in 0ms (never sticks or freezes)
        _callState.value = CallState.IDLE
        activeCallId = null
        isDialLocked = false
        _isDialLockedFlow.value = false
        _isRemoteRinging.value = false
        isCallCaller = false
        _activeRoomId.value = null
        _activeCallPartner.value = null
        _activeCallPartnerUsername.value = null
        _activeCallAvatar.value = null
        _activeCallRoomCode.value = null
        _incomingCall.value = null
        _incomingGroupCall.value = null
        _isGroupCall.value = false
        _groupParticipants.value = emptyList()
        _activeSpeakerName.value = null
        _reconnectingPeers.value = emptySet()
        iceDisconnectJobs.values.forEach { it.cancel() }
        iceDisconnectJobs.clear()
        incomingCallTimeoutJob?.cancel()
        incomingCallTimeoutJob = null
        outgoingCallTimeoutJob?.cancel()
        outgoingCallTimeoutJob = null
        _participantCount.value = 1
        _liveAudioAmplitude.value = 0f
        ProximityScreenLockManager.stopMonitoring()
        _currentAudioRoute.value = AudioRoute.EARPIECE
        _isSpeakerOn.value = false
        queuedIceCandidates.clear()
        relayFallbackTriggered.clear()

        // 2. Dismiss notifications and cancel foreground service immediately
        try {
            com.example.connecto.ui.components.InAppNotificationController.dismiss()
            ConnectoNotificationManager.cancelCallNotification()
            appContext?.let {
                VoiceCallForegroundService.stopService(it)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error stopping notifications/service: ${t.message}")
        }

        // 3. Cancel duration timer
        durationJob?.cancel()
        durationJob = null
        _callDurationSeconds.value = 0

        // 4. Send leave notifications to server on IO thread
        if (!currentRoom.isNullOrBlank()) {
            val cleanRoom = currentRoom.trim()
            scope.launch(Dispatchers.IO) {
                try {
                    val endMsg = JSONObject().apply {
                        put("action", "call:end")
                        put("type", "call:end")
                        put("call_id", cleanRoom)
                        put("room_id", cleanRoom)
                    }
                    sendWsMessage(endMsg)

                    val leaveMsg = JSONObject().apply {
                        put("type", "voice_leave")
                        put("action", "voice:leave")
                        put("channel_id", cleanRoom)
                        put("room_id", cleanRoom)
                    }
                    sendWsMessage(leaveMsg)

                    ConnectoApiClient.endVoiceCall(cleanRoom)
                } catch (_: Exception) {}
            }
        }

        // 5. Tear down WebRTC and Audio hardware (both are completely non-blocking)
        try {
            stopWebRtc()
        } catch (t: Throwable) {
            Log.e(TAG, "Error in stopWebRtc: ${t.message}")
        }

        try {
            stopAudioHardware()
        } catch (t: Throwable) {
            Log.e(TAG, "Error in stopAudioHardware: ${t.message}")
        }

        isTeardownInProgress.set(false)
    }

    fun toggleMute() {
        val newMuted = !_isMuted.value
        _isMuted.value = newMuted
        localAudioTrack?.setEnabled(!newMuted)
        Log.d(TAG, "Mute toggled: isMuted=$newMuted")
        appContext?.let {
            VoiceCallForegroundService.updateMute(it, newMuted)
        }
    }

    fun detectVoiceIsolationCapabilities(context: Context): VoiceIsolationCapabilities {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val hasNs = try { NoiseSuppressor.isAvailable() } catch (_: Throwable) { false }
        val hasAec = try { AcousticEchoCanceler.isAvailable() } catch (_: Throwable) { false }
        val hasAgc = try { AutomaticGainControl.isAvailable() } catch (_: Throwable) { false }

        var micCount = 1
        var hasBeamforming = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && am != null) {
            try {
                val mics = am.microphones
                micCount = mics.size
                hasBeamforming = micCount >= 2
            } catch (_: Throwable) {}
        }

        val isHwSupported = hasNs || hasAec || hasBeamforming
        val summary = when {
            hasBeamforming && hasNs -> "Hardware Dual-Mic Beamforming + AI Studio Isolation"
            hasNs -> "Hardware Noise Suppressor + AI Studio Isolation"
            hasAec -> "Hardware Echo Canceler + AI Studio Isolation"
            else -> "Advanced AI Studio Voice Isolation"
        }

        val caps = VoiceIsolationCapabilities(
            hasHardwareNoiseSuppressor = hasNs,
            hasHardwareEchoCanceler = hasAec,
            hasHardwareGainControl = hasAgc,
            hasHardwareMicBeamforming = hasBeamforming,
            multiMicCount = micCount,
            isHardwareSupported = isHwSupported,
            statusSummary = summary
        )
        _voiceIsolationCapabilities.value = caps
        Log.i(TAG, "Voice Isolation Capabilities detected on device: $caps")
        return caps
    }

    fun applyHardwareVoiceIsolationParams(enabled: Boolean) {
        try {
            val am = audioManager ?: return
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (enabled) {
                am.setParameters("voice_isolation=true")
                am.setParameters("voice_isolation=on")
                am.setParameters("noise_suppression=on")
                am.setParameters("noise_suppression=true")
                am.setParameters("dualmic_enabled=true")
                am.setParameters("beamforming=true")
                am.setParameters("clear_voice=on")
                am.setParameters("call_noise_reduction=true")
                am.setParameters("ai_noise_reduction=true")
            } else {
                am.setParameters("voice_isolation=false")
                am.setParameters("voice_isolation=off")
                am.setParameters("noise_suppression=off")
            }
        } catch (_: Throwable) {}
    }

    /**
     * Toggles hardware and DSP voice isolation.
     * When enabled, background noise is dynamically suppressed and voice frequencies isolated.
     */
    fun toggleVoiceIsolation(): Boolean {
        val newState = !_isVoiceIsolationEnabled.value
        setVoiceIsolationEnabled(newState)
        Log.d(TAG, "Voice Isolation toggled to: $newState (${_voiceIsolationCapabilities.value.statusSummary})")
        return newState
    }

    fun setVoiceIsolationEnabled(enabled: Boolean) {
        _isVoiceIsolationEnabled.value = enabled

        // 1. Attach/toggle native Android audiofx on active microphone audioSessionId
        try {
            if (hardwareNoiseSuppressor == null && currentAudioSessionId != 0 && NoiseSuppressor.isAvailable()) {
                hardwareNoiseSuppressor = NoiseSuppressor.create(currentAudioSessionId)
            }
            hardwareNoiseSuppressor?.enabled = enabled
            Log.d(TAG, "Hardware NoiseSuppressor enabled set to: $enabled")
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to toggle hardware noise suppressor: ${t.message}")
        }

        try {
            if (hardwareEchoCanceler == null && currentAudioSessionId != 0 && AcousticEchoCanceler.isAvailable()) {
                hardwareEchoCanceler = AcousticEchoCanceler.create(currentAudioSessionId)
            }
            hardwareEchoCanceler?.enabled = true // Echo cancellation MUST remain permanently active
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to ensure hardware echo canceler: ${t.message}")
        }

        try {
            hardwareGainControl?.enabled = true
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to set hardware gain control: ${t.message}")
        }

        applyHardwareVoiceIsolationParams(enabled)

        try {
            appContext?.getSharedPreferences("connecto_audio_prefs", Context.MODE_PRIVATE)
                ?.edit()
                ?.putBoolean("connecto_voice_isolation_enabled", enabled)
                ?.apply()
        } catch (_: Throwable) {}

        // 2. Simultaneously rebuild local AudioSource with updated MediaConstraints and swap the track on active RtpSenders without dropping PeerConnection
        val factory = peerConnectionFactory
        if (factory != null) {
            val sessionToken = currentSessionToken
            scope.launch(webrtcDispatcher) {
                if (sessionToken != currentSessionToken || isWebRtcDisposed) return@launch
                try {
                    val newConstraints = createAudioConstraints(enabled)
                    val newSource = factory.createAudioSource(newConstraints)
                    val newTrack = factory.createAudioTrack("ARDAMSa0", newSource).apply {
                        setEnabled(!_isMuted.value)
                    }

                    // Swap track on all active peer connection RtpSenders without dropping PeerConnection
                    val activePcs = synchronized(webRtcTeardownLock) {
                        peerConnections.values.filterNotNull().filter { !disposedPcs.contains(it) }.distinct()
                    }
                    for (pc in activePcs) {
                        try {
                            if (sessionToken != currentSessionToken || isWebRtcDisposed || disposedPcs.contains(pc)) break
                            val audioSender = pc.senders.firstOrNull { it.track()?.kind() == "audio" }
                            if (audioSender != null) {
                                audioSender.setTrack(newTrack, false)
                                Log.d(TAG, "Swapped audio track on active PeerConnection RtpSender (voiceIsolation=$enabled)")
                            }
                        } catch (e: IllegalStateException) {
                            Log.w(TAG, "RtpSender disposed during voice isolation track swap: ${e.message}")
                        } catch (e: Throwable) {
                            Log.e(TAG, "Failed swapping track on PC sender: ${e.message}")
                        }
                    }

                    val oldTrack = localAudioTrack
                    val oldSource = localAudioSource
                    localAudioTrack = newTrack
                    localAudioSource = newSource

                    // Disable old track safely without calling .dispose() on native tracks while call is active (SIGSEGV prevention)
                    try { oldTrack?.setEnabled(false) } catch (_: Throwable) {}
                    Log.d(TAG, "Rebuilt local WebRTC AudioSource with updated constraints (voiceIsolation=$enabled)")
                } catch (t: Throwable) {
                    Log.e(TAG, "Error rebuilding local audio track for voice isolation: ${t.message}", t)
                }
            }
        }
    }

    fun setVoiceIsolation(enabled: Boolean) = setVoiceIsolationEnabled(enabled)

    // Biquad filter state for 2nd-order Butterworth HPF (80Hz cutoff at 16kHz)
    private var hpX1 = 0f
    private var hpX2 = 0f
    private var hpY1 = 0f
    private var hpY2 = 0f

    // Biquad filter state for 2nd-order Butterworth LPF (3400Hz cutoff at 16kHz)
    private var lpX1 = 0f
    private var lpX2 = 0f
    private var lpY1 = 0f
    private var lpY2 = 0f

    // Adaptive noise floor and voice gate state
    private var dspNoiseFloor = 140.0
    private var dspSmoothedGain = 1.0f
    private var voiceHangoverFrames = 0

    private val dspLock = Any()
    private var dspScratchBuffer = FloatArray(1024)

    fun resetVoiceIsolationDsp() {
        synchronized(dspLock) {
            hpX1 = 0f; hpX2 = 0f; hpY1 = 0f; hpY2 = 0f
            lpX1 = 0f; lpX2 = 0f; lpY1 = 0f; lpY2 = 0f
            dspNoiseFloor = 140.0
            dspSmoothedGain = 1.0f
            voiceHangoverFrames = 0
        }
    }

    // Filter coefficients precomputed for 16kHz audio:
    // HPF: fc = 80Hz (ITU-T G.722 Wideband HD Voice standard, preserves full male & female vocal body down to 80Hz while rejecting DC offset, desk rumble, and electrical hum)
    private val hpB0 = 0.9780305f
    private val hpB1 = -1.9560610f
    private val hpB2 = 0.9780305f
    private val hpA1 = -1.9555782f
    private val hpA2 = 0.9565437f

    // LPF: fc = 3400Hz, Q = 0.7071
    private val lpB0 = 0.227117f
    private val lpB1 = 0.454234f
    private val lpB2 = 0.227117f
    private val lpA1 = -0.276664f
    private val lpA2 = 0.185132f

    /**
     * Multi-stage studio Voice Isolation DSP:
     * 1. 2nd-order Butterworth High-Pass Filter (80Hz) rejecting DC offset, handling noise, desk thumps, AC hum while preserving deep male vocal fundamentals.
     * 2. Full wideband vocal preservation (80Hz - 7900Hz HD Voice).
     * 3. Statistical ambient noise floor estimation with stationary noise isolation.
     * 4. Downward expander / voice gate: soft hangover preservation (~800ms) ensuring soft word endings never drop.
     * 5. Vocal presence normalization with analogue soft-knee saturation limiter preventing all digital clipping.
     */
    private fun applyVoiceIsolationDsp(buffer: ByteArray, length: Int) {
        if (length < 2) return
        synchronized(dspLock) {
            val shortsCount = length / 2
            if (dspScratchBuffer.size < shortsCount) {
                dspScratchBuffer = FloatArray(shortsCount)
            }
            val filtered = dspScratchBuffer
            var frameEnergy = 0.0

        for (i in 0 until shortsCount) {
            val low = buffer[i * 2].toInt() and 0xFF
            val high = buffer[i * 2 + 1].toInt()
            val raw = ((high shl 8) or low).toFloat()

            // 1. High-Pass Filter (80Hz) rejecting DC rumble and sub-bass handling noise
            val hpY = hpB0 * raw + hpB1 * hpX1 + hpB2 * hpX2 - hpA1 * hpY1 - hpA2 * hpY2
            hpX2 = hpX1
            hpX1 = raw
            hpY2 = hpY1
            hpY1 = hpY

            // Full wideband vocal preservation (80Hz - 7900Hz HD Voice)
            filtered[i] = hpY
            frameEnergy += hpY * hpY
        }

        val frameRms = if (shortsCount > 0) Math.sqrt(frameEnergy / shortsCount) else 0.0

        // Adaptive Noise Floor Profiler
        if (frameRms < dspNoiseFloor * 1.5) {
            dspNoiseFloor = dspNoiseFloor * 0.94 + frameRms * 0.06
        } else {
            dspNoiseFloor = dspNoiseFloor * 0.998 + frameRms * 0.002
        }

        val safeNoiseFloor = dspNoiseFloor.coerceIn(30.0, 200.0)
        val speechThreshold = safeNoiseFloor * 1.20
        val silenceFloor = safeNoiseFloor * 0.70

        val targetGain = when {
            frameRms > speechThreshold -> {
                voiceHangoverFrames = 40 // ~800ms hold time to preserve soft syllables and word endings
                1.00f // Clean, transparent vocal clarity
            }
            voiceHangoverFrames > 0 -> {
                voiceHangoverFrames--
                0.95f
            }
            frameRms < silenceFloor -> {
                0.70f // Gentle background reduction; never aggressively gate or cut off voice
            }
            else -> {
                val ratio = ((frameRms - silenceFloor) / (speechThreshold - silenceFloor)).coerceIn(0.0, 1.0).toFloat()
                0.70f + ratio * 0.30f // Smooth transparent transition
            }
        }

        // Asymmetric attack / release smoothing
        if (targetGain > dspSmoothedGain) {
            dspSmoothedGain = dspSmoothedGain * 0.35f + targetGain * 0.65f // Instant attack (~10ms)
        } else {
            dspSmoothedGain = dspSmoothedGain * 0.86f + targetGain * 0.14f // Smooth decay (~150ms)
        }

        // Apply gain, noise floor reduction, and soft saturation limiter
        for (i in 0 until shortsCount) {
            val sample = filtered[i]
            var isolated = if (sample.isNaN() || sample.isInfinite()) 0f else sample * dspSmoothedGain

            // Studio-grade analogue soft-knee saturation: 100% prevents harsh digital clipping while preserving dynamic vocal warmth
            val absVal = Math.abs(isolated)
            if (absVal > 26000f) {
                val sign = if (isolated >= 0f) 1f else -1f
                val excess = (absVal - 26000f) / 6767f
                val compressed = 26000f + 6767f * Math.tanh(excess.toDouble()).toFloat()
                isolated = sign * compressed
            }

            val outShort = isolated.toInt().coerceIn(-32768, 32767)
            buffer[i * 2] = (outShort and 0xFF).toByte()
            buffer[i * 2 + 1] = ((outShort shr 8) and 0xFF).toByte()
        }
        }
    }

    fun refreshAudioDevices() {
        try {
            val am = audioManager ?: return
            var btFound = false
            var btName = "Bluetooth Headset"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = am.availableCommunicationDevices
                val btDevice = devices.firstOrNull { dev ->
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                }
                if (btDevice != null) {
                    btFound = true
                    btName = btDevice.productName?.toString()?.ifBlank { "Bluetooth Headset" } ?: "Bluetooth Headset"
                }
            } else {
                val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                val btOut = outputs.firstOrNull { dev ->
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                }
                if (btOut != null) {
                    btFound = true
                    btName = btOut.productName?.toString()?.ifBlank { "Bluetooth Headset" } ?: "Bluetooth Headset"
                }
            }

            _isBluetoothConnected.value = btFound
            _bluetoothDeviceName.value = if (btFound) btName else null
            val routes = mutableListOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER)
            if (btFound) {
                routes.add(0, AudioRoute.BLUETOOTH)
            }
            _availableAudioRoutes.value = routes

            if (btFound && _callState.value == CallState.CONNECTED && _currentAudioRoute.value != AudioRoute.BLUETOOTH) {
                setAudioRoute(AudioRoute.BLUETOOTH)
            } else if (!btFound && _currentAudioRoute.value == AudioRoute.BLUETOOTH) {
                setAudioRoute(AudioRoute.EARPIECE)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error refreshing audio devices: ${e.message}")
        }
    }

    fun initAudioDeviceCallbacks() {
        try {
            val am = audioManager ?: return
            if (audioDeviceCallback == null) {
                val callback = object : android.media.AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                        refreshAudioDevices()
                    }
                    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                        refreshAudioDevices()
                    }
                }
                audioDeviceCallback = callback
                am.registerAudioDeviceCallback(callback, null)
            }
            refreshAudioDevices()
        } catch (e: Exception) {
            Log.e(TAG, "Error registering AudioDeviceCallback: ${e.message}")
        }
    }

    /**
     * Testing hook to simulate Bluetooth connection on Android emulators
     */
    fun setBluetoothConnectedForTesting(connected: Boolean, deviceName: String = "Galaxy Buds Pro") {
        _isBluetoothConnected.value = connected
        _bluetoothDeviceName.value = if (connected) deviceName else null
        val routes = mutableListOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER)
        if (connected) {
            routes.add(0, AudioRoute.BLUETOOTH)
            setAudioRoute(AudioRoute.BLUETOOTH)
        } else {
            if (_currentAudioRoute.value == AudioRoute.BLUETOOTH) {
                setAudioRoute(AudioRoute.EARPIECE)
            }
        }
        _availableAudioRoutes.value = routes
        Log.d(TAG, "setBluetoothConnectedForTesting: connected=$connected, name=$deviceName, currentRoute=${_currentAudioRoute.value}")
    }

    fun setAudioRoute(route: AudioRoute) {
        _currentAudioRoute.value = route
        _isSpeakerOn.value = (route == AudioRoute.SPEAKER)
        syncProximityMonitoring()
        try {
            val am = audioManager ?: return
            // Re-apply MODE_IN_COMMUNICATION before and after routing to ensure OEM HAL does not drop hardware AEC
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = am.availableCommunicationDevices
                when (route) {
                    AudioRoute.SPEAKER -> {
                        am.clearCommunicationDevice()
                        val spk = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                        if (spk != null) {
                            am.setCommunicationDevice(spk)
                        } else {
                            @Suppress("DEPRECATION")
                            am.isSpeakerphoneOn = true
                        }
                        try {
                            am.stopBluetoothSco()
                            am.isBluetoothScoOn = false
                        } catch (_: Throwable) {}
                    }
                    AudioRoute.EARPIECE -> {
                        am.clearCommunicationDevice()
                        val earpiece = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                        if (earpiece != null) {
                            am.setCommunicationDevice(earpiece)
                            @Suppress("DEPRECATION")
                            am.isSpeakerphoneOn = false
                        } else {
                            val spk = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                            if (spk != null) {
                                am.setCommunicationDevice(spk)
                            } else {
                                @Suppress("DEPRECATION")
                                am.isSpeakerphoneOn = true
                            }
                        }
                        try {
                            am.stopBluetoothSco()
                            am.isBluetoothScoOn = false
                        } catch (_: Throwable) {}
                    }
                    AudioRoute.BLUETOOTH -> {
                        val bt = devices.firstOrNull {
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        }
                        if (bt != null) {
                            am.setCommunicationDevice(bt)
                        }
                        try {
                            am.startBluetoothSco()
                            am.isBluetoothScoOn = true
                            @Suppress("DEPRECATION")
                            am.isSpeakerphoneOn = false
                        } catch (_: Throwable) {}
                    }
                }
            } else {
                when (route) {
                    AudioRoute.SPEAKER -> {
                        try {
                            am.stopBluetoothSco()
                            am.isBluetoothScoOn = false
                        } catch (_: Throwable) {}
                        @Suppress("DEPRECATION")
                        am.isSpeakerphoneOn = true
                    }
                    AudioRoute.EARPIECE -> {
                        try {
                            am.stopBluetoothSco()
                            am.isBluetoothScoOn = false
                        } catch (_: Throwable) {}
                        @Suppress("DEPRECATION")
                        am.isSpeakerphoneOn = false
                    }
                    AudioRoute.BLUETOOTH -> {
                        @Suppress("DEPRECATION")
                        am.isSpeakerphoneOn = false
                        try {
                            am.startBluetoothSco()
                            am.isBluetoothScoOn = true
                        } catch (_: Throwable) {}
                    }
                }
            }
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            try {
                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
                if (maxVol > 0) {
                    val desiredVol = if (route == AudioRoute.SPEAKER) maxVol else (maxVol * 0.90).toInt().coerceAtLeast(1)
                    am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, desiredVol, 0)
                }
            } catch (_: Throwable) {}
            try {
                audioTrack?.setVolume(1.0f)
            } catch (_: Throwable) {}
            Log.d(TAG, "Switched audio route to: $route (mode=${am.mode})")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to switch audio route $route: ${e.message}")
        }
    }

    fun toggleSpeaker() {
        if (_isBluetoothConnected.value) {
            val nextRoute = when (_currentAudioRoute.value) {
                AudioRoute.BLUETOOTH -> AudioRoute.SPEAKER
                AudioRoute.SPEAKER -> AudioRoute.EARPIECE
                AudioRoute.EARPIECE -> AudioRoute.BLUETOOTH
            }
            setAudioRoute(nextRoute)
        } else {
            val nextRoute = if (_currentAudioRoute.value == AudioRoute.SPEAKER) AudioRoute.EARPIECE else AudioRoute.SPEAKER
            setAudioRoute(nextRoute)
        }
    }

    private var activeAudioFocusRequest: Any? = null

    fun applyAudioSettingsForCall() {
        try {
            val am = audioManager ?: return
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isMicrophoneMute = false

            // Explicitly request audio focus for voice communication
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setOnAudioFocusChangeListener { focusChange ->
                            Log.d(TAG, "Audio focus changed: $focusChange")
                        }
                        .build()
                    activeAudioFocusRequest = focusReq
                    am.requestAudioFocus(focusReq)
                } else {
                    @Suppress("DEPRECATION")
                    am.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                }
            } catch (fe: Throwable) {
                Log.w(TAG, "Failed requesting audio focus: ${fe.message}")
            }

            // Ensure voice call volume is audible and loud (90%-100% of max volume)
            try {
                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
                if (maxVol > 0) {
                    val desiredVol = if (_currentAudioRoute.value == AudioRoute.SPEAKER) maxVol else (maxVol * 0.90).toInt().coerceAtLeast(1)
                    am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, desiredVol, 0)
                }
                val maxMus = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (maxMus > 0) {
                    val currMus = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                    if (currMus < (maxMus * 0.70).toInt()) {
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, (maxMus * 0.85).toInt(), 0)
                    }
                }
            } catch (_: Throwable) {}

            setAudioRoute(_currentAudioRoute.value)
        } catch (e: Exception) {
            Log.e(TAG, "Error setting AudioManager mode: ${e.message}")
        }
    }

    fun syncProximityMonitoring() {
        try {
            val isInCall = (_callState.value == CallState.CONNECTED)
            val isEarpiece = (_currentAudioRoute.value == AudioRoute.EARPIECE)
            if (isInCall && isEarpiece) {
                ProximityScreenLockManager.startMonitoring()
            } else {
                ProximityScreenLockManager.stopMonitoring()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing proximity monitoring: ${e.message}")
        }
    }

    // ----------------------------------------------------
    // Audio Hardware Engine (AudioRecord & AudioTrack)
    // ----------------------------------------------------

    private fun startAudioHardware() {
        applyAudioSettingsForCall()
        resetVoiceIsolationDsp()
        val context = appContext ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Cannot start audio capture: RECORD_AUDIO permission not granted")
            return
        }

        try {
            detectVoiceIsolationCapabilities(context)
            applyHardwareVoiceIsolationParams(_isVoiceIsolationEnabled.value)
            initAudioDeviceCallbacks()
        } catch (_: Exception) {}

        // Ensure WebRTC local audio track is created for P2P negotiation
        try {
            startLocalAudio()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start local WebRTC audio: ${t.message}", t)
        }

        // Initialize AudioTrack and AudioRecord fallback engine so voice is 100% audible immediately
        synchronized(audioHardwareLock) {
            initAudioTrack(SAMPLE_RATE)
            startAudioPlayoutThread(SAMPLE_RATE)

            val isEchoCall = _activeCallTitle.value.contains("Echo", ignoreCase = true)
            val hasConnectedPeer = peerConnections.values.any { pc ->
                try {
                    val s = pc.iceConnectionState()
                    s == PeerConnection.IceConnectionState.CONNECTED || s == PeerConnection.IceConnectionState.COMPLETED
                } catch (_: Throwable) { false }
            }

            // When WebRTC peer connection is already fully connected, microphone is managed by WebRTC
            if (hasConnectedPeer && !isEchoCall) {
                Log.d(TAG, "WebRTC peer connection already connected; mic managed by WebRTC engine")
                return
            }

            if (isRecordingActive && audioRecord != null && audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                Log.d(TAG, "Audio hardware is already actively running, ignoring duplicate start")
                return
            }

            startAudioRecordLoop()
        }
    }

    private fun stopFallbackAudioTrackOnly() {
        stopAudioPlayoutThread()
        val trackToRelease: AudioTrack?
        synchronized(audioHardwareLock) {
            trackToRelease = audioTrack
            audioTrack = null
        }
        scope.launch(Dispatchers.IO) {
            try {
                trackToRelease?.pause()
                trackToRelease?.flush()
                trackToRelease?.stop()
                trackToRelease?.release()
                Log.d(TAG, "Fallback AudioTrack released; playout handed over to WebRTC P2P")
            } catch (_: Throwable) {}
        }
    }

    private fun stopFallbackAudioRecordOnly() {
        val jobToCancel: Job?
        val recordToRelease: AudioRecord?
        synchronized(audioHardwareLock) {
            isRecordingActive = false
            jobToCancel = recordingJob
            recordingJob = null
            recordToRelease = audioRecord
            audioRecord = null
        }
        scope.launch(Dispatchers.IO) {
            try {
                if (recordToRelease?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recordToRelease.stop()
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Error stopping fallback AudioRecord: ${t.message}")
            }
            try {
                jobToCancel?.cancel()
            } catch (_: Throwable) {}
            try {
                recordToRelease?.release()
            } catch (t: Throwable) {
                Log.e(TAG, "Error releasing fallback AudioRecord: ${t.message}")
            }
            Log.d(TAG, "Fallback AudioRecord paused; mic ownership transferred to WebRTC P2P")
        }
    }

    private fun stopAudioHardware() {
        stopAudioPlayoutThread()
        val jobToCancel: Job?
        val recordToRelease: AudioRecord?
        val trackToRelease: AudioTrack?

        synchronized(audioHardwareLock) {
            isRecordingActive = false
            jobToCancel = recordingJob
            recordingJob = null
            recordToRelease = audioRecord
            audioRecord = null
            trackToRelease = audioTrack
            audioTrack = null
        }

        synchronized(audioRelayLock) {
            audioRelayBuffer.reset()
            lastRelaySendTimeMs = 0L
            jitterAudioQueue.clear()
            wasLastFrameUnderrun = true
        }

        scope.launch(Dispatchers.IO) {
            try {
                if (recordToRelease?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recordToRelease.stop()
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Error stopping AudioRecord: ${t.message}")
            }

            try {
                jobToCancel?.cancel()
                withTimeoutOrNull(500) {
                    jobToCancel?.join()
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Error joining recording job: ${t.message}")
            }

            try {
                recordToRelease?.release()
            } catch (t: Throwable) {
                Log.e(TAG, "Error releasing AudioRecord: ${t.message}")
            }

            try {
                hardwareNoiseSuppressor?.release()
            } catch (_: Throwable) {}
            try {
                hardwareEchoCanceler?.release()
            } catch (_: Throwable) {}
            try {
                hardwareGainControl?.release()
            } catch (_: Throwable) {}
            hardwareNoiseSuppressor = null
            hardwareEchoCanceler = null
            hardwareGainControl = null

            try {
                if (trackToRelease?.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    trackToRelease.stop()
                }
                trackToRelease?.release()
            } catch (t: Throwable) {
                Log.e(TAG, "Error releasing AudioTrack: ${t.message}")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    audioManager?.clearCommunicationDevice()
                } catch (t: Throwable) {
                    Log.e(TAG, "Error clearing communication device: ${t.message}")
                }
            }

            try {
                val am = audioManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activeAudioFocusRequest is AudioFocusRequest) {
                    am?.abandonAudioFocusRequest(activeAudioFocusRequest as AudioFocusRequest)
                    activeAudioFocusRequest = null
                } else {
                    @Suppress("DEPRECATION")
                    am?.abandonAudioFocus(null)
                }
            } catch (_: Throwable) {}

            try {
                audioManager?.mode = AudioManager.MODE_NORMAL
            } catch (t: Throwable) {
                Log.e(TAG, "Error resetting AudioManager mode: ${t.message}")
            }
        }
    }

    private var currentTrackSampleRate = SAMPLE_RATE

    private fun initAudioTrack(sampleRate: Int = SAMPLE_RATE) {
        try {
            val effectiveRate = if (sampleRate in 8000..48000) sampleRate else SAMPLE_RATE
            if (audioTrack != null && audioTrack?.state == AudioTrack.STATE_INITIALIZED && currentTrackSampleRate == effectiveRate) {
                if (audioTrack?.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    audioTrack?.play()
                }
                return
            }
            if (audioTrack != null && currentTrackSampleRate != effectiveRate) {
                try {
                    audioTrack?.stop()
                    audioTrack?.release()
                } catch (_: Throwable) {}
                audioTrack = null
            }
            currentTrackSampleRate = effectiveRate
            val minBuf = AudioTrack.getMinBufferSize(
                effectiveRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            // 120ms hardware buffer prevents underruns while maintaining instantaneous playback
            val bufSize = maxOf(minBuf * 2, (effectiveRate * 2 * 120) / 1000)

            val trackBuilder = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(effectiveRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }

            val session = currentAudioSessionId
            if (session != AudioManager.AUDIO_SESSION_ID_GENERATE && session > 0) {
                try {
                    trackBuilder.setSessionId(session)
                } catch (_: Throwable) {}
            }
            audioTrack = trackBuilder.build()

            audioTrack?.play()
            try {
                audioTrack?.setVolume(1.0f)
            } catch (_: Throwable) {}
            Log.d(TAG, "AudioTrack initialized and playing at $effectiveRate Hz (bufSize=$bufSize)")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed initializing AudioTrack: ${t.message}", t)
        }
    }

    private fun startAudioPlayoutThread(sampleRate: Int = SAMPLE_RATE) {
        synchronized(audioHardwareLock) {
            initAudioTrack(sampleRate)
            if (isPlayoutThreadRunning && playoutThread?.isAlive == true) {
                return
            }
            isPlayoutThreadRunning = true
            playoutThread = Thread({
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                Log.d(TAG, "ConnectoVoicePlayout thread started at URGENT_AUDIO priority")
                while (isPlayoutThreadRunning && !Thread.currentThread().isInterrupted) {
                    try {
                        var packet = audioPacketQueue.poll(45, java.util.concurrent.TimeUnit.MILLISECONDS)
                        val track = audioTrack ?: continue
                        if (packet == null) {
                            // Packet Loss Concealment (PLC): smoothly fade out the previous frame instead of abrupt silence/clicking
                            val prev = lastPlayedPcmFrame
                            if (prev != null && !wasLastFrameUnderrun) {
                                wasLastFrameUnderrun = true
                                val plcFrame = prev.copyOf()
                                for (i in 0 until plcFrame.size / 2) {
                                    val s = ((plcFrame[i * 2 + 1].toInt() shl 8) or (plcFrame[i * 2].toInt() and 0xFF)).toShort()
                                    val decayed = (s * 0.25f).toInt().toShort()
                                    plcFrame[i * 2] = (decayed.toInt() and 0xFF).toByte()
                                    plcFrame[i * 2 + 1] = ((decayed.toInt() shr 8) and 0xFF).toByte()
                                }
                                packet = plcFrame
                            } else {
                                continue
                            }
                        } else {
                            wasLastFrameUnderrun = false
                            lastPlayedPcmFrame = packet
                        }
                        if (track.state == AudioTrack.STATE_INITIALIZED) {
                            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                                try { track.play() } catch (_: Throwable) {}
                            }
                            var offset = 0
                            var remaining = packet.size
                            while (remaining > 0 && isPlayoutThreadRunning) {
                                val written = track.write(packet, offset, remaining, AudioTrack.WRITE_BLOCKING)
                                if (written > 0) {
                                    offset += written
                                    remaining -= written
                                } else {
                                    break
                                }
                            }
                        }
                    } catch (_: InterruptedException) {
                        break
                    } catch (t: Throwable) {
                        Log.e(TAG, "Exception in audio playout thread: ${t.message}")
                    }
                }
                Log.d(TAG, "ConnectoVoicePlayout thread stopped cleanly")
            }, "ConnectoVoicePlayout").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun stopAudioPlayoutThread() {
        isPlayoutThreadRunning = false
        audioPacketQueue.clear()
        lastPlayedPcmFrame = null
        lastRxVoiceSeq = -1L
        lastRxVoiceTs = 0L
        try {
            playoutThread?.interrupt()
        } catch (_: Throwable) {}
        playoutThread = null
    }

    private fun playAudioChunk(base64Audio: String, sampleRate: Int = SAMPLE_RATE, seq: Long = -1L, pktTs: Long = 0L) {
        if (base64Audio.isEmpty()) return
        audioDecodeExecutor.execute {
            try {
                // Drop genuinely stale/out-of-order delayed bursts (>2.5s behind latest received packet)
                if (pktTs > 0L) {
                    val latestTs = lastRxVoiceTs
                    if (latestTs > 0L && pktTs < latestTs - 2500L) {
                        return@execute
                    }
                    if (pktTs > latestTs) {
                        lastRxVoiceTs = pktTs
                    }
                }
                if (seq >= 0L) {
                    val prevSeq = lastRxVoiceSeq
                    if (prevSeq >= 0L && seq <= prevSeq && (prevSeq - seq) < 1000L) {
                        return@execute
                    }
                    lastRxVoiceSeq = seq
                }

                val bytes = Base64.decode(base64Audio, Base64.NO_WRAP)
                if (bytes.isEmpty()) return@execute

                if (!isPlayoutThreadRunning || playoutThread?.isAlive != true) {
                    startAudioPlayoutThread(sampleRate)
                }

                // Adaptive jitter buffer: allow up to 10 frames (~200-400ms) during cellular jitter bursts, trimming only excess backlog down to 6
                if (audioPacketQueue.size >= 10) {
                    while (audioPacketQueue.size > 6) {
                        audioPacketQueue.poll()
                    }
                }
                audioPacketQueue.offer(bytes)
            } catch (t: Throwable) {
                Log.e(TAG, "Error enqueuing incoming audio chunk: ${t.message}")
            }
        }
    }

    private fun startAudioRecordLoop() {
        startAudioRecordLoopInternal()
    }

    private fun startAudioRecordLoopInternal() {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            Log.e(TAG, "Invalid AudioRecord minBufferSize: $minBuf")
            return
        }
        // 160ms capture buffer prevents hardware overruns/dropped frames during Android OS scheduling pauses
        val bufSize = maxOf(minBuf * 2, (SAMPLE_RATE * 2 * 160) / 1000)

        try {
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize
            )

            val activeRecord = if (record.state == AudioRecord.STATE_INITIALIZED) {
                record
            } else {
                Log.w(TAG, "VOICE_COMMUNICATION failed, falling back to MIC audio source")
                try { record.release() } catch (_: Throwable) {}
                val fallbackRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
                if (fallbackRecord.state != AudioRecord.STATE_INITIALIZED) {
                    Log.e(TAG, "AudioRecord initialization failed on all audio sources")
                    try { fallbackRecord.release() } catch (_: Throwable) {}
                    return
                }
                fallbackRecord
            }

            try {
                activeRecord.startRecording()
            } catch (t: Throwable) {
                Log.e(TAG, "Failed calling startRecording: ${t.message}")
                try { activeRecord.release() } catch (_: Throwable) {}
                return
            }
            audioRecord = activeRecord
            isRecordingActive = true
            Log.d(TAG, "AudioRecord started recording")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    activeRecord.setPreferredMicrophoneDirection(AudioRecord.MIC_DIRECTION_TOWARDS_USER)
                    activeRecord.setPreferredMicrophoneFieldDimension(0.0f)
                } catch (t: Throwable) {
                    Log.w(TAG, "Microphone directionality not supported: ${t.message}")
                }
            }

            val sessionId = activeRecord.audioSessionId
            currentAudioSessionId = sessionId
            if (NoiseSuppressor.isAvailable()) {
                try {
                    hardwareNoiseSuppressor = NoiseSuppressor.create(sessionId)?.apply {
                        this.enabled = _isVoiceIsolationEnabled.value
                    }
                    Log.d(TAG, "Hardware NoiseSuppressor attached to AudioRecord (enabled=${hardwareNoiseSuppressor?.enabled})")
                } catch (t: Throwable) {
                    Log.w(TAG, "Could not attach hardware NoiseSuppressor: ${t.message}")
                }
            }
            if (AcousticEchoCanceler.isAvailable()) {
                try {
                    hardwareEchoCanceler = AcousticEchoCanceler.create(sessionId)?.apply {
                        this.enabled = true // Echo cancellation MUST stay active during calls to prevent acoustic feedback loop
                    }
                    Log.d(TAG, "Hardware AcousticEchoCanceler attached to AudioRecord (enabled=${hardwareEchoCanceler?.enabled})")
                } catch (t: Throwable) {
                    Log.w(TAG, "Could not attach hardware AcousticEchoCanceler: ${t.message}")
                }
            }
            if (AutomaticGainControl.isAvailable()) {
                try {
                    hardwareGainControl = AutomaticGainControl.create(sessionId)?.apply {
                        this.enabled = true // AGC automatically normalizes soft whispers and loud voices to optimal volume
                    }
                    Log.d(TAG, "Hardware AutomaticGainControl attached to AudioRecord (enabled=${hardwareGainControl?.enabled})")
                } catch (t: Throwable) {
                    Log.w(TAG, "Could not attach hardware AutomaticGainControl: ${t.message}")
                }
            }
            applyHardwareVoiceIsolationParams(_isVoiceIsolationEnabled.value)

            recordingJob = scope.launch(Dispatchers.IO) {
                val buffer = ByteArray(CHUNK_SIZE_BYTES)
                val relayBatchBuffer = ByteArray(CHUNK_SIZE_BYTES * 2) // 40ms batching (25 pkt/s) halves TCP/JSON/DO overhead
                var relayBatchOffset = 0
                var consecutiveErrors = 0
                var lastAmpEmitTimeMs = 0L
                try {
                    while (isActive && isRecordingActive && activeRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        val read = activeRecord.read(buffer, 0, buffer.size)
                        if (read > 0) {
                            consecutiveErrors = 0
                            if (_isVoiceIsolationEnabled.value) {
                                applyVoiceIsolationDsp(buffer, read)
                            }
                            // Calculate RMS amplitude for UI audio visualizer
                            var sum = 0.0
                            val shortsCount = read / 2
                            for (i in 0 until shortsCount) {
                                val low = buffer[i * 2].toInt() and 0xFF
                                val high = buffer[i * 2 + 1].toInt()
                                val sample = (high shl 8) or low
                                sum += sample * sample
                            }
                            val rms = if (shortsCount > 0) Math.sqrt(sum / shortsCount) else 0.0
                            val rawAmp = (rms / 16000.0).toFloat()
                            val normalized = if (rawAmp.isNaN() || rawAmp.isInfinite()) 0f else rawAmp.coerceIn(0f, 1f)

                            // Throttle visualizer state emissions to ~15fps (every 66ms) to lock 120Hz UI refresh rate
                            val nowMs = SystemClock.uptimeMillis()
                            if (nowMs - lastAmpEmitTimeMs >= 66L || Math.abs(normalized - _liveAudioAmplitude.value) > 0.08f) {
                                lastAmpEmitTimeMs = nowMs
                                _liveAudioAmplitude.value = normalized
                            }

                            // Transmit audio packet if not muted and in active call
                            val roomId = _activeRoomId.value
                            if (!_isMuted.value && _callState.value == CallState.CONNECTED) {
                                if (_activeCallTitle.value.contains("Echo", ignoreCase = true)) {
                                    if (!isPlayoutThreadRunning || playoutThread?.isAlive != true) {
                                        startAudioPlayoutThread(SAMPLE_RATE)
                                    }
                                    audioPacketQueue.offer(buffer.copyOf(read))
                                } else if (!roomId.isNullOrBlank()) {
                                    val copyLen = minOf(read, relayBatchBuffer.size - relayBatchOffset)
                                    System.arraycopy(buffer, 0, relayBatchBuffer, relayBatchOffset, copyLen)
                                    relayBatchOffset += copyLen
                                    if (relayBatchOffset >= relayBatchBuffer.size) {
                                        val base64Str = Base64.encodeToString(relayBatchBuffer, 0, relayBatchOffset, Base64.NO_WRAP)
                                        relayBatchOffset = 0
                                        val partner = _activeCallPartnerUsername.value ?: _activeCallPartner.value
                                        val packet = JSONObject().apply {
                                            put("action", "voice_data")
                                            put("room_id", roomId)
                                            put("audio", base64Str)
                                            put("sample_rate", SAMPLE_RATE)
                                            put("seq", voiceTxSeq.incrementAndGet())
                                            put("ts", System.currentTimeMillis())
                                            if (!partner.isNullOrBlank()) {
                                                put("target", partner)
                                            }
                                        }
                                        sendWsMessage(packet)
                                    }
                                }
                            } else {
                                relayBatchOffset = 0
                            }
                        } else if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
                            consecutiveErrors++
                            Log.w(TAG, "AudioRecord read returned error code ($read), retry count: $consecutiveErrors")
                            if (consecutiveErrors > 30) {
                                Log.e(TAG, "AudioRecord persistent hardware error ($read), breaking loop")
                                break
                            }
                            delay(30)
                        } else {
                            delay(10)
                        }
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "Exception in AudioRecord loop: ${t.message}")
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start AudioRecord loop: ${t.message}", t)
        }
    }

    private fun startDurationTimer() {
        if (durationJob?.isActive == true) {
            return
        }
        durationJob?.cancel()
        _callDurationSeconds.value = 0
        durationJob = scope.launch {
            while (isActive && _callState.value == CallState.CONNECTED) {
                delay(1000L)
                _callDurationSeconds.value += 1
            }
        }
    }
}
