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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.Dish
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import androidx.compose.ui.platform.LocalContext
import com.novaos.launcher.HotelSession
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun RoomServiceScreen(config: HotelConfig) {
    ScreenScaffold(stringResource(R.string.room_title)) {
        if (config.roomService.categories.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.room_empty), style = MaterialTheme.typography.headlineSmall, color = NovaColors.TextSecondary)
            }
        } else {
            RoomService(config)
        }
    }
}

private class Notice(val title: String, val text: String)

@Composable
private fun RoomService(config: HotelConfig) {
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
    val canOrder = lines.isNotEmpty() && !sending && lines.all { it.available } && lines.size == cart.size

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

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Plain Column, not lazy: every category stays composed, so its FocusRequester is always attached.
            Column(
                Modifier.width(170.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                menu.categories.forEachIndexed { i, category ->
                    val isSelected = i == selected
                    NovaTile(
                        onClick = { selected = i },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .focusRequester(categoryFocus[i])
                            .onFocusChanged { if (it.isFocused) selected = i },
                        color = if (isSelected) Accent.copy(alpha = 0.22f) else NovaColors.Surface,
                    ) {
                        Text(
                            category.name,
                            Modifier.align(Alignment.CenterStart).padding(horizontal = 14.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isSelected) NovaColors.Text else NovaColors.TextSecondary,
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
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(menu.categories[selected].items) { i, dish ->
                        DishCard(
                            dish = dish,
                            qty = cart[dish.id] ?: 0,
                            price = price(dish.price),
                            // start, not left: in RTL (Arabic) the categories are on the right.
                            modifier = Modifier.focusProperties { if (i % 3 == 0) start = back },
                            onClick = { update(dish, 1) },
                        )
                    }
                }
            }

            val panel = RoundedCornerShape(18.dp)
            Column(
                Modifier
                    .width(250.dp)
                    .fillMaxHeight()
                    .background(NovaColors.Surface, panel)
                    .border(1.dp, NovaColors.Border, panel)
                    .padding(14.dp),
            ) {
                Text(stringResource(R.string.room_cart), style = MaterialTheme.typography.titleLarge, color = NovaColors.Text)
                if (lines.isEmpty()) {
                    Text(
                        stringResource(R.string.room_cart_empty),
                        Modifier.weight(1f).padding(top = 10.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NovaColors.TextTertiary,
                    )
                } else {
                    LazyColumn(
                        Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(lines, key = { it.id }) { dish ->
                            CartLine(
                                dish = dish,
                                qtyPrice = stringResource(R.string.room_qty_price, cart[dish.id] ?: 0, price(dish.price)),
                                onLess = {
                                    if (cart[dish.id] == 1) orderFocus.requestFocus()
                                    update(dish, -1)
                                },
                                onMore = { update(dish, 1) },
                            )
                        }
                    }
                }
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.room_total), style = MaterialTheme.typography.titleMedium, color = NovaColors.TextSecondary)
                    Spacer(Modifier.weight(1f))
                    Text(price(total), style = MaterialTheme.typography.titleMedium, color = NovaColors.Text)
                }
                NovaTile(
                    onClick = { submit() },
                    modifier = Modifier.fillMaxWidth().height(50.dp).focusRequester(orderFocus),
                    color = if (canOrder) Accent else NovaColors.SurfaceHigh,
                ) {
                    Text(
                        stringResource(if (sending) R.string.room_sending else R.string.room_order),
                        Modifier.align(Alignment.Center),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (canOrder) NovaColors.Text else NovaColors.TextTertiary,
                    )
                }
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

@Composable
private fun DishCard(dish: Dish, qty: Int, price: String, modifier: Modifier, onClick: () -> Unit) {
    NovaTile(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Column {
            val image = rememberAssetBitmap(dish.image)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(NovaColors.SurfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (image != null) {
                    Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Text(dish.name.take(1), style = MaterialTheme.typography.headlineLarge, color = NovaColors.TextTertiary)
                }
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                // Fixed line counts keep every card the same height.
                Text(
                    dish.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = NovaColors.Text,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    dish.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(if (dish.available) price else stringResource(R.string.pair_unavailable), style = MaterialTheme.typography.labelLarge, color = if (dish.available) NovaColors.Text else NovaColors.Error, maxLines = 1)
            }
        }
        if (qty > 0) {
            Text(
                qty.toString(),
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Accent, RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelLarge,
                color = NovaColors.Text,
            )
        }
    }
}

@Composable
private fun CartLine(dish: Dish, qtyPrice: String, onLess: () -> Unit, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(dish.name, style = MaterialTheme.typography.titleSmall, color = NovaColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(qtyPrice, style = MaterialTheme.typography.bodySmall, color = NovaColors.TextSecondary, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        QtyButton(plus = false, description = stringResource(R.string.room_less), onClick = onLess)
        Spacer(Modifier.width(8.dp))
        QtyButton(plus = true, description = stringResource(R.string.room_more), onClick = onMore)
    }
}

@Composable
private fun QtyButton(plus: Boolean, description: String, onClick: () -> Unit) {
    NovaTile(
        onClick = onClick,
        modifier = Modifier.size(32.dp).semantics { contentDescription = description },
        shape = RoundedCornerShape(14.dp),
        color = NovaColors.SurfaceHigh,
    ) {
        Canvas(Modifier.size(12.dp).align(Alignment.Center)) {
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
            NovaTile(
                onClick = onDismiss,
                // The panes stay composed underneath: keep D-pad focus inside the overlay.
                modifier = Modifier.width(180.dp).height(48.dp).focusRequester(ok).focusProperties {
                    up = FocusRequester.Cancel
                    down = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                },
                color = Accent,
            ) {
                Text(stringResource(R.string.room_ok), Modifier.align(Alignment.Center), style = MaterialTheme.typography.titleMedium, color = NovaColors.Text)
            }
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
