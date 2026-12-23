
package com.krishnagoldshop.calculator

import android.app.DatePickerDialog
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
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
    val days: Int,
    val months: Int,
    val interest: Double,
    val total: Double
)

// DATABASE

class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "KrishnaGold.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE customers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                phone TEXT,
                principal REAL NOT NULL,
                startDate INTEGER NOT NULL,
                days INTEGER NOT NULL,
                months INTEGER NOT NULL,
                interest REAL NOT NULL,
                total REAL NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(
        db: SQLiteDatabase,
        oldVersion: Int,
        newVersion: Int
    ) {
        // No database upgrade needed in version 1.
    }

    fun saveCustomer(customer: Customer): Boolean {
        val values = ContentValues().apply {
            put("name", customer.name)
            put("phone", customer.phone)
            put("principal", customer.principal)
            put("startDate", customer.startDate)
            put("days", customer.days)
            put("months", customer.months)
            put("interest", customer.interest)
            put("total", customer.total)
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
            while (it.moveToNext()) {
                result.add(
                    Customer(
                        id = it.getInt(0),
                        name = it.getString(1),
                        phone = it.getString(2) ?: "",
                        principal = it.getDouble(3),
                        startDate = it.getLong(4),
                        days = it.getInt(5),
                        months = it.getInt(6),
                        interest = it.getDouble(7),
                        total = it.getDouble(8)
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

// DATE FUNCTIONS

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

fun calculateDays(startDate: Long, endDate: Long): Int {
    val difference = (endDate - startDate) / 86400000L

    // Inclusive calculation:
    // Same starting date = 1 day.
    return difference.toInt() + 1
}

// INTEREST CALCULATION

fun calculateInterest(
    principal: Double,
    months: Int
): Double {

    val p = BigDecimal.valueOf(principal)

    val firstMonths = minOf(months, 12)
    val extraMonths = maxOf(months - 12, 0)

    val firstInterest = p
        .multiply(BigDecimal("0.02"))
        .multiply(BigDecimal(firstMonths))

    val extraInterest = p
        .multiply(BigDecimal("0.0225"))
        .multiply(BigDecimal(extraMonths))

    return firstInterest
        .add(extraInterest)
        .setScale(2, RoundingMode.HALF_UP)
        .toDouble()
}

fun money(value: Double): String {
    return "₹" + String.format(
        Locale.US,
        "%,.2f",
        value
    )
}

// APPLICATION UI

@Composable
fun GoldShopApp(db: DatabaseHelper) {

    val context = LocalContext.current

    var customerName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }

    var startDate by remember {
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

    var message by remember {
        mutableStateOf("")
    }

    fun resetCalculator() {
        customerName = ""
        phone = ""
        amount = ""
        startDate = todayMillis()
        result = null
        message = ""
    }

    Scaffold(
        containerColor = Color(0xFFF5F6FA),

        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Text(
                    text = "KRISHNA GOLD SHOP",
                    color = Navy,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "INTEREST CALCULATOR",
                    color = Gold,
                    fontWeight = FontWeight.Bold
                )
            }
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

            // HISTORY BUTTON

            Button(
                onClick = {
                    showHistory = !showHistory
                    message = ""
                    if (showHistory) {
                        history = db.getCustomers()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Navy
                )
            ) {
                Text(
                    if (showHistory)
                        "BACK TO CALCULATOR"
                    else
                        "CUSTOMER HISTORY"
                )
            }

            if (showHistory) {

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
                                customer.name,
                                fontWeight = FontWeight.Bold,
                                color = Navy
                            )

                            Text("Mobile: ${customer.phone}")
                            Text("Principal: ${money(customer.principal)}")
                            Text("Start Date: ${formatDate(customer.startDate)}")
                            Text("Days: ${customer.days}")
                            Text("Months: ${customer.months}")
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

                Text(
                    "CUSTOMER DETAILS",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        customerName = it
                        result = null
                    },
                    label = { Text("Customer Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = {
                        if (
                            it.length <= 10 &&
                            it.all { ch -> ch.isDigit() }
                        ) {
                            phone = it
                            result = null
                        }
                    },
                    label = { Text("Mobile Number") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it
                        result = null
                    },
                    label = { Text("Principal Amount (₹)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // STARTING DATE

                OutlinedButton(
                    onClick = {

                        val calendar = Calendar.getInstance()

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

                        ).apply {
                            datePicker.maxDate = todayMillis()
                        }.show()
                    },

                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "LOAN START DATE: ${formatDate(startDate)}"
                    )
                }

                // INTEREST RULES

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFE8EDF5)
                    )
                ) {

                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement =
                            Arrangement.spacedBy(5.dp)
                    ) {

                        Text(
                            "INTEREST RULES",
                            fontWeight = FontWeight.Bold,
                            color = Navy
                        )

                        Text("First 12 months: 2% per month")
                        Text("After 12 months: 2.25% per month")
                        Text("Every started 30 days = 1 month")
                    }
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
                        val today = todayMillis()

                        when {

                            customerName.isBlank() -> {
                                message = "Please enter customer name"
                            }

                            phone.isNotBlank() && phone.length != 10 -> {
                                message = "Enter a valid 10-digit mobile number"
                            }

                            principal == null ||
                                    !principal.isFinite() ||
                                    principal <= 0 -> {

                                message = "Enter a valid principal amount"
                            }

                            startDate > today -> {
                                message = "Starting date cannot be in future"
                            }

                            else -> {

                                val days = calculateDays(
                                    startDate,
                                    today
                                )

                                val months = (days + 29) / 30

                                val interest = calculateInterest(
                                    principal,
                                    months
                                )

                                result = Customer(
                                    id = 0,
                                    name = customerName.trim(),
                                    phone = phone,
                                    principal = principal,
                                    startDate = startDate,
                                    days = days,
                                    months = months,
                                    interest = interest,
                                    total = principal + interest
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
                            Text("Customer: ${customer.name}")
                            Text("Mobile: ${customer.phone}")
                            Text("Principal: ${money(customer.principal)}")
                            Text("Start Date: ${formatDate(customer.startDate)}")
                            Text("Total Days: ${customer.days}")
                            Text("Calculated Months: ${customer.months}")

                            HorizontalDivider()

                            Text(
                                "First 12 months @ 2%: ${
                                    money(
                                        customer.principal *
                                                minOf(customer.months, 12) *
                                                0.02
                                    )
                                }"
                            )

                            Text(
                                "Additional months @ 2.25%: ${
                                    money(
                                        customer.principal *
                                                maxOf(customer.months - 12, 0) *
                                                0.0225
                                    )
                                }"
                            )

                            HorizontalDivider()

                            Text(
                                "TOTAL INTEREST: ${money(customer.interest)}",
                                color = Color(0xFF16804A),
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "TOTAL PAYABLE: ${money(customer.total)}",
                                color = Navy,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )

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
