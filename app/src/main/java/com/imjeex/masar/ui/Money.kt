package com.imjeex.masar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imjeex.masar.*
import com.imjeex.masar.R
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.logic.Quick
import com.imjeex.masar.logic.QuickAdd
import kotlinx.coroutines.delay

typealias Say = (String, String?, () -> Unit) -> Unit

val moneyIcons: List<Pair<String, ImageVector>> = listOf(
    "food" to Icons.Utensils, "basket" to Icons.ShoppingBasket, "coffee" to Icons.Coffee, "car" to Icons.Car, "phone" to Icons.Smartphone, "shirt" to Icons.Shirt,
    "home" to Icons.House, "health" to Icons.Stethoscope, "study" to Icons.GraduationCap, "gift" to Icons.Gift, "plane" to Icons.Plane, "game" to Icons.Gamepad2,
    "family" to Icons.Users, "store" to Icons.Store, "tools" to Icons.Wrench, "package" to Icons.Package,
    "washer" to Icons.WashingMachine, "spray" to Icons.SprayCan, "book" to Icons.Book, "scissors" to Icons.Scissors, "tech" to Icons.Headphones, "gym" to Icons.Dumbbell,
    "bus" to Icons.Bus, "heart" to Icons.HandHeart, "pill" to Icons.Pill, "laptop" to Icons.Laptop, "sofa" to Icons.Sofa, "bulb" to Icons.Lightbulb,
    "water" to Icons.Droplets, "fuel" to Icons.Fuel, "baby" to Icons.Baby, "paw" to Icons.PawPrint, "cake" to Icons.Cake, "pizza" to Icons.Pizza,
    "icecream" to Icons.IceCreamCone, "popcorn" to Icons.Popcorn, "tv" to Icons.Tv, "camera" to Icons.Camera, "music" to Icons.Music, "ticket" to Icons.Ticket,
    "bike" to Icons.Bike, "tent" to Icons.Tent, "sprout" to Icons.Sprout, "flower" to Icons.Flower2, "glasses" to Icons.Glasses, "watch" to Icons.Watch,
    "hammer" to Icons.Hammer, "key" to Icons.Key, "bed" to Icons.BedDouble, "work" to Icons.Briefcase, "card" to Icons.CreditCard, "trophy" to Icons.Trophy,
)
fun moneyIcon(k: String) = if (k == "rare") Icons.Zap else moneyIcons.firstOrNull { it.first == k }?.second ?: Icons.Package

/** Earths and plants of the village, for categories: enough that each has its own. */
val moneyColors = listOf(Color(0xFFC4553B), Color(0xFF6F8F4E), Color(0xFF8A5A35), Color(0xFF3F6C94), Color(0xFFD09A22), Color(0xFF9A5B7C), Color(0xFF3E8E86), Color(0xFF7D6E62),
    Color(0xFFE08A3C), Color(0xFF4F7A3A), Color(0xFF6A5AA0), Color(0xFFB03A5B), Color(0xFF5B8FB9), Color(0xFFA9A03A), Color(0xFF5E4636), Color(0xFFCF7F78),
    Color(0xFF2F5D62), Color(0xFFB57A2E), Color(0xFF8C6BB1), Color(0xFF7FA66B), Color(0xFF9C3B2E))
val dark @Composable get() = c.background.luminance() < .3f
@Composable fun moneyColor(i: Int): Color { val x = moneyColors[Math.floorMod(i, moneyColors.size)]; return if (dark) lerp(x, Color.White, .22f) else x }
@Composable fun moneyInk(i: Int): Color { val x = moneyColors[Math.floorMod(i, moneyColors.size)]; return if (dark) lerp(x, Color.White, .55f) else lerp(x, Color.Black, .3f) }

/** Amounts all wear the same digits. */
val number @Composable get() = t.displayLarge.copy(fontSize = 26.sp, lineHeight = 34.sp)

/** What lies over the money pages. */
sealed interface MoneySheet {
    data object Salary : MoneySheet
    data object EditMonth : MoneySheet
    data object Extra : MoneySheet
    data object Export : MoneySheet
    data class Bill(val d: Due?) : MoneySheet
    data class EditPlan(val p: Plan?, val kind: Int) : MoneySheet
    data class More(val p: Plan) : MoneySheet
    data class EditCategory(val c: Category?) : MoneySheet
    data class Mend(val s: Spend) : MoneySheet
    data class PaidOn(val d: Due) : MoneySheet
    data class Put(val category: Long, val item: Long) : MoneySheet
}

