package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Hardware
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.gl.HudTelemetry
import com.example.ui.theme.VoxelAmber
import com.example.ui.theme.VoxelEmerald
import com.example.ui.theme.VoxelHudBorder
import com.example.ui.theme.VoxelHudSurface
import com.example.ui.theme.VoxelTerracotta
import com.example.ui.theme.VoxelTextPrimary
import com.example.ui.theme.VoxelTextSecondary
import com.example.voxel.BlockType
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun VoxelHudOverlay(
  telemetry: HudTelemetry,
  selectedBlockId: Byte,
  onJoystickMove: (forward: Float, right: Float) -> Unit,
  onLookDrag: (deltaYaw: Float, deltaPitch: Float) -> Unit,
  onJump: () -> Unit,
  onBreakBlock: () -> Unit,
  onPlaceBlock: () -> Unit,
  onSelectBlock: (Byte) -> Unit,
  onResetWorld: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showDebugInfo by remember { mutableStateOf(true) }
  val cameraDescription = stringResource(R.string.cd_camera_area)

  Box(modifier = modifier.fillMaxSize()) {
    // 1. Full-screen camera look pad underneath HUD buttons & joystick (supports multi-touch)
    Box(
      modifier =
        Modifier.fillMaxSize()
          .testTag("camera_look_area")
          .semantics { contentDescription = cameraDescription }
          .pointerInput(Unit) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = true)
              down.consume()
              drag(down.id) { change ->
                val delta = change.positionChange()
                change.consume()
                onLookDrag(delta.x * LOOK_SENSITIVITY, -delta.y * LOOK_SENSITIVITY)
              }
            }
          }
    )

    // 2. Center crosshair reticle
    CrosshairReticle(
      hasTarget = telemetry.hasTarget,
      modifier = Modifier.align(Alignment.Center),
    )

    // 3. Top status & quick actions bar (safe from notch & status bar)
    TopHudBar(
      telemetry = telemetry,
      showDebugInfo = showDebugInfo,
      onToggleInfo = { showDebugInfo = !showDebugInfo },
      onResetWorld = onResetWorld,
      modifier =
        Modifier.align(Alignment.TopCenter)
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 12.dp, vertical = 8.dp),
    )

    // 4. Bottom controls: Virtual Joystick (left), Hotbar (center), Jump/Break/Place (right)
    BoxWithConstraints(
      modifier =
        Modifier.align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
      val compactWidth = maxWidth < 540.dp

      if (compactWidth) {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
          ) {
            VirtualJoystick(onMove = onJoystickMove)
            ActionButtonsCluster(
              canBreak = telemetry.canBreakTarget,
              hasTarget = telemetry.hasTarget,
              onJump = onJump,
              onBreakBlock = onBreakBlock,
              onPlaceBlock = onPlaceBlock,
            )
          }
          BlockHotbar(
            selectedBlockId = selectedBlockId,
            onSelectBlock = onSelectBlock,
            modifier = Modifier.align(Alignment.CenterHorizontally),
          )
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Bottom,
        ) {
          VirtualJoystick(onMove = onJoystickMove)
          BlockHotbar(
            selectedBlockId = selectedBlockId,
            onSelectBlock = onSelectBlock,
            modifier = Modifier.padding(horizontal = 12.dp),
          )
          ActionButtonsCluster(
            canBreak = telemetry.canBreakTarget,
            hasTarget = telemetry.hasTarget,
            onJump = onJump,
            onBreakBlock = onBreakBlock,
            onPlaceBlock = onPlaceBlock,
          )
        }
      }
    }
  }
}

@Composable
private fun CrosshairReticle(hasTarget: Boolean, modifier: Modifier = Modifier) {
  val reticleColor = if (hasTarget) Color.White else Color.White.copy(alpha = 0.72f)
  Canvas(modifier = modifier.size(20.dp).testTag("crosshair")) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val arm = if (hasTarget) 8.dp.toPx() else 6.dp.toPx()
    val stroke = 2.dp.toPx()
    drawLine(
      color = Color.Black.copy(alpha = 0.45f),
      start = Offset(cx - arm, cy),
      end = Offset(cx + arm, cy),
      strokeWidth = stroke + 1.5f,
    )
    drawLine(
      color = Color.Black.copy(alpha = 0.45f),
      start = Offset(cx, cy - arm),
      end = Offset(cx, cy + arm),
      strokeWidth = stroke + 1.5f,
    )
    drawLine(
      color = reticleColor,
      start = Offset(cx - arm, cy),
      end = Offset(cx + arm, cy),
      strokeWidth = stroke,
    )
    drawLine(
      color = reticleColor,
      start = Offset(cx, cy - arm),
      end = Offset(cx, cy + arm),
      strokeWidth = stroke,
    )
  }
}

