package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.gl.HudTelemetry
import com.example.gl.VoxelGLSurfaceView
import com.example.gl.VoxelRenderer
import com.example.ui.VoxelHudOverlay
import com.example.ui.theme.TinyVoxelTheme
import com.example.voxel.BlockType

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      TinyVoxelTheme {
        TinyVoxelGameScreen()
      }
    }
  }
}

@Composable
fun TinyVoxelGameScreen() {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var telemetry by remember { mutableStateOf(HudTelemetry()) }
  var selectedBlockId by remember { mutableStateOf(BlockType.GRASS) }

  val renderer = remember {
    VoxelRenderer { updatedTelemetry ->
      telemetry = updatedTelemetry
    }
  }

  val glView = remember {
    VoxelGLSurfaceView(context, renderer)
  }

  DisposableEffect(lifecycleOwner, glView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> glView.onResume()
        Lifecycle.Event.ON_PAUSE -> glView.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    AndroidView(
      factory = { glView },
      modifier = Modifier.fillMaxSize(),
    )

    VoxelHudOverlay(
      telemetry = telemetry,
      selectedBlockId = selectedBlockId,
      onJoystickMove = { forward, right -> renderer.setJoystickInput(forward, right) },
      onLookDrag = { dyaw, dpitch -> renderer.addLookDelta(dyaw, dpitch) },
      onJump = { renderer.triggerJump() },
      onBreakBlock = { renderer.triggerBreak() },
      onPlaceBlock = { renderer.triggerPlace() },
      onSelectBlock = { blockId ->
        selectedBlockId = blockId
        renderer.selectBlock(blockId)
      },
      onResetWorld = { renderer.triggerResetWorld() },
    )
  }
}