@Composable
fun MoneyScreen(all: All, m: Moment, app: App, page: MutableState<String>, say: Say) {
    val b = all.money; val mo = b.month; var sheet by remember { mutableStateOf<MoneySheet?>(null) }; val open: (MoneySheet) -> Unit = { sheet = it }
    BackHandler(page.value != "home") { page.value = "home" }; val scroll = rememberScrollState()     // back from a page, he is where he was
    val undoMonth: () -> Unit = { page.value = "home"; say("بدأ شهرك الجديد", "تراجع") { app.undoMonth() } }
    if (mo == null) { Box(Modifier.fillMaxSize())     // only until the first month is written, a blink after the app opens
    } else AnimatedContent(page.value, transitionSpec = { Flow.along(targetState != "home") }, label = "money") { at -> when (at) {
        "bills" -> BillsPage(b, mo, app, { page.value = "home" }, open)
        "goals" -> PlansPage(b, mo, Due.GOAL, app, { page.value = "home" }, say, open)
        "debts" -> PlansPage(b, mo, Due.DEBT, app, { page.value = "home" }, say, open)
        "log" -> LogPage(b, m.now, { page.value = "home" }, open)
        "spends" -> SpendsPage(b, mo, m, all.prefs.dayStart, app, { page.value = "home" }, open)
        "incomes" -> IncomesPage(b, mo, app, { page.value = "home" }, say, open)
        "months" -> MonthsPage(b, { page.value = "home" })
        else -> MoneyHome(all, b, mo, m, app, say, scroll, { page.value = it }, open)
    } }
    val close = { sheet = null }
    when (val s = sheet) {
        null -> {}
        MoneySheet.Salary -> mo?.let { SalaryCame(all, it, m, close) { sum, next -> if (all.prefs.trial || it.salary == 0L) app.beginReal(sum, emptyList(), next) else { app.startMonth(sum, emptyList(), next); undoMonth() } } }
        MoneySheet.EditMonth -> mo?.let { SalarySheet(all, it, m, app, { page.value = "home"; close() }, close) }
        MoneySheet.Extra -> ExtraSheet(app, close, say)
        MoneySheet.Export -> ExportSheet(b, app, close, say)
        is MoneySheet.Bill -> mo?.let { BillSheet(s.d, it, m, app, close) }
        is MoneySheet.EditPlan -> mo?.let { PlanSheet(b, s.p, s.kind, it, m, app, close) }
        is MoneySheet.More -> mo?.let { MoreSheet(b, s.p, it, app, close, say) }
        is MoneySheet.EditCategory -> CategorySheet(b, s.c, app, close, say)
        is MoneySheet.Mend -> MendSheet(b, s.s, m.now, app, close)
        is MoneySheet.PaidOn -> PaidSheet(b, s.d, m.now, app, close)
        is MoneySheet.Put -> mo?.let { PutSheet(b, it, s, app, m, close, say) }
    }
}

/** A tinted line that says something found in the numbers. */
@Composable
fun Note(text: String, icon: ImageVector, color: Int, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(moneyColor(color).copy(alpha = if (dark) .20f else .13f)).padding(12.dp), Arrangement.spacedBy(10.dp)) {
    Icon(icon, null, Modifier.size(20.dp), tint = moneyInk(color)); Text(text, Modifier.weight(1f), style = t.bodyMedium, color = c.onSurface)
}

