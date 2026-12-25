package com.substop.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class Subscription(
    val id: Long,
    val name: String,
    val price: Double,
    val dueTimestamp: Long,
    val isTrial: Boolean
) {
    fun getDaysLeft(): Int {
        val diff = dueTimestamp - System.currentTimeMillis()
        val days = (diff / (1000L * 60 * 60 * 24)).toInt()
        return if (diff > 0 && days == 0) 1 else days.coerceAtLeast(0)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createNotificationChannel(this)
        scheduleDailyCheck(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF1E56A0),
                    secondary = Color(0xFF163172),
                    background = Color(0xFFF6F8FA)
                )
            ) {
                SubStopApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubStopApp() {
    val context = LocalContext.current
    var subscriptions by remember { mutableStateOf(loadSubscriptions(context)) }
    var showDialog by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val totalMonthly = subscriptions.sumOf { it.price }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SubStop — Анти-Подписка", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showInfo = true }) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = "О программе",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = "Добавить")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Расходы в месяц", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "${String.format("%.0f", totalMonthly)} ₽",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Активных подписок: ${subscriptions.size}",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (subscriptions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Пока нет активных подписок.\nНажмите «+», чтобы добавить сервис\nи не забыть вовремя его отключить",
                        color = Color.Gray,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(subscriptions.sortedBy { it.dueTimestamp }, key = { it.id }) { sub ->
                        SubscriptionCard(
                            sub = sub,
                            onDelete = {
                                subscriptions = subscriptions.filter { it.id != sub.id }
                                saveSubscriptions(context, subscriptions)
                            }
                        )
                    }
                }
            }
        }

        if (showDialog) {
            AddSubscriptionDialog(
                onDismiss = { showDialog = false },
                onAdd = { name, price, days, isTrial ->
                    val due = System.currentTimeMillis() + days * 24L * 60 * 60 * 1000
                    val newSub = Subscription(System.currentTimeMillis(), name, price, due, isTrial)
                    subscriptions = subscriptions + newSub
                    saveSubscriptions(context, subscriptions)
                    showDialog = false
                }
            )
        }

        if (showInfo) {
            AlertDialog(
                onDismissRequest = { showInfo = false },
                title = { Text("SubStop v1.0") },
                text = {
                    Text("Трекер подписок и пробных периодов.\n\nПриложение работает полностью локально на вашем устройстве, не запрашивает данные банковских карт и заранее предупреждает о предстоящих списаниях за 2 дня.")
                },
                confirmButton = {
                    TextButton(onClick = { showInfo = false }) { Text("Понятно") }
                }
            )
        }
    }
}
@Composable
fun SubscriptionCard(sub: Subscription, onDelete: () -> Unit) {
    val daysLeft = sub.getDaysLeft()
    val badgeColor = when {
        daysLeft <= 2 -> Color(0xFFD32F2F)
        daysLeft <= 5 -> Color(0xFFF57C00)
        else -> Color(0xFF388E3C)
    }
    val statusText = when (daysLeft) {
        0 -> "Списание СЕГОДНЯ!"
        1 -> "Списание ЗАВТРА!"
        else -> "Списание через: $daysLeft дн."
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(sub.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    if (sub.isTrial) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = Color(0xFFFFEBEE),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "ПРОБНЫЙ",
                                color = Color(0xFFD32F2F),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    statusText,
                    color = badgeColor,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${String.format("%.0f", sub.price)} ₽",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Color.Gray)
                }
            }
        }
    }
}

@Composable
fun AddSubscriptionDialog(onDismiss: () -> Unit, onAdd: (String, Double, Int, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("") }
    var isTrial by remember { mutableStateOf(true) }

    val presets = listOf(
        Triple("Яндекс Плюс", "399", "30"),
        Triple("Кинопоиск", "299", "30"),
        Triple("Ozon Premium", "199", "30"),
        Triple("Telegram Premium", "299", "30"),
        Triple("VK Музыка", "199", "30"),
        Triple("Связь / Интернет", "600", "30")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая подписка") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Быстрый выбор:", fontSize = 12.sp, color = Color.Gray)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        AssistChip(
                            onClick = {
                                name = preset.first
                                price = preset.second
                                days = preset.third
                            },
                            label = { Text(preset.first, fontSize = 12.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название сервиса") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text("Сумма списания (₽)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = days,
                    onValueChange = { days = it },
                    label = { Text("Через сколько дней списание?") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isTrial, onCheckedChange = { isTrial = it })
                    Text("Это пробный период")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = price.toDoubleOrNull() ?: 0.0
                    val d = days.toIntOrNull() ?: 1
                    if (name.isNotBlank()) {
                        onAdd(name.trim(), p, d, isTrial)
                    }
                }
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

class CheckSubscriptionsWorker(appContext: Context, workerParams: WorkerParameters) :
    Worker(appContext, workerParams) {
    override fun doWork(): Result {
        val list = loadSubscriptions(applicationContext)
        list.forEach { sub ->
            val left = sub.getDaysLeft()
            if (left <= 2) {
                val whenText = if (left == 0) "сегодня" else "через $left дн."
                sendNotification(
                    applicationContext,
                    "Скоро списание: ${sub.name}",
                    "Спишут ${String.format("%.0f", sub.price)} ₽ ($whenText). Успейте отменить!"
                )
            }
        }
        return Result.success()
    }
}

fun scheduleDailyCheck(context: Context) {
    val request = PeriodicWorkRequestBuilder<CheckSubscriptionsWorker>(12, TimeUnit.HOURS).build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        "substop_daily_check",
        ExistingPeriodicWorkPolicy.KEEP,
        request
    )
}

fun createNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            "substop_alerts",
            "Напоминания о подписках",
            NotificationManager.IMPORTANCE_HIGH
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }
}

fun sendNotification(context: Context, title: String, text: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        != PackageManager.PERMISSION_GRANTED
    ) return

    val notification = NotificationCompat.Builder(context, "substop_alerts")
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(text)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .build()

    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.notify(System.currentTimeMillis().toInt(), notification)
}

fun saveSubscriptions(context: Context, list: List<Subscription>) {
    val prefs = context.getSharedPreferences("substop_prefs", Context.MODE_PRIVATE)
    val array = JSONArray()
    list.forEach {
        val obj = JSONObject()
        obj.put("id", it.id)
        obj.put("name", it.name)
        obj.put("price", it.price)
        obj.put("dueTimestamp", it.dueTimestamp)
        obj.put("isTrial", it.isTrial)
        array.put(obj)
    }
    prefs.edit().putString("subs_json", array.toString()).apply()
}

fun loadSubscriptions(context: Context): List<Subscription> {
    val prefs = context.getSharedPreferences("substop_prefs", Context.MODE_PRIVATE)
    val jsonStr = prefs.getString("subs_json", null) ?: return emptyList()
    val array = JSONArray(jsonStr)
    val list = mutableListOf<Subscription>()
    for (i in 0 until array.length()) {
        val obj = array.getJSONObject(i)
        list.add(
            Subscription(
                id = obj.getLong("id"),
                name = obj.getString("name"),
                price = obj.getDouble("price"),
                dueTimestamp = obj.optLong("dueTimestamp", System.currentTimeMillis() + 86400000L),
                isTrial = obj.getBoolean("isTrial")
            )
        )
    }
    return list
}
