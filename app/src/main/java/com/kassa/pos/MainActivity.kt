package com.kassa.pos

import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {
    private lateinit var db: KassaDb
    private lateinit var body: LinearLayout
    private lateinit var tabs: LinearLayout
    private val money = NumberFormat.getNumberInstance(Locale("ru", "KZ"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = KassaDb(this)
        buildShell()
        showSales()
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF7F8FA.toInt())
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(12))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        top.addView(TextView(this).apply {
            text = "КАССА"
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFF111827.toInt())
        })
        top.addView(TextView(this).apply {
            text = "Офлайн • данные хранятся на телефоне"
            textSize = 13f
            setTextColor(0xFF6B7280.toInt())
        })

        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val scroll = ScrollView(this).apply { addView(body) }
        tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(8))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        addTab("Продажа") { showSales() }
        addTab("История") { showHistory() }
        addTab("Отчёт") { showReport() }

        root.addView(top)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(tabs)
        setContentView(root)
    }

    private fun addTab(label: String, click: () -> Unit) {
        tabs.addView(Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setOnClickListener { click() }
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
    }

    private fun clearBody(title: String, subtitle: String? = null) {
        body.removeAllViews()
        body.addView(TextView(this).apply {
            text = title
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFF111827.toInt())
        })
        if (subtitle != null) body.addView(TextView(this).apply {
            text = subtitle
            textSize = 14f
            setTextColor(0xFF6B7280.toInt())
            setPadding(0, dp(4), 0, dp(14))
        })
    }

    private fun showSales() {
        val s = shiftRange()
        clearBody("Продажа", "Смена: ${dateTime(s.first)} → ${dateTime(s.second)}")
        val summary = db.summary(s.first, s.second)
        body.addView(card("Текущая смена", "${summary.count} продаж • ${cash(summary.total)} ₸\nНаличные: ${cash(summary.cash)} ₸   Банк: ${cash(summary.bank)} ₸"))

        val amount = EditText(this).apply {
            hint = "Сумма, ₸"
            textSize = 28f
            gravity = Gravity.CENTER
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setPadding(dp(12), dp(18), dp(12), dp(18))
        }
        body.addView(amount)
        val quick = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(5000, 10000, 15000, 20000).forEach { v ->
            quick.addView(Button(this).apply {
                text = cash(v.toDouble())
                isAllCaps = false
                setOnClickListener { amount.setText(v.toString()) }
            }, LinearLayout.LayoutParams(0, dp(50), 1f))
        }
        body.addView(quick)

        val name = EditText(this).apply { hint = "Комментарий (необязательно)" }
        body.addView(name)

        val pay = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cashBtn = Button(this).apply { text = "💵 Наличные"; isAllCaps = false }
        val bankBtn = Button(this).apply { text = "💳 Банк"; isAllCaps = false }
        cashBtn.setOnClickListener { saveSale(amount, name, "CASH") }
        bankBtn.setOnClickListener { saveSale(amount, name, "BANK") }
        pay.addView(cashBtn, LinearLayout.LayoutParams(0, dp(58), 1f))
        pay.addView(bankBtn, LinearLayout.LayoutParams(0, dp(58), 1f))
        body.addView(pay)

        body.addView(section("Последние продажи"))
        val recent = db.sales(s.first, s.second, 8)
        if (recent.isEmpty()) body.addView(muted("Продаж пока нет"))
        recent.forEach { sale ->
            body.addView(card(sale.title.ifBlank { "Продажа" }, "${timeOnly(sale.ts)} • ${if (sale.payment == "CASH") "Наличные" else "Банк"} • ${cash(sale.amount)} ₸"))
        }
    }

    private fun saveSale(amount: EditText, name: EditText, payment: String) {
        val a = amount.text.toString().replace(',', '.').toDoubleOrNull()
        if (a == null || a <= 0) {
            Toast.makeText(this, "Введите сумму", Toast.LENGTH_SHORT).show(); return
        }
        db.addSale(name.text.toString().trim(), a, payment)
        Toast.makeText(this, "Продажа добавлена", Toast.LENGTH_SHORT).show()
        showSales()
    }

    private fun showHistory() {
        clearBody("История", "Все сохранённые продажи")
        val all = db.sales(0, Long.MAX_VALUE, 100)
        if (all.isEmpty()) body.addView(muted("История пустая"))
        all.forEach { sale ->
            body.addView(card(sale.title.ifBlank { "Продажа" }, "${dateTime(sale.ts)} • ${if (sale.payment == "CASH") "Наличные" else "Банк"}\n${cash(sale.amount)} ₸"))
        }
    }

    private fun showReport() {
        val s = shiftRange(); val sum = db.summary(s.first, s.second)
        clearBody("Отчёт смены", "${dateTime(s.first)} → ${dateTime(s.second)}")
        body.addView(card("Продажи", sum.count.toString()))
        body.addView(card("Общая сумма", "${cash(sum.total)} ₸"))
        body.addView(card("Наличные", "${cash(sum.cash)} ₸"))
        body.addView(card("Банк", "${cash(sum.bank)} ₸"))
        body.addView(Button(this).apply {
            text = "ЗАКРЫТЬ СМЕНУ"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle("Закрыть смену?")
                    .setMessage("Продажи останутся в истории. Начнётся новая смена с текущего времени.")
                    .setPositiveButton("Закрыть") { _, _ ->
                        getSharedPreferences("kassa", MODE_PRIVATE).edit().putLong("manual_shift_start", System.currentTimeMillis()).apply()
                        Toast.makeText(this@MainActivity, "Смена закрыта", Toast.LENGTH_SHORT).show(); showReport()
                    }.setNegativeButton("Отмена", null).show()
            }
        })
    }

    private fun shiftRange(): Pair<Long, Long> {
        val now = Calendar.getInstance()
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (now.before(this)) add(Calendar.DAY_OF_YEAR, -1)
        }
        val scheduledStart = start.timeInMillis
        val manual = getSharedPreferences("kassa", MODE_PRIVATE).getLong("manual_shift_start", 0L)
        val actualStart = if (manual > scheduledStart && manual <= now.timeInMillis) manual else scheduledStart
        val end = Calendar.getInstance().apply { timeInMillis = scheduledStart; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        return Pair(actualStart, end)
    }

    private fun card(title: String, value: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        setBackgroundColor(0xFFFFFFFF.toInt())
        val lp = LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(6), 0, dp(6)); layoutParams = lp
        addView(TextView(this@MainActivity).apply { text = title; textSize = 16f; setTypeface(typeface, Typeface.BOLD); setTextColor(0xFF111827.toInt()) })
        addView(TextView(this@MainActivity).apply { text = value; textSize = 15f; setTextColor(0xFF4B5563.toInt()); setPadding(0, dp(4), 0, 0) })
    }

    private fun section(text: String) = TextView(this).apply { this.text = text; textSize = 18f; setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(22), 0, dp(6)) }
    private fun muted(text: String) = TextView(this).apply { this.text = text; textSize = 14f; setTextColor(0xFF6B7280.toInt()); gravity = Gravity.CENTER; setPadding(0, dp(24), 0, dp(24)) }
    private fun cash(v: Double) = money.format(v)
    private fun dateTime(ts: Long) = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(ts))
    private fun timeOnly(ts: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}

