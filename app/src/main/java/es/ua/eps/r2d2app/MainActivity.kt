package es.ua.eps.r2d2app

import android.opengl.GLSurfaceView
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import es.ua.eps.r2d2app.opengl.MyGLRenderer

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            R2D2AppContent()
        }
    }
}

@Composable
fun R2D2AppContent() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val renderer = remember { MyGLRenderer(context) }

    var rotationY by remember { mutableFloatStateOf(0f) }
    var headRotationY by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableFloatStateOf(1f) }

    // Sincronización inicial
    LaunchedEffect(Unit) {
        renderer.setZoom(zoom)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. VISTA OPENGL
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(2)
                    setRenderer(renderer)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoomAmount, _ ->
                        rotationY += pan.x * 0.5f
                        renderer.setRotation(rotationY)

                        zoom = (zoom * zoomAmount).coerceIn(0.5f, 3.0f)
                        renderer.setZoom(zoom)
                    }
                }
        )

        // 2. BOTONERA LATERAL (ZOOM Y RESET)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
                .background(Color.Black.copy(alpha = 0.3f), shape = CircleShape)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Botón Zoom In
            IconButton(onClick = {
                zoom = (zoom + 0.2f).coerceIn(0.5f, 3.0f)
                renderer.setZoom(zoom)
            }) {
                Icon(Icons.Default.Add, contentDescription = "Zoom +", tint = Color.White)
            }

            // Botón Zoom Out
            IconButton(onClick = {
                zoom = (zoom - 0.2f).coerceIn(0.5f, 3.0f)
                renderer.setZoom(zoom)
            }) {
                Icon(Icons.Default.Remove, contentDescription = "Zoom -", tint = Color.White)
            }

            Divider(color = Color.White.copy(alpha = 0.5f), modifier = Modifier.width(20.dp))

            // Botón Reset (Cámara y Robot)
            IconButton(onClick = {
                zoom = 1f
                rotationY = 0f
                headRotationY = 0f
                renderer.setZoom(zoom)
                renderer.setRotation(rotationY)
                renderer.setHeadRotation(headRotationY)
            }) {
                Icon(Icons.Default.Refresh, contentDescription = "Reset", tint = Color.Blue)
            }
        }

        // 3. PANEL INFERIOR (CABEZA)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(32.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.5f),
                shape = CircleShape,
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Text(
                    text = " Cabeza: ${headRotationY.toInt()}° ",
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            Slider(
                value = headRotationY,
                onValueChange = {
                    headRotationY = it
                    renderer.setHeadRotation(it)
                },
                valueRange = -180f..180f,
                modifier = Modifier.fillMaxWidth(0.8f),
                colors = SliderDefaults.colors(
                    thumbColor = Color.Blue,
                    activeTrackColor = Color.Blue
                )
            )
        }
    }
}