@Composable
private fun MoneyHome(all: All, b: Money, mo: Month, m: Moment, app: App, say: Say, scroll: ScrollState, go: (String) -> Unit, open: (MoneySheet) -> Unit) {
    val calendar = Days.of(m.now, 0); val late = calendar >= mo.nextPay; val none = mo.salary == 0L; val soon = late || none || (calendar >= mo.nextPay - 3 && calendar - Days.of(mo.startedAt, 0) > 7); val left = b.daysLeft(mo, m.today)
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("money"), Arrangement.spacedBy(GAP)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScreenTitle("الميزانية", if (none) "قوائمك جاهزة، والحساب يبدأ من نزول الراتب" else if (late) "كان موعد راتبك ${Days.dayDate(mo.nextPay)}" else "الراتب الجاي ${Days.dayDate(mo.nextPay)}") }
            val hide = all.prefs.hide; IconButton({ app.write { prefs { it.copy(hide = !hide) } } }, Modifier.size(48.dp).testTag("eye")) { Icon(if (hide) Icons.EyeOff else Icons.Eye, if (hide) "أظهر المبالغ" else "اخفِ المبالغ", Modifier.size(24.dp), tint = c.onSurfaceVariant) }
        }
        if (all.prefs.trial && !none) Note("تجربة، الحساب الحقيقي يبدأ من راتبك ${Days.dayDate(mo.nextPay)}.", Icons.Info, 4, Modifier.testTag("trial"))
        SalaryCard(all, mo, calendar, soon, late, app, open)
        Safe(b, mo, left, late, go)
        QuickCard(b, mo, m.now, app, say, open) { go("log") }
        QuietButton("مصدر دخل إضافي", Modifier.fillMaxWidth().testTag("extra_income"), Icons.Plus) { open(MoneySheet.Extra) }
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) {
            DailyCard(if (none) null else b.daily(mo, m.today, all.prefs.dayStart, all.prefs.budget * 100), Modifier.weight(1f).fillMaxHeight())
            Card(Modifier.weight(1f).fillMaxHeight(), pad = 14) {
                val spent = b.spent(mo); val budget = all.prefs.budget * 100
                Text(if (budget > 0) "ميزانيتك" else "صرفت هالشهر", style = t.titleSmall, color = c.onSurfaceVariant); Text(money(spent), Modifier.testTag("spent"), style = number, color = c.secondary, maxLines = 1)
                if (budget > 0) { Bar(spent.toFloat() / budget, Modifier.padding(vertical = 6.dp), if (spent > budget) c.error else c.tertiary); Text(if (spent > budget) "زاد عن ${money(budget)}" else "من ${money(budget)}", style = t.bodySmall, color = c.onSurfaceVariant) }
                else Text(b.spendsOf(mo).count { it.amount > 0 }.let { if (it == 0) "ما سجّلت شي للحين" else if (it == 1) "على مرة وحدة" else "على ${times(it)}" }, style = t.bodySmall, color = c.onSurfaceVariant)
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) {
            val bills = b.duesOf(mo); val goals = b.plansOf(Due.GOAL)
            Tile("الالتزامات", if (bills.isEmpty()) "إيجار، جوال، أقساط" else "دفعت ${bills.count { it.paid }} من\u00A0${bills.size}", R.drawable.money_bills, Modifier.weight(1f).testTag("go_bills")) { go("bills") }
            Tile("الادخار", if (goals.isEmpty()) "أضف هدف ادخار" else goals.maxBy { b.share(it) }.let { "${it.name} \u200E${(b.share(it) * 100).toInt()}%" }, jar(goals.maxOfOrNull { b.share(it) } ?: 0f), Modifier.weight(1f).testTag("go_goals")) { go("goals") }
        }
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) {
            val debts = b.plansOf(Due.DEBT); val owe = debts.sumOf { (it.target - b.reached(it)).coerceAtLeast(0) }; val more = b.incomesOf(mo).sumOf { it.amount }
            Tile("الديون", if (debts.isEmpty()) "ما عليك شي مسجل" else if (owe == 0L) "سددتها كلها" else "باقي ${money(owe)}", chain(if (owe == 0L) 1f else debts.sumOf { b.reached(it).coerceAtMost(it.target) }.toFloat() / debts.sumOf { it.target }), Modifier.weight(1f).testTag("go_debts")) { go("debts") }
            Tile("الدخل", if (more == 0L) if (b.carried(mo) > 0) "معه فائض ${secret(b.carried(mo))}" else "الراتب والدخل الإضافي" else "جاك زيادة\u00A0${money(more)}", R.drawable.money_salary, Modifier.weight(1f).testTag("go_incomes")) { go("incomes") }
        }
        Card(Modifier.fillMaxWidth(), pad = 0) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) { CardTitle("المصاريف", Modifier.weight(1f)); TextButton({ go("spends") }, Modifier.defaultMinSize(minWidth = 1.dp).testTag("go_spends")) { Text("كلها", style = t.titleSmall, color = c.tertiary) } }
            b.categories.sortedByDescending { b.total(mo, it) }.take(4).forEach { x -> CategoryLine(b, mo, x, Modifier.clickable(role = Role.Button) { if (b.items(x).isEmpty()) open(MoneySheet.Put(x.id, 0)) else go("spends") }.padding(horizontal = 16.dp)) }
            Spacer(Modifier.height(10.dp))
        }
        Where(b, mo, m, all.prefs.dayStart)
        Card(Modifier.fillMaxWidth()) {
            if (!soon) SettingRow(Icons.Banknote, "نزل الراتب", "يقفل الشهر ويبدأ الجديد", null, Modifier.testTag("salary")) { open(MoneySheet.Salary) }
            SettingRow(Icons.CalendarDays, "الشهور اللي فاتت", null, b.months.count { it.closedAt != null }.let { if (it == 0) "للحين ما فيه" else monthsCount(it) }, Modifier.testTag("go_months")) { go("months") }
            SettingRow(Icons.FileSpreadsheet, "صدّر لإكسل", "شهر أو أكثر، وكل شهر بملف لحاله", null, Modifier.testTag("export")) { open(MoneySheet.Export) }
        }
    }
}
fun jar(share: Float) = when { share >= 1f -> R.drawable.jar_3; share >= .5f -> R.drawable.jar_2; share > 0f -> R.drawable.jar_1; else -> R.drawable.jar_0 }
/** What is empty above a jar that is not full, or above an open lock, counts in the picture but not to the eye: it stands that much higher. */
fun Modifier.lifted(art: Int) = graphicsLayer { translationY = -size.height * when (art) { R.drawable.jar_0, R.drawable.jar_1, R.drawable.jar_2 -> .127f; R.drawable.chain_2 -> .17f; else -> 0f } }
/** A debt: locked, then parted, then open. */
fun chain(share: Float) = when { share >= 1f -> R.drawable.chain_2; share >= .5f -> R.drawable.chain_1; else -> R.drawable.chain_0 }

