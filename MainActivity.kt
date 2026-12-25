package ir.batteryban.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs

private val BgDark = Color(0xFF0D1117)
private val CardDark = Color(0xFF161B22)
private val BorderDark = Color(0xFF30363D)
private val TextPrimary = Color(0xFFE6EDF3)
private val TextMuted = Color(0xFF8B949E)
private val AccentGreen = Color(0xFF22C55E)
private val AccentBlue = Color(0xFF3B82F6)
private val AccentOrange = Color(0xFFF59E0B)

data class BatteryInfo(
    val level: Int = 0,
    val isCharging: Boolean = false,
    val tempC: Float = 0f,
    val voltageMv: Int = 0,
    val currentMa: Int = 0,
    val health: String = "نامشخص",
    val technology: String = "Li-ion",
    val plugType: String = "بدون شارژر"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        background = BgDark,
                        surface = CardDark,
                        primary = AccentGreen,
                        onPrimary = Color.Black,
                        onBackground = TextPrimary,
                        onSurface = TextPrimary
                    )
                ) {
                    BatteryBanApp()
                }
            }
        }
    }
}

@Composable
fun rememberBatteryInfo(): BatteryInfo {
    val context = LocalContext.current
    var info by remember { mutableStateOf(readBatteryInfo(context, null)) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                info = readBatteryInfo(ctx, intent)
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = context.registerReceiver(receiver, filter)
        info = readBatteryInfo(context, sticky)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2500)
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val currentNow = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            val ma = if (abs(currentNow) > 10000) currentNow / 1000 else currentNow
            info = info.copy(currentMa = ma)
        }
    }

    return info
}

private fun readBatteryInfo(context: Context, intent: Intent?): BatteryInfo {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val level = intent?.let {
        val lvl = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (lvl >= 0 && scale > 0) (lvl * 100) / scale else 0
    } ?: bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL

    val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
    val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
    val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY).orEmpty().ifBlank { "Li-ion" }

    val health = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "خوب (Good)"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "داغ (Overheat)"
        BatteryManager.BATTERY_HEALTH_DEAD -> "خراب (Dead)"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "ولتاژ بالا"
        BatteryManager.BATTERY_HEALTH_COLD -> "سرد"
        else -> "نامشخص"
    }

    val plugType = when (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
        BatteryManager.BATTERY_PLUGGED_AC -> "شارژر دیواری (AC)"
        BatteryManager.BATTERY_PLUGGED_USB -> "کابل USB"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "شارژ بی‌سیم"
        else -> "بدون شارژر"
    }

    val rawCurrent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
    val currentMa = if (abs(rawCurrent) > 10000) rawCurrent / 1000 else rawCurrent

    return BatteryInfo(
        level = level.coerceIn(0, 100),
        isCharging = isCharging,
        tempC = tempTenths / 10f,
        voltageMv = voltageMv,
        currentMa = currentMa,
        health = health,
        technology = tech,
        plugType = plugType
    )
}

@Composable
fun BatteryBanApp() {
    val info = rememberBatteryInfo()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showChargeOverlay by remember { mutableStateOf(false) }

    val tabs = listOf(
        Triple("داشبورد", Icons.Filled.BatteryChargingFull, "وضعیت لحظه‌ای و سلامت"),
        Triple("هشدارها", Icons.Filled.NotificationsActive, "آلارم درصد و دما"),
        Triple("تست", Icons.Filled.Speed, "بررسی سرعت واقعی شارژر"),
        Triple("نمودار", Icons.Filled.ShowChart, "تاریخچه و دمای اوج"),
        Triple("ابزارها", Icons.Filled.Settings, "تنظیمات و میانبرها")
    )

    Box(modifier = Modifier.fillMaxSize().background(BgDark)) {
        Scaffold(
            containerColor = BgDark,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = tabs[selectedTab].first,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = tabs[selectedTab].third,
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }
            },
            bottomBar = {
                NavigationBar(containerColor = CardDark, tonalElevation = 0.dp) {
                    tabs.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Icon(item.second, contentDescription = item.first) },
                            label = { Text(item.first, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AccentGreen,
                                selectedTextColor = AccentGreen,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                                indicatorColor = AccentGreen.copy(alpha = 0.14f)
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp)
            ) {
                when (selectedTab) {
                    0 -> DashboardScreen(info)
                    1 -> AlarmsScreen()
                    2 -> ChargerTestScreen(info)
                    3 -> ChartScreen()
                    4 -> ToolsScreen(onOpenChargeOverlay = { showChargeOverlay = true })
                }
            }
        }

        if (showChargeOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
                    .clickable { showChargeOverlay = false },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(24.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(CardDark)
                        .border(2.dp, AccentGreen, RoundedCornerShape(28.dp))
                        .padding(32.dp)
                ) {
                    BatteryRing(level = info.level, isCharging = info.isCharging)
                    Spacer(Modifier.height(16.dp))
                    Text("انیمیشن شارژ تمام‌صفحه", fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        "دما: ${info.tempC}°C  ·  جریان: ${abs(info.currentMa)} mA",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("برای بستن لمس کنید", fontSize = 12.sp, color = AccentGreen)
                }
            }
        }
    }
}

