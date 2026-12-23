package com.krishnagoldshop.calculator

import android.app.DatePickerDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.Period
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private val Navy = Color(0xFF102C50)
private val Gold = Color(0xFFD6A843)

data class Customer(
    val id: Int,
    val name: String,
    val phone: String,
    val principal: Double,
    val startDate: Long,
    val endDate: Long,
    val days: Int,
    val months: Int,
    val interest: Double,
    val total: Double,
    val calculationOption: Int = 1,
    val rateUsed: Double = 2.0
)

// INTEREST RATE & SETTINGS PREFERENCES

object InterestRatePrefs {
    private const val PREF_NAME = "interest_rates_opt_v5"
    private const val KEY_RATE_FIRST = "rate_first"
    private const val KEY_RATE_AFTER = "rate_after"
    private const val KEY_CALC_OPTION = "calc_option"
    private const val KEY_ALLOW_FRACTIONAL = "allow_fractional"

    data class Settings(
        val rateFirst: Double,
        val rateAfter: Double,
        val calculationOption: Int,
        val allowFractional: Boolean
    )

    fun getSettings(context: Context): Settings {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val rateFirst = prefs.getFloat(KEY_RATE_FIRST, 2.0f).toDouble() // Default ₹2.0 per ₹100 / month
        val rateAfter = prefs.getFloat(KEY_RATE_AFTER, 2.25f).toDouble() // Default ₹2.25 per ₹100 / month
        val option = prefs.getInt(KEY_CALC_OPTION, 1) // Default Option 1 (Simple)
        val allowFractional = prefs.getBoolean(KEY_ALLOW_FRACTIONAL, true) // Default ON
        return Settings(rateFirst, rateAfter, option, allowFractional)
    }

    fun saveSettings(context: Context, rateFirst: Double, rateAfter: Double, option: Int, allowFractional: Boolean) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putFloat(KEY_RATE_FIRST, rateFirst.toFloat())
            .putFloat(KEY_RATE_AFTER, rateAfter.toFloat())
            .putInt(KEY_CALC_OPTION, option)
            .putBoolean(KEY_ALLOW_FRACTIONAL, allowFractional)
            .apply()
    }
}

// DATABASE

class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "KrishnaGold.db", null, 4) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE customers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                phone TEXT,
                principal REAL NOT NULL,
                startDate INTEGER NOT NULL,
                endDate INTEGER NOT NULL,
                days INTEGER NOT NULL,
                months INTEGER NOT NULL,
                interest REAL NOT NULL,
                total REAL NOT NULL,
                calculationOption INTEGER DEFAULT 1,
                rateUsed REAL DEFAULT 2.0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(
        db: SQLiteDatabase,
        oldVersion: Int,
        newVersion: Int
    ) {
        if (oldVersion < 2) {
            try { db.execSQL("ALTER TABLE customers ADD COLUMN calculationOption INTEGER DEFAULT 1") } catch (_: Exception) {}
        }
        if (oldVersion < 3) {
            try { db.execSQL("ALTER TABLE customers ADD COLUMN endDate INTEGER DEFAULT 0") } catch (_: Exception) {}
        }
        if (oldVersion < 4) {
            try { db.execSQL("ALTER TABLE customers ADD COLUMN rateUsed REAL DEFAULT 2.0") } catch (_: Exception) {}
        }
    }

    fun saveCustomer(customer: Customer): Boolean {
        val values = ContentValues().apply {
            put("name", customer.name)
            put("phone", customer.phone)
            put("principal", customer.principal)
            put("startDate", customer.startDate)
            put("endDate", customer.endDate)
            put("days", customer.days)
            put("months", customer.months)
            put("interest", customer.interest)
            put("total", customer.total)
            put("calculationOption", customer.calculationOption)
            put("rateUsed", customer.rateUsed)
        }

        return writableDatabase.insert(
            "customers", null, values
        ) != -1L
    }

    fun getCustomers(): List<Customer> {
        val result = mutableListOf<Customer>()

        val cursor = readableDatabase.rawQuery(
            "SELECT * FROM customers ORDER BY id DESC",
            null
        )

        cursor.use {
            val optCol = it.getColumnIndex("calculationOption")
            val endCol = it.getColumnIndex("endDate")
            val rateCol = it.getColumnIndex("rateUsed")
            while (it.moveToNext()) {
                val option = if (optCol != -1) it.getInt(optCol) else 1
                val endDateVal = if (endCol != -1) it.getLong(endCol) else it.getLong(4)
                val rateVal = if (rateCol != -1) it.getDouble(rateCol) else 2.0
                result.add(
                    Customer(
                        id = it.getInt(0),
                        name = it.getString(1),
                        phone = it.getString(2) ?: "",
                        principal = it.getDouble(3),
                        startDate = it.getLong(4),
                        endDate = endDateVal,
                        days = it.getInt(5),
                        months = it.getInt(6),
                        interest = it.getDouble(7),
                        total = it.getDouble(8),
                        calculationOption = option,
                        rateUsed = rateVal
                    )
                )
            }
        }

        return result
    }

    fun deleteCustomer(id: Int) {
        writableDatabase.delete(
            "customers",
            "id = ?",
            arrayOf(id.toString())
        )
    }
}

