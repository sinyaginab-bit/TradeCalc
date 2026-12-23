package com.tradecalc.app

import android.os.Bundle
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.DecimalFormat
import kotlin.math.abs
import kotlin.math.floor

private val Bg = Color(0xFF0B1018)
private val Panel = Color(0xFF151E2A)
private val Panel2 = Color(0xFF1B2735)
private val Muted = Color(0xFF91A0B3)
private val Green = Color(0xFF32D296)
private val Red = Color(0xFFFF667A)
private val Blue = Color(0xFF62A8FF)
private val fmt = DecimalFormat("#,##0.##")

data class Instrument(val name:String, val step:Double, val stepValue:Double, val commissionOpen:Double, val commissionClose:Double)
data class Trade(
    val symbol:String, val side:String, val entry:Double, val stop:Double, val take:Double,
    val qty:Int, val pnl:Double,
    val exit:Double? = null, val actualPnl:Double? = null,
    val openedAt:Long = System.currentTimeMillis(),
    val step:Double = 1.0, val stepValue:Double = 1.0,
    val commissionOpen:Double = 0.0, val commissionClose:Double = 0.0,
    val closedAt:Long? = null
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TradeCalcApp(this) }
    }
}

@Composable
fun TradeCalcApp(ctx: Context) {
    val prefs = remember { ctx.getSharedPreferences("tradecalc", Context.MODE_PRIVATE) }
    var tab by remember { mutableStateOf(0) }
    val defaultInstruments = listOf(
        Instrument("GLDRUBF", 0.1, 0.1, 0.0, 0.0),
        Instrument("IMOEXF", 0.5, 5.0, 0.0, 0.0)
    )
    var instruments by remember {
        mutableStateOf(loadInstruments(prefs, defaultInstruments))
    }
    var selected by remember { mutableIntStateOf(prefs.getInt("selected", 0).coerceIn(0, instruments.lastIndex)) }
    var risk by remember { mutableStateOf(prefs.getString("risk", "300") ?: "300") }
    var dailyLimit by remember { mutableStateOf(prefs.getString("daily", "1000") ?: "1000") }
    var dailyPnl by remember { mutableStateOf(prefs.getString("pnl", "0") ?: "0") }
    var side by remember { mutableStateOf("ЛОНГ") }
    var entry by remember { mutableStateOf("10000") }
    var stop by remember { mutableStateOf("9950") }
    var take by remember { mutableStateOf("10100") }
    var manualQty by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(loadHistory(prefs)) }
    var accountSize by remember { mutableStateOf(prefs.getString("account", "50000") ?: "50000") }
    var maxOpenInstruments by remember { mutableStateOf(prefs.getString("max_open", "3") ?: "3") }
    var showInstrument by remember { mutableStateOf(false) }
    var editingIndex by remember { mutableIntStateOf(-1) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newStep by remember { mutableStateOf("1") }
    var newStepValue by remember { mutableStateOf("1") }
    var newCommissionOpen by remember { mutableStateOf("0") }
    var newCommissionClose by remember { mutableStateOf("0") }
    var closingTradeIndex by remember { mutableIntStateOf(-1) }
    var editingTradeIndex by remember { mutableIntStateOf(-1) }
    var deletingTradeIndex by remember { mutableIntStateOf(-1) }
    var editSymbol by remember { mutableStateOf("") }
    var editSide by remember { mutableStateOf("ЛОНГ") }
    var editEntry by remember { mutableStateOf("") }
    var editStop by remember { mutableStateOf("") }
    var editTake by remember { mutableStateOf("") }
    var editQty by remember { mutableStateOf("") }
    var editExit by remember { mutableStateOf("") }
    var actualExitPrice by remember { mutableStateOf("") }
    var historySymbol by remember { mutableStateOf("Все") }
    var historySide by remember { mutableStateOf("Все") }
    var dateFrom by remember { mutableStateOf("") }
    var dateTo by remember { mutableStateOf("") }

    val filteredHistoryWithIndices = remember(history, historySymbol, historySide, dateFrom, dateTo) {
        val from = runCatching { LocalDate.parse(dateFrom.trim()) }.getOrNull()
        val to = runCatching { LocalDate.parse(dateTo.trim()) }.getOrNull()
        history.withIndex().filter { (_, trade) ->
            val date = Instant.ofEpochMilli(trade.closedAt ?: trade.openedAt).atZone(ZoneId.systemDefault()).toLocalDate()
            (historySymbol == "Все" || trade.symbol == historySymbol) &&
            (historySide == "Все" || trade.side == historySide) &&
            (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to))
        }
    }
    val filteredHistory = filteredHistoryWithIndices.map { it.value }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val header = listOf("Инструмент", "Направление", "Вход", "Стоп", "Тейк", "Контракты", "Плановый результат", "Выход", "Фактический результат", "Открыта", "Закрыта", "Комиссия открытия", "Комиссия закрытия")
            fun csvCell(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
            val rows = filteredHistory.map { tr -> listOf(
                tr.symbol, tr.side, tr.entry.toString(), tr.stop.toString(), tr.take.toString(), tr.qty.toString(), tr.pnl.toString(),
                tr.exit?.toString() ?: "", tr.actualPnl?.toString() ?: "",
                Instant.ofEpochMilli(tr.openedAt).atZone(ZoneId.systemDefault()).toLocalDateTime().toString(),
                tr.closedAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime().toString() } ?: "",
                tr.commissionOpen.toString(), tr.commissionClose.toString()
            ).joinToString(";") { csvCell(it) } }
            val csv = "\uFEFF" + (listOf(header.joinToString(";") { csvCell(it) }) + rows).joinToString("\r\n")
            runCatching { ctx.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(csv) } }
        }
    }

    val inst = instruments.getOrElse(selected) { instruments.first() }
    val e = entry.toDoubleOrNull() ?: 0.0
    val s = stop.toDoubleOrNull() ?: 0.0
    val t = take.toDoubleOrNull() ?: 0.0
    val riskBudget = risk.toDoubleOrNull() ?: 0.0
    val calculation = TradeMath.calculate(
        side = side, entry = e, stop = s, take = t,
        priceStep = inst.step, stepValue = inst.stepValue,
        commissionOpen = inst.commissionOpen, commissionClose = inst.commissionClose,
        riskBudget = riskBudget, manualQuantity = manualQty.toIntOrNull()
    )
    val pricesValid = calculation.valid
    val stopTicks = calculation.stopTicks
    val takeTicks = calculation.takeTicks
    val riskOne = calculation.riskPerContract
    val rewardOne = calculation.rewardPerContract
    val breakEven = calculation.breakEvenPrice
    val qty = calculation.quantity
    val totalRisk = calculation.totalRisk
    val totalReward = calculation.totalReward
    val rr = calculation.riskReward
    val dailyRemain = ((dailyLimit.toDoubleOrNull() ?: 0.0) + (dailyPnl.toDoubleOrNull() ?: 0.0)).coerceAtMost(dailyLimit.toDoubleOrNull() ?: 0.0)

    LaunchedEffect(instruments) { prefs.edit().putString("instruments", saveInstruments(instruments)).apply() }
    LaunchedEffect(history) { prefs.edit().putString("history", saveHistory(history)).apply() }
    LaunchedEffect(selected) { prefs.edit().putInt("selected", selected).apply() }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Blue, secondary = Green,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    listOf("Сделка","Инструменты","История","Риск").forEachIndexed { i, label ->
                        NavigationBarItem(
                            selected = tab == i, onClick = { tab = i },
                            icon = { Icon(listOf(Icons.Default.Calculate, Icons.Default.Tune, Icons.Default.History, Icons.Default.Shield)[i], null) },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor=Blue, selectedTextColor=Blue, indicatorColor=Panel2, unselectedIconColor=Muted, unselectedTextColor=Muted)
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.SpaceBetween, modifier=Modifier.fillMaxWidth()) {
                    Column {
                        Text("TRADECALC", color=Blue, fontSize=12.sp, fontWeight=FontWeight.Bold, letterSpacing=2.sp)
                        Text(listOf("Расчёт сделки","Мои инструменты","История сделок","Контроль риска")[tab], fontSize=25.sp, fontWeight=FontWeight.Bold)
                    }
                    Surface(color=Panel2, shape=RoundedCornerShape(14.dp)) {
                        Text("MOEX  •  ₽", modifier=Modifier.padding(horizontal=12.dp, vertical=9.dp), color=Muted, fontSize=12.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                when(tab) {
                    0 -> {
                        CardBox {
                            Text("ИНСТРУМЕНТ / ШАБЛОН", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                var expanded by remember { mutableStateOf(false) }
                                Box {
                                    OutlinedButton(onClick={expanded=true}) { Text(inst.name); Icon(Icons.Default.ExpandMore,null) }
                                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                                        instruments.forEachIndexed { i, item ->
                                            DropdownMenuItem(text={Text(item.name)}, onClick={ selected=i; expanded=false })
                                        }
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text("Шаг ${fmt.format(inst.step)} • ${fmt.format(inst.stepValue)} ₽", color=Muted, fontSize=11.sp)
                            }
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                listOf("ЛОНГ","ШОРТ").forEach { v ->
                                    FilterChip(selected=side==v,onClick={side=v},label={Text(v)},leadingIcon={Icon(if(v=="ЛОНГ") Icons.Default.TrendingUp else Icons.Default.TrendingDown,null)}, colors=FilterChipDefaults.filterChipColors(selectedContainerColor=if(v=="ЛОНГ") Green.copy(alpha=.18f) else Red.copy(alpha=.18f)))
                                }
                            }
                            NumberField("Цена входа", entry, {entry=it})
                            NumberField("Стоп-лосс", stop, {stop=it})
                            NumberField("Тейк-профит", take, {take=it})
                            NumberField("Риск на сделку, ₽", risk, {risk=it})
                            NumberField("Количество контрактов (пусто = авто)", manualQty, {manualQty=it}, integer=true)
                            if (!pricesValid) {
                                Text("Проверь направление, положительные цены и кратность стопа/тейка шагу цены.", color=Red, fontSize=12.sp)
                            }
                            if (dailyRemain <= 0) Text("Дневной лимит убытка уже исчерпан.", color=Red, fontWeight=FontWeight.Bold, fontSize=12.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        CardBox {
                            Text("РЕЗУЛЬТАТ РАСЧЁТА", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                                Column {
                                    Text("Контрактов", color=Muted, fontSize=12.sp)
                                    Text("$qty", fontSize=34.sp, fontWeight=FontWeight.Bold, color=Blue)
                                }
                                Column(horizontalAlignment=Alignment.End) {
                                    Text("Risk / Reward", color=Muted, fontSize=12.sp)
                                    Text(if(riskOne>0) "1 : ${fmt.format(rr)}" else "—", fontSize=24.sp, fontWeight=FontWeight.Bold)
                                }
                            }
                            HorizontalDivider(color=Panel2)
                            ResultLine("Риск на 1 контракт", "${fmt.format(riskOne)} ₽", Red)
                            ResultLine("Общий риск", "${fmt.format(totalRisk)} ₽", Red)
                            ResultLine("Потенциальная прибыль (чистая)", "${fmt.format(totalReward)} ₽", if(totalReward>=0) Green else Red)
                            ResultLine("Комиссия открытия", "${fmt.format(inst.commissionOpen*qty)} ₽", Muted)
                            ResultLine("Комиссия закрытия", "${fmt.format(inst.commissionClose*qty)} ₽", Muted)
                            ResultLine("Безубыточный выход", fmt.format(breakEven), Blue)
                            Text("Прибыль и риск показаны после обеих комиссий. Безубыточность — ориентир без проскальзывания.", color=Muted, fontSize=10.sp)
                            if (totalRisk > riskBudget && riskBudget > 0) Text("Внимание: риск ${fmt.format(totalRisk-riskBudget)} ₽ выше заданного бюджета.", color=Red, fontWeight=FontWeight.Bold)
                            Button(
                                onClick={
                                    if(pricesValid && qty>0 && riskOne>0) {
                                        history = (history + Trade(inst.name, side, e, s, t, qty, totalReward, step=inst.step, stepValue=inst.stepValue, commissionOpen=inst.commissionOpen, commissionClose=inst.commissionClose)).takeLast(500)
                                        prefs.edit().putString("risk",risk).apply()
                                    }
                                },
                                enabled=pricesValid && qty>0 && riskOne>0,
                                modifier=Modifier.fillMaxWidth()
                            ) { Icon(Icons.Default.Save,null); Spacer(Modifier.width(8.dp)); Text("Сохранить расчёт в историю") }
                        }
                        Spacer(Modifier.height(12.dp))
                        CardBox {
                            Text("ЦЕНОВЫЕ УРОВНИ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                            ResultLine("Стоп", fmt.format(s), Red)
                            ResultLine("Тейк", fmt.format(t), Green)
                            Text("В этой версии уровни рассчитываются вручную; push-уведомления и подключение котировок добавим отдельно.", color=Muted, fontSize=10.sp)
                        }
                    }
                    1 -> {
                        CardBox {
                            Text("СОХРАНЁННЫЕ ИНСТРУМЕНТЫ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                            instruments.forEachIndexed { i, item ->
                                Row(Modifier.fillMaxWidth().padding(vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).clickable { selected=i }) {
                                        Text(item.name, fontWeight=FontWeight.Bold)
                                        Text("Шаг ${fmt.format(item.step)} • стоимость шага ${fmt.format(item.stepValue)} ₽ • комиссия ${fmt.format(item.commissionOpen + item.commissionClose)} ₽/круг", color=Muted, fontSize=11.sp)
                                    }
                                    if(selected==i) Icon(Icons.Default.CheckCircle, null, tint=Green)
                                    IconButton(onClick={
                                        editingIndex=i
                                        newName=item.name
                                        newStep=item.step.toString()
                                        newStepValue=item.stepValue.toString()
                                        newCommissionOpen=item.commissionOpen.toString()
                                        newCommissionClose=item.commissionClose.toString()
                                        showInstrument=true
                                    }) { Icon(Icons.Default.Edit, "Редактировать", tint=Blue) }
                                    IconButton(onClick={selected=i; showDeleteConfirm=true}, enabled=instruments.size>1) {
                                        Icon(Icons.Default.DeleteOutline, "Удалить", tint=Red)
                                    }
                                }
                                HorizontalDivider(color=Panel2)
                            }
                            OutlinedButton(onClick={
                                editingIndex=-1
                                newName=""; newStep="1"; newStepValue="1"; newCommissionOpen="0"; newCommissionClose="0"
                                showInstrument=true
                            },modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.Add,null); Text("Добавить инструмент") }
                            Text("Параметры инструмента вводятся вручную. Перед реальной сделкой сверяй спецификацию контракта с биржей/брокером.", color=Muted, fontSize=11.sp)
                        }
                    }
                    2 -> {
                        CardBox {
                            Text("ПОСЛЕДНИЕ РАСЧЁТЫ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                            if(history.isEmpty()) Text("Пока нет сохранённых расчётов.", color=Muted)
                            Text("ФИЛЬТРЫ И ЭКСПОРТ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp), verticalAlignment=Alignment.CenterVertically) {
                                var symbolMenu by remember { mutableStateOf(false) }
                                Box(Modifier.weight(1f)) {
                                    OutlinedButton(onClick={symbolMenu=true}, modifier=Modifier.fillMaxWidth()) { Text(historySymbol, maxLines=1); Icon(Icons.Default.ExpandMore,null) }
                                    DropdownMenu(expanded=symbolMenu,onDismissRequest={symbolMenu=false}) {
                                        (listOf("Все") + history.map { it.symbol }.distinct().sorted()).forEach { option ->
                                            DropdownMenuItem(text={Text(option)},onClick={historySymbol=option; symbolMenu=false})
                                        }
                                    }
                                }
                                var sideMenu by remember { mutableStateOf(false) }
                                Box(Modifier.weight(1f)) {
                                    OutlinedButton(onClick={sideMenu=true}, modifier=Modifier.fillMaxWidth()) { Text(historySide); Icon(Icons.Default.ExpandMore,null) }
                                    DropdownMenu(expanded=sideMenu,onDismissRequest={sideMenu=false}) {
                                        listOf("Все", "ЛОНГ", "ШОРТ").forEach { option -> DropdownMenuItem(text={Text(option)},onClick={historySide=option; sideMenu=false}) }
                                    }
                                }
                            }
                            Text("Период по дате сделки (ГГГГ-ММ-ДД)", color=Muted, fontSize=10.sp)
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(dateFrom,{dateFrom=it},label={Text("С даты")},singleLine=true,modifier=Modifier.weight(1f))
                                OutlinedTextField(dateTo,{dateTo=it},label={Text("По дату")},singleLine=true,modifier=Modifier.weight(1f))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick={dateFrom=""; dateTo=""; historySymbol="Все"; historySide="Все"},modifier=Modifier.weight(1f)) { Text("Сбросить") }
                                Button(onClick={exportLauncher.launch("TradeCalc_history.csv")},modifier=Modifier.weight(1f)) { Icon(Icons.Default.FileDownload,null); Spacer(Modifier.width(5.dp)); Text("Экспорт CSV") }
                            }
                            Text("В выборке: ${filteredHistory.size} записей", color=Muted, fontSize=10.sp)
                            val stats = TradeStatsCalculator.calculate(filteredHistory, risk.toDoubleOrNull())
                            Text("СТАТИСТИКА ЗАКРЫТЫХ СДЕЛОК", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                            ResultLine("Фактический результат", "${fmt.format(stats.net)} ₽", if(stats.net>=0) Green else Red)
                            ResultLine("Закрыто сделок", "${stats.closed}", Color.White)
                            ResultLine("Прибыльных / убыточных", "${stats.wins} / ${stats.losses}", Color.White)
                            ResultLine("Безубыточных", "${stats.breakeven}", Muted)
                            ResultLine("Доля прибыльных", "${fmt.format(stats.winRate)} %", if(stats.winRate>=50) Green else Red)
                            ResultLine("Средняя прибыль", "${fmt.format(stats.averageWin)} ₽", Green)
                            ResultLine("Средний убыток", "${fmt.format(stats.averageLoss)} ₽", Red)
                            ResultLine("Profit Factor", stats.profitFactor?.let { fmt.format(it) } ?: "—", Blue)
                            ResultLine("Макс. серия убытков", "${stats.maxLosingStreak}", Red)
                            ResultLine("Максимальная просадка", "${fmt.format(stats.maxDrawdown)} ₽", if(stats.maxDrawdown>0) Red else Green)
                            ResultLine("Средний результат на сделку", "${fmt.format(if(stats.closed==0) 0.0 else stats.net/stats.closed)} ₽", if(stats.net>=0) Green else Red)
                            stats.bestDay?.let { ResultLine("Лучший день (${it.date})", "+${fmt.format(it.net)} ₽", Green) }
                            stats.worstDay?.let { ResultLine("Худший день (${it.date})", "${fmt.format(it.net)} ₽", Red) }
                            ResultLine("Средний плановый риск", "${fmt.format(stats.averagePlannedRisk)} ₽", Muted)
                            if (risk.toDoubleOrNull()!=null && (risk.toDoubleOrNull() ?: 0.0)>0) {
                                ResultLine("Сделок выше лимита ${fmt.format(risk.toDoubleOrNull()!!)} ₽", "${stats.tradesOverRiskBudget}", if(stats.tradesOverRiskBudget>0) Red else Green)
                            }
                            listOf("ЛОНГ", "ШОРТ").forEach { direction ->
                                val directionStats = TradeStatsCalculator.calculate(filteredHistory.filter { it.side == direction }, risk.toDoubleOrNull())
                                HorizontalDivider(color=Panel2)
                                Text("СТАТИСТИКА $direction", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                                ResultLine("Закрыто сделок", "${directionStats.closed}", Color.White)
                                ResultLine("Прибыльных / убыточных", "${directionStats.wins} / ${directionStats.losses}", Color.White)
                                ResultLine("Доля прибыльных", "${fmt.format(directionStats.winRate)} %", if(directionStats.winRate>=50) Green else Red)
                                ResultLine("Финансовый результат", "${fmt.format(directionStats.net)} ₽", if(directionStats.net>=0) Green else Red)
                                ResultLine("Profit Factor", directionStats.profitFactor?.let { fmt.format(it) } ?: "—", Blue)
                            }
                            val timeline = TradeTimelineStatsCalculator.calculate(filteredHistory)
                            if (timeline.equity.isNotEmpty()) {
                                HorizontalDivider(color=Panel2)
                                Text("КРИВАЯ КАПИТАЛА", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                                Text("Накопленный фактический результат закрытых сделок", color=Muted, fontSize=10.sp)
                                EquityCurve(timeline.equity.map { it.cumulativeNet })
                                ResultLine("Итог по кривой", "${fmt.format(timeline.equity.last().cumulativeNet)} ₽", if(timeline.equity.last().cumulativeNet>=0) Green else Red)
                            }
                            if (timeline.daily.isNotEmpty()) {
                                HorizontalDivider(color=Panel2)
                                Text("ТОРГОВЫЕ ДНИ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                                Text("Календарь закрытых сделок по дням", color=Muted, fontSize=10.sp)
                                TradingCalendar(timeline.daily)
                                Text("Последние активные дни", color=Muted, fontSize=10.sp, fontWeight=FontWeight.SemiBold)
                                timeline.daily.takeLast(14).reversed().forEach { day ->
                                    Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
                                        ResultLine(day.date.toString(), "${fmt.format(day.net)} ₽", if(day.net>=0) Green else Red)
                                        Text("Сделок: ${day.closed} • прибыльных: ${day.wins} • убыточных: ${day.losses}", color=Muted, fontSize=10.sp)
                                    }
                                }
                            }
                            if (timeline.byWeekday.isNotEmpty()) {
                                HorizontalDivider(color=Panel2)
                                Text("СТАТИСТИКА ПО ДНЯМ НЕДЕЛИ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                                timeline.byWeekday.forEach { day ->
                                    ResultLine(day.dayName, "${fmt.format(day.net)} ₽ • ${day.closed} сд.", if(day.net>=0) Green else Red)
                                }
                            }
                            if(stats.bySymbol.isNotEmpty()) {
                                HorizontalDivider(color=Panel2)
                                Text("РЕЗУЛЬТАТ ПО ИНСТРУМЕНТАМ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                                stats.bySymbol.forEach { row ->
                                    Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                        ResultLine(row.symbol, "${fmt.format(row.net)} ₽", if(row.net>=0) Green else Red)
                                        Text("Сделок: ${row.closed} • прибыльных: ${row.wins} • убыточных: ${row.losses}", color=Muted, fontSize=10.sp)
                                    }
                                }
                            }
                            Text("Статистика считается только по закрытым сделкам. Открытые расчёты не влияют на процент прибыльных.", color=Muted, fontSize=10.sp)
                            HorizontalDivider(color=Panel2)
                            Text("ПОСЛЕДНИЕ РАСЧЁТЫ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                            filteredHistoryWithIndices.asReversed().forEach { indexed ->
                                val tr = indexed.value
                                val index = indexed.index
                                Column(Modifier.fillMaxWidth().padding(vertical=8.dp), verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                                        Text("${tr.symbol} • ${tr.side}", fontWeight=FontWeight.Bold)
                                        Text("${tr.qty} контр.", color=Blue)
                                    }
                                    Text("Вход ${fmt.format(tr.entry)} / SL ${fmt.format(tr.stop)} / TP ${fmt.format(tr.take)}", color=Muted, fontSize=11.sp)
                                    if (tr.actualPnl == null) {
                                        Text("Потенциал: ${fmt.format(tr.pnl)} ₽ • Сделка не закрыта", color=Muted, fontWeight=FontWeight.SemiBold)
                                        OutlinedButton(onClick={ closingTradeIndex=index; actualExitPrice=tr.take.toString() }) {
                                            Icon(Icons.Default.Flag, null); Spacer(Modifier.width(6.dp)); Text("Записать закрытие")
                                        }
                                    } else {
                                        Text("Выход: ${fmt.format(tr.exit ?: 0.0)}", color=Muted, fontSize=11.sp)
                                        Text("Факт: ${fmt.format(tr.actualPnl)} ₽", color=if(tr.actualPnl>=0) Green else Red, fontWeight=FontWeight.Bold)
                                    }
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick={
                                            editingTradeIndex=index
                                            editSymbol=tr.symbol; editSide=tr.side
                                            editEntry=tr.entry.toString(); editStop=tr.stop.toString(); editTake=tr.take.toString()
                                            editQty=tr.qty.toString(); editExit=tr.exit?.toString() ?: ""
                                        }) { Icon(Icons.Default.Edit, null); Spacer(Modifier.width(4.dp)); Text("Изменить") }
                                        OutlinedButton(onClick={deletingTradeIndex=index}, colors=ButtonDefaults.outlinedButtonColors(contentColor=Red)) {
                                            Icon(Icons.Default.Delete, null); Spacer(Modifier.width(4.dp)); Text("Удалить")
                                        }
                                    }
                                }
                                HorizontalDivider(color=Panel2)
                            }
                            Text("Сделки и фактические результаты хранятся локально на устройстве (до 500 записей).", color=Muted, fontSize=10.sp)
                        }
                    }
                    3 -> {
                        CardBox {
                            Text("ПЕРСОНАЛЬНЫЙ РЕГЛАМЕНТ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                            NumberField("Размер счёта, ₽", accountSize, {accountSize=it; prefs.edit().putString("account",it).apply()})
                            NumberField("Стандартный риск на сделку, ₽", risk, {risk=it; prefs.edit().putString("risk",it).apply()})
                            NumberField("Дневной лимит убытка, ₽", dailyLimit, {dailyLimit=it; prefs.edit().putString("daily",it).apply()})
                            NumberField("Максимум одновременно открытых инструментов", maxOpenInstruments, {maxOpenInstruments=it; prefs.edit().putString("max_open",it).apply()}, integer=true)
                            NumberField("Результат за сегодня, ₽ (убыток — со знаком минус)", dailyPnl, {dailyPnl=it; prefs.edit().putString("pnl",it).apply()})
                            HorizontalDivider(color=Panel2)
                            ResultLine("Риск от счёта", "${fmt.format(((risk.toDoubleOrNull() ?: 0.0) / (accountSize.toDoubleOrNull() ?: 1.0)) * 100)} %", Muted)
                            ResultLine("Дневной лимит", "${fmt.format(dailyLimit.toDoubleOrNull() ?: 0.0)} ₽", Muted)
                            ResultLine("Результат дня", "${fmt.format(dailyPnl.toDoubleOrNull() ?: 0.0)} ₽", if((dailyPnl.toDoubleOrNull()?:0.0)>=0) Green else Red)
                            ResultLine("Остаток до лимита", "${fmt.format(dailyRemain.coerceAtLeast(0.0))} ₽", if(dailyRemain>0) Green else Red)
                            if(dailyRemain<=0) Text("ДНЕВНОЙ ЛИМИТ ИСЧЕРПАН. Расчёт новых сделок не запрещён, но риск требует отдельного решения.", color=Red, fontWeight=FontWeight.Bold)
                            Text("Дневной результат вводится вручную. Автоматического подключения к брокеру нет.", color=Muted, fontSize=10.sp)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("TradeCalc 1.2 • расчётный помощник, не торговый терминал", color=Muted, fontSize=10.sp, modifier=Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
    if(closingTradeIndex in history.indices) {
        val tr = history[closingTradeIndex]
        AlertDialog(
            onDismissRequest={ closingTradeIndex=-1 },
            title={ Text("Закрыть ${tr.symbol}") },
            text={
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("${tr.side} • ${tr.qty} контракт(ов)", color=Muted)
                    OutlinedTextField(
                        value=actualExitPrice, onValueChange={actualExitPrice=it},
                        label={Text("Фактическая цена выхода")},
                        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),
                        singleLine=true
                    )
                    val px=actualExitPrice.toDoubleOrNull()
                    if(px!=null && px>0 && tr.step>0) {
                        val result=TradeMath.realizedPnl(tr.side, tr.entry, px, tr.qty, tr.step, tr.stepValue, tr.commissionOpen, tr.commissionClose)
                        Text("Оценка результата после комиссии: ${fmt.format(result)} ₽", color=if(result>=0) Green else Red)
                    }
                    Text("Укажи цену фактического выхода. Комиссия открытия и закрытия будет вычтена из результата.", color=Muted, fontSize=11.sp)
                }
            },
            confirmButton={ TextButton(onClick={
                val px=actualExitPrice.toDoubleOrNull()
                if(px!=null && px>0 && tr.step>0) {
                    val result=TradeMath.realizedPnl(tr.side, tr.entry, px, tr.qty, tr.step, tr.stepValue, tr.commissionOpen, tr.commissionClose)
                    history=history.toMutableList().also { it[closingTradeIndex]=tr.copy(exit=px, actualPnl=result, closedAt=System.currentTimeMillis()) }
                    closingTradeIndex=-1
                }
            }, enabled=(actualExitPrice.toDoubleOrNull() ?: 0.0)>0) { Text("Сохранить результат") } },
            dismissButton={ TextButton(onClick={closingTradeIndex=-1}) { Text("Отмена") } }
        )
    }

    if(editingTradeIndex in history.indices) {
        val original = history[editingTradeIndex]
        AlertDialog(
            onDismissRequest={ editingTradeIndex=-1 },
            title={ Text("Редактировать сделку") },
            text={
                Column(verticalArrangement=Arrangement.spacedBy(7.dp)) {
                    OutlinedTextField(editSymbol,{editSymbol=it},label={Text("Инструмент")},singleLine=true)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        listOf("ЛОНГ", "ШОРТ").forEach { v -> FilterChip(selected=editSide==v,onClick={editSide=v},label={Text(v)}) }
                    }
                    OutlinedTextField(editEntry,{editEntry=it},label={Text("Цена входа")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                    OutlinedTextField(editStop,{editStop=it},label={Text("Стоп")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                    OutlinedTextField(editTake,{editTake=it},label={Text("Тейк")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                    OutlinedTextField(editQty,{editQty=it},label={Text("Количество контрактов")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                    OutlinedTextField(editExit,{editExit=it},label={Text("Фактический выход (пусто — не закрыта)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                    Text("При изменении фактической цены результат после комиссии будет пересчитан. Даты открытия и закрытия сохраняются.",color=Muted,fontSize=10.sp)
                }
            },
            confirmButton={ TextButton(onClick={
                val en=editEntry.toDoubleOrNull(); val st=editStop.toDoubleOrNull(); val tk=editTake.toDoubleOrNull()
                val q=editQty.toIntOrNull(); val ex=editExit.toDoubleOrNull()
                val candidate = if(en!=null && st!=null && tk!=null && q!=null) TradeMath.calculate(
                    editSide,en,st,tk,original.step,original.stepValue,original.commissionOpen,original.commissionClose,Double.MAX_VALUE,q
                ) else null
                val directionValid = candidate?.valid == true && q!=null && q>0 && editSymbol.isNotBlank()
                if(directionValid && (editExit.isBlank() || (ex!=null && ex>0))) {
                    val planned = candidate!!.totalReward
                    val actual = ex?.let { TradeMath.realizedPnl(editSide,en!!,it,q!!,original.step,original.stepValue,original.commissionOpen,original.commissionClose) }
                    history=history.toMutableList().also { it[editingTradeIndex]=original.copy(
                        symbol=editSymbol.trim().uppercase(),side=editSide,entry=en!!,stop=st!!,take=tk!!,qty=q,
                        pnl=planned,exit=ex,actualPnl=actual,closedAt=if(ex==null) null else (original.closedAt ?: System.currentTimeMillis())
                    ) }
                    editingTradeIndex=-1
                }
            },enabled=editEntry.toDoubleOrNull()?.let { it>0 }==true && editStop.toDoubleOrNull()?.let { it>0 }==true && editTake.toDoubleOrNull()?.let { it>0 }==true && editQty.toIntOrNull()?.let { it>0 }==true && editSymbol.isNotBlank() && (editExit.isBlank() || editExit.toDoubleOrNull()?.let { it>0 }==true)) { Text("Сохранить") } },
            dismissButton={ TextButton(onClick={editingTradeIndex=-1}) { Text("Отмена") } }
        )
    }
    if(deletingTradeIndex in history.indices) {
        val tr=history[deletingTradeIndex]
        AlertDialog(
            onDismissRequest={deletingTradeIndex=-1},
            title={Text("Удалить сделку?")},
            text={Text("${tr.symbol} • ${tr.side} • ${tr.qty} контракт(ов). Запись будет удалена из истории, и статистика пересчитается.")},
            confirmButton={TextButton(onClick={
                history=history.toMutableList().also { it.removeAt(deletingTradeIndex) }
                deletingTradeIndex=-1
            },colors=ButtonDefaults.textButtonColors(contentColor=Red)) { Text("Удалить") }},
            dismissButton={TextButton(onClick={deletingTradeIndex=-1}) { Text("Отмена") }}
        )
    }

    if(showInstrument) {
        AlertDialog(onDismissRequest={showInstrument=false; editingIndex=-1}, title={Text(if(editingIndex>=0) "Редактировать инструмент" else "Новый инструмент")}, text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(newName,{newName=it},label={Text("Тикер")},singleLine=true)
                OutlinedTextField(newStep,{newStep=it},label={Text("Шаг цены")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                OutlinedTextField(newStepValue,{newStepValue=it},label={Text("Стоимость шага, ₽")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                OutlinedTextField(newCommissionOpen,{newCommissionOpen=it},label={Text("Комиссия открытия на контракт, ₽")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                OutlinedTextField(newCommissionClose,{newCommissionClose=it},label={Text("Комиссия закрытия на контракт, ₽")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
            }
        }, confirmButton={ TextButton(onClick={
            val st=newStep.toDoubleOrNull()?:0.0; val sv=newStepValue.toDoubleOrNull()?:0.0; val co=newCommissionOpen.toDoubleOrNull()?:-1.0; val cc=newCommissionClose.toDoubleOrNull()?:-1.0
            val duplicate = instruments.withIndex().any { (i, item) -> i != editingIndex && item.name.equals(newName.trim(), true) }
            if(newName.isNotBlank() && st>0 && sv>0 && co>=0 && cc>=0 && !duplicate) {
                val updated=Instrument(newName.trim().uppercase(),st,sv,co,cc)
                if(editingIndex>=0 && editingIndex<instruments.size) {
                    instruments=instruments.toMutableList().also { it[editingIndex]=updated }
                    if(selected==editingIndex) selected=editingIndex
                } else {
                    instruments=instruments+updated
                    selected=instruments.lastIndex
                }
                newName=""; showInstrument=false; editingIndex=-1
            }
        }) { Text("Сохранить") } }, dismissButton={TextButton(onClick={showInstrument=false; editingIndex=-1}){Text("Отмена")}})
    }
    if(showDeleteConfirm) {
        AlertDialog(
            onDismissRequest={showDeleteConfirm=false},
            title={Text("Удалить ${instruments.getOrNull(selected)?.name ?: "инструмент"}?")},
            text={Text("Инструмент будет удалён из списка. История прошлых расчётов останется.")},
            confirmButton={TextButton(onClick={
                if(instruments.size>1 && selected in instruments.indices) {
                    instruments=instruments.toMutableList().also { it.removeAt(selected) }
                    selected=selected.coerceAtMost(instruments.lastIndex)
                }
                showDeleteConfirm=false
            }) { Text("Удалить", color=Red) }},
            dismissButton={TextButton(onClick={showDeleteConfirm=false}) { Text("Отмена") }}
        )
    }
}

@Composable
private fun TradingCalendar(days: List<DailyTradeStats>) {
    if (days.isEmpty()) return
    val statsByDate = remember(days) { days.associateBy { it.date } }
    var month by remember(days) { mutableStateOf(java.time.YearMonth.from(days.maxOf { it.date })) }
    var selectedDate by remember(days) { mutableStateOf(days.maxByOrNull { it.date }?.date) }
    val firstDay = month.atDay(1)
    val offset = (firstDay.dayOfWeek.value + 6) % 7
    val cells = (0 until ((offset + month.lengthOfMonth() + 6) / 7) * 7).map { index ->
        val dayNumber = index - offset + 1
        if (dayNumber in 1..month.lengthOfMonth()) month.atDay(dayNumber) else null
    }
    val weekdays = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { month = month.minusMonths(1); selectedDate = null }) {
                Icon(Icons.Default.ChevronLeft, "Предыдущий месяц", tint = Blue)
            }
            Text(month.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("ru"))
                .replaceFirstChar { it.titlecase(java.util.Locale("ru")) } + " " + month.year,
                color = Color.White, fontWeight = FontWeight.Bold)
            IconButton(onClick = { month = month.plusMonths(1); selectedDate = null }) {
                Icon(Icons.Default.ChevronRight, "Следующий месяц", tint = Blue)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            weekdays.forEach { name -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(name, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            } }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { date ->
                    val stat = date?.let { statsByDate[it] }
                    val cellColor = when {
                        stat == null -> Panel2.copy(alpha = 0.35f)
                        stat.net > 0.0000001 -> Green.copy(alpha = 0.18f)
                        stat.net < -0.0000001 -> Red.copy(alpha = 0.18f)
                        else -> Blue.copy(alpha = 0.16f)
                    }
                    val isSelected = date != null && date == selectedDate
                    Box(Modifier.weight(1f).aspectRatio(1f)
                        .background(if (isSelected) Blue.copy(alpha = 0.24f) else cellColor, RoundedCornerShape(8.dp))
                        .border(if (isSelected) 1.dp else 0.dp, if (isSelected) Blue else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable(enabled = stat != null) { selectedDate = date }
                        .padding(3.dp), contentAlignment = Alignment.Center) {
                        if (date != null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(date.dayOfMonth.toString(), color = if (stat != null) Color.White else Muted,
                                fontSize = 11.sp, fontWeight = if (stat != null) FontWeight.Bold else FontWeight.Normal)
                            if (stat != null) Box(Modifier.size(5.dp).background(
                                if (stat.net > 0.0000001) Green else if (stat.net < -0.0000001) Red else Blue,
                                RoundedCornerShape(50)))
                        }
                    }
                }
            }
        }
        val selected = selectedDate?.let { statsByDate[it] }
        if (selected != null && selected.date.monthValue == month.monthValue && selected.date.year == month.year) {
            Surface(color=Panel2, shape=RoundedCornerShape(10.dp), modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(selected.date.toString(), color=Color.White, fontWeight=FontWeight.SemiBold, fontSize=12.sp)
                    ResultLine("Результат", "${fmt.format(selected.net)} ₽", if(selected.net>=0) Green else Red)
                    Text("Сделок: ${selected.closed} • прибыльных: ${selected.wins} • убыточных: ${selected.losses}", color=Muted, fontSize=10.sp)
                }
            }
        } else Text("Выбери отмеченный день, чтобы увидеть результат.", color=Muted, fontSize=10.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Плюс" to Green, "Минус" to Red, "Ноль" to Blue).forEach { (label, color) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(7.dp).background(color, RoundedCornerShape(50)))
                    Text(label, color=Muted, fontSize=10.sp)
                }
            }
        }
    }
}

@Composable
private fun EquityCurve(values: List<Double>) {
    if (values.isEmpty()) return
    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp).padding(vertical = 8.dp)) {
        val minValue = minOf(0.0, values.minOrNull() ?: 0.0)
        val maxValue = maxOf(0.0, values.maxOrNull() ?: 0.0)
        val range = (maxValue - minValue).takeIf { it > 0.000001 } ?: 1.0
        val points = values.mapIndexed { index, value ->
            val x = if (values.size == 1) size.width / 2f else size.width * index / (values.size - 1).toFloat()
            val y = size.height - (((value - minValue) / range).toFloat() * size.height)
            androidx.compose.ui.geometry.Offset(x, y)
        }
        val zeroY = size.height - (((0.0 - minValue) / range).toFloat() * size.height)
        drawLine(Muted.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(0f, zeroY), androidx.compose.ui.geometry.Offset(size.width, zeroY), strokeWidth = 1.dp.toPx())
        if (points.size == 1) drawCircle(Blue, radius = 4.dp.toPx(), center = points.first())
        else {
            for (i in 0 until points.lastIndex) drawLine(Blue, points[i], points[i + 1], strokeWidth = 3.dp.toPx())
            drawCircle(Blue, radius = 4.dp.toPx(), center = points.last())
        }
    }
}

@Composable
fun CardBox(content:@Composable ColumnScope.()->Unit) {
    Surface(color=Panel, shape=RoundedCornerShape(20.dp), modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp), content=content)
    }
}
@Composable
fun NumberField(label:String, value:String, onChange:(String)->Unit, integer:Boolean=false) {
    OutlinedTextField(value=value,onValueChange=onChange,label={Text(label,fontSize=12.sp)},singleLine=true,modifier=Modifier.fillMaxWidth(),
        keyboardOptions=KeyboardOptions(keyboardType=if(integer) KeyboardType.Number else KeyboardType.Decimal),
        colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Blue, unfocusedBorderColor=Panel2, focusedLabelColor=Blue, cursorColor=Blue))
}
@Composable
fun ResultLine(label:String,value:String,color:Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
        Text(label,color=Muted,fontSize=13.sp)
        Text(value,color=color,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
    }
}


private fun loadInstruments(prefs: android.content.SharedPreferences, defaults: List<Instrument>): List<Instrument> {
    val raw = prefs.getString("instruments", null) ?: return defaults
    return try {
        val array = JSONArray(raw)
        val loaded = mutableListOf<Instrument>()
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            val legacy = o.optDouble("commission", 0.0)
            loaded += Instrument(o.getString("name"), o.getDouble("step"), o.getDouble("stepValue"), o.optDouble("commissionOpen", legacy / 2.0), o.optDouble("commissionClose", legacy / 2.0))
        }
        loaded.filter { it.name.isNotBlank() && it.step > 0 && it.stepValue > 0 && it.commissionOpen >= 0 && it.commissionClose >= 0 }.ifEmpty { defaults }
    } catch (_: Exception) { defaults }
}

private fun saveInstruments(items: List<Instrument>): String {
    val array = JSONArray()
    items.forEach { item ->
        array.put(JSONObject().put("name", item.name).put("step", item.step).put("stepValue", item.stepValue).put("commissionOpen", item.commissionOpen).put("commissionClose", item.commissionClose))
    }
    return array.toString()
}

private fun loadHistory(prefs: android.content.SharedPreferences): List<Trade> {
    val raw = prefs.getString("history", null) ?: return emptyList()
    return try {
        val array = JSONArray(raw)
        val loaded = mutableListOf<Trade>()
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            loaded += Trade(
                o.getString("symbol"), o.getString("side"), o.getDouble("entry"), o.getDouble("stop"),
                o.getDouble("take"), o.getInt("qty"), o.getDouble("pnl"),
                if(o.isNull("exit")) null else o.optDouble("exit"),
                if(o.isNull("actualPnl")) null else o.optDouble("actualPnl"),
                o.optLong("openedAt", System.currentTimeMillis()),
                o.optDouble("step", 1.0), o.optDouble("stepValue", 1.0),
                o.optDouble("commissionOpen", 0.0), o.optDouble("commissionClose", 0.0),
                if (o.optLong("closedAt", 0L) > 0L) o.optLong("closedAt") else null
            )
        }
        loaded.takeLast(500)
    } catch (_: Exception) { emptyList() }
}

private fun saveHistory(items: List<Trade>): String {
    val array = JSONArray()
    items.takeLast(500).forEach { tr ->
        array.put(JSONObject().put("symbol", tr.symbol).put("side", tr.side).put("entry", tr.entry)
            .put("stop", tr.stop).put("take", tr.take).put("qty", tr.qty).put("pnl", tr.pnl)
            .put("exit", tr.exit ?: JSONObject.NULL).put("actualPnl", tr.actualPnl ?: JSONObject.NULL)
            .put("openedAt", tr.openedAt).put("step", tr.step).put("stepValue", tr.stepValue)
            .put("commissionOpen", tr.commissionOpen).put("commissionClose", tr.commissionClose)
            .put("closedAt", tr.closedAt ?: JSONObject.NULL))
    }
    return array.toString()
}
