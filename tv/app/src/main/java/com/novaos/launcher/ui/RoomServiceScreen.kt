package com.novaos.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.Dish
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.HotelSession
import com.novaos.launcher.R
import com.novaos.launcher.inLanguage
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun RoomServiceScreen(config: HotelConfig, onOrdered: () -> Unit) {
    val menu = config.roomService.inLanguage(currentLocale().language)
    // Equal times mean the kitchen works round the clock.
    val hours = if (config.kitchenFrom == config.kitchenTo) "" else " · " + stringResource(R.string.room_hours, config.kitchenFrom, config.kitchenTo)
    PageScaffold(stringResource(R.string.room_title), config.roomNumber, note = stringResource(R.string.room_note) + hours) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (menu.categories.isEmpty()) {
                Text(
                    stringResource(R.string.room_empty), Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.headlineSmall, color = NovaColors.TextSecondary,
                )
            } else {
                RoomService(config.copy(roomService = menu), onOrdered)
            }
        }
        Text(
            stringResource(R.string.room_allergy, config.receptionPhone),
            Modifier.padding(top = 10.5.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.75.sp),
            color = NovaColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private class Notice(val title: String, val text: String)

@Composable
private fun RoomService(config: HotelConfig, onOrdered: () -> Unit) {
    val menu = config.roomService
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val locale = currentLocale()
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val price = { amount: Long -> "${number.format(amount)} ${menu.currency}".trimEnd() }

    // distinctBy: a repeated id in the config must not crash the keyed cart list.
    val allDishes = remember(menu) { menu.categories.flatMap { it.items }.distinctBy { it.id } }
    val categoryFocus = remember(menu) { menu.categories.map { FocusRequester() } }
    val orderFocus = remember { FocusRequester() }
    var selected by remember(menu.categories.size) { mutableIntStateOf(0) }
    val context = LocalContext.current
    val session = remember { HotelSession(context) }
    val stored = remember { session.basket(config.stayId)?.let { JSONObject(it) } }
    var orderId by remember { mutableStateOf(stored?.getString("id") ?: UUID.randomUUID().toString()) }
    val cart = remember {
        mutableStateMapOf<String, Int>().apply {
            stored?.getJSONObject("items")?.let { items ->
                for (id in items.keys()) put(id, items.getInt(id))
            }
        }
    }
    var sending by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val lines = allDishes.filter { it.id in cart }
    val total = lines.sumOf { it.price * cart.getValue(it.id) }
    val canOrder = config.kitchenOpen && lines.isNotEmpty() && !sending && lines.all { it.available } && lines.size == cart.size

    LaunchedEffect(categoryFocus) { categoryFocus.first().requestFocus() }
    fun update(dish: Dish, delta: Int) {
        if (sending || (delta > 0 && !dish.available)) return
        val qty = (cart[dish.id] ?: 0) + delta
        if (qty > 99 || (dish.id !in cart && cart.size >= 25)) return
        if (qty > 0) cart[dish.id] = qty else cart.remove(dish.id)
        orderId = UUID.randomUUID().toString()
        val value = JSONObject().put("id", orderId).put("items", JSONObject(cart.toMap()))
        session.saveBasket(config.stayId, value.toString())
    }
    LaunchedEffect(allDishes) {
        val removed = cart.keys - allDishes.map { it.id }.toSet()
        if (removed.isNotEmpty()) {
            for (id in removed) cart.remove(id)
            orderId = UUID.randomUUID().toString()
            session.saveBasket(config.stayId, JSONObject().put("id", orderId).put("items", JSONObject(cart.toMap())).toString())
        }
    }
    fun submit() {
        if (sending || !canOrder) return
        val items = lines.map { it to cart.getValue(it.id) }
        val id = orderId
        sending = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { session.order(config.stayId, id, items) }.getOrDefault(false)
            }
            sending = false
            // Shows the new order now, or why it was refused (the kitchen has just closed).
            onOrdered()
            if (ok && orderId == id) {
                cart.clear()
                session.saveBasket(config.stayId, null)
            }
            notice = if (ok) {
                Notice(resources.getString(R.string.room_sent_title), resources.getString(R.string.room_sent_text))
            } else {
                Notice(resources.getString(R.string.room_failed_title), resources.getString(R.string.room_failed_text, config.receptionPhone))
            }
        }
    }

    // Sizes follow the RoomService mockup (1280x720 px canvas) at 0.75 dp per px.
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Plain Column, not lazy: every category stays composed, so its FocusRequester is always attached.
            Column(
                Modifier.width(142.5.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.5.dp),
            ) {
                menu.categories.forEachIndexed { i, category ->
                    val isSelected = i == selected
                    NovaTile(
                        onClick = { selected = i },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(37.5.dp)
                            .focusRequester(categoryFocus[i])
                            .onFocusChanged { if (it.isFocused) selected = i },
                        shape = RoundedCornerShape(10.5.dp),
                        color = if (isSelected) NovaColors.SurfaceFocus else Color.Transparent,
                        focusedColor = NovaColors.SurfaceFocus,
                        idleBorder = false,
                    ) {
                        Text(
                            category.name,
                            Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp),
                            style = TextStyle(fontFamily = Inter, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal, fontSize = 12.75.sp),
                            color = if (isSelected) Color.White else NovaColors.TextOnSky,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            key(selected) {
                // Left from the first column goes back to the selected category, not the geometrically nearest one.
                val back = categoryFocus[selected]
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(menu.categories[selected].items) { i, dish ->
                        DishCard(
                            dish = dish,
                            tint = DishTints[i % DishTints.size],
                            qty = cart[dish.id] ?: 0,
                            price = price(dish.price),
                            // start, not left: in RTL (Arabic) the categories are on the right.
                            modifier = Modifier.focusProperties { if (i % 3 == 0) start = back },
                            onClick = { update(dish, 1) },
                        )
                    }
                }
            }

            val panel = RoundedCornerShape(15.dp)
            Column(
                Modifier
                    .width(217.5.dp)
                    .fillMaxHeight()
                    .background(NovaColors.Surface.copy(alpha = 0.95f), panel)
                    .border(1.dp, Color.White.copy(alpha = 0.1f), panel)
                    .padding(16.5.dp),
                verticalArrangement = Arrangement.spacedBy(10.5.dp),
            ) {
                // The order button stays at the bottom, as in the mockup; a long list scrolls above it.
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.5.dp)) {
                    config.orders.forEach { OrderStatus(it, config.receptionPhone) }
                    Text(stringResource(R.string.room_cart), style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp), color = NovaColors.Text)
                    if (lines.isEmpty()) {
                        Text(
                            stringResource(R.string.room_cart_empty),
                            style = TextStyle(fontFamily = Inter, fontSize = 12.sp),
                            color = NovaColors.TextTertiary,
                        )
                    } else {
                        LazyColumn(
                            Modifier.weight(1f, fill = false),
                            contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(lines, key = { it.id }) { dish ->
                                CartLine(
                                    dish = dish,
                                    qty = cart[dish.id] ?: 0,
                                    price = price(dish.price * (cart[dish.id] ?: 0)),
                                    onLess = {
                                        if (cart[dish.id] == 1) orderFocus.requestFocus()
                                        update(dish, -1)
                                    },
                                    onMore = { update(dish, 1) },
                                )
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(NovaColors.Border))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val totalStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(stringResource(R.string.room_total), style = totalStyle, color = NovaColors.Text)
                            Spacer(Modifier.weight(1f))
                            Text(price(total), style = totalStyle, color = NovaColors.Text)
                        }
                        Text(stringResource(R.string.room_bill_note), style = TextStyle(fontFamily = Inter, fontSize = 10.5.sp), color = NovaColors.TextSecondary)
                    }
                }
                AccentButton(
                    stringResource(if (!config.kitchenOpen) R.string.room_closed else if (sending) R.string.room_sending else R.string.room_order),
                    onClick = { submit() },
                    modifier = Modifier.fillMaxWidth().focusRequester(orderFocus),
                    enabled = canOrder,
                )
            }
        }

        notice?.let {
            NoticeOverlay(it, onDismiss = {
                orderFocus.requestFocus()
                notice = null
            })
        }
    }
}