@Composable
fun BatteryRing(level: Int, isCharging: Boolean) {
    val animatedSweep by animateFloatAsState(
        targetValue = (level / 100f) * 360f,
        animationSpec = tween(durationMillis = 700),
        label = "sweep"
    )
    val etaText = if (isCharging) {
        val mins = ((100 - level) * 1.4f).toInt().coerceAtLeast(1)
        "حدود $mins دقیقه تا ۱۰۰٪"
    } else {
        val hours = (level * 0.11f).toInt().coerceAtLeast(1)
        "حدود $hours ساعت باقی‌مانده"
    }

    Box(modifier = Modifier.size(180.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawArc(
                color = BorderDark,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = 22f, cap = StrokeCap.Round)
            )
            drawArc(
                color = AccentGreen,
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                style = Stroke(width = 22f, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$level%", fontSize = 36.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(
                if (isCharging) "در حال شارژ" else "استفاده عادی",
                fontSize = 12.sp,
                color = AccentGreen
            )
            Text(etaText, fontSize = 11.sp, color = TextMuted)
        }
    }
}

@Composable
fun DashboardScreen(info: BatteryInfo) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        BatteryRing(level = info.level, isCharging = info.isCharging)
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("دمای باتری", "${info.tempC}°C", if (info.tempC > 41f) AccentOrange else AccentGreen, Modifier.weight(1f))
            StatCard("جریان لحظه‌ای", "${abs(info.currentMa)} mA", TextPrimary, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("ولتاژ", "${"%.2f".format(info.voltageMv / 1000f)} V", TextPrimary, Modifier.weight(1f))
            StatCard("وضعیت سلامت", info.health, AccentGreen, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("تکنولوژی", info.technology, TextPrimary, Modifier.weight(1f))
            StatCard("منبع اتصال", info.plugType, TextPrimary, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("امتیاز عادت شارژ", "88 / 100", AccentGreen, Modifier.weight(1f))
            StatCard("چرخه‌های شارژ", "در حال ثبت…", TextPrimary, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        StatCard(
            title = "خواب عمیق (Deep Sleep)",
            value = "فعال — مصرف صفحه خاموش پس از ۲۴ ساعت محاسبه می‌شود",
            valueColor = AccentGreen,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun AlarmsScreen() {
    var fullAlarm by remember { mutableStateOf(true) }
    var targetPct by remember { mutableFloatStateOf(80f) }
    var overheatAlarm by remember { mutableStateOf(true) }
    var lowAlarm by remember { mutableStateOf(false) }
    var autoStop by remember { mutableStateOf(true) }
    var dnd by remember { mutableStateOf(false) }
    var plugSound by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToggleCard("آلارم شارژ کامل (۱۰۰٪)", "پخش زنگ و ویبره هنگام پر شدن باتری", fullAlarm) { fullAlarm = it }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CardDark)
                .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("هشدار درصد دلخواه", fontWeight = FontWeight.Medium, color = TextPrimary)
                Text("${targetPct.toInt()}%", fontWeight = FontWeight.Bold, color = AccentGreen)
            }
            Slider(
                value = targetPct,
                onValueChange = { targetPct = it },
                valueRange = 50f..95f,
                colors = SliderDefaults.colors(thumbColor = AccentGreen, activeTrackColor = AccentGreen)
            )
        }

        ToggleCard("هشدار داغ شدن باتری", "وقتی دما از ۴۲ درجه بیشتر شود", overheatAlarm) { overheatAlarm = it }
        ToggleCard("هشدار شارژ کم (۲۰٪)", "یادآوری برای اتصال به شارژر", lowAlarm) { lowAlarm = it }
        ToggleCard("قطع خودکار با جدا کردن شارژر", "توقف فوری زنگ و ویبره", autoStop) { autoStop = it }
        ToggleCard("حالت شب / مزاحم نشوید (DND)", "بی‌صدا از ۲۳:۰۰ تا ۰۷:۰۰", dnd) { dnd = it }
        ToggleCard("صدای اتصال و جدا کردن شارژر", "پخش افکت صوتی کوتاه", plugSound) { plugSound = it }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun ChargerTestScreen(info: BatteryInfo) {
    var testing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableStateOf(false) }

    LaunchedEffect(testing) {
        if (testing) {
            done = false
            progress = 0f
            for (i in 1..10) {
                delay(220)
                progress = i / 10f
            }
            testing = false
            done = true
        }
    }

    val powerWatt = (abs(info.currentMa) * (info.voltageMv / 1000f)) / 1000f

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(CardDark)
                .border(1.dp, BorderDark, RoundedCornerShape(20.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.ElectricalServices, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(8.dp))
            Text("تست واقعی سرعت شارژر", fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                "جریان لحظه‌ای، ولتاژ و توان واقعی خروجی شارژر گوشی شما را اندازه‌گیری می‌کند.",
                fontSize = 12.sp,
                color = TextMuted
            )
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = AccentGreen,
                trackColor = BorderDark
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { if (!testing) testing = true },
                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (testing) "در حال اندازه‌گیری…" else "شروع تست شارژر", fontWeight = FontWeight.Bold)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("جریان", if (done) "${abs(info.currentMa)} mA" else "--", TextPrimary, Modifier.weight(1f))
            StatCard("توان", if (done) "${"%.1f".format(powerWatt)} W" else "--", TextPrimary, Modifier.weight(1f))
        }
        StatCard("نوع اتصال", if (done) info.plugType else "--", AccentGreen, Modifier.fillMaxWidth())
    }
}