// MAIN ACTIVITY

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = DatabaseHelper(applicationContext)

        setContent {
            MaterialTheme {
                GoldShopApp(database)
            }
        }
    }
}

// DATE & DURATION FUNCTIONS

fun dateMillis(year: Int, month: Int, day: Int): Long {
    val calendar = Calendar.getInstance(
        TimeZone.getTimeZone("UTC")
    )

    calendar.clear()
    calendar.set(year, month, day, 0, 0, 0)

    return calendar.timeInMillis
}

fun todayMillis(): Long {
    val calendar = Calendar.getInstance()

    return dateMillis(
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    )
}

fun formatDate(millis: Long): String {
    val formatter = SimpleDateFormat(
        "dd-MM-yyyy",
        Locale.getDefault()
    )

    formatter.timeZone = TimeZone.getTimeZone("UTC")

    return formatter.format(millis)
}

data class LoanDuration(
    val totalDays: Int,
    val years: Int,
    val months: Int,
    val days: Int,
    val completedMonths: Int,
    val remainingDays: Int
)

fun calculateLoanDuration(startDateMillis: Long, endDateMillis: Long): LoanDuration {
    val start = Instant.ofEpochMilli(startDateMillis).atZone(ZoneId.of("UTC")).toLocalDate()
    val end = Instant.ofEpochMilli(endDateMillis).atZone(ZoneId.of("UTC")).toLocalDate()

    if (end.isBefore(start)) {
        return LoanDuration(1, 0, 0, 0, 0, 0)
    }

    val daysBetween = ChronoUnit.DAYS.between(start, end).toInt()
    val totalDays = if (daysBetween == 0) 1 else daysBetween

    val period = Period.between(start, end)
    val years = period.years
    val months = period.months
    val days = period.days

    val completedMonths = (years * 12) + months

    return LoanDuration(totalDays, years, months, days, completedMonths, days)
}

// INTEREST CALCULATION LOGIC

fun calculateInterest(
    principal: Double,
    duration: LoanDuration,
    rate: Double,
    option: Int
): Double {
    val pUnits = principal / 100.0
    val remFraction = duration.remainingDays.toDouble() / 30.0

    if (option == 1) {
        // Simple Interest: rate per ₹100 per month across total months (completed + remaining days)
        val totalMonths = duration.completedMonths + remFraction
        return BigDecimal(pUnits * rate * totalMonths)
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()
    } else {
        // Compound Interest: Compounding every completed 12 months starting from month 13 onwards
        var currentPrincipal = principal
        var remainingMonthsToCompound = duration.completedMonths

        while (remainingMonthsToCompound > 0) {
            val monthsInBlock = minOf(remainingMonthsToCompound, 12)
            val units = currentPrincipal / 100.0
            val blockInterest = units * rate * monthsInBlock
            currentPrincipal += blockInterest
            remainingMonthsToCompound -= monthsInBlock
        }

        // Remaining days on the final updated principal
        val finalUnits = currentPrincipal / 100.0
        val finalInterest = finalUnits * rate * remFraction
        currentPrincipal += finalInterest

        val totalInterest = currentPrincipal - principal
        return BigDecimal(totalInterest)
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()
    }
}

fun money(value: Double): String {
    return "₹" + String.format(
        Locale.US,
        "%,.2f",
        value
    )
}

