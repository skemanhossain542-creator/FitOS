package com.fitos.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitos.app.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private val Ink = Color(0xFF17211D)
private val Green = Color(0xFF197A55)
private val Canvas = Color(0xFFF5F7F4)
private val Muted = Color(0xFF66736B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = FitDatabase.get(this)
        setContent { FitOSApp(db) }
    }
}

private data class Exercise(val name: String, val target: String, val tip: String, val rest: Int = 45)
private val routine = listOf(
    Exercise("Bodyweight squat", "3 sets · 10 reps", "Keep your whole foot grounded. Sit back comfortably; stop if pain increases."),
    Exercise("Incline push-up", "3 sets · 8 reps", "Use a stable counter or wall. Keep your body in one straight line."),
    Exercise("Backpack row", "3 sets · 10 reps", "Use a securely loaded backpack. Hinge gently and pull toward your ribs."),
    Exercise("Glute bridge", "3 sets · 12 reps", "Squeeze glutes without arching your lower back."),
    Exercise("Dead bug", "2 sets · 8 each side", "Move slowly; keep your trunk controlled and breathe."),
    Exercise("Bird dog", "2 sets · 8 each side", "Reach long without twisting or sagging your back.")
)

@Composable
private fun FitOSApp(db: FitDatabase) {
    val dao = db.dao()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var stepPermission by remember { mutableStateOf(Build.VERSION.SDK_INT < 29 || context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { stepPermission = it }
    val logs by dao.workouts().collectAsStateWithLifecycle(initialValue = emptyList())
    val bodyLogs by dao.bodyLogs().collectAsStateWithLifecycle(initialValue = emptyList())
    val stepLogs by dao.recentSteps().collectAsStateWithLifecycle(initialValue = emptyList())
    val today = LocalDate.now().toString()

    DisposableEffect(stepPermission, today) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        // Aggregate sensor events in memory and persist batches instead of writing per step.
        var pendingSteps = 0
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                pendingSteps += event.values.firstOrNull()?.toInt()?.coerceAtLeast(1) ?: 1
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val registered = stepPermission && sensor != null &&
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        val flushJob = if (registered) scope.launch {
            while (true) {
                delay(15_000)
                val batch = pendingSteps
                if (batch > 0) {
                    pendingSteps = 0
                    dao.addSteps(today, batch)
                }
            }
        } else null
        onDispose {
            manager.unregisterListener(listener)
            flushJob?.cancel()
            val finalBatch = pendingSteps
            if (registered && finalBatch > 0) scope.launch { dao.addSteps(today, finalBatch) }
        }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Green, background = Canvas, surface = Color.White, onBackground = Ink, onSurface = Ink)) {
        Scaffold(containerColor = Canvas, bottomBar = {
            NavigationBar(containerColor = Color.White) {
                listOf("Today", "Workout", "Steps", "Progress").forEachIndexed { index, label ->
                    NavigationBarItem(selected = tab == index, onClick = { tab = index }, icon = { Text(listOf("⌂", "◉", "↗", "▥")[index]) }, label = { Text(label) })
                }
            }
        }) { padding ->
            when (tab) {
                0 -> HomeScreen(Modifier.padding(padding), stepLogs.firstOrNull { it.date == today }?.steps ?: 0, logs.size, bodyLogs.firstOrNull()?.weightKg, onStart = { tab = 1 })
                1 -> WorkoutScreen(Modifier.padding(padding), dao, scope, context)
                2 -> StepsScreen(Modifier.padding(padding), stepLogs.firstOrNull { it.date == today }?.steps ?: 0, stepPermission,
                    onPermission = { if (Build.VERSION.SDK_INT >= 29) permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) else stepPermission = true })
                else -> ProgressScreen(Modifier.padding(padding), bodyLogs, logs, dao, scope)
            }
        }
    }
}

@Composable
private fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().background(Canvas).padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