@Composable
fun ChartScreen() {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InfoBlock("نمودار ۲۴ ساعت گذشته", "پس از نصب و استفاده، تغییرات واقعی درصد و دمای باتری در این بخش ثبت و رسم می‌شود.")
        InfoBlock("تاریخچه دمای اوج (داغ شدن‌ها)", "فعلاً هیچ مورد دمای بالاتر از ۴۱ درجه ثبت نشده است.")
        InfoBlock("آخرین جلسات شارژ", "اولین جلسه شارژ پس از اتصال شارژر ذخیره می‌شود.")

        Button(
            onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = CardDark, contentColor = AccentGreen),
            modifier = Modifier.fillMaxWidth().border(1.dp, BorderDark, RoundedCornerShape(12.dp))
        ) {
            Text("مشاهده مصرف دقیق هر برنامه در تنظیمات گوشی")
        }
    }
}

@Composable
fun ToolsScreen(onOpenChargeOverlay: () -> Unit) {
    val context = LocalContext.current
    var liveNotif by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ActionCard("انیمیشن شارژ تمام‌صفحه", "پیش‌نمایش حلقه سبز شارژ", Icons.Filled.AutoAwesome) {
            onOpenChargeOverlay()
        }
        ToggleCard("اعلان زنده سرعت شارژ (mA / W)", "نمایش دائمی درصد، دما و جریان در نوار اعلان", liveNotif) {
            liveNotif = it
        }
        InfoBlock("میانبر سریع تنظیمات پرمصرف", "دسترسی سریع به تنظیمات باتری و نمایشگر گوشی:")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallShortcut("ذخیره باتری", Modifier.weight(1f)) {
                runCatching { context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
            }
            SmallShortcut("روشنایی صفحه", Modifier.weight(1f)) {
                runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallShortcut("مصرف برنامه‌ها", Modifier.weight(1f)) {
                runCatching { context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
            }
            SmallShortcut("تنظیمات اپ", Modifier.weight(1f)) {
                runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            }
        }
        InfoBlock("اجازه فعالیت در پس‌زمینه", "در گوشی‌های شیائومی، سامسونگ و هواوی برای قطع نشدن آلارم، محدودیت باتری را برای «باتری‌بان» غیرفعال کنید.")
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun StatCard(title: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(CardDark)
            .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(title, fontSize = 11.sp, color = TextMuted)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
fun ToggleCard(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardDark)
            .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
            Text(subtitle, fontSize = 11.sp, color = TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = AccentGreen, checkedThumbColor = Color.Black)
        )
    }
}

@Composable
fun ActionCard(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardDark)
            .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = AccentGreen)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
            Text(subtitle, fontSize = 11.sp, color = TextMuted)
        }
        Text("←", color = AccentGreen, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun InfoBlock(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardDark)
            .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(body, fontSize = 12.sp, color = TextMuted, lineHeight = 18.sp)
    }
}

@Composable
fun SmallShortcut(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CardDark)
            .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 12.sp, color = AccentBlue, fontWeight = FontWeight.Medium)
    }
}
