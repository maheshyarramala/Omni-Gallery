package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.data.prefs.LockMethod
import com.example.security.AppLockManager

@Composable
fun LockScreen(
    title: String,
    subtitle: String,
    method: LockMethod,
    expectedHash: String,
    salt: String,
    biometricEnabled: Boolean,
    isSetupMode: Boolean = false,
    onUnlockSuccess: (String) -> Unit,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var errorText by remember { mutableStateOf<String?>(null) }
    var pinBuffer by remember { mutableStateOf("") }
    var firstSetupSecret by remember { mutableStateOf<String?>(null) }
    val patternNodes = remember { mutableStateListOf<Int>() }

    LaunchedEffect(Unit) {
        if (!isSetupMode && biometricEnabled && activity != null && AppLockManager.isBiometricAvailable(context)) {
            AppLockManager.showBiometricPrompt(
                activity = activity,
                title = title,
                subtitle = subtitle,
                onSuccess = { onUnlockSuccess("") },
                onError = { errorText = it }
            )
        }
    }

    fun submitSecret(secret: String) {
        if (isSetupMode) {
            if (secret.length < 4) {
                errorText = if (method == LockMethod.PATTERN) "Connect at least 4 dots" else "Enter at least 4 digits"
                return
            }
            if (firstSetupSecret == null) {
                firstSetupSecret = secret
                pinBuffer = ""
                patternNodes.clear()
                errorText = null
            } else if (firstSetupSecret == secret) {
                onUnlockSuccess(secret)
            } else {
                errorText = "Does not match. Try again."
                firstSetupSecret = null
                pinBuffer = ""
                patternNodes.clear()
            }
        } else {
            if (AppLockManager.verifySecret(secret, expectedHash, salt)) {
                onUnlockSuccess(secret)
            } else {
                errorText = "Incorrect. Please try again."
                pinBuffer = ""
                patternNodes.clear()
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Locked",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }

            Text(
                text = if (isSetupMode && firstSetupSecret != null) "Confirm ${method.name.lowercase().replaceFirstChar { it.uppercase() }}" else title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (isSetupMode && firstSetupSecret != null) "Re-enter to confirm your lock secret" else subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (method == LockMethod.PATTERN) {
                PatternLockGrid(
                    selectedNodes = patternNodes,
                    onPatternChanged = { errorText = null },
                    onPatternCompleted = { nodes ->
                        submitSecret(AppLockManager.patternToSecret(nodes))
                    }
                )
            } else {
                // PIN dots indicator (fixed 6 slots so typing digits 5–6 doesn't shift the layout)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    repeat(6) { index ->
                        val filled = index < pinBuffer.length
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }

                // Numeric keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("BIO", "0", "DEL")
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            row.forEach { key ->
                                when (key) {
                                    "BIO" -> {
                                        if (!isSetupMode && biometricEnabled && activity != null) {
                                            IconButton(
                                                onClick = {
                                                    AppLockManager.showBiometricPrompt(
                                                        activity = activity,
                                                        title = title,
                                                        subtitle = subtitle,
                                                        onSuccess = { onUnlockSuccess("") },
                                                        onError = { errorText = it }
                                                    )
                                                },
                                                modifier = Modifier.size(68.dp)
                                            ) {
                                                Icon(Icons.Filled.Fingerprint, contentDescription = "Biometric unlock", modifier = Modifier.size(30.dp))
                                            }
                                        } else {
                                            Spacer(Modifier.size(68.dp))
                                        }
                                    }
                                    "DEL" -> {
                                        IconButton(
                                            onClick = {
                                                if (pinBuffer.isNotEmpty()) pinBuffer = pinBuffer.dropLast(1)
                                            },
                                            modifier = Modifier.size(68.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace")
                                        }
                                    }
                                    else -> {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .size(68.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    if (pinBuffer.length < 6) {
                                                        pinBuffer += key
                                                        errorText = null
                                                        if (!isSetupMode && pinBuffer.length >= 4 &&
                                                            AppLockManager.verifySecret(pinBuffer, expectedHash, salt)
                                                        ) {
                                                            onUnlockSuccess(pinBuffer)
                                                        }
                                                    }
                                                }
                                                .testTag("pin_key_$key")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = key,
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { submitSecret(pinBuffer) },
                    enabled = pinBuffer.length >= 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pin_submit_button")
                ) {
                    Text(if (isSetupMode && firstSetupSecret == null) "Next" else if (isSetupMode) "Confirm PIN" else "Unlock")
                }
            }

            if (onCancel != null) {
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
            } else if (!isSetupMode && biometricEnabled && activity != null && method == LockMethod.PATTERN) {
                OutlinedButton(
                    onClick = {
                        AppLockManager.showBiometricPrompt(
                            activity = activity,
                            title = title,
                            subtitle = subtitle,
                            onSuccess = { onUnlockSuccess("") },
                            onError = { errorText = it }
                        )
                    }
                ) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Use Biometrics")
                }
            }
        }
    }
}

@Composable
private fun PatternLockGrid(
    selectedNodes: MutableList<Int>,
    onPatternChanged: () -> Unit,
    onPatternCompleted: (List<Int>) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.outlineVariant
    var currentFinger by remember { mutableStateOf<Offset?>(null) }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .padding(16.dp)
            .pointerInput(Unit) {
                fun nodeCenter(index: Int): Offset {
                    val col = index % 3
                    val row = index / 3
                    val cellW = size.width / 3f
                    val cellH = size.height / 3f
                    return Offset(cellW * col + cellW / 2f, cellH * row + cellH / 2f)
                }

                fun hitNode(pos: Offset): Int? {
                    val radius = minOf(size.width, size.height) / 9f
                    for (i in 0 until 9) {
                        if ((pos - nodeCenter(i)).getDistance() <= radius * 1.45f) return i
                    }
                    return null
                }

                detectDragGestures(
                    onDragStart = { start ->
                        selectedNodes.clear()
                        currentFinger = start
                        hitNode(start)?.let {
                            selectedNodes.add(it)
                            onPatternChanged()
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        currentFinger = change.position
                        hitNode(change.position)?.let { node ->
                            if (node !in selectedNodes) {
                                selectedNodes.add(node)
                                onPatternChanged()
                            }
                        }
                    },
                    onDragEnd = {
                        currentFinger = null
                        if (selectedNodes.isNotEmpty()) {
                            onPatternCompleted(selectedNodes.toList())
                        }
                    },
                    onDragCancel = {
                        currentFinger = null
                        selectedNodes.clear()
                    }
                )
            }
            .testTag("pattern_lock_grid")
    ) {
        fun centerOf(index: Int): Offset {
            val col = index % 3
            val row = index / 3
            val cw = size.width / 3f
            val ch = size.height / 3f
            return Offset(cw * col + cw / 2f, ch * row + ch / 2f)
        }

        // Draw connecting lines (dp-scaled for consistent size across screen densities)
        val lineStroke = 4.dp.toPx()
        val activeLineStroke = 3.2.dp.toPx()
        val haloRadius = 18.dp.toPx()
        val activeDotRadius = 7.dp.toPx()
        val inactiveDotRadius = 5.5.dp.toPx()

        for (i in 0 until selectedNodes.size - 1) {
            drawLine(
                color = primary,
                start = centerOf(selectedNodes[i]),
                end = centerOf(selectedNodes[i + 1]),
                strokeWidth = lineStroke,
                cap = StrokeCap.Round
            )
        }
        val finger = currentFinger
        if (finger != null && selectedNodes.isNotEmpty()) {
            drawLine(
                color = primary.copy(alpha = 0.5f),
                start = centerOf(selectedNodes.last()),
                end = finger,
                strokeWidth = activeLineStroke,
                cap = StrokeCap.Round
            )
        }

        // Draw 3x3 dots
        for (i in 0 until 9) {
            val c = centerOf(i)
            val active = i in selectedNodes
            if (active) {
                drawCircle(color = primary.copy(alpha = 0.22f), radius = haloRadius, center = c)
            }
            drawCircle(
                color = if (active) primary else inactive,
                radius = if (active) activeDotRadius else inactiveDotRadius,
                center = c
            )
        }
    }
}