// APPLICATION UI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoldShopApp(db: DatabaseHelper) {

    val context = LocalContext.current

    var settings by remember { mutableStateOf(InterestRatePrefs.getSettings(context)) }

    var customerName by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }

    var startDate by remember {
        mutableLongStateOf(todayMillis())
    }

    var endDate by remember {
        mutableLongStateOf(todayMillis())
    }

    var result by remember {
        mutableStateOf<Customer?>(null)
    }

    var history by remember {
        mutableStateOf(db.getCustomers())
    }

    var showHistory by remember {
        mutableStateOf(false)
    }

    var showSettings by remember {
        mutableStateOf(false)
    }

    var rateFirstInput by remember { mutableStateOf(settings.rateFirst.toString()) }
    var rateAfterInput by remember { mutableStateOf(settings.rateAfter.toString()) }
    var calculationOption by remember { mutableIntStateOf(settings.calculationOption) }
    var allowFractional by remember { mutableStateOf(settings.allowFractional) }

    // Active rate selection (2.0 or 2.25 or custom) initialized to rateFirst
    var activeRate by remember { mutableDoubleStateOf(settings.rateFirst) }

    var settingsMessage by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    fun resetCalculator() {
        customerName = ""
        amount = ""
        startDate = todayMillis()
        endDate = todayMillis()
        result = null
        message = ""
    }

    Scaffold(
        containerColor = Color(0xFFF5F6FA),

        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "KRISHNA GOLD SHOP",
                            color = Navy,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "INTRUST CALCULATOR",
                            color = Gold,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                actions = {
                    // History Icon Button
                    IconButton(onClick = {
                        showHistory = !showHistory
                        showSettings = false
                        message = ""
                        if (showHistory) {
                            history = db.getCustomers()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "History",
                            tint = Navy
                        )
                    }

                    // Settings Icon Button (Three dots / MoreVert)
                    IconButton(onClick = {
                        showSettings = !showSettings
                        showHistory = false
                        message = ""
                        if (showSettings) {
                            rateFirstInput = settings.rateFirst.toString()
                            rateAfterInput = settings.rateAfter.toString()
                            calculationOption = settings.calculationOption
                            allowFractional = settings.allowFractional
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Settings",
                            tint = Navy
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFFF5F6FA)
                )
            )
        }

    ) { padding ->

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),

            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            if (showSettings) {

                Text(
                    "SETTINGS",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "Default Interest Rates (₹ per ₹100 per month):",
                    style = MaterialTheme.typography.bodyMedium
                )

                OutlinedTextField(
                    value = rateFirstInput,
                    onValueChange = { rateFirstInput = it },
                    label = { Text("Rate Option A (Default: 2.0)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )

                OutlinedTextField(
                    value = rateAfterInput,
                    onValueChange = { rateAfterInput = it },
                    label = { Text("Rate Option B (Default: 2.25)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Fractional Amount Setting Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Allow Fractional Amount",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Navy
                        )
                        Text(
                            if (allowFractional) "ON: Allow decimal amounts (e.g. ₹1000.50)" else "OFF: Whole numbers only (e.g. ₹1000)",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    Switch(
                        checked = allowFractional,
                        onCheckedChange = { allowFractional = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Gold,
                            checkedTrackColor = Navy,
                            uncheckedThumbColor = Navy,
                            uncheckedTrackColor = Color.LightGray
                        )
                    )
                }

                if (settingsMessage.isNotEmpty()) {
                    Text(
                        settingsMessage,
                        color = Navy,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        val rf = rateFirstInput.toDoubleOrNull()
                        val ra = rateAfterInput.toDoubleOrNull()
                        if ((rf != null && rf >= 0) && (ra != null && ra >= 0)) {
                            InterestRatePrefs.saveSettings(context, rf, ra, calculationOption, allowFractional)
                            settings = InterestRatePrefs.Settings(rf, ra, calculationOption, allowFractional)
                            activeRate = rf
                            settingsMessage = "Settings saved successfully!"
                        } else {
                            settingsMessage = "Please enter valid numeric rates."
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Navy
                    )
                ) {
                    Text("SAVE SETTINGS")
                }

                OutlinedButton(
                    onClick = {
                        showSettings = false
                        settingsMessage = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("BACK TO CALCULATOR")
                }

            } else if (showHistory) {

                Text(
                    "CUSTOMER HISTORY",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                if (history.isEmpty()) {
                    Text("No customer records found.")
                }

                history.forEach { customer ->

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = Color.White
                        )
                    ) {

                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(6.dp)
                        ) {

                            Text(
                                customer.name.ifBlank { "Customer" },
                                fontWeight = FontWeight.Bold,
                                color = Navy
                            )

                            val duration = calculateLoanDuration(customer.startDate, customer.endDate)
                            Text("Principal: ${money(customer.principal)}")
                            Text("Start Date: ${formatDate(customer.startDate)} | End Date: ${formatDate(customer.endDate)}")
                            Text("Duration: ${duration.years} Years ${duration.months} Months ${duration.days} Days")
                            Text("Method: ${if (customer.calculationOption == 2) "Compound Interest" else "Simple Interest"} (@ ₹${customer.rateUsed}/₹100/mo)")
                            Text("Interest: ${money(customer.interest)}")

                            Text(
                                "Total Payable: ${money(customer.total)}",
                                fontWeight = FontWeight.Bold
                            )

                            TextButton(
                                onClick = {
                                    db.deleteCustomer(customer.id)
                                    history = db.getCustomers()
                                }
                            ) {
                                Text(
                                    "DELETE CUSTOMER",
                                    color = Color.Red
                                )
                            }
                        }
                    }
                }

            } else {

                // CUSTOMER DETAILS

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "CUSTOMER DETAILS",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    // TOGGLES ROW (2 / 2.25 toggle AND Simple / Compound toggle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Rate Toggle (2 / 2.25)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Rate: ₹${if (activeRate == settings.rateAfter) settings.rateAfter else settings.rateFirst}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = Navy
                            )
                            Switch(
                                checked = activeRate == settings.rateAfter,
                                onCheckedChange = { isRateB ->
                                    activeRate = if (isRateB) settings.rateAfter else settings.rateFirst
                                    result = null
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Gold,
                                    checkedTrackColor = Navy,
                                    uncheckedThumbColor = Navy,
                                    uncheckedTrackColor = Color.LightGray
                                )
                            )
                        }

                        // Method Toggle (Simple / Compound)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                if (calculationOption == 2) "Compound" else "Simple",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = Navy
                            )
                            Switch(
                                checked = calculationOption == 2,
                                onCheckedChange = { isCompound ->
                                    calculationOption = if (isCompound) 2 else 1
                                    InterestRatePrefs.saveSettings(context, settings.rateFirst, settings.rateAfter, calculationOption, settings.allowFractional)
                                    settings = InterestRatePrefs.Settings(settings.rateFirst, settings.rateAfter, calculationOption, settings.allowFractional)
                                    result = null
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Gold,
                                    checkedTrackColor = Navy,
                                    uncheckedThumbColor = Navy,
                                    uncheckedTrackColor = Color.LightGray
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        customerName = it
                        result = null
                    },
                    label = { Text("Customer Name (Optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = amount,
                    onValueChange = { input ->
                        if (settings.allowFractional) {
                            if (input.count { it == '.' } <= 1 && input.all { it.isDigit() || it == '.' }) {
                                amount = input
                                result = null
                            }
                        } else {
                            if (input.all { it.isDigit() }) {
                                amount = input
                                result = null
                            }
                        }
                    },
                    label = { Text(if (settings.allowFractional) "Principal Amount (₹)" else "Principal Amount (₹ - Whole Numbers Only)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (settings.allowFractional) KeyboardType.Decimal else KeyboardType.Number
                    )
                )

                // LOAN START DATE

                OutlinedButton(
                    onClick = {

                        val calendar = Calendar.getInstance()
                        calendar.timeInMillis = startDate

                        DatePickerDialog(
                            context,

                            { _, year, month, day ->

                                startDate = dateMillis(
                                    year,
                                    month,
                                    day
                                )

                                result = null
                                message = ""
                            },

                            calendar.get(Calendar.YEAR),
                            calendar.get(Calendar.MONTH),
                            calendar.get(Calendar.DAY_OF_MONTH)

                        ).show()
                    },

                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "LOAN START DATE: ${formatDate(startDate)}"
                    )
                }

                // LOAN END DATE

                OutlinedButton(
                    onClick = {

                        val calendar = Calendar.getInstance()
                        calendar.timeInMillis = endDate

                        DatePickerDialog(
                            context,

                            { _, year, month, day ->

                                endDate = dateMillis(
                                    year,
                                    month,
                                    day
                                )

                                result = null
                                message = ""
                            },

                            calendar.get(Calendar.YEAR),
                            calendar.get(Calendar.MONTH),
                            calendar.get(Calendar.DAY_OF_MONTH)

                        ).show()
                    },

                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "LOAN END DATE: ${formatDate(endDate)}"
                    )
                }

                if (message.isNotEmpty()) {
                    Text(
                        message,
                        color = Navy,
                        fontWeight = FontWeight.Bold
                    )
                }

                // CALCULATE BUTTON

                Button(
                    onClick = {

                        message = ""
                        result = null

                        val principal = amount.toDoubleOrNull()

                        when {

                            principal == null ||
                                    !principal.isFinite() ||
                                    principal <= 0 -> {

                                message = "Enter a valid principal amount"
                            }

                            endDate < startDate -> {
                                message = "End date cannot be earlier than start date"
                            }

                            else -> {

                                val duration = calculateLoanDuration(startDate, endDate)
                                val interest = calculateInterest(
                                    principal,
                                    duration,
                                    activeRate,
                                    calculationOption
                                )

                                val nameToSave = customerName.trim().ifBlank { "Customer" }

                                result = Customer(
                                    id = 0,
                                    name = nameToSave,
                                    phone = "",
                                    principal = principal,
                                    startDate = startDate,
                                    endDate = endDate,
                                    days = duration.totalDays,
                                    months = duration.completedMonths,
                                    interest = interest,
                                    total = principal + interest,
                                    calculationOption = calculationOption,
                                    rateUsed = activeRate
                                )
                            }
                        }
                    },

                    modifier = Modifier.fillMaxWidth(),

                    colors = ButtonDefaults.buttonColors(
                        containerColor = Navy
                    )
                ) {
                    Text("CALCULATE INTEREST")
                }

                // RESULT RECEIPT

                result?.let { customer ->

                    val duration = calculateLoanDuration(customer.startDate, customer.endDate)
                    val currentDateStr = formatDate(todayMillis())
                    val startDateStr = formatDate(customer.startDate)

                    val receiptText = """
                        GOLD – INTEREST RECEIPT

                        Customer Name: ${customer.name}
                        Date: $currentDateStr
                        Loan Start Date: $startDateStr
                        Duration: ${duration.years} Years ${duration.months} Months ${duration.days} Days
                        Principal: ${money(customer.principal)}
                        Interest: ${money(customer.interest)}
                        Total Payable: ${money(customer.total)}
                    """.trimIndent()

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = Color.White
                        )
                    ) {

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(10.dp)
                        ) {

                            Text(
                                "INTEREST RECEIPT",
                                color = Gold,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )

                            Text("KRISHNA GOLD SHOP")
                            Text("Duration: ${duration.years} Years ${duration.months} Months ${duration.days} Days")
                            Text("Principal: ${money(customer.principal)}")
                            Text("Interest: ${money(customer.interest)}")
                            Text(
                                "Total Payable: ${money(customer.total)}",
                                color = Navy,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )

                            // SHARE BUTTON
                            Button(
                                onClick = {
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, receiptText)
                                        type = "text/plain"
                                    }
                                    val shareIntent = Intent.createChooser(sendIntent, null)
                                    context.startActivity(shareIntent)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Navy
                                )
                            ) {
                                Text("SHARE RECEIPT")
                            }

                            // SAVE BUTTON
                            Button(
                                onClick = {

                                    val saved = db.saveCustomer(customer)

                                    if (saved) {
                                        history = db.getCustomers()
                                        result = null
                                        message = "Customer saved successfully!"
                                    } else {
                                        message = "Unable to save customer"
                                    }
                                },

                                modifier = Modifier.fillMaxWidth(),

                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Gold
                                )
                            ) {
                                Text(
                                    "SAVE CUSTOMER",
                                    color = Color.Black
                                )
                            }
                        }
                    }
                }

                // RESET BUTTON

                OutlinedButton(
                    onClick = {
                        resetCalculator()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("RESET")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
