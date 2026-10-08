package br.ufg.akcit.smartglasses.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufg.akcit.smartglasses.server.ServerConnectionState

@Composable
fun AssistantOrb(
    connectionState: ServerConnectionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val isConnected = connectionState is ServerConnectionState.Connected
  val isConnecting = connectionState is ServerConnectionState.Connecting
  val isFailed = connectionState is ServerConnectionState.Failed

  val infiniteTransition = rememberInfiniteTransition(label = "orb_pulse")
  val pulseScale by infiniteTransition.animateFloat(
      initialValue = 1f,
      targetValue = if (isConnected) 1.25f else 1f,
      animationSpec = infiniteRepeatable(
          animation = tween(1400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
      ),
      label = "pulse_scale",
  )

  val pulseAlpha by infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = if (isConnected) 0.05f else 0.35f,
      animationSpec = infiniteRepeatable(
          animation = tween(1400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
      ),
      label = "pulse_alpha",
  )

  val orbColor by animateColorAsState(
      targetValue = when {
        isConnected -> MaterialTheme.colorScheme.primary
        isConnecting -> MaterialTheme.colorScheme.secondaryContainer
        isFailed -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
      },
      label = "orb_color",
  )

  val iconColor by animateColorAsState(
      targetValue = when {
        isConnected -> MaterialTheme.colorScheme.onPrimary
        isConnecting -> MaterialTheme.colorScheme.onSecondaryContainer
        isFailed -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
      },
      label = "icon_color",
  )

  Column(
      modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp).fillMaxHeight(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
  ) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(240.dp),
    ) {
      // Pulsing outer halo when connected
      if (isConnected) {
        Box(
            modifier = Modifier
                .size(220.dp)
                .scale(pulseScale)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = pulseAlpha))
        )
        Box(
            modifier = Modifier
                .size(190.dp)
                .scale(1f + ((pulseScale - 1f) * 0.5f))
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
        )
      }

      // Central Orb
      Box(
          modifier = Modifier
              .size(150.dp)
              .clip(CircleShape)
              .background(orbColor)
              .clickable(onClick = onClick),
          contentAlignment = Alignment.Center,
      ) {
        when {
          isConnecting -> {
            CircularProgressIndicator(
                color = iconColor,
                strokeWidth = 3.dp,
                modifier = Modifier.size(48.dp),
            )
          }
          isFailed -> {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Tentar novamente",
                tint = iconColor,
                modifier = Modifier.size(56.dp),
            )
          }
          isConnected -> {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = "Assistente Ativo",
                tint = iconColor,
                modifier = Modifier.size(60.dp),
            )
          }
          else -> {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = "Conectar",
                tint = iconColor,
                modifier = Modifier.size(54.dp),
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Title and description under orb
    val titleText = when (connectionState) {
      is ServerConnectionState.Connected -> "Assistente Conectado"
      is ServerConnectionState.Connecting -> "Conectando ao Orquestrador..."
      is ServerConnectionState.Failed -> "Falha na Conexão com Servidor"
      ServerConnectionState.Disconnected -> "Assistente Pronto"
    }

    val subtitleText = when (connectionState) {
      is ServerConnectionState.Connected -> "Sessão Ativa: ${connectionState.sessionId.take(8)}..."
      is ServerConnectionState.Connecting -> "Autenticando e abrindo sessão gRPC"
      is ServerConnectionState.Failed -> connectionState.message
      ServerConnectionState.Disconnected -> "Toque no orbe para conectar ao orquestrador"
    }

    Text(
        text = titleText,
        color = Color.White,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(6.dp))

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.45f),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
      Text(
          text = subtitleText,
          color = Color.White.copy(alpha = 0.8f),
          fontSize = 13.sp,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }
  }
}