/** The salary: how much, when it came or comes, and the button that begins the month with it. */
@Composable
private fun SalaryCard(all: All, mo: Month, calendar: Long, soon: Boolean, late: Boolean, app: App, open: (MoneySheet) -> Unit) = Card(Modifier.fillMaxWidth().testTag("salary_card")) {
    val none = mo.salary == 0L; val sum = if (none) all.prefs.salary * 100 else mo.salary; val next = Money.nextPay(calendar, all.prefs.payday)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("الراتب", style = t.titleMedium, color = c.onSurfaceVariant)
            if (sum > 0) Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text(secret(sum), Modifier.testTag("salary_sum"), style = number, color = c.onSurface, maxLines = 1); Text("ريال", Modifier.padding(bottom = 5.dp), style = t.bodyMedium, color = c.onSurfaceVariant) }
            Text(if (sum == 0L) "أضفه كامل مرة وحدة، ويتعبى لك كل شهر." else if (none) "لما ينزل اضغط الزر، ويبدأ الحساب إلى ${Days.dayDate(next)}." else "نزل ${Days.date(mo.startedAt)}", style = t.bodyMedium, color = c.onSurfaceVariant)
        }
        if (sum > 0) IconButton({ open(MoneySheet.EditMonth) }, Modifier.size(48.dp).testTag("edit_salary")) { Icon(Icons.Pencil, "عدّل الراتب", Modifier.size(20.dp), tint = c.onSurfaceVariant) }
    }
    if (sum == 0L) MainButton("أضف الراتب", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("add_salary"), Icons.Plus) { open(MoneySheet.EditMonth) }
    else if (soon) MainButton("نزل الراتب", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("salary_late"), Icons.Banknote) { open(MoneySheet.Salary) }
}
/** What stands for an amount he has covered. */
const val COVERED = "••••"
val LocalCovered = staticCompositionLocalOf { false }
@Composable fun secret(h: Long): String = if (LocalCovered.current) COVERED else money(h)