@Composable
private fun TopHudBar(
  telemetry: HudTelemetry,
  showDebugInfo: Boolean,
  onToggleInfo: () -> Unit,
  onResetWorld: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Surface(
      color = VoxelHudSurface,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.border(1.dp, VoxelHudBorder, RoundedCornerShape(14.dp)),
    ) {
      Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.labelLarge,
            color = VoxelEmerald,
            fontWeight = FontWeight.Bold,
          )
          if (showDebugInfo) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "${telemetry.fps} FPS",
              style = MaterialTheme.typography.labelMedium,
              color = VoxelAmber,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
        if (showDebugInfo) {
          Text(
            text =
              "X:${telemetry.posX} Y:${telemetry.posY} Z:${telemetry.posZ} • ${telemetry.loadedChunks} Chunk",
            style = MaterialTheme.typography.labelSmall,
            color = VoxelTextSecondary,
          )
        } else {
          Text(
            text = stringResource(R.string.hud_controls_hint),
            style = MaterialTheme.typography.labelSmall,
            color = VoxelTextSecondary,
          )
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Surface(
        color = VoxelHudSurface,
        shape = CircleShape,
        modifier = Modifier.border(1.dp, VoxelHudBorder, CircleShape),
      ) {
        IconButton(
          onClick = onToggleInfo,
          modifier = Modifier.testTag("toggle_info_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = stringResource(R.string.cd_info_button),
            tint = if (showDebugInfo) VoxelEmerald else VoxelTextPrimary,
          )
        }
      }
      Surface(
        color = VoxelHudSurface,
        shape = CircleShape,
        modifier = Modifier.border(1.dp, VoxelHudBorder, CircleShape),
      ) {
        IconButton(
          onClick = onResetWorld,
          modifier = Modifier.testTag("reset_world_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = stringResource(R.string.cd_reset_button),
            tint = VoxelTextPrimary,
          )
        }
      }
    }
  }
}

@Composable
private fun VirtualJoystick(
  onMove: (forward: Float, right: Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val outerSize = 116.dp
  val knobSize = 48.dp
  val maxRadiusPx = with(LocalDensity.current) { ((outerSize - knobSize) * 0.5f).toPx() }
  val joystickDesc = stringResource(R.string.cd_joystick)

  var knobX by remember { mutableFloatStateOf(0f) }
  var knobY by remember { mutableFloatStateOf(0f) }

  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .size(outerSize)
        .clip(CircleShape)
        .background(VoxelHudSurface)
        .border(1.5.dp, VoxelHudBorder, CircleShape)
        .testTag("virtual_joystick")
        .semantics { contentDescription = joystickDesc }
        .pointerInput(Unit) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            knobX = 0f
            knobY = 0f

            fun updateStick(dx: Float, dy: Float) {
              val nextX = knobX + dx
              val nextY = knobY + dy
              val dist = sqrt(nextX * nextX + nextY * nextY)
              if (dist > maxRadiusPx && dist > 0f) {
                val scale = maxRadiusPx / dist
                knobX = nextX * scale
                knobY = nextY * scale
              } else {
                knobX = nextX
                knobY = nextY
              }
              val right = (knobX / maxRadiusPx).coerceIn(-1f, 1f)
              val forward = (-knobY / maxRadiusPx).coerceIn(-1f, 1f)
              onMove(forward, right)
            }

            try {
              drag(down.id) { change ->
                val delta = change.positionChange()
                change.consume()
                updateStick(delta.x, delta.y)
              }
            } finally {
              knobX = 0f
              knobY = 0f
              onMove(0f, 0f)
            }
          }
        },
  ) {
    // Inner directional crosshair hint
    Canvas(modifier = Modifier.fillMaxSize()) {
      val c = Offset(size.width * 0.5f, size.height * 0.5f)
      val r = size.minDimension * 0.3f
      drawCircle(color = Color.White.copy(alpha = 0.08f), radius = r, center = c)
    }

    // Draggable thumb knob
    Box(
      modifier =
        Modifier.offset { IntOffset(knobX.roundToInt(), knobY.roundToInt()) }
          .size(knobSize)
          .clip(CircleShape)
          .background(Color.White.copy(alpha = 0.28f))
          .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape)
    )
  }
}

