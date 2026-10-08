/*
 * Copyright (c) Meta Platforms, Inc. and affiliates.
 * All rights reserved.
 *
 * This source code is licensed under the license found in the
 * LICENSE file in the root directory of this source tree.
 */

// HomeScreen - DAT Registration Entry Point
//
// This screen handles DAT device registration.

package br.ufg.akcit.smartglasses.ui

import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.ufg.akcit.smartglasses.R
import br.ufg.akcit.smartglasses.wearables.WearablesViewModel

@Composable
fun HomeScreen(
    viewModel: WearablesViewModel,
    modifier: Modifier = Modifier,
    onOpenServerSettings: () -> Unit = {},
) {
  val scrollState = rememberScrollState()
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val activity = LocalActivity.current
  val context = LocalContext.current
  val errorActivityUnavailable = stringResource(R.string.error_activity_unavailable)

  Column(
      modifier =
          modifier
              .fillMaxSize()
              .verticalScroll(scrollState)
              .padding(horizontal = 24.dp, vertical = 12.dp)
              .navigationBarsPadding(),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Top AppBar
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
      )
      IconButton(onClick = onOpenServerSettings) {
        Icon(
            imageVector = Icons.Default.Settings,
            contentDescription = "Configuração do Servidor",
            tint = MaterialTheme.colorScheme.onBackground,
        )
      }
    }

    Spacer(modifier = Modifier.weight(1f))
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
          painter = painterResource(id = R.drawable.camera_access_icon),
          contentDescription = stringResource(R.string.camera_access_icon_description),
          tint = AppColor.DeepBlue,
          modifier = Modifier.size(80.dp * LocalDensity.current.density),
      )
      Column(
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
      ) {
        TipRow(
            iconResId = R.drawable.smart_glasses_icon,
            title = stringResource(R.string.home_tip_session_title),
            text = stringResource(R.string.home_tip_session),
        )
        TipRow(
            iconResId = R.drawable.video_icon,
            title = stringResource(R.string.home_tip_preview_title),
            text = stringResource(R.string.home_tip_preview),
        )
        TipRow(
            iconResId = R.drawable.tap_icon,
            title = stringResource(R.string.home_tip_capture_title),
            text = stringResource(R.string.home_tip_capture),
        )
      }
    }
    Spacer(modifier = Modifier.weight(1f))

    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      // App Registration Button
      Text(
          text = stringResource(R.string.home_redirect_message),
          color = Color.Gray,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 24.dp),
      )
      SwitchButton(
          label = stringResource(R.string.register_button_title),
          enabled = uiState.canStartRegistration,
          onClick = {
            activity?.let { viewModel.startRegistration(it) }
                ?: Toast.makeText(context, errorActivityUnavailable, Toast.LENGTH_SHORT).show()
          },
      )
    }
  }
}