/** The one number he opens the page for, and on a tap how it came to be. */
@Composable
private fun Safe(b: Money, mo: Month, left: Int, late: Boolean, go: (String) -> Unit) {
    var how by rememberSaveable { mutableStateOf(false) }; val free = b.free(mo); val income = b.income(mo)
    Card(Modifier.fillMaxWidth().testTag("safe"), { how = !how }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("آمن للصرف لين الراتب", style = t.titleMedium, color = c.onSurfaceVariant)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val text = secret(free.coerceAtLeast(0)); Rolling(text, "free", Modifier.testTag("free"), t.displayLarge.copy(fontSize = if (text.length > 7) 34.sp else 44.sp, lineHeight = 54.sp), c.onSurface); Text("ريال", Modifier.padding(bottom = 10.dp), style = t.bodyMedium, color = c.onSurfaceVariant)
                }
                Text(if (mo.salary == 0L) "يطلع لك المتبقي هنا بعد نزول الراتب" else if (late) "وصل موعد راتبك" else if (left == 1) "باقي يوم" else "باقي ${days(left)}" + if (income > 0 && free in 1..<income && !LocalCovered.current) "، والآمن ${percent(free, income)} من الدخل" else "", style = t.bodyMedium, color = c.onSurfaceVariant)
            }
            Image(painterResource(R.drawable.money_pouch), null, Modifier.size(96.dp))
        }
        if (!LocalCovered.current) Bar(if (income <= 0) 0f else free.toFloat() / income, Modifier.padding(top = 12.dp))
        // these two move with every tick on a bill; the safe one does not, for what is not paid yet is held out of it
        if (mo.salary > 0) Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
            val owed = b.counted(mo); val sum = owed.sumOf { it.amount }
            Column(Modifier.weight(1f)) { Text("الموجود الحين", style = t.bodySmall, color = c.onSurfaceVariant); Rolling(secret(b.inHand(mo)), "in_hand", Modifier.testTag("in_hand"), t.titleMedium) }
            if (sum > 0) Column(Modifier.weight(1f)) { Text("المدفوع من الالتزامات", style = t.bodySmall, color = c.onSurfaceVariant); Rolling("${money(owed.filter { it.paid }.sumOf { it.amount })} من ${money(sum)}", "paid_of", Modifier.testTag("paid_of"), t.titleMedium) }
        }
        if (free < 0 && income > 0) Note("التزاماتك وصرفك أكثر من دخلك بـ${secret(-free)} ريال. أجّل منها اللي تقدر عليه.", Icons.Info, 0, Modifier.padding(top = 12.dp))
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text(if (how) "أخفِها" else "تفاصيل الحسبة", style = t.titleSmall, color = c.tertiary); Icon(Icons.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = if (how) 180f else 0f }, tint = c.tertiary) }
        AnimatedVisibility(how) {
            Column(Modifier.padding(top = 6.dp)) {
                Line("الدخل", b.earned(mo), "incomes", go, own = true); if (b.carried(mo) > 0) Line("فائض راتب ${b.before(mo)?.let { Days.salaryMonth(it.nextPay) }.orEmpty()}", b.carried(mo), "incomes", go, "line_carry", own = true); Line("الفواتير", -b.held(mo, Due.BILL), "bills", go); Line("الادخار", -b.held(mo, Due.GOAL), "goals", go); Line("أقساط الديون", -b.held(mo, Due.DEBT), "debts", go); Line("اللي صرفته", -b.spent(mo), "spends", go)
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = c.outlineVariant); Line("الباقي", free, null, go, own = true); val wait = b.duesOf(mo).filter { !it.paid }.sumOf { it.amount }
                if (wait > 0) Text("منها ${money(wait)} ريال محجوزة لشي ما دفعته للحين.", style = t.bodySmall, color = c.onSurfaceVariant)
                Text("الفواتير والأقساط محجوزة من راتبك حتى قبل ما تدفعها، عشان ما تنصرف بالغلط.", style = t.bodySmall, color = c.onSurfaceVariant)
            }
        }
    }
}
@Composable
private fun Line(label: String, h: Long, to: String?, go: (String) -> Unit, tag: String = "line_$to", own: Boolean = false) = Row(Modifier.fillMaxWidth().heightIn(min = if (to == null) 40.dp else 48.dp).then(if (to == null) Modifier else Modifier.clickable(role = Role.Button) { go(to) }.testTag(tag)), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), style = if (to == null) t.titleMedium else t.bodyLarge); Text(if (own) secret(h) else money(h), style = t.titleMedium, color = c.onSurface); if (to != null) { Spacer(Modifier.width(6.dp)); Icon(Icons.ChevronLeft, null, Modifier.offset(x = 5.dp).size(16.dp), tint = c.outline) }
}