/** Header colours of the dish cards in the mockup, used while a dish has no photo. */
private val DishTints = listOf(
    Color(0xFFE8590C), Color(0xFFF59F00), Color(0xFF12B886), Color(0xFFD6336C), Color(0xFF7950F2), Color(0xFF1C7ED6),
)

@Composable
private fun DishCard(dish: Dish, tint: Color, qty: Int, price: String, modifier: Modifier, onClick: () -> Unit) {
    NovaTile(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(198.dp),
        shape = RoundedCornerShape(13.5.dp),
        color = NovaColors.Surface.copy(alpha = 0.92f),
        idleBorderColor = Color.White.copy(alpha = 0.08f),
    ) {
        Column {
            val image = rememberAssetBitmap(dish.image)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .clip(RoundedCornerShape(topStart = 13.5.dp, topEnd = 13.5.dp))
                    .background(if (dish.available) tint else NovaColors.SurfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (image != null) {
                    Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Image(painterResource(R.drawable.ic_dish), null, Modifier.size(30.dp))
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.5.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    dish.name,
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.75.sp),
                    color = NovaColors.Text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    dish.description,
                    style = TextStyle(fontFamily = Inter, fontSize = 10.5.sp),
                    color = NovaColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                Row(Modifier.height(27.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (dish.available) price else stringResource(R.string.pair_unavailable),
                        Modifier.weight(1f),
                        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
                        color = if (dish.available) NovaColors.Text else NovaColors.Error,
                        maxLines = 1,
                    )
                    // Decorative: OK on the card adds the dish.
                    if (dish.available) PlusBadge()
                }
            }
        }
        if (qty > 0) {
            Text(
                "×$qty",
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(NovaColors.Background.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
                color = Color.White,
            )
        }
    }
}

@Composable
private fun PlusBadge() {
    Box(Modifier.size(27.dp).background(Accent, CircleShape), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(10.dp)) {
            val stroke = 2.dp.toPx()
            drawLine(NovaColors.Background, Offset(0f, center.y), Offset(size.width, center.y), stroke, StrokeCap.Round)
            drawLine(NovaColors.Background, Offset(center.x, 0f), Offset(center.x, size.height), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun CartLine(dish: Dish, qty: Int, price: String, onLess: () -> Unit, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // The name may wrap to a second line; the quantity sits after it and is never cut off.
            Row(verticalAlignment = Alignment.Bottom) {
                val style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 15.sp)
                Text(dish.name, Modifier.weight(1f, fill = false), style = style, color = NovaColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(" ×$qty", style = style, color = NovaColors.Text, maxLines = 1, softWrap = false)
            }
            Text(price, style = TextStyle(fontFamily = Inter, fontSize = 12.sp), color = NovaColors.TextOnSky, maxLines = 1)
        }
        Spacer(Modifier.width(6.dp))
        QtyButton(plus = false, description = stringResource(R.string.room_less), onClick = onLess)
        Spacer(Modifier.width(6.dp))
        QtyButton(plus = true, description = stringResource(R.string.room_more), onClick = onMore)
    }
}

@Composable
private fun QtyButton(plus: Boolean, description: String, onClick: () -> Unit) {
    NovaTile(
        onClick = onClick,
        modifier = Modifier.size(27.dp).semantics { contentDescription = description },
        shape = CircleShape,
        color = ButtonFill,
        idleBorderColor = ButtonBorder,
    ) {
        Canvas(Modifier.size(10.dp).align(Alignment.Center)) {
            val stroke = 2.dp.toPx()
            drawLine(NovaColors.Text, Offset(0f, center.y), Offset(size.width, center.y), stroke, StrokeCap.Round)
            if (plus) drawLine(NovaColors.Text, Offset(center.x, 0f), Offset(center.x, size.height), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun NoticeOverlay(notice: Notice, onDismiss: () -> Unit) {
    val ok = remember { FocusRequester() }
    LaunchedEffect(notice) { ok.requestFocus() }
    BackHandler(onBack = onDismiss)
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxSize().background(NovaColors.Background.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(440.dp).background(NovaColors.Surface, shape).border(1.dp, NovaColors.Border, shape).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(notice.title, style = MaterialTheme.typography.headlineMedium, color = NovaColors.Text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            // shortcut: very long orders are cut at 10 lines, add a scrollable list if menus grow.
            Text(
                notice.text,
                style = MaterialTheme.typography.bodyMedium,
                color = NovaColors.TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(22.dp))
            AccentButton(
                stringResource(R.string.room_ok),
                onClick = onDismiss,
                // The panes stay composed underneath: keep D-pad focus inside the overlay.
                modifier = Modifier.width(180.dp).focusRequester(ok).focusProperties {
                    up = FocusRequester.Cancel
                    down = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                },
            )
        }
    }
}

/** The webhook body: {room, guest, items:[{id,name,quantity,price}], total, currency, createdAt (ISO-8601 UTC)}. */
internal fun orderJson(room: String, guest: String, items: List<Pair<Dish, Int>>, currency: String, createdAt: Long): String {
    val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    return JSONObject()
        .put("room", room)
        .put("guest", guest)
        .put("items", JSONArray(items.map { (dish, qty) ->
            JSONObject().put("id", dish.id).put("name", dish.name).put("quantity", qty).put("price", dish.price)
        }))
        .put("total", items.sumOf { (dish, qty) -> dish.price * qty })
        .put("currency", currency)
        .put("createdAt", iso.format(Date(createdAt)))
        .toString()
}
