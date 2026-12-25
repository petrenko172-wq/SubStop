package com.substop.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

data class Subscription(
    val id: Long,
    val name: String,
    val price: Double,
    val daysLeft: Int,
    val isTrial: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    val totalMonthly = subscriptions.sumOf { it.price }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SubStop — Анти-Подписка", fontWeight = FontWeight.Bold) },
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
                        "Пока пусто.\nНажмите «+», чтобы добавить подписку",
                        color = Color.Gray,
                        fontSize = 16.sp
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(subscriptions.sortedBy { it.daysLeft }, key = { it.id }) { sub ->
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
                    val newSub = Subscription(System.currentTimeMillis(), name, price, days, isTrial)
                    subscriptions = subscriptions + newSub
                    saveSubscriptions(context, subscriptions)
                    showDialog = false
                }
            )
        }
    }
}

@Composable
fun SubscriptionCard(sub: Subscription, onDelete: () -> Unit) {
    val badgeColor = when {
        sub.daysLeft <= 2 -> Color(0xFFD32F2F)
        sub.daysLeft <= 5 -> Color(0xFFF57C00)
        else -> Color(0xFF388E3C)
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
                    "Списание через: ${sub.daysLeft} дн.",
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая подписка") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название (напр. Яндекс Плюс)") },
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
                    Text("Это бесплатный пробный период")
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

fun saveSubscriptions(context: Context, list: List<Subscription>) {
    val prefs = context.getSharedPreferences("substop_prefs", Context.MODE_PRIVATE)
    val array = JSONArray()
    list.forEach {
        val obj = JSONObject()
        obj.put("id", it.id)
        obj.put("name", it.name)
        obj.put("price", it.price)
        obj.put("daysLeft", it.daysLeft)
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
                daysLeft = obj.getInt("daysLeft"),
                isTrial = obj.getBoolean("isTrial")
            )
        )
    }
    return list
}