@Composable
private fun Heading(kicker: String, title: String, subtitle: String) {
    Text(kicker.uppercase(), color = Green, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Ink)
    Text(subtitle, color = Muted, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun HomeScreen(modifier: Modifier, steps: Int, workouts: Int, weight: Double?, onStart: () -> Unit) {
    Page(modifier) {
        Heading("Your offline fitness companion", "Good day.", "Small, consistent sessions build a stronger body.")
        Panel {
            Text("TODAY'S MOVEMENT", color = Muted, style = MaterialTheme.typography.labelMedium)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$steps", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                Text(" steps", color = Muted, modifier = Modifier.padding(bottom = 8.dp))
            }
            LinearProgressIndicator(progress = { (steps / 6000f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Green)
            Text("Daily starter goal: 6,000 steps", color = Muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard("Sessions", workouts.toString(), Modifier.weight(1f))
            MetricCard("Latest weight", weight?.let { "%.1f kg".format(it) } ?: "Not set", Modifier.weight(1f))
        }
        Panel {
            Text("Today's focus", fontWeight = FontWeight.Bold)
            Text("Full body + core control", color = Muted)
            Text("Squat · incline push-up · row · glute bridge · dead bug", color = Muted)
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("Start guided workout") }
        }
        Text("Your logs stay on this device. Step tracking runs while FitOS is open.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) { Text(label, color = Muted); Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge) }
    }
}

@Composable
private fun WorkoutScreen(modifier: Modifier, dao: FitDao, scope: kotlinx.coroutines.CoroutineScope, context: Context) {
    var index by remember { mutableIntStateOf(0) }
    var set by remember { mutableIntStateOf(1) }
    var reps by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var rest by remember { mutableIntStateOf(0) }
    var deadlineElapsedMs by remember { mutableLongStateOf(0L) }
    var completed by remember { mutableIntStateOf(0) }
    val exercise = routine[index.coerceIn(routine.indices)]
    LaunchedEffect(running, deadlineElapsedMs) {
        if (running) {
            while (running) {
                val remainingMs = (deadlineElapsedMs - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                rest = ((remainingMs + 999L) / 1000L).toInt()
                if (remainingMs <= 0L) break
                delay(minOf(250L, remainingMs))
            }
            if (running) {
                rest = 0
                running = false
                vibrate(context)
            }
        }
    }
    Page(modifier) {
        Heading("Guided session", "Full-body A", "Follow the movement cues. Count reps manually; FitOS records your sets.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(routine.size) { i -> Box(Modifier.weight(1f).height(5.dp).background(if (i <= index) Green else Color(0xFFE1E8E2), RoundedCornerShape(8.dp))) }
        }
        Panel {
            Text("EXERCISE ${index + 1} OF ${routine.size}", color = Green, fontWeight = FontWeight.Bold)
            Text(exercise.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(exercise.target, color = Muted)
            Text(exercise.tip)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { reps = (reps - 1).coerceAtLeast(0) }) { Text("−") }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text("REPS", color = Muted); Text("$reps", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold) }
                Button(onClick = { reps++ }) { Text("+ Rep") }
            }
            Text("Set $set of 3 (adjust to your prescribed target)", color = Muted)
            Button(onClick = {
                scope.launch { dao.addWorkout(WorkoutLog(date = LocalDate.now().toString(), workout = "Full-body A", exercise = exercise.name, setsCompleted = 1, repsPerSet = reps, durationSeconds = 0)) }
                completed++
                reps = 0
                if (set < 3) { set++; rest = exercise.rest; running = true }
                else if (index < routine.lastIndex) { index++; set = 1 }
                else { index = 0; set = 1 }
            }, modifier = Modifier.fillMaxWidth()) { Text("Save set & continue") }
        }
        Panel {
            Text("REST TIMER", fontWeight = FontWeight.Bold)
            Text(if (rest > 0) "${rest / 60}:${(rest % 60).toString().padStart(2, '0')}" else "Ready", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { running = false; rest = 30; deadlineElapsedMs = 0L }) { Text("30 sec") }
                OutlinedButton(onClick = { running = false; rest = 60; deadlineElapsedMs = 0L }) { Text("60 sec") }
                Button(onClick = {
                    if (!running && rest > 0) {
                        deadlineElapsedMs = android.os.SystemClock.elapsedRealtime() + rest * 1000L
                        running = true
                    }
                }) { Text(if (running) "Running" else "Start") }
                TextButton(onClick = { running = false; rest = 0; deadlineElapsedMs = 0L }) { Text("Skip") }
            }
        }
        Text("Sets saved: $completed · You can stop or rest whenever needed.", color = Muted)
    }
}

@Composable
private fun StepsScreen(modifier: Modifier, savedSteps: Int, permission: Boolean, onPermission: () -> Unit) {
    Page(modifier) {
        Heading("Daily activity", "Every step counts.", "Automatic step detection uses your phone's step sensor when available.")
        Panel {
            Text("TODAY", color = Muted)
            Text("$savedSteps", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
            Text("steps saved today", color = Muted)
            LinearProgressIndicator(progress = { (savedSteps / 6000f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            Text("${(savedSteps / 6000f * 100).toInt().coerceAtMost(100)}% of 6,000-step starter goal")
        }
        Panel {
            Text("Step tracking", fontWeight = FontWeight.Bold)
            Text(if (permission) "Activity recognition permission granted. Sensor availability depends on your phone." else "Allow physical activity access to count steps automatically.", color = Muted)
            if (!permission) Button(onClick = onPermission) { Text("Enable step counting") }
            Text("FitOS currently records steps while the app is open. Background tracking is not enabled in this starter build.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ProgressScreen(modifier: Modifier, bodyLogs: List<BodyLog>, workouts: List<WorkoutLog>, dao: FitDao, scope: kotlinx.coroutines.CoroutineScope) {
    var weight by remember { mutableStateOf("") }
    var waist by remember { mutableStateOf("") }
    Page(modifier) {
        Heading("Your history", "Progress, not perfection.", "Track trends over weeks, not day-to-day fluctuations.")
        Panel {
            Text("Log body measurements", fontWeight = FontWeight.Bold)
            OutlinedTextField(value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' }.take(6) }, label = { Text("Weight (kg) — required") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = waist, onValueChange = { waist = it.filter { c -> c.isDigit() || c == '.' }.take(6) }, label = { Text("Waist (cm) — optional") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                val w = weight.toDoubleOrNull(); val wa = waist.toDoubleOrNull()
                if (w != null && w in 30.0..300.0 && (wa == null || wa in 30.0..250.0)) {
                    scope.launch { dao.addBodyLog(BodyLog(date = LocalDate.now().toString(), weightKg = w, waistCm = wa)) }
                    weight = ""; waist = ""
                }
            }, enabled = weight.toDoubleOrNull() != null, modifier = Modifier.fillMaxWidth()) { Text("Save measurement") }
        }
        Panel {
            Text("Recent body logs", fontWeight = FontWeight.Bold)
            if (bodyLogs.isEmpty()) Text("No measurements yet.", color = Muted)
            bodyLogs.take(8).forEach { Text("${it.date}  ·  ${"%.1f".format(it.weightKg)} kg${it.waistCm?.let { w -> " · ${"%.1f".format(w)} cm waist" } ?: ""}") }
        }
        Panel {
            Text("Recent workout sets", fontWeight = FontWeight.Bold)
            if (workouts.isEmpty()) Text("Complete a set to start your history.", color = Muted)
            workouts.take(10).forEach { Text("${it.date} · ${it.exercise} · ${it.repsPerSet} reps") }
        }
    }
}

@Suppress("DEPRECATION")
private fun vibrate(context: Context) {
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
        if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
        else vibrator.vibrate(350)
    } catch (_: Exception) { }
}