@Composable
private fun ActionButtonsCluster(
  canBreak: Boolean,
  hasTarget: Boolean,
  onJump: () -> Unit,
  onBreakBlock: () -> Unit,
  onPlaceBlock: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.End,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Jump button above Break/Place
    ActionPadButton(
      label = stringResource(R.string.action_jump),
      icon = Icons.Rounded.ArrowUpward,
      contentDescription = stringResource(R.string.cd_jump_button),
      accentColor = VoxelAmber,
      active = true,
      testTag = "jump_button",
      onClick = onJump,
    )

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      ActionPadButton(
        label = stringResource(R.string.action_break),
        icon = Icons.Rounded.Hardware,
        contentDescription = stringResource(R.string.cd_break_button),
        accentColor = VoxelTerracotta,
        active = canBreak,
        testTag = "break_button",
        onClick = onBreakBlock,
      )
      ActionPadButton(
        label = stringResource(R.string.action_place),
        icon = Icons.Rounded.AddBox,
        contentDescription = stringResource(R.string.cd_place_button),
        accentColor = VoxelEmerald,
        active = hasTarget,
        testTag = "place_button",
        onClick = onPlaceBlock,
      )
    }
  }
}

@Composable
private fun ActionPadButton(
  label: String,
  icon: ImageVector,
  contentDescription: String,
  accentColor: Color,
  active: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val bg = if (active) accentColor.copy(alpha = 0.28f) else VoxelHudSurface
  val border = if (active) accentColor.copy(alpha = 0.85f) else VoxelHudBorder
  val tint = if (active) Color.White else VoxelTextSecondary

  Surface(
    color = bg,
    shape = RoundedCornerShape(16.dp),
    modifier =
      Modifier.size(width = 62.dp, height = 58.dp)
        .border(1.5.dp, border, RoundedCornerShape(16.dp))
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .testTag(testTag)
        .semantics { this.contentDescription = contentDescription },
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.fillMaxSize(),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp),
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = tint,
      )
    }
  }
}

@Composable
private fun BlockHotbar(
  selectedBlockId: Byte,
  onSelectBlock: (Byte) -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedBlock =
    remember(selectedBlockId) {
      BlockType.HOTBAR_BLOCKS.firstOrNull { it.id == selectedBlockId }
        ?: BlockType.HOTBAR_BLOCKS.first()
    }

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Surface(
      color = VoxelHudSurface,
      shape = RoundedCornerShape(10.dp),
    ) {
      Text(
        text = stringResource(selectedBlock.nameRes),
        style = MaterialTheme.typography.labelSmall,
        color = VoxelTextPrimary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
      )
    }

    Surface(
      color = VoxelHudSurface,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.border(1.dp, VoxelHudBorder, RoundedCornerShape(16.dp)),
    ) {
      LazyRow(
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(BlockType.HOTBAR_BLOCKS, key = { it.id }) { block ->
          val isSelected = block.id == selectedBlockId
          val blockName = stringResource(block.nameRes)
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier.size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                  if (isSelected) Color.White.copy(alpha = 0.22f) else Color.Transparent
                )
                .border(
                  width = if (isSelected) 2.dp else 1.dp,
                  color = if (isSelected) VoxelEmerald else Color.Transparent,
                  shape = RoundedCornerShape(10.dp),
                )
                .clickable { onSelectBlock(block.id) }
                .testTag("hotbar_block_${block.id}")
                .semantics { contentDescription = blockName },
          ) {
            // Mini two-tone voxel swatch icon
            Box(
              modifier =
                Modifier.size(28.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(Color(block.accentArgb))
                  .border(1.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(5.dp))
            ) {
              Box(
                modifier =
                  Modifier.fillMaxWidth()
                    .height(10.dp)
                    .background(Color(block.swatchArgb))
              )
            }
          }
        }
      }
    }
  }
}

private const val LOOK_SENSITIVITY = 0.24f