/** "قهوة 15": written as he says it, shown as understood, kept with one tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickCard(b: Money, mo: Month, now: Long, app: App, say: Say, open: (MoneySheet) -> Unit, all: () -> Unit) = Card(Modifier.fillMaxWidth()) {
    var typed by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }; val text = typed.text; fun write(s: String) { typed = TextFieldValue(s, TextRange(s.length)) }; val read = remember(text) { QuickAdd.read(text) }; val focus = LocalFocusManager.current
    val moved = remember(read.map { it.name }) { mutableStateMapOf<Int, Pair<Long, Long>>() }; val sums = remember(text) { mutableStateMapOf<Int, String>() }; var choosing by remember { mutableIntStateOf(-1) }
    fun place(i: Int, q: Quick) = moved[i] ?: QuickAdd.place(q.name, b)
    fun sum(i: Int, q: Quick) = sums[i]?.let(::amount) ?: q.amount
    fun keep(l: List<Spend>, what: String) { app.spend(l); say(what, "تراجع") { app.dropSpends(l) } }
    CardTitle("سجّل مصروف"); Spacer(Modifier.height(6.dp))
    Field(typed, { if (it.text.length <= 120) typed = it }, "اكتب مثل: قهوة 15 وبنزين 50", "quick")
    val names = remember(text, b) { QuickAdd.suggest(text, b.names) }; Suggest(names, Modifier.padding(top = 8.dp)) { write(QuickAdd.complete(text, it)) }
    if (read.isEmpty() && text.isNotBlank()) Text("اكتب المبلغ بعد الاسم", Modifier.padding(start = 14.dp, top = 6.dp).testTag("quick_ask"), style = t.bodySmall, color = c.onSurfaceVariant)
    read.forEachIndexed { i, q ->
        val p = place(i, q); val cat = b.everyCategory.firstOrNull { it.id == p?.first }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(MaterialTheme.shapes.medium).background(c.surfaceContainerHigh).clickable(role = Role.Button, onClickLabel = "عدّل المبلغ أو التصنيف") { choosing = i }.heightIn(min = 56.dp).padding(10.dp, 6.dp).testTag("read_$i"), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Round(cat?.icon ?: "package", cat?.color ?: 7)
            Column(Modifier.weight(1f)) { Text(q.name.ifBlank { "بدون اسم" }, style = t.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis); if (p == null) Text("اختر تصنيفها", Modifier.testTag("place_$i"), style = t.titleSmall, color = c.tertiary) else Text((if (q.back) "استرجاع إلى " else "") + p.let { b.placeOf(it.first, it.second) }, Modifier.testTag("place_$i"), style = t.bodySmall, color = c.onSurfaceVariant) }
            Text((if (q.back) "+" else "") + money(sum(i, q)), Modifier.testTag("sum_$i"), style = t.titleMedium); Icon(Icons.Pencil, null, Modifier.size(16.dp), tint = c.outline)
        }
    }
    read.filter { !it.back }.firstNotNullOfOrNull { b.billIn(mo, it.name) }?.let { Note("«${it.name}» محجوزة من راتبك في «الالتزامات». لو هذي هي، علّمها مدفوعة هناك بدل ما تنحسب مرتين.", Icons.Info, 4, Modifier.padding(top = 8.dp).testTag("quick_bill")) }
    // the button has to come up over the keyboard as the lines are read
    val seen = remember { BringIntoViewRequester() }; val keys = WindowInsets.isImeVisible; LaunchedEffect(read.size, names.isEmpty(), keys) { if (read.isNotEmpty() && keys) { delay(350); seen.bringIntoView() } }
    if (read.isNotEmpty()) Box(Modifier.bringIntoViewRequester(seen).padding(bottom = 6.dp)) {
        MainButton(if (read.size > 1) "سجّلها كلها" else "سجّلها", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("quick_save"), Icons.Check, read.indices.all { sum(it, read[it]) > 0 }) {
            if (b.categories.isEmpty()) { say("أضف تصنيف أول من «المصاريف»", null) {}; return@MainButton }
            read.indices.firstOrNull { place(it, read[it]) == null }?.let { choosing = it; return@MainButton }     // he is asked once; the next time it is known
            val l = read.mapIndexedNotNull { i, q -> place(i, q)?.let { Spend(Ids.next(), mo.id, it.first, it.second, if (q.back) -sum(i, q) else sum(i, q), Clock.now(), q.name.cut(40)) } }
            write(""); focus.clearFocus(); if (l.isNotEmpty()) keep(l, if (l.size == 1) "انسجلت ${money(kotlin.math.abs(l[0].amount))} في ${b.nameOf(l[0].category, l[0].item)}" else "انسجلت ${spendsCount(l.size)}")
        }
    }
    val often = remember(b) { b.often(Clock.now()) }
    if (read.isEmpty() && often.isNotEmpty()) FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        often.forEach { a -> QuickChip("${a.name} ${money(a.amount)}", moneyIcon(b.everyCategory.firstOrNull { it.id == a.category }?.icon ?: "")) { val l = listOf(Spend(Ids.next(), mo.id, a.category, a.item, a.amount, Clock.now(), if (a.name == b.nameOf(a.category, a.item)) "" else a.name)); keep(l, "انسجلت ${a.name} ${money(a.amount)}") } }
    }
    val last = b.spendsOf(mo).takeLast(3).reversed()
    if (read.isEmpty() && b.spends.isNotEmpty()) Column(Modifier.padding(top = 12.dp)) {
        if (last.isNotEmpty()) Text("آخر اللي سجلته", style = t.titleSmall, color = c.onSurfaceVariant)
        last.forEach { s -> SpendLine(s.note.ifBlank { b.nameOf(s.category, s.item) }, Days.stampOf(s.at, now), s.amount, Modifier.testTag("last_${kotlin.math.abs(s.amount) / 100}")) { open(MoneySheet.Mend(s)) } }
        TextButton(all, Modifier.fillMaxWidth().testTag("go_log")) { Text("سجل المصاريف", style = t.titleSmall, color = c.tertiary) }
    }
    if (choosing in read.indices) Sheet({ choosing = -1 }, "place_sheet", "تصنيف «${read[choosing].name.ifBlank { money(read[choosing].amount) }}»", guard = false) {
        MoneyField(sums[choosing] ?: plain(read[choosing].amount), { sums[choosing] = it }, "المبلغ", "place_amount")
        val asked = place(choosing, read[choosing]) == null; if (asked && read[choosing].name.isNotBlank()) Text("اختر مرة وحدة، وبعدها أعرفها لحالي.", style = t.bodyMedium, color = c.onSurfaceVariant)
        Places(b, place(choosing, read[choosing])) { x -> moved[choosing] = x; if (asked) choosing = -1 }
        MainButton("تم", Modifier.fillMaxWidth().testTag("place_done"), enabled = choosing in read.indices && sum(choosing, read[choosing]) > 0) { choosing = -1 }
    }
}
/** One thing he paid: what, when, how much. A press opens it to be set right. */
@Composable
fun SpendLine(name: String, sub: String, amount: Long, modifier: Modifier = Modifier, lead: (@Composable () -> Unit)? = null, onClick: () -> Unit) = Row(modifier.fillMaxWidth().heightIn(min = 56.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "عدّل", onClick = onClick), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    lead?.invoke(); Column(Modifier.weight(1f)) { Text(name, style = t.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(sub, style = t.bodySmall, color = c.onSurfaceVariant) }
    Text((if (amount < 0) "\u200E+" else "") + money(kotlin.math.abs(amount)), style = t.titleSmall, color = if (amount < 0) c.tertiary else c.onSurface); Icon(Icons.Pencil, null, Modifier.size(16.dp), tint = c.outline)
}
@Composable
private fun QuickChip(text: String, icon: ImageVector, onClick: () -> Unit) = Row(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(c.primaryContainer).clickable(role = Role.Button, onClick = onClick).padding(16.dp, 8.dp).testTag("again_$text"), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Icon(icon, null, Modifier.size(18.dp), tint = c.onPrimaryContainer); Text(text, style = t.titleSmall, color = c.onPrimaryContainer) }

/** Every place a spend can go. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Places(b: Money, now: Pair<Long, Long>?, onPick: (Pair<Long, Long>) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    b.categories.sortedBy { it.example }.forEach { x -> Chip(x.name, now == x.id to 0L, Modifier.testTag("place_${x.name}"), moneyIcon(x.icon)) { onPick(x.id to 0L) }; b.items(x).forEach { i -> Chip("${x.name}: ${i.name}", now == x.id to i.id, Modifier.testTag("place_${i.name}"), moneyIcon(x.icon)) { onPick(x.id to i.id) } } }
}

@Composable
fun Round(icon: String, color: Int, size: Int = 40, pale: Boolean = false) = Box(Modifier.size(size.dp).alpha(if (pale) .55f else 1f).clip(CircleShape).background(moneyColor(color).copy(alpha = if (dark) .26f else .17f)), Alignment.Center) { Icon(moneyIcon(icon), null, Modifier.size((size / 2).dp), tint = moneyInk(color)) }

/** The colour of the day's limit: green with nothing spent, amber at the half, red once it is reached, and every shade between. */
fun heat(share: Float, green: Color, amber: Color, red: Color): Color { val s = share.coerceIn(0f, 1f); return if (s < .5f) lerp(green, amber, s * 2) else lerp(amber, red, s * 2 - 1) }

/** What is left of the day, with its bar: whole and green as it begins, shorter and warmer as he spends, all red once it is gone. [tag] tells the places it stands in apart. */
@Composable
fun DayLeft(d: Money.Daily, tag: String) {
    val color by animateColorAsState(heat(d.share, c.tertiary, moneyColor(4), if (dark) Color(0xFFE8614C) else c.error), label = "daily"); val covered = LocalCovered.current
    Text("باقي لليوم", style = t.titleSmall, color = c.onSurfaceVariant); Rolling(secret(d.left), "${tag}daily_left", Modifier.testTag("${tag}daily_left"), number, if (d.left < 0 && !covered) c.error else c.secondary)
    if (!covered) Bar(d.open, Modifier.padding(vertical = 6.dp).testTag("${tag}daily_bar"), color)
}

@Composable
private fun DailyCard(day: Money.Daily?, modifier: Modifier) = Card(modifier.testTag("daily"), pad = 14) {
    // before the first salary there is no limit to keep or to pass
    val d = day ?: return@Card run { Text("باقي لليوم", style = t.titleSmall, color = c.onSurfaceVariant); Text(secret(0), Modifier.testTag("daily_left"), style = number, color = c.secondary); Text("يبدأ مع نزول الراتب", Modifier.padding(top = 6.dp), style = t.bodySmall, color = c.onSurfaceVariant) }
    DayLeft(d, ""); val covered = LocalCovered.current
    // in words as well as in colour
    val step = when { d.share < .5f -> 0; d.share < .75f -> 1; d.share < 1f -> 2; else -> 3 }
    Text(when { covered -> "المبلغ مخفي"; d.limit <= 0 -> "ما بقي شي مفتوح للصرف"; d.spent <= 0 -> "حدك ${money(d.limit)}، وما صرفت شي"; step == 0 -> "من ${money(d.limit)}، ماشي تمام"; step == 1 -> "من ${money(d.limit)}، راح نصه"; step == 2 -> "من ${money(d.limit)}، قربت توصله"; d.share == 1f -> "وصلت حدك ${money(d.limit)}"; else -> "عدّيت ${money(d.limit)}، وبكرة نوزّع الباقي" }, style = t.bodySmall, color = c.onSurfaceVariant)
}

@Composable
private fun Tile(title: String, sub: String, art: Int?, modifier: Modifier, onClick: () -> Unit) = Card(modifier.fillMaxHeight(), onClick, 14) {
    // a narrow phone or large letters: the picture gives way to the words
    val conf = LocalConfiguration.current; val side = if (conf.screenWidthDp / conf.fontScale < 345) 34.dp else 54.dp
    Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) { Text(title, style = t.titleMedium); Text(sub, style = t.bodySmall, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        if (art != null) Image(painterResource(art), null, Modifier.size(side).lifted(art)) else Box(Modifier.size(side).clip(CircleShape).background(moneyColor(1).copy(alpha = if (dark) .26f else .17f)), Alignment.Center) { Icon(Icons.HandCoins, null, Modifier.size(side / 2), tint = moneyInk(1)) }
    }
}

@Composable
fun CategoryLine(b: Money, mo: Month, x: Category, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    val sum = b.total(mo, x); val spent = b.spent(mo); Round(x.icon, x.color, pale = x.example)
    Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) { Row { Text(x.name, Modifier.weight(1f), style = t.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(money(sum), style = t.titleSmall) }; Bar(if (spent <= 0) 0f else sum.toFloat() / spent, color = moneyColor(x.color)) }
}

/** The parts of one category keep its colour, each paler than the one before it. */
@Composable private fun shade(p: Money.Portion, paper: Color) = lerp(moneyColor(p.category.color), paper, (p.nth * .3f).coerceAtMost(.65f))

/** Where the salary went, and what the numbers say about it. */
@Composable
private fun Where(b: Money, mo: Month, m: Moment, dayStart: Int) = Card(Modifier.fillMaxWidth().testTag("where")) {
    val drains = b.drains(mo); val held = b.duesOf(mo).sumOf { it.amount }; val income = b.income(mo).coerceAtLeast(1)
    CardTitle("توزيع الراتب"); val covered = LocalCovered.current
    if (mo.salary == 0L) { Text("يطلع لك التوزيع هنا بعد نزول الراتب.", Modifier.testTag("where_waits"), style = t.bodyMedium, color = c.onSurfaceVariant); return@Card }
    if (drains.isEmpty() && held == 0L) { Text("أول ما تسجّل فاتورة أو مصروف يطلع لك التوزيع هنا.", style = t.bodyMedium, color = c.onSurfaceVariant); return@Card }
    val parts = buildList {
        if (held > 0) add(Triple("الالتزامات", held, c.secondary)); b.portions(mo).forEach { add(Triple(it.name, it.amount, shade(it, c.surfaceContainer))) }
        if (!covered) b.free(mo).let { if (it > 0) add(Triple("الباقي", it, c.surfaceContainerHighest)) }
    }
    val sum = parts.sumOf { it.second }.toFloat()
    val pcts = if (covered || b.free(mo) >= 0) shares(parts.map { it.second }) else parts.map { percent(it.second, income) }
    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        Canvas(Modifier.size(124.dp).semantics { contentDescription = "توزيع الراتب: " + parts.indices.joinToString("، ") { "${parts[it].first} ${pcts[it]}" } }) {
            val w = 22.dp.toPx(); var at = -90f; val gap = if (parts.size > 1) 2f else 0f
            parts.forEach { (_, a, color) -> val turn = 360f * a / sum; drawArc(color, at + gap / 2, (turn - gap).coerceAtLeast(.5f), false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w)); at += turn }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { parts.forEachIndexed { i, (n, _, color) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(11.dp).clip(CircleShape).background(color).border(1.dp, c.outline.copy(alpha = .5f), CircleShape)); Text(n, Modifier.weight(1f), style = t.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(pcts[i], style = t.titleSmall) } } }
    }
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        val spent = drains.sumOf { it.amount }
        if (b.carried(mo) > 0) Note("عندك فائض ${secret(b.carried(mo))} ريال من راتب ${b.before(mo)?.let { Days.salaryMonth(it.nextPay) }.orEmpty()}", Icons.Wallet, 1, Modifier.testTag("surplus"))
        drains.firstOrNull { !it.category.rare }?.let { Note("أكثر شي صرفت عليه: ${it.name}، ${percent(it.amount, spent)} من مصروفك", Icons.Coins, it.category.color, Modifier.testTag("drain")) }
        b.grew(mo, m.now)?.let { Note(it, Icons.TrendingUp, 4) }
        b.atTheEnd(mo, m.today, dayStart)?.let { if (it >= 0) Note("لو كملت على هالمعدل، يبقى لك ${secret(it / 100 * 100)} ريال وقت الراتب", Icons.TrendingUp, 1) else Note("لو كملت على هالمعدل، ينقصك ${secret(-it / 100 * 100)} ريال قبل الراتب", Icons.TrendingUp, 0) }
    }
}