data class Sale(val id: Long, val title: String, val amount: Double, val payment: String, val ts: Long)
data class Summary(val count: Int, val total: Double, val cash: Double, val bank: Double)

class KassaDb(context: Context) : SQLiteOpenHelper(context, "kassa.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE sales(id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT NOT NULL,amount REAL NOT NULL,payment TEXT NOT NULL,ts INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("DROP TABLE IF EXISTS products")
    }

    fun addSale(title: String, amount: Double, payment: String) {
        writableDatabase.insert("sales", null, ContentValues().apply {
            put("title", title); put("amount", amount); put("payment", payment); put("ts", System.currentTimeMillis())
        })
    }

    fun sales(from: Long, to: Long, limit: Int): List<Sale> {
        val out = mutableListOf<Sale>()
        readableDatabase.rawQuery("SELECT id,title,amount,payment,ts FROM sales WHERE ts>=? AND ts<? ORDER BY ts DESC LIMIT ?", arrayOf(from.toString(), to.toString(), limit.toString())).use { c ->
            while (c.moveToNext()) out += Sale(c.getLong(0), c.getString(1), c.getDouble(2), c.getString(3), c.getLong(4))
        }
        return out
    }

    fun summary(from: Long, to: Long): Summary {
        var count = 0; var total = 0.0; var cash = 0.0; var bank = 0.0
        readableDatabase.rawQuery("SELECT payment,amount FROM sales WHERE ts>=? AND ts<?", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                count++; val p = c.getString(0); val a = c.getDouble(1); total += a
                if (p == "CASH") cash += a else bank += a
            }
        }
        return Summary(count, total, cash, bank)
    }
}
