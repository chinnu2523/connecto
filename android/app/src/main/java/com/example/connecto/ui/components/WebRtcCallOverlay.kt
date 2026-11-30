package com.example.connecto.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.example.connecto.network.ConnectoApiClient
import com.example.connecto.ui.theme.OnlineGreen
import com.example.connecto.ui.theme.getDynamicAccentGradientColors
import com.example.connecto.ui.designsystem.resolveImageModel
import com.example.connecto.voice.AudioRoute
import com.example.connecto.voice.CallState
import com.example.connecto.voice.VoiceCallManager
import com.example.connecto.voice.CallParticipant
import com.example.connecto.voice.IncomingGroupCallData
import com.example.connecto.voice.CallStatsDto
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import com.example.connecto.ui.designsystem.LocalConnectoColors

@Composable
fun WebRtcCallOverlay(
    callTitle: String = "1:1 Voice Call",
    participantCount: Int = 2,
    roomCode: String? = null,
    allowVideo: Boolean = false,
    onInviteClick: (() -> Unit)? = null,
    onEndCall: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val gradientColors = getDynamicAccentGradientColors()

    // Bind real hardware state from VoiceCallManager
    val isMuted by VoiceCallManager.isMuted.collectAsState()
    val isSpeakerOn by VoiceCallManager.isSpeakerOn.collectAsState()
    val isVoiceIsolationEnabled by VoiceCallManager.isVoiceIsolationEnabled.collectAsState()
    val voiceIsolationCapabilities by VoiceCallManager.voiceIsolationCapabilities.collectAsState()
    val callDuration by VoiceCallManager.callDurationSeconds.collectAsState()
    val callStats by VoiceCallManager.callStats.collectAsState()
    val callState by VoiceCallManager.callState.collectAsState()
    val isRemoteRinging by VoiceCallManager.isRemoteRinging.collectAsState()
    val managerParticipantCount by VoiceCallManager.participantCount.collectAsState()

    var isVideoOn by remember { mutableStateOf(false) }
    var isEndingCall by remember { mutableStateOf(false) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    // Permission Launcher
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasMicPermission = isGranted
        if (isGranted) {
            VoiceCallManager.restartAudioHardwareIfConnected()
        }
    }

    LaunchedEffect(hasMicPermission) {
        if (hasMicPermission) {
            VoiceCallManager.restartAudioHardwareIfConnected()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val minutes = callDuration / 60
    val seconds = callDuration % 60
    val formattedTime = String.format("%02d:%02d", minutes, seconds)

    val effectiveParticipants = maxOf(participantCount, managerParticipantCount)

    val statusSubtitle = when (callState) {
        CallState.OUTGOING_RINGING -> if (isRemoteRinging) "Ringing..." else "Calling..."
        CallState.INCOMING_RINGING -> "Incoming call..."
        CallState.CONNECTED -> if (!roomCode.isNullOrBlank()) {
            "Room #$roomCode • $effectiveParticipants active"
        } else {
            "Connected • HD Voice"
        }
        CallState.IDLE -> "Call Ended"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.2.dp, Brush.linearGradient(gradientColors), RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Status + ICE Connection State
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(gradientColors)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (allowVideo && isVideoOn) Icons.Default.Videocam else Icons.Default.Headset,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = callTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (callState == CallState.CONNECTED) OnlineGreen else Color(0xFFFFB300))
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = statusSubtitle,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Live Equalizer Visualizer Bars (isolated in leaf component)
                MiniLiveEqualizerBars(
                    isMuted = isMuted,
                    modifier = Modifier.padding(end = 8.dp)
                )

                // Duration Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = formattedTime,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // In-Call Action Control Buttons (Mute, Video, Speaker, End Call)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Mute Mic Toggle Button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (isMuted) Color.Red.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, if (isMuted) Color.Red else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { VoiceCallManager.toggleMute() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Mute Microphone",
                        tint = if (isMuted) Color.Red else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Camera Video Toggle Button (if enabled)
                if (allowVideo) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isVideoOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, if (isVideoOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { isVideoOn = !isVideoOn },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isVideoOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = "Toggle Video Camera",
                            tint = if (isVideoOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Speaker Toggle Button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (isSpeakerOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, if (isSpeakerOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { VoiceCallManager.toggleSpeaker() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Speaker",
                        tint = if (isSpeakerOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Voice Isolation Toggle Button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (isVoiceIsolationEnabled) OnlineGreen.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, if (isVoiceIsolationEnabled) OnlineGreen else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable {
                            val active = VoiceCallManager.toggleVoiceIsolation()
                            val summary = VoiceCallManager.voiceIsolationCapabilities.value.statusSummary
                            android.widget.Toast.makeText(
                                context,
                                if (active) "Voice Isolation: Active ($summary)" else "Voice Isolation: Off",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "Voice Isolation",
                        tint = if (isVoiceIsolationEnabled) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // End Call Button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Red)
                        .clickable(enabled = !isEndingCall) {
                            if (!isEndingCall) {
                                isEndingCall = true
                                VoiceCallManager.endCall()
                                onEndCall()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "End Call",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}


@Composable
fun FullScreenCallUI(
    callTitle: String = "Voice Call",
    participantCount: Int = 2,
    roomCode: String? = null,
    avatarUrl: String? = null,
    allowVideo: Boolean = false,
    onMinimize: (() -> Unit)? = null,
    onEndCall: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val designColors = LocalConnectoColors.current
    val gradientColors = getDynamicAccentGradientColors()

    val isMuted by VoiceCallManager.isMuted.collectAsState()
    val isSpeakerOn by VoiceCallManager.isSpeakerOn.collectAsState()
    val currentAudioRoute by VoiceCallManager.currentAudioRoute.collectAsState()
    val isBluetoothConnected by VoiceCallManager.isBluetoothConnected.collectAsState()
    val bluetoothDeviceName by VoiceCallManager.bluetoothDeviceName.collectAsState()
    var showAudioRouteDialog by remember { mutableStateOf(false) }
    val isVoiceIsolationEnabled by VoiceCallManager.isVoiceIsolationEnabled.collectAsState()
    val voiceIsolationCapabilities by VoiceCallManager.voiceIsolationCapabilities.collectAsState()

    val callDuration by VoiceCallManager.callDurationSeconds.collectAsState()
    val callStats by VoiceCallManager.callStats.collectAsState()
    val callState by VoiceCallManager.callState.collectAsState()
    val isRemoteRinging by VoiceCallManager.isRemoteRinging.collectAsState()
    val managerParticipantCount by VoiceCallManager.participantCount.collectAsState()
    val managerAvatar by VoiceCallManager.activeCallAvatar.collectAsState()
    val callPartner by VoiceCallManager.activeCallPartner.collectAsState()
    val activePartnerUsername by VoiceCallManager.activeCallPartnerUsername.collectAsState()
    val isVideoCall by VoiceCallManager.isVideoCall.collectAsState()
    val isLocalVideoEnabled by VoiceCallManager.isLocalVideoEnabled.collectAsState()
    val localVideoTrack by VoiceCallManager.localVideoTrack.collectAsState()
    val remoteVideoTrack by VoiceCallManager.remoteVideoTrack.collectAsState()
    val canUseVideoCall = allowVideo || com.example.connecto.security.ScreenSecurityManager.isAdminPair(activePartnerUsername, context)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (isGranted && canUseVideoCall && !isLocalVideoEnabled) {
            VoiceCallManager.toggleVideo()
        }
    }
    LaunchedEffect(canUseVideoCall, isLocalVideoEnabled, hasCameraPermission) {
        if (canUseVideoCall && isLocalVideoEnabled && !hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    androidx.activity.compose.BackHandler(enabled = true) {
        if (callState == CallState.CONNECTED) {
            onMinimize?.invoke()
        } else {
            onEndCall()
        }
    }

    var resolvedAvatar by remember(avatarUrl, managerAvatar) {
        mutableStateOf(avatarUrl ?: managerAvatar)
    }
    var isEndingCall by remember { mutableStateOf(false) }

    LaunchedEffect(managerAvatar) {
        if (!managerAvatar.isNullOrBlank()) {
            resolvedAvatar = managerAvatar
        }
    }

    val cleanDisplayName = (callPartner ?: callTitle)
        .removePrefix("1:1 Voice Call with ")
        .removePrefix("Voice Call with ")
        .removePrefix("Call with ")
        .trim()
        .ifEmpty { "Friend" }

    LaunchedEffect(cleanDisplayName, activePartnerUsername, resolvedAvatar) {
        if (resolvedAvatar.isNullOrBlank() || resolvedAvatar == "👤" || resolvedAvatar == "👾") {
            val queryUser = activePartnerUsername?.trim()?.removePrefix("@")?.ifBlank { null }
                ?: cleanDisplayName.takeIf { !it.contains(" ") && it != "Friend" }
            if (!queryUser.isNullOrBlank()) {
                val cached = ConnectoApiClient.cachedFriends.find {
                    it.friendUsername.equals(queryUser, ignoreCase = true) ||
                    it.friendDisplayName.equals(queryUser, ignoreCase = true)
                }
                if (!cached?.friendAvatarUrl.isNullOrBlank()) {
                    resolvedAvatar = cached?.friendAvatarUrl
                    return@LaunchedEffect
                }
                val dbAv = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        com.example.connecto.data.ConnectoDatabaseHelper.getInstance(context).getFriendByUsernameOrHandle(queryUser)?.avatarUrl
                    } catch (_: Exception) { null }
                }
                if (!dbAv.isNullOrBlank()) {
                    resolvedAvatar = dbAv
                    return@LaunchedEffect
                }

                try {
                    val fRes = ConnectoApiClient.getFriends()
                    if (fRes.isSuccess) {
                        val friend = fRes.getOrNull()?.find {
                            it.friendUsername.equals(queryUser, ignoreCase = true) ||
                            it.friendDisplayName.equals(queryUser, ignoreCase = true)
                        }
                        if (!friend?.friendAvatarUrl.isNullOrBlank()) {
                            resolvedAvatar = friend?.friendAvatarUrl
                            return@LaunchedEffect
                        }
                    }

                    val res = ConnectoApiClient.getProfile(queryUser)
                    if (res.isSuccess) {
                        val p = res.getOrNull()
                        val myU = (ConnectoApiClient.currentUsername ?: "").trim().lowercase().removePrefix("@")
                        if (p != null && p.username.trim().lowercase().removePrefix("@") != myU) {
                            val pic = p.avatarUrl
                            if (!pic.isNullOrBlank()) {
                                resolvedAvatar = pic
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasMicPermission = isGranted
        if (isGranted) VoiceCallManager.restartAudioHardwareIfConnected()
    }
    LaunchedEffect(hasMicPermission) {
        if (hasMicPermission) VoiceCallManager.restartAudioHardwareIfConnected()
        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val minutes = callDuration / 60
    val seconds = callDuration % 60
    val formattedTime = String.format("%02d:%02d", minutes, seconds)

    val callerInitial = cleanDisplayName.trim().take(1).uppercase().ifEmpty { "C" }
    val hue = (Math.abs(cleanDisplayName.hashCode()) % 360).toFloat()
    val avatarAccent = Color.hsv(hue, 0.65f, 0.9f)
    val themeAccent = designColors.primary

    val statusSubtitle = when (callState) {
        CallState.OUTGOING_RINGING -> if (isRemoteRinging) "Ringing..." else "Calling..."
        CallState.INCOMING_RINGING -> "Incoming Voice Call..."
        CallState.CONNECTED -> if (!roomCode.isNullOrBlank()) "Active Room #$roomCode • Lossless HD Audio" else "Connected • End-to-End Encrypted"
        CallState.IDLE -> "Call Ended"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070B14)),
        contentAlignment = Alignment.Center
    ) {
        val bgModel = resolveImageModel(resolvedAvatar)
        val isBgEmoji = resolvedAvatar?.let { !it.contains("/") && !it.contains(".") && it.length <= 4 } == true
        if (!resolvedAvatar.isNullOrBlank() && !isBgEmoji && bgModel != null) {
            // Whole-screen friend profile photo covering display with dark scrim (zero live GPU blur pass for steady 120Hz)
            AsyncImage(
                model = bgModel,
                contentDescription = cleanDisplayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.25f }
            )

            // Cinematic multi-stop gradient scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xD9000000), // ~85% black at top status bar
                                Color(0x99000000), // ~60% black behind name & timer
                                Color(0x33000000), // ~20% black in upper center
                                Color(0x12000000), // ~7% black in middle (photo is fully visible & crisp)
                                Color(0x40000000), // ~25% black in lower center
                                Color(0xB3000000), // ~70% black
                                Color(0xF2000000)  // ~95% black at bottom behind controls
                            )
                        )
                    )
            )
        } else {
            // High-end ambient obsidian backdrop when no photo is set
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF070B14),
                                Color(0xFF0F172A),
                                Color(0xFF03060C)
                            )
                        )
                    )
            )

            // Subtle ambient radial halo (isolated in leaf composable)
            AmbientCallHalo(
                avatarAccent = avatarAccent,
                themeAccent = themeAccent
            )
        }

        // Admin-to-Admin WebRTC Video Renderers (Remote full-screen + Local PiP)
        if (canUseVideoCall && (remoteVideoTrack != null || (isLocalVideoEnabled && localVideoTrack != null))) {
            val eglContext = remember { VoiceCallManager.getEglBaseContext() }
            if (remoteVideoTrack != null && eglContext != null) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        org.webrtc.SurfaceViewRenderer(ctx).apply {
                            init(eglContext, null)
                            setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                            setEnableHardwareScaler(true)
                        }
                    },
                    update = { view ->
                        val track = remoteVideoTrack
                        if (view.tag !== track) {
                            (view.tag as? org.webrtc.VideoTrack)?.removeSink(view)
                            track?.addSink(view)
                            view.tag = track
                        }
                    },
                    onRelease = { view ->
                        (view.tag as? org.webrtc.VideoTrack)?.removeSink(view)
                        try { view.release() } catch (_: Throwable) {}
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isLocalVideoEnabled && localVideoTrack != null && eglContext != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 68.dp, end = 16.dp)
                        .width(108.dp)
                        .height(152.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { ctx ->
                            org.webrtc.SurfaceViewRenderer(ctx).apply {
                                init(eglContext, null)
                                setMirror(true)
                                setZOrderMediaOverlay(true)
                                setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setEnableHardwareScaler(true)
                            }
                        },
                        update = { view ->
                            val track = localVideoTrack
                            if (view.tag !== track) {
                                (view.tag as? org.webrtc.VideoTrack)?.removeSink(view)
                                track?.addSink(view)
                                view.tag = track
                            }
                        },
                        onRelease = { view ->
                            (view.tag as? org.webrtc.VideoTrack)?.removeSink(view)
                            try { view.release() } catch (_: Throwable) {}
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // TOP HEADER: Minimize Button, Security Status Pill, Audio Route
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Minimize Button
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .clickable { onMinimize?.invoke() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Minimize Call",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Security & Status Capsule Pill
                val securityPillText = when (callState) {
                    CallState.CONNECTED -> if (isVoiceIsolationEnabled) "E2E • VOICE ISOLATION" else "E2E ENCRYPTED"
                    CallState.OUTGOING_RINGING -> if (isRemoteRinging) "RINGING" else "CALLING"
                    CallState.INCOMING_RINGING -> "INCOMING"
                    CallState.IDLE -> "ENDED"
                }
                val securityPillColor = if (callState == CallState.CONNECTED) OnlineGreen else Color(0xFFFBBF24)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                        .clickable {
                            val isolationSummary = voiceIsolationCapabilities.statusSummary
                            android.widget.Toast.makeText(
                                context,
                                "🔒 End-to-End Encrypted\nMicrophone: $isolationSummary",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Encrypted",
                        tint = securityPillColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(securityPillColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = securityPillText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = Color.White.copy(alpha = 0.90f)
                    )
                }

                // High Definition Audio Route Indicator (Speaker / Bluetooth / Earpiece)
                val isBtActive = isBluetoothConnected || currentAudioRoute == AudioRoute.BLUETOOTH
                val topAudioIcon = when {
                    isBtActive -> Icons.Default.Bluetooth
                    currentAudioRoute == AudioRoute.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
                    else -> Icons.Default.Phone
                }
                val topAudioTint = when {
                    isBtActive -> Color(0xFF38BDF8)
                    currentAudioRoute == AudioRoute.SPEAKER -> OnlineGreen
                    else -> Color.White
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isBtActive) Color(0xFF38BDF8).copy(alpha = 0.22f)
                            else if (currentAudioRoute == AudioRoute.SPEAKER) OnlineGreen.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.10f)
                        )
                        .border(
                            1.dp,
                            if (isBtActive) Color(0xFF38BDF8).copy(alpha = 0.50f)
                            else if (currentAudioRoute == AudioRoute.SPEAKER) OnlineGreen.copy(alpha = 0.50f)
                            else Color.White.copy(alpha = 0.18f),
                            CircleShape
                        )
                        .clickable { showAudioRouteDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = topAudioIcon,
                        contentDescription = "Audio Route",
                        tint = topAudioTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // USER INFO & TIMER
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 10.dp)
            ) {

                Text(
                    text = cleanDisplayName,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacing = (-0.3).sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                if (callState == CallState.CONNECTED) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(OnlineGreen)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = formattedTime,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                            color = Color(0xFFF1F5F9)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        ConnectionQualityIndicator(stats = callStats)
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    val isUnstableNet = callStats?.let { it.roundTripTimeMs > 300 || it.packetLossPct > 7.0 } == true
                    Text(
                        text = if (isUnstableNet) "Unstable network connection" else if (!roomCode.isNullOrBlank()) "Room #$roomCode • Lossless Audio" else "Connected • High Definition Audio",
                        fontSize = 12.sp,
                        color = if (isUnstableNet) Color(0xFFEF4444) else Color(0xFF94A3B8)
                    )
                } else {
                    Text(
                        text = statusSubtitle,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF94A3B8),
                        textAlign = TextAlign.Center
                    )
                }
            }

            // CENTER: Portrait (fallback monogram) & Dynamic Audio Equalizer Waveform
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(190.dp)
                ) {
                    // Subtle voice aura ring expanding dynamically with live audio (zero parent recomposition via graphicsLayer)
                    Box(
                        modifier = Modifier
                            .size(174.dp)
                            .graphicsLayer {
                                val amp = VoiceCallManager.liveAudioAmplitude.value
                                val safeAmp = if (amp.isNaN() || amp.isInfinite()) 0f else amp.coerceIn(0f, 1f)
                                val scale = if (callState == CallState.CONNECTED && !isMuted) 1f + (safeAmp * 0.22f) else 1f
                                scaleX = scale
                                scaleY = scale
                                alpha = if (callState == CallState.CONNECTED && !isMuted) (0.25f + safeAmp * 0.45f).coerceIn(0f, 0.70f) else 0.15f
                            }
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        OnlineGreen.copy(alpha = 0.55f),
                                        Color(0xFF06B6D4).copy(alpha = 0.25f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    // Master Portrait Circle with Connecto badge
                    Box(
                        modifier = Modifier.size(154.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            Color(0xFF1E293B),
                                            Color(0xFF0F172A)
                                        )
                                    )
                                )
                                .border(
                                    2.5.dp,
                                    Brush.linearGradient(
                                        if (callState == CallState.CONNECTED) listOf(OnlineGreen, Color(0xFF06B6D4))
                                        else listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.15f))
                                    ),
                                    CircleShape
                                )
                                .shadow(20.dp, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            val imgModel = resolveImageModel(resolvedAvatar)
                            val isEmoji = resolvedAvatar?.let { !it.contains("/") && !it.contains(".") && it.length <= 4 } == true
                            if (!resolvedAvatar.isNullOrBlank() && !isEmoji && imgModel != null) {
                                AsyncImage(
                                    model = imgModel,
                                    contentDescription = cleanDisplayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            } else if (isEmoji && resolvedAvatar != null) {
                                Text(
                                    text = resolvedAvatar ?: "",
                                    fontSize = 64.sp
                                )
                            } else {
                                Text(
                                    text = callerInitial,
                                    fontSize = 64.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Connecto app icon badge on bottom-right of profile pic
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(Color(0xFF0D0E15))
                                .border(2.dp, if (callState == CallState.CONNECTED) OnlineGreen else Color(0xFF6C5CE7), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(id = com.example.connecto.R.drawable.connecto_app_icon),
                                contentDescription = "Connecto",
                                modifier = Modifier.size(34.dp).clip(CircleShape)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Frosted Live Audio Waveform & Status Capsule
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Refined 7-Bar Dynamic Equalizer Waveform (Single-Clock RenderThread Optimized, isolated in leaf composable)
                        DynamicWaveformVisualizer(
                            isMuted = isMuted,
                            isConnected = callState == CallState.CONNECTED
                        )

                        Text(
                            text = if (isMuted) "Microphone Muted"
                                   else if (callState == CallState.CONNECTED) {
                                       if (isVoiceIsolationEnabled) "Connected • Voice Isolation Active"
                                       else "Connected • Encrypted Audio"
                                   } else if (callState == CallState.OUTGOING_RINGING) {
                                       if (isRemoteRinging) "Ringing..." else "Calling..."
                                   } else "Connecting...",
                            fontSize = 12.sp,
                            color = if (isMuted) Color(0xFFEF4444) else Color.White.copy(alpha = 0.90f),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // BOTTOM CONTROLS DOCK: Professional Console
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(32.dp))
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Row 1: 4 Control Buttons (Mute, Bluetooth/Speaker Route, Keypad, Chat)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Mute / Unmute
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { VoiceCallManager.toggleMute() }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isMuted) Color(0xFFEF4444).copy(alpha = 0.22f)
                                        else Color.White.copy(alpha = 0.10f)
                                    )
                                    .border(
                                        1.5.dp,
                                        if (isMuted) Color(0xFFEF4444) else Color.White.copy(alpha = 0.20f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = "Mute",
                                    tint = if (isMuted) Color(0xFFEF4444) else Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isMuted) "Unmute" else "Mute",
                                color = if (isMuted) Color(0xFFEF4444) else Color(0xFF94A3B8),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // 2. Audio Route Selector (Bluetooth / Speaker / Earpiece)
                        val isBt = isBluetoothConnected || currentAudioRoute == AudioRoute.BLUETOOTH
                        val routeIcon = when {
                            isBt -> Icons.Default.Bluetooth
                            currentAudioRoute == AudioRoute.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
                            else -> Icons.Default.Phone
                        }
                        val routeTint = when {
                            isBt -> Color(0xFF38BDF8)
                            currentAudioRoute == AudioRoute.SPEAKER -> OnlineGreen
                            else -> Color.White
                        }
                        val routeLabel = when {
                            isBt -> "Bluetooth"
                            currentAudioRoute == AudioRoute.SPEAKER -> "Speaker"
                            else -> "Earpiece"
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                if (isBluetoothConnected) {
                                    showAudioRouteDialog = true
                                } else {
                                    VoiceCallManager.toggleSpeaker()
                                }
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isBt) Color(0xFF38BDF8).copy(alpha = 0.22f)
                                        else if (currentAudioRoute == AudioRoute.SPEAKER) OnlineGreen.copy(alpha = 0.22f)
                                        else Color.White.copy(alpha = 0.10f)
                                    )
                                    .border(
                                        1.5.dp,
                                        if (isBt) Color(0xFF38BDF8).copy(alpha = 0.60f)
                                        else if (currentAudioRoute == AudioRoute.SPEAKER) OnlineGreen.copy(alpha = 0.60f)
                                        else Color.White.copy(alpha = 0.20f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = routeIcon,
                                    contentDescription = "Audio Output",
                                    tint = routeTint,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = routeLabel,
                                color = routeTint,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // 3. Voice Isolation Toggle
                        val isIsoActive = isVoiceIsolationEnabled
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                val active = VoiceCallManager.toggleVoiceIsolation()
                                val summary = VoiceCallManager.voiceIsolationCapabilities.value.statusSummary
                                android.widget.Toast.makeText(
                                    context,
                                    if (active) "Voice Isolation: Active ($summary)" else "Voice Isolation: Off (Normal Mic)",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isIsoActive) OnlineGreen.copy(alpha = 0.22f)
                                        else Color.White.copy(alpha = 0.10f)
                                    )
                                    .border(
                                        1.5.dp,
                                        if (isIsoActive) OnlineGreen.copy(alpha = 0.80f)
                                        else Color.White.copy(alpha = 0.20f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = "Voice Isolation",
                                    tint = if (isIsoActive) OnlineGreen else Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isIsoActive) "Isolated" else "Isolation",
                                color = if (isIsoActive) OnlineGreen else Color(0xFF94A3B8),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // 4. Chat Button
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { onMinimize?.invoke() }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.20f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = "Chat",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Chat",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // 5. Admin-to-Admin Only Video Camera Toggle
                        if (canUseVideoCall) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    if (hasCameraPermission) {
                                        VoiceCallManager.toggleVideo()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isLocalVideoEnabled) themeAccent.copy(alpha = 0.25f)
                                            else Color.White.copy(alpha = 0.10f)
                                        )
                                        .border(
                                            1.5.dp,
                                            if (isLocalVideoEnabled) themeAccent else Color.White.copy(alpha = 0.20f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isLocalVideoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                        contentDescription = "Toggle Video",
                                        tint = if (isLocalVideoEnabled) themeAccent else Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isLocalVideoEnabled) "Cam On" else "Video",
                                    color = if (isLocalVideoEnabled) themeAccent else Color(0xFF94A3B8),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Row 2: Heroic End Call Action
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .height(56.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFFEF4444),
                                        Color(0xFFDC2626)
                                    )
                                )
                            )
                            .border(1.5.dp, Color(0xFFF87171).copy(alpha = 0.50f), RoundedCornerShape(28.dp))
                            .clickable(enabled = !isEndingCall) {
                                if (!isEndingCall) {
                                    isEndingCall = true
                                    VoiceCallManager.endCall()
                                    onEndCall()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallEnd,
                                contentDescription = "End Call",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "End Call",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                }
            }
        }

        // Audio Route Selection Dialog
        if (showAudioRouteDialog) {
            AudioRouteSelectionDialog(onDismiss = { showAudioRouteDialog = false })
        }


    }
}

/**
 * Audio Route Selection Dialog
 * Displays options: Bluetooth, Speaker, Earpiece
 */
@Composable
fun AudioRouteSelectionDialog(
    onDismiss: () -> Unit
) {
    val currentRoute by VoiceCallManager.currentAudioRoute.collectAsState()
    val isBluetoothConnected by VoiceCallManager.isBluetoothConnected.collectAsState()
    val bluetoothDeviceName by VoiceCallManager.bluetoothDeviceName.collectAsState()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF1E293B),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = "Audio Output",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Select preferred device for call audio",
                    fontSize = 12.5.sp,
                    color = Color(0xFF94A3B8)
                )
                Spacer(modifier = Modifier.height(18.dp))

                // 1. Bluetooth option
                val btSub = if (isBluetoothConnected) (bluetoothDeviceName ?: "Connected Audio Device") else "No device connected"
                AudioRouteSelectionItem(
                    icon = Icons.Default.Bluetooth,
                    title = "Bluetooth",
                    subtitle = btSub,
                    isSelected = currentRoute == AudioRoute.BLUETOOTH,
                    isEnabled = isBluetoothConnected,
                    onClick = {
                        VoiceCallManager.setAudioRoute(AudioRoute.BLUETOOTH)
                        onDismiss()
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 2. Speaker option
                AudioRouteSelectionItem(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    title = "Speaker",
                    subtitle = "Device loudspeaker",
                    isSelected = currentRoute == AudioRoute.SPEAKER,
                    isEnabled = true,
                    onClick = {
                        VoiceCallManager.setAudioRoute(AudioRoute.SPEAKER)
                        onDismiss()
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 3. Earpiece option
                AudioRouteSelectionItem(
                    icon = Icons.Default.Phone,
                    title = "Earpiece",
                    subtitle = "Internal phone receiver • Screen turns off at ear",
                    isSelected = currentRoute == AudioRoute.EARPIECE,
                    isEnabled = true,
                    onClick = {
                        VoiceCallManager.setAudioRoute(AudioRoute.EARPIECE)
                        onDismiss()
                    }
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Dismiss / Close
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onDismiss() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Close",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioRouteSelectionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    isSelected: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit
) {
    val itemBg = if (isSelected) OnlineGreen.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f)
    val itemBorder = if (isSelected) OnlineGreen.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.08f)
    val alpha = if (isEnabled) 1f else 0.40f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(itemBg)
            .border(1.dp, itemBorder, RoundedCornerShape(14.dp))
            .clickable(enabled = isEnabled) { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(if (isSelected) OnlineGreen.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (isSelected) OnlineGreen else Color.White.copy(alpha = alpha),
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) OnlineGreen else Color.White.copy(alpha = alpha)
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = Color(0xFF94A3B8).copy(alpha = alpha)
            )
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = OnlineGreen,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}



/**
 * Minimized Call Capsule Dock
 * Aesthetic floating pill shown above the bottom bar when the user minimizes an active voice call
 * to multitask through Home, Messages, Channels, or Profile.
 */
@Composable
fun MinimizedCallPill(
    callTitle: String = "Voice Call",
    avatarUrl: String? = null,
    onExpand: () -> Unit = {},
    onEndCall: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val callDuration by VoiceCallManager.callDurationSeconds.collectAsState()
    val callState by VoiceCallManager.callState.collectAsState()
    val isRemoteRinging by VoiceCallManager.isRemoteRinging.collectAsState()
    val isMuted by VoiceCallManager.isMuted.collectAsState()
    val callPartner by VoiceCallManager.activeCallPartner.collectAsState()
    val managerAvatar by VoiceCallManager.activeCallAvatar.collectAsState()
    val designColors = LocalConnectoColors.current
    var isEndingCall by remember { mutableStateOf(false) }

    val cleanName = (callPartner ?: callTitle)
        .removePrefix("1:1 Voice Call with ")
        .removePrefix("Voice Call with ")
        .removePrefix("Call with ")
        .trim()
        .ifEmpty { "Call" }

    val resolvedPic = avatarUrl ?: managerAvatar
    val minutes = callDuration / 60
    val seconds = callDuration % 60
    val formattedTime = String.format("%02d:%02d", minutes, seconds)

    val infiniteTransition = rememberInfiniteTransition(label = "pillPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Reverse),
        label = "pillAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFF0F172A),
                        Color(0xFF1E293B)
                    )
                )
            )
            .border(1.2.dp, designColors.primary.copy(alpha = 0.45f), RoundedCornerShape(28.dp))
            .shadow(10.dp, RoundedCornerShape(28.dp))
            .clickable { onExpand() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Pulsing Green Indicator Dot
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .graphicsLayer { alpha = pulseAlpha }
                        .clip(CircleShape)
                        .background(if (callState == CallState.CONNECTED) OnlineGreen else Color(0xFFF59E0B))
                )

                Spacer(modifier = Modifier.width(10.dp))

                // Small Avatar or Icon
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(designColors.primary.copy(alpha = 0.20f))
                        .border(1.dp, designColors.primary.copy(alpha = 0.50f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!resolvedPic.isNullOrBlank()) {
                        AsyncImage(
                            model = resolvedPic,
                            contentDescription = cleanName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    } else {
                        Text(
                            text = cleanName.take(1).uppercase(),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Text(
                        text = cleanName,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = if (callState == CallState.CONNECTED) formattedTime else if (isRemoteRinging) "Ringing..." else "Calling...",
                        color = if (isMuted) Color(0xFFF87171) else Color(0xFF94A3B8),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Quick Actions: Mute Toggle + End Call
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isMuted) Color(0xFFEF4444).copy(alpha = 0.20f) else Color.White.copy(alpha = 0.10f))
                        .clickable { VoiceCallManager.toggleMute() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Mute",
                        tint = if (isMuted) Color(0xFFEF4444) else Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDC2626))
                        .clickable(enabled = !isEndingCall) {
                            if (!isEndingCall) {
                                isEndingCall = true
                                VoiceCallManager.endCall()
                                onEndCall()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "End Call",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}



// ─────────────────────────────────────────────────────────────────────────────
// Real-Time Network Quality Telemetry (Ping, Jitter & Packet Loss)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun ConnectionQualityIndicator(
    stats: CallStatsDto?,
    modifier: Modifier = Modifier
) {
    val rtt = stats?.roundTripTimeMs ?: 0.0
    val loss = stats?.packetLossPct ?: 0.0

    // Green (Excellent): RTT < 120ms and packet loss < 2%
    // Yellow (Fair): RTT 120ms–300ms or packet loss 2%–7%
    // Red (Poor): RTT > 300ms or packet loss > 7%
    val qualityLevel = when {
        stats == null || (rtt == 0.0 && loss == 0.0) -> 3
        rtt > 300.0 || loss > 7.0 -> 1
        rtt > 120.0 || loss > 2.0 -> 2
        else -> 3
    }

    val activeColor = when (qualityLevel) {
        1 -> Color(0xFFEF4444)
        2 -> Color(0xFFF59E0B)
        else -> Color(0xFF10B981)
    }

    val barHeights = listOf(4.dp, 7.dp, 10.dp)

    Row(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        barHeights.forEachIndexed { index, height ->
            val isFilled = index < qualityLevel
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(height)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (isFilled) activeColor else Color.White.copy(alpha = 0.22f))
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Real-Time WebRTC Diagnostics Pill (Proto, RTT, JitterBuf, ICE, Candidate, Loss)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun CallDiagnosticPill(
    callStats: CallStatsDto?,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }

    val rawIce = callStats?.iceConnectionState?.trim()?.lowercase() ?: "checking"
    val iceDisplay = when (rawIce) {
        "connected", "completed" -> "connected"
        "checking" -> "checking"
        "failed" -> "failed"
        "disconnected" -> "disconnected"
        "closed" -> "closed"
        else -> rawIce.ifBlank { "checking" }
    }

    val iceColor = when (iceDisplay) {
        "connected" -> Color(0xFF10B981) // Emerald Green
        "checking" -> Color(0xFFF59E0B)  // Amber
        "failed", "disconnected", "closed" -> Color(0xFFEF4444) // Red
        else -> Color(0xFF94A3B8)
    }

    val candidate = callStats?.candidateType?.ifBlank { "unknown" } ?: "unknown"
    val candColor = when (candidate.lowercase()) {
        "relay" -> Color(0xFF60A5FA)  // Blue for TURN relay
        "srflx" -> Color(0xFFA78BFA)  // Purple for STUN srflx
        "host"  -> Color(0xFF34D399)  // Green for LAN / direct
        else    -> Color(0xFFCBD5E1)
    }

    val proto = callStats?.protocol?.lowercase() ?: "udp"
    val protoColor = if (proto == "udp") Color(0xFF38BDF8) else Color(0xFFFBBF24)

    val rttMs = callStats?.roundTripTimeMs?.toInt() ?: 0
    val rttColor = when {
        rttMs in 1..80 -> Color(0xFF34D399)
        rttMs in 81..180 -> Color(0xFFFBBF24)
        rttMs > 180 -> Color(0xFFEF4444)
        else -> Color(0xFF94A3B8)
    }

    val jitterBufMs = callStats?.jitterBufferMs?.toInt() ?: 0
    val jbColor = when {
        jitterBufMs in 1..60 -> Color(0xFF34D399)
        jitterBufMs in 61..120 -> Color(0xFFFBBF24)
        jitterBufMs > 120 -> Color(0xFFEF4444)
        else -> Color(0xFF94A3B8)
    }

    val packetsSent = callStats?.packetsSent ?: 0
    val micStatus = if (callStats?.micActive != false) "mic:ON" else "mic:MUT"
    val bytesIn = callStats?.bytesReceived ?: 0L
    val bytesInFormatted = when {
        bytesIn >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.1fMB", bytesIn / (1024f * 1024f))
        bytesIn >= 1024 -> "${bytesIn / 1024}KB"
        else -> "${bytesIn}B"
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { isExpanded = !isExpanded },
        color = Color(0xCC0E131F),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33475569))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(iceColor)
                )
                Text(
                    text = "Proto: $proto ($candidate)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = protoColor
                )
                Text(
                    text = "•",
                    fontSize = 9.sp,
                    color = Color.White.copy(alpha = 0.35f)
                )
                Text(
                    text = "RTT: ${rttMs}ms",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = rttColor
                )
                Text(
                    text = "•",
                    fontSize = 9.sp,
                    color = Color.White.copy(alpha = 0.35f)
                )
                Text(
                    text = "JitterBuf: ${jitterBufMs}ms",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = jbColor
                )
                Text(
                    text = if (isExpanded) "▲" else "▼",
                    fontSize = 8.5.sp,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }

            if (isExpanded) {
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "ICE: $iceDisplay",
                        fontSize = 9.5.sp,
                        color = iceColor
                    )
                    Text(
                        text = "•",
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.35f)
                    )
                    Text(
                        text = "Loss: ${String.format(java.util.Locale.US, "%.1f", callStats?.packetLossPct ?: 0.0)}%",
                        fontSize = 9.5.sp,
                        color = Color(0xFFCBD5E1)
                    )
                    Text(
                        text = "•",
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.35f)
                    )
                    Text(
                        text = "Out: ${packetsSent}p ($micStatus)",
                        fontSize = 9.5.sp,
                        color = Color(0xFFCBD5E1)
                    )
                    Text(
                        text = "•",
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.35f)
                    )
                    Text(
                        text = "In: $bytesInFormatted",
                        fontSize = 9.5.sp,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Isolated 60fps VAD Participant Tile
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun ParticipantTile(
    participant: CallParticipant,
    onCancelInvite: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isSpeaking = participant.isSpeaking
    val audioLevel = participant.audioLevel
    val isRinging = participant.isRinging
    val isMuted = participant.isMuted
    val isReconnecting = participant.isReconnecting

    val animatedScale by animateFloatAsState(
        targetValue = if (isSpeaking) 1.0f + (audioLevel.coerceIn(0f, 1f) * 0.05f) else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioLowBouncy),
        label = "tileVADScale"
    )

    val tileBorder = if (isSpeaking) {
        BorderStroke(2.dp, Color(0xFF10B981))
    } else {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    }

    val tileAlpha = if (isRinging) 0.55f else 1.0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 150.dp, max = 240.dp)
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
                alpha = tileAlpha
            }
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF141722))
            .border(tileBorder, RoundedCornerShape(18.dp))
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        // Glowing Emerald Ring behind Avatar when Speaking
        if (isSpeaking) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981).copy(alpha = 0.25f))
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Participant Avatar
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E2230))
                    .border(
                        width = if (isSpeaking) 2.dp else 1.dp,
                        color = if (isSpeaking) Color(0xFF10B981) else Color.White.copy(alpha = 0.15f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!participant.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = resolveImageModel(participant.avatarUrl),
                        contentDescription = participant.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                } else {
                    val init = participant.displayName.take(1).uppercase().ifBlank { "U" }
                    Text(
                        text = init,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Display Name
            Text(
                text = participant.displayName,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            // Equalizer Bars or Subtitle
            if (isSpeaking) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val transition = rememberInfiniteTransition(label = "vadTileEq")
                    val h1 by transition.animateFloat(
                        initialValue = 4f, targetValue = 12f,
                        animationSpec = infiniteRepeatable(tween(250, easing = LinearEasing), RepeatMode.Reverse),
                        label = "h1"
                    )
                    val h2 by transition.animateFloat(
                        initialValue = 10f, targetValue = 4f,
                        animationSpec = infiniteRepeatable(tween(280, easing = LinearEasing), RepeatMode.Reverse),
                        label = "h2"
                    )
                    val h3 by transition.animateFloat(
                        initialValue = 6f, targetValue = 14f,
                        animationSpec = infiniteRepeatable(tween(220, easing = LinearEasing), RepeatMode.Reverse),
                        label = "h3"
                    )
                    Box(modifier = Modifier.width(2.5.dp).height(h1.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF10B981)))
                    Box(modifier = Modifier.width(2.5.dp).height(h2.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF10B981)))
                    Box(modifier = Modifier.width(2.5.dp).height(h3.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF10B981)))
                }
            }
        }

        // Top-Right Badges: Muted / Reconnecting / Ringing
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        ) {
            when {
                isMuted -> {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MicOff,
                            contentDescription = "Muted",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                isRinging -> {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x33FFFFFF))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Calling...",
                            fontSize = 10.sp,
                            color = Color(0xFFCBD5E1),
                            fontWeight = FontWeight.Medium
                        )
                        if (onCancelInvite != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(12.dp)
                                    .clickable { onCancelInvite() }
                            )
                        }
                    }
                }
            }
        }

        // Non-blocking Reconnecting Audio Badge
        if (isReconnecting) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCCF59E0B))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "Reconnecting audio...",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Full-Screen Dynamic Speaker Grid (FullScreenGroupCallUI)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun FullScreenGroupCallUI(
    callTitle: String = "Group Voice Call",
    onMinimize: (() -> Unit)? = null,
    onEndCall: () -> Unit = {},
    onAddParticipant: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val callDuration by VoiceCallManager.callDurationSeconds.collectAsState()
    val callStats by VoiceCallManager.callStats.collectAsState()
    val isMuted by VoiceCallManager.isMuted.collectAsState()
    val currentAudioRoute by VoiceCallManager.currentAudioRoute.collectAsState()
    val isBluetoothConnected by VoiceCallManager.isBluetoothConnected.collectAsState()
    val bluetoothDeviceName by VoiceCallManager.bluetoothDeviceName.collectAsState()
    val participants by VoiceCallManager.groupParticipants.collectAsState()

    var showAudioRouteDialog by remember { mutableStateOf(false) }
    var showReactionsRow by remember { mutableStateOf(false) }
    var isEndingCall by remember { mutableStateOf(false) }

    val minutes = callDuration / 60
    val seconds = callDuration % 60
    val formattedTime = String.format("%02d:%02d", minutes, seconds)

    val isNetworkUnstable = callStats?.let { it.roundTripTimeMs > 300.0 || it.packetLossPct > 7.0 } == true

    androidx.activity.compose.BackHandler(enabled = true) {
        onMinimize?.invoke()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0C13))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top Bar Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Minimize Button
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0x1FFFFFFF))
                        .clickable { onMinimize?.invoke() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Minimize",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Title & Duration & Telemetry
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = callTitle,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Encrypted",
                            tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = formattedTime,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF94A3B8)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        ConnectionQualityIndicator(stats = callStats)
                    }
                    if (isNetworkUnstable) {
                        Text(
                            text = "Unstable network connection",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFEF4444)
                        )
                    }
                }

                // Add Participant Button
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0x1FFFFFFF))
                        .clickable { onAddParticipant?.invoke() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = "Add Participant",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Clean status spacer
            Spacer(modifier = Modifier.height(4.dp))

            // Adaptive Participant Grid
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    participants.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Waiting for participants to connect...",
                                color = Color(0xFF94A3B8),
                                fontSize = 13.5.sp
                            )
                        }
                    }
                    participants.size <= 2 -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            participants.forEach { p ->
                                ParticipantTile(
                                    participant = p,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    participants.size in 3..4 -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ParticipantTile(participant = participants[0], modifier = Modifier.weight(1f))
                                if (participants.size > 1) {
                                    ParticipantTile(participant = participants[1], modifier = Modifier.weight(1f))
                                }
                            }
                            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (participants.size > 2) {
                                    ParticipantTile(participant = participants[2], modifier = Modifier.weight(1f))
                                }
                                if (participants.size > 3) {
                                    ParticipantTile(participant = participants[3], modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 80.dp)
                        ) {
                            items(participants, key = { it.userId }) { p ->
                                ParticipantTile(participant = p)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Floating Reactions Row (Optional)
            AnimatedVisibility(visible = showReactionsRow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val reactions = listOf("👍", "🔥", "😂", "👏", "❤️")
                    reactions.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1E2230))
                                .clickable {
                                    showReactionsRow = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 20.sp)
                        }
                    }
                }
            }

            // Floating Bottom Control Dock (Height: 68dp, Radius: 34dp, Blur / Dark Glass)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(34.dp))
                    .background(Color(0xFF141824).copy(alpha = 0.90f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(34.dp))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Audio Route Button
                    val routeIcon = when (currentAudioRoute) {
                        AudioRoute.BLUETOOTH -> Icons.Default.Bluetooth
                        AudioRoute.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
                        AudioRoute.EARPIECE -> Icons.Default.Phone
                    }
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { showAudioRouteDialog = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = routeIcon,
                            contentDescription = "Audio Route",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // 2. Mic Mute Button
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (isMuted) Color(0xFFEF4444) else Color.White.copy(alpha = 0.10f))
                            .clickable { VoiceCallManager.toggleMute() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = "Mute",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    // 3. Reactions / Chat Button
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (showReactionsRow) Color(0xFF10B981).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.10f))
                            .clickable { showReactionsRow = !showReactionsRow },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = "Reactions",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // 4. Leave Call Button
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .clickable(enabled = !isEndingCall) {
                                if (!isEndingCall) {
                                    isEndingCall = true
                                    VoiceCallManager.endCall()
                                    onEndCall()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = "Leave Call",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAudioRouteDialog) {
        AudioRouteSelectionDialog(
            onDismiss = { showAudioRouteDialog = false }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Minimized Multitasking Call Bar (Global Sticky Overlay)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun MinimizedMultitaskingCallBar(
    callTitle: String = "Voice Call",
    speakerName: String? = null,
    onExpand: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val callDuration by VoiceCallManager.callDurationSeconds.collectAsState()
    val isMuted by VoiceCallManager.isMuted.collectAsState()
    val activeSpeaker by VoiceCallManager.activeSpeakerName.collectAsState()

    val minutes = callDuration / 60
    val seconds = callDuration % 60
    val formattedTime = String.format("%02d:%02d", minutes, seconds)

    val effectiveSpeaker = activeSpeaker ?: speakerName

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF141824))
            .border(1.dp, Color(0xFF10B981), RoundedCornerShape(12.dp))
            .clickable { onExpand() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Animated Green Equalizer + Speaker Name
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                val transition = rememberInfiniteTransition(label = "minBarEq")
                val h1 by transition.animateFloat(
                    initialValue = 4f, targetValue = 12f,
                    animationSpec = infiniteRepeatable(tween(260, easing = LinearEasing), RepeatMode.Reverse),
                    label = "bh1"
                )
                val h2 by transition.animateFloat(
                    initialValue = 11f, targetValue = 5f,
                    animationSpec = infiniteRepeatable(tween(290, easing = LinearEasing), RepeatMode.Reverse),
                    label = "bh2"
                )
                val h3 by transition.animateFloat(
                    initialValue = 6f, targetValue = 13f,
                    animationSpec = infiniteRepeatable(tween(230, easing = LinearEasing), RepeatMode.Reverse),
                    label = "bh3"
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(modifier = Modifier.width(2.5.dp).height(h1.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF10B981)))
                    Box(modifier = Modifier.width(2.5.dp).height(h2.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF10B981)))
                    Box(modifier = Modifier.width(2.5.dp).height(h3.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF10B981)))
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = if (!effectiveSpeaker.isNullOrBlank()) "Speaking: $effectiveSpeaker" else callTitle,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Center: Live Timer
            Text(
                text = formattedTime,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            // Right: Quick Actions (Mute + Hang Up)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (isMuted) Color(0xFFEF4444).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f))
                        .clickable { VoiceCallManager.toggleMute() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Mute",
                        tint = if (isMuted) Color(0xFFEF4444) else Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDC2626))
                        .clickable { onEndCall() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "End Call",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Mode B — Full-Screen Incoming Group Call UI
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun IncomingGroupCallUI(
    incomingData: IncomingGroupCallData,
    onAccept: (initialMute: Boolean) -> Unit,
    onDecline: (replyMessage: String?) -> Unit
) {
    var initialMuteState by remember { mutableStateOf(false) }
    var showReplySheet by remember { mutableStateOf(false) }

    val bgGradient = Brush.verticalGradient(
        listOf(
            Color(0xFF0F172A),
            Color(0xFF090A0F),
            Color(0xFF000000)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            // Center Hero (Live Participant Preview)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Ambient Slow Pulsing Ring Behind Avatar Cluster
                val transition = rememberInfiniteTransition(label = "pulseRing")
                val pulseScale by transition.animateFloat(
                    initialValue = 0.95f,
                    targetValue = 1.15f,
                    animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                    label = "pulseScale"
                )

                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        }
                        .clip(CircleShape)
                        .background(Color(0xFF10B981).copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    // Overlapping Avatar Cluster (64dp circular avatars with 3dp #090A0F cutout borders)
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val displayList = incomingData.activeParticipants.take(3)
                        displayList.forEachIndexed { idx, p ->
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .offset(x = if (idx > 0) (-16 * idx).dp else 0.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1E2230))
                                    .border(3.dp, Color(0xFF090A0F), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!p.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = resolveImageModel(p.avatarUrl),
                                        contentDescription = p.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                    )
                                } else {
                                    Text(
                                        text = p.displayName.take(1).uppercase().ifBlank { "U" },
                                        color = Color.White,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Group Name (24sp Bold White)
                Text(
                    text = incomingData.groupName,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Invited by [initiatorName] (15sp #94A3B8)
                Text(
                    text = "Invited by ${incomingData.initiatorName}",
                    fontSize = 15.sp,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Live Pill Badge: ● N people currently in call
                val count = incomingData.activeParticipants.size
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0x1F10B981))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "● $count ${if (count == 1) "person" else "people"} currently in call",
                        color = Color(0xFF34D399),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Pre-Call "Join Muted" Toggle & Quick Reply Mini Sheet
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Quick Reply Mini Sheet
                AnimatedVisibility(visible = showReplySheet) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF161922))
                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Quick Reply to Group",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        val replies = listOf(
                            "I'll join in a few minutes",
                            "Can't talk right now",
                            "Text me instead"
                        )
                        replies.forEach { reply ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF222736))
                                    .clickable {
                                        showReplySheet = false
                                        onDecline(reply)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = reply,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Two Glassmorphic Interactive Pills (#161922, radius 20dp, padding 8dp 16dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Join Muted Pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF161922))
                            .border(
                                width = 1.dp,
                                color = if (initialMuteState) Color(0xFF10B981) else Color.White.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable { initialMuteState = !initialMuteState }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (initialMuteState) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = null,
                                tint = if (initialMuteState) Color(0xFF10B981) else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Join Muted",
                                color = if (initialMuteState) Color(0xFF10B981) else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // 2. Reply Pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF161922))
                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
                            .clickable { showReplySheet = !showReplySheet }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Reply",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Bottom Accept / Decline Controls (Two large 68px circular buttons)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Decline Button (#EF4444 red fill)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444))
                                .clickable { onDecline(null) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallEnd,
                                contentDescription = "Decline",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Decline",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Join Button (#10B981 emerald fill)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                                .clickable { onAccept(initialMuteState) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Phone,
                                contentDescription = "Join Call",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Join Call",
                            color = Color(0xFF34D399),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DynamicWaveformVisualizer(
    isMuted: Boolean,
    isConnected: Boolean,
    amplitude: Float = -1f,
    modifier: Modifier = Modifier
) {
    val liveAmp by VoiceCallManager.liveAudioAmplitude.collectAsState()
    val effAmp = if (amplitude >= 0f) amplitude else liveAmp
    val safeAmplitude = if (effAmp.isNaN() || effAmp.isInfinite()) 0f else effAmp.coerceIn(0f, 1f)

    val barMultipliers = remember { listOf(0.40f, 0.70f, 1.0f, 0.85f, 1.0f, 0.70f, 0.40f) }
    val animAmp by animateFloatAsState(
        targetValue = if (isMuted || !isConnected) 0f else safeAmplitude,
        animationSpec = tween(65, easing = FastOutSlowInEasing),
        label = "waveformAmp"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        barMultipliers.forEach { multiplier ->
            val heightDp = (6f + animAmp * 32f * multiplier).coerceIn(6f, 38f).dp
            Box(
                modifier = Modifier
                    .width(4.5.dp)
                    .height(heightDp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        brush = if (isMuted) {
                            Brush.verticalGradient(listOf(Color(0xFFEF4444).copy(alpha = 0.7f), Color(0xFFEF4444).copy(alpha = 0.7f)))
                        } else {
                            Brush.verticalGradient(listOf(OnlineGreen, Color(0xFF06B6D4)))
                        }
                    )
            )
        }
    }
}

@Composable
fun MiniLiveEqualizerBars(
    isMuted: Boolean,
    modifier: Modifier = Modifier
) {
    val liveAmplitude by VoiceCallManager.liveAudioAmplitude.collectAsState()
    val safeAmplitude = if (liveAmplitude.isNaN() || liveAmplitude.isInfinite()) 0f else liveAmplitude.coerceIn(0f, 1f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
    ) {
        val barHeights = listOf(
            10.dp + (safeAmplitude * 20f).dp,
            14.dp + (safeAmplitude * 32f).dp,
            18.dp + (safeAmplitude * 42f).dp,
            14.dp + (safeAmplitude * 28f).dp,
            10.dp + (safeAmplitude * 18f).dp
        )
        barHeights.forEach { targetHeight ->
            val safeTargetHeight = targetHeight.coerceIn(4.dp, 36.dp)
            val animatedHeight by animateDpAsState(
                targetValue = if (isMuted) 4.dp else safeTargetHeight,
                animationSpec = tween(70),
                label = "equalizerBar"
            )
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(animatedHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isMuted) Color.Gray else OnlineGreen)
            )
        }
    }
}

@Composable
private fun AmbientCallHalo(
    avatarAccent: Color,
    themeAccent: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "haloTransition")
    val glowScale by infiniteTransition.animateFloat(
        initialValue = 0.95f, targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(2800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glowScale"
    )
    Box(
        modifier = modifier
            .size(360.dp)
            .graphicsLayer {
                scaleX = glowScale
                scaleY = glowScale
                alpha = 0.15f
            }
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(
                        avatarAccent.copy(alpha = 0.35f),
                        themeAccent.copy(alpha = 0.15f),
                        Color.Transparent
                    )
                )
            )
    )
}
