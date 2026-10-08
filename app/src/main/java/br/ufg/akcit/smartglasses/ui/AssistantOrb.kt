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
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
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
import br.ufg.akcit.smartglasses.voice.VoiceState

@Composable
fun AssistantOrb(
    connectionState: ServerConnectionState,
    voiceState: VoiceState = VoiceState.IDLE,
    voiceAmplitude: Float = 0f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val isConnected = connectionState is ServerConnectionState.Connected
  val isConnecting = connectionState is ServerConnectionState.Connecting
  val isFailed = connectionState is ServerConnectionState.Failed

  val isVoiceListeningCommand = voiceState == VoiceState.LISTENING_COMMAND
  val isVoiceListeningWakeWord = voiceState == VoiceState.LISTENING_WAKE_WORD
  val isVoiceProcessing = voiceState == VoiceState.PROCESSING
  val isVoiceSpeaking = voiceState == VoiceState.SPEAKING
  val isVoiceInitializing = voiceState == VoiceState.INITIALIZING

  val infiniteTransition = rememberInfiniteTransition(label = "orb_pulse")
  val pulseScale by infiniteTransition.animateFloat(
      initialValue = 1f,
      targetValue = if (isVoiceListeningCommand || isVoiceSpeaking) 1.35f else if (isConnected) 1.22f else 1f,
      animationSpec = infiniteRepeatable(
          animation = tween(if (isVoiceListeningCommand || isVoiceSpeaking) 800 else 1400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
      ),
      label = "pulse_scale",
  )

  val pulseAlpha by infiniteTransition.animateFloat(
      initialValue = 0.4f,
      targetValue = if (isConnected) 0.05f else 0.4f,
      animationSpec = infiniteRepeatable(
          animation = tween(if (isVoiceListeningCommand || isVoiceSpeaking) 800 else 1400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
      ),
      label = "pulse_alpha",
  )

  val orbColor by animateColorAsState(
      targetValue = when {
        isFailed -> MaterialTheme.colorScheme.errorContainer
        isVoiceListeningCommand -> MaterialTheme.colorScheme.tertiary
        isVoiceSpeaking -> MaterialTheme.colorScheme.primary
        isVoiceProcessing -> MaterialTheme.colorScheme.secondaryContainer
        isConnected -> MaterialTheme.colorScheme.primary
        isConnecting || isVoiceInitializing -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
      },
      label = "orb_color",
  )

  val iconColor by animateColorAsState(
      targetValue = when {
        isFailed -> MaterialTheme.colorScheme.onErrorContainer
        isVoiceListeningCommand -> MaterialTheme.colorScheme.onTertiary
        isVoiceProcessing -> MaterialTheme.colorScheme.onSecondaryContainer
        isConnected -> MaterialTheme.colorScheme.onPrimary
        isConnecting || isVoiceInitializing -> MaterialTheme.colorScheme.onSecondaryContainer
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
        modifier = Modifier.size(260.dp),
    ) {
      // Pulsing outer halos
      if (isConnected && !isConnecting && !isVoiceProcessing) {
        val dynamicScale = pulseScale + (voiceAmplitude * 0.4f)
        Box(
            modifier = Modifier
                .size(240.dp)
                .scale(dynamicScale)
                .clip(CircleShape)
                .background(orbColor.copy(alpha = pulseAlpha))
        )
        Box(
            modifier = Modifier
                .size(200.dp)
                .scale(1f + (voiceAmplitude * 0.5f))
                .clip(CircleShape)
                .background(orbColor.copy(alpha = 0.18f))
        )
      }

      // Central Orb Button
      Box(
          modifier = Modifier
              .size(150.dp)
              .clip(CircleShape)
              .background(orbColor)
              .clickable(onClick = onClick),
          contentAlignment = Alignment.Center,
      ) {
        when {
          isConnecting || isVoiceInitializing || isVoiceProcessing -> {
            CircularProgressIndicator(
                color = iconColor,
                strokeWidth = 3.5.dp,
                modifier = Modifier.size(52.dp),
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
          isVoiceListeningCommand -> {
            Icon(
                imageVector = Icons.Default.Stop,
                contentDescription = "Cancelar fala",
                tint = iconColor,
                modifier = Modifier.size(60.dp),
            )
          }
          isVoiceSpeaking -> {
            Icon(
                imageVector = Icons.Default.VolumeUp,
                contentDescription = "Assistente falando",
                tint = iconColor,
                modifier = Modifier.size(60.dp),
            )
          }
          isVoiceListeningWakeWord -> {
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = "Aguardando wake word",
                tint = iconColor,
                modifier = Modifier.size(58.dp),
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

    // Title and description under orb (clean UI: no transcription shown on screen)
    val titleText = when {
      isVoiceSpeaking -> "Assistente Respondendo..."
      isVoiceProcessing -> "Processando Pergunta..."
      isVoiceListeningCommand -> "Ouvindo sua Pergunta..."
      isVoiceListeningWakeWord -> "Aguardando \"Olá Óculos\""
      isVoiceInitializing -> "Iniciando Reconhecimento..."
      isConnected -> "Assistente Conectado"
      isConnecting -> "Conectando ao Orquestrador..."
      isFailed -> "Falha na Conexão com Servidor"
      else -> "Assistente Pronto"
    }

    val subtitleText = when {
      isVoiceSpeaking -> "Tocando resposta nos alto-falantes"
      isVoiceProcessing -> "Analisando pergunta e imagem da cena..."
      isVoiceListeningCommand -> "Fale o que deseja"
      isVoiceListeningWakeWord -> "Diga \"Olá Óculos\" ou toque no orbe para falar"
      isVoiceInitializing -> "Carregando modelo de voz..."
      isConnected && connectionState is ServerConnectionState.Connected ->
        "Sessão Ativa: ${connectionState.sessionId.take(8)}..."
      isConnecting -> "Autenticando e abrindo sessão gRPC"
      isFailed && connectionState is ServerConnectionState.Failed -> connectionState.message
      else -> "Toque no orbe para conectar ao orquestrador"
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
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
      )
    }
  }
}
