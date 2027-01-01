package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import android.content.ClipData
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.tor.ExitCheckState
import com.example.tor.TorConnectionState
import com.example.tor.TorUiState
import com.example.ui.theme.MonoFontFamily
import com.example.vpn.VpnStatus
import com.example.vpn.VpnUiState
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ConnectScreen(
    uiState: TorUiState,
    vpnEnabled: Boolean,
    vpnState: VpnUiState,
    onToggleConnection: () -> Unit,
    onToggleVpnMode: (Boolean) -> Unit,
    onNewIdentity: () -> Unit,
    onVerifyExitIp: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val accentColor by animateColorAsState(
        targetValue = when (uiState.connectionState) {
            TorConnectionState.ON -> MaterialTheme.colorScheme.secondary
            TorConnectionState.STARTING,
            TorConnectionState.STOPPING -> MaterialTheme.colorScheme.tertiary
            TorConnectionState.ERROR -> MaterialTheme.colorScheme.error
            TorConnectionState.OFF -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(320),
        label = "accentColor"
    )

    val statusText = when (uiState.connectionState) {
        TorConnectionState.OFF -> stringResource(R.string.status_off)
        TorConnectionState.STARTING -> stringResource(R.string.status_starting)
        TorConnectionState.ON -> stringResource(R.string.status_on)
        TorConnectionState.STOPPING -> stringResource(R.string.status_stopping)
        TorConnectionState.ERROR -> stringResource(R.string.status_error)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.14f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "tor-android engine",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                StatusPill(label = statusText, color = accentColor)
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Hero Animated Tor Portal Orb
            TorPortalOrb(
                state = uiState.connectionState,
                progress = uiState.bootstrapPercent,
                accentColor = accentColor,
                onClick = onToggleConnection
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = uiState.bootstrapSummary,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            AnimatedVisibility(visible = uiState.connectionState == TorConnectionState.STARTING) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LinearProgressIndicator(
                        progress = { (uiState.bootstrapPercent.coerceIn(0, 100)) / 100f },
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(6.dp)
                            .clip(CircleShape),
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.label_bootstrap_progress, uiState.bootstrapPercent),
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Primary Action Button
            val isConnectedOrStarting = uiState.connectionState == TorConnectionState.ON ||
                uiState.connectionState == TorConnectionState.STARTING

            Button(
                onClick = onToggleConnection,
                enabled = uiState.connectionState != TorConnectionState.STOPPING,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isConnectedOrStarting) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = if (isConnectedOrStarting) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("tor_toggle_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isConnectedOrStarting) {
                        stringResource(R.string.action_disconnect)
                    } else {
                        stringResource(R.string.action_connect)
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }

            // Error banner if present
            AnimatedVisibility(visible = !uiState.errorMessage.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = uiState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Device VPN Mode Card
            VpnModeCard(
                vpnEnabled = vpnEnabled,
                vpnState = vpnState,
                onToggleVpnMode = onToggleVpnMode,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Quick Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalButton(
                    onClick = onNewIdentity,
                    enabled = uiState.connectionState == TorConnectionState.ON,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("new_identity_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Autorenew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_new_identity),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                FilledTonalButton(
                    onClick = onVerifyExitIp,
                    enabled = uiState.connectionState == TorConnectionState.ON &&
                        uiState.exitCheckState !is ExitCheckState.Checking,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("verify_exit_button")
                ) {
                    if (uiState.exitCheckState is ExitCheckState.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.exitCheckState is ExitCheckState.Checking) {
                            stringResource(R.string.action_checking_exit)
                        } else {
                            stringResource(R.string.action_check_exit)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Exit Verification Card
            AnimatedVisibility(visible = uiState.exitCheckState !is ExitCheckState.Idle) {
                ExitCheckCard(
                    state = uiState.exitCheckState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Proxy Endpoints
            ProxyEndpointCard(
                title = stringResource(R.string.label_socks_proxy),
                port = uiState.socksPort,
                copyContentDescription = stringResource(R.string.cd_copy_socks),
                onCopy = { addr ->
                    coroutineScope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("SOCKS5", addr)))
                    }
                    onCopyText("SOCKS5", addr)
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            ProxyEndpointCard(
                title = stringResource(R.string.label_http_tunnel),
                port = uiState.httpTunnelPort,
                copyContentDescription = stringResource(R.string.cd_copy_http),
                onCopy = { addr ->
                    coroutineScope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("HTTP Tunnel", addr)))
                    }
                    onCopyText("HTTP Tunnel", addr)
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (uiState.circuitRefreshCount > 0) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Circuits rotated this session: ${uiState.circuitRefreshCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = CircleShape
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color = color, shape = CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color
            )
        }
    }
}

@Composable
private fun TorPortalOrb(
    state: TorConnectionState,
    progress: Int,
    accentColor: Color,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orbPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "arcRotation"
    )

    val cdLabel = stringResource(R.string.cd_tor_power_button)
    val isActive = state == TorConnectionState.ON || state == TorConnectionState.STARTING

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(210.dp)
            .clip(CircleShape)
            .semantics { contentDescription = cdLabel }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = accentColor),
                role = Role.Button,
                onClick = onClick
            )
            .testTag("tor_portal_orb")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2f
            val animScale = if (isActive) pulse else 1f

            // Outer ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (state == TorConnectionState.ON) 0.28f else 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * animScale
                ),
                radius = baseRadius * animScale,
                center = center
            )

            // Concentric onion rings
            listOf(0.84f, 0.70f, 0.56f).forEachIndexed { idx, factor ->
                drawCircle(
                    color = accentColor.copy(alpha = 0.18f + (idx * 0.10f)),
                    radius = baseRadius * factor,
                    center = center,
                    style = Stroke(width = (1.5.dp).toPx())
                )
            }

            // Progress or rotating bootstrap arc
            if (state == TorConnectionState.STARTING) {
                drawArc(
                    color = accentColor,
                    startAngle = rotation,
                    sweepAngle = 110f + (progress * 1.4f),
                    useCenter = false,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                    topLeft = Offset(center.x - baseRadius * 0.84f, center.y - baseRadius * 0.84f),
                    size = androidx.compose.ui.geometry.Size(
                        baseRadius * 1.68f,
                        baseRadius * 1.68f
                    )
                )
            } else if (state == TorConnectionState.ON) {
                drawCircle(
                    color = accentColor,
                    radius = baseRadius * 0.84f,
                    center = center,
                    style = Stroke(width = 3.5.dp.toPx())
                )
            }

            // Core disc
            drawCircle(
                color = accentColor.copy(alpha = 0.14f),
                radius = baseRadius * 0.44f,
                center = center
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = if (state == TorConnectionState.ON) {
                    Icons.Rounded.VerifiedUser
                } else {
                    Icons.Rounded.PowerSettingsNew
                },
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(44.dp)
            )
            if (state == TorConnectionState.STARTING) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$progress%",
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ProxyEndpointCard(
    title: String,
    port: Int,
    copyContentDescription: String,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = port > 0
    val address = if (active) "127.0.0.1:$port" else stringResource(R.string.label_not_assigned)

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = address,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (active) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    }
                )
            }

            IconButton(
                onClick = { onCopy(address) },
                enabled = active,
                modifier = Modifier.testTag("copy_${title.lowercase().replace(" ", "_")}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = copyContentDescription,
                    tint = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ExitCheckCard(
    state: ExitCheckState,
    modifier: Modifier = Modifier
) {
    when (state) {
        ExitCheckState.Idle -> Unit
        ExitCheckState.Checking -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = modifier
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Checking exit node via check.torproject.org…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is ExitCheckState.Success -> {
            val tint = if (state.isTor) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.tertiary
            }
            val bg = if (state.isTor) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.tertiaryContainer
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = bg),
                shape = MaterialTheme.shapes.medium,
                modifier = modifier
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (state.isTor) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (state.isTor) "Verified via Tor Network" else "Not routed via Tor",
                            style = MaterialTheme.typography.titleSmall,
                            color = tint
                        )
                        Text(
                            text = state.ip,
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        is ExitCheckState.Failure -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = modifier
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun VpnModeCard(
    vpnEnabled: Boolean,
    vpnState: VpnUiState,
    onToggleVpnMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (vpnState.status) {
        VpnStatus.ACTIVE -> MaterialTheme.colorScheme.secondary
        VpnStatus.STARTING -> MaterialTheme.colorScheme.tertiary
        VpnStatus.ERROR -> MaterialTheme.colorScheme.error
        VpnStatus.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val badgeLabel = when (vpnState.status) {
        VpnStatus.ACTIVE -> stringResource(R.string.vpn_status_active)
        VpnStatus.STARTING -> stringResource(R.string.vpn_status_starting)
        VpnStatus.ERROR -> stringResource(R.string.vpn_status_error)
        VpnStatus.OFF -> stringResource(R.string.vpn_status_off)
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = if (vpnState.status == VpnStatus.ACTIVE) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.VpnKey,
                                contentDescription = null,
                                tint = if (vpnState.status == VpnStatus.ACTIVE) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.vpn_mode_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.vpn_mode_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = vpnEnabled,
                    onCheckedChange = onToggleVpnMode,
                    modifier = Modifier.testTag("vpn_mode_switch")
                )
            }

            AnimatedVisibility(visible = vpnState.status == VpnStatus.ACTIVE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.vpn_tx_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatBytes(vpnState.txBytes),
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.vpn_rx_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatBytes(vpnState.rxBytes),
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !vpnState.errorMessage.isNullOrBlank()) {
                Text(
                    text = vpnState.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
