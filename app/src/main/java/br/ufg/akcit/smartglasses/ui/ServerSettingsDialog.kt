package br.ufg.akcit.smartglasses.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.ufg.akcit.smartglasses.server.ServerConnectionTester
import br.ufg.akcit.smartglasses.server.ServerSettingsStore
import kotlinx.coroutines.launch

@Composable
fun ServerSettingsDialog(
    settingsStore: ServerSettingsStore,
    onDismissRequest: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentTarget by settingsStore.targetFlow.collectAsStateWithLifecycle(initialValue = settingsStore.default)

  var hostText by remember(currentTarget.host) { mutableStateOf(currentTarget.host) }
  var portText by remember(currentTarget.port) { mutableStateOf(currentTarget.port.toString()) }

  var isTesting by remember { mutableStateOf(false) }
  var testResult by remember { mutableStateOf<Result<String>?>(null) }

  AlertDialog(
      onDismissRequest = onDismissRequest,
      icon = {
        Icon(
            imageVector = Icons.Default.Settings,
            contentDescription = null,
            tint = AppColor.DeepBlue,
        )
      },
      title = {
        Text(
            text = "Configuração do Servidor",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(
              text = "Defina o endereço IP e a porta do servidor gRPC/Elo na rede local:",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          OutlinedTextField(
              value = hostText,
              onValueChange = {
                hostText = it
                testResult = null
              },
              label = { Text("IP / Host") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
              placeholder = { Text("ex: 192.168.15.15") },
          )

          OutlinedTextField(
              value = portText,
              onValueChange = {
                portText = it.filter(Char::isDigit)
                testResult = null
              },
              label = { Text("Porta") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.fillMaxWidth(),
              placeholder = { Text("50051") },
          )

          Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedButton(
                onClick = {
                  val port = portText.toIntOrNull() ?: currentTarget.port
                  isTesting = true
                  testResult = null
                  scope.launch {
                    val result = ServerConnectionTester.testConnection(hostText.trim(), port)
                    testResult = result
                    isTesting = false
                  }
                },
                enabled = !isTesting && hostText.isNotBlank(),
            ) {
              if (isTesting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Testando...")
              } else {
                Text("Testar Conexão")
              }
            }

            TextButton(
                onClick = {
                  scope.launch {
                    settingsStore.resetToDefault()
                    hostText = settingsStore.default.host
                    portText = settingsStore.default.port.toString()
                    testResult = null
                    Toast.makeText(context, "Restaurado para o padrão", Toast.LENGTH_SHORT).show()
                  }
                }
            ) {
              Text("Padrão", color = MaterialTheme.colorScheme.secondary)
            }
          }

          testResult?.let { res ->
            res.fold(
                onSuccess = { msg ->
                  Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = AppColor.Green,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = msg,
                        color = AppColor.Green,
                        fontSize = 13.sp,
                    )
                  }
                },
                onFailure = { err ->
                  Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                        imageVector = Icons.Default.Error,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Falha: ${err.message ?: "Não foi possível conectar"}",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                    )
                  }
                },
            )
          }
        }
      },
      confirmButton = {
        Button(
            onClick = {
              val port = portText.toIntOrNull() ?: currentTarget.port
              scope.launch {
                settingsStore.setTarget(hostText.trim(), port)
                Toast.makeText(context, "Configurações salvas: ${hostText.trim()}:$port", Toast.LENGTH_SHORT).show()
                onDismissRequest()
              }
            },
            enabled = hostText.isNotBlank() && portText.isNotBlank(),
        ) {
          Text("Salvar")
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissRequest) {
          Text("Cancelar")
        }
      },
  )
}
