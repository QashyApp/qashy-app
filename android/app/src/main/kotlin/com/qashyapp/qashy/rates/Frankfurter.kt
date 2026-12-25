package com.qashyapp.qashy.rates

import java.io.IOException
import java.math.BigDecimal
import java.math.MathContext
import java.net.URL
import java.time.LocalDate
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** A rate as the service published it. [date] is the day it belongs to. */
data class Published(val date: LocalDate, val rate: BigDecimal)

/**
 * Daily rates from frankfurter.dev. Only currency codes and a date are sent: never an amount,
 * and nothing that names the app's user or their phone.
 */
object Frankfurter {
    private const val PIVOT = "EUR"
    private val CODE = Regex("[A-Z]{3}")

    /**
     * Every request is priced in euros. Asking for a pair directly loses digits when one of the
     * two is worth thousands of times less than the other.
     */
    fun url(currency: String, home: String, day: LocalDate): String {
        require(CODE.matches(currency) && CODE.matches(home))
        val quotes = listOf(currency, home).filter { it != PIVOT }.sorted().joinToString(",")
        return "https://api.frankfurter.dev/v2/rates?base=$PIVOT&quotes=$quotes&date=$day"
    }

    /** Home units for one unit of [currency], or null when the answer doesn't hold both. */
    fun parse(body: String, currency: String, home: String): Published? {
        val rows = JSONArray(body)
        val perEuro = mutableMapOf(PIVOT to BigDecimal.ONE)
        var date: LocalDate? = null
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val quote = row.getString("quote")
            val rate = row.get("rate").toString().toBigDecimal()
            if (row.getString("base") != PIVOT || rate.signum() <= 0) return null
            // The older of the two days, when they differ.
            date = minOf(date ?: LocalDate.MAX, LocalDate.parse(row.getString("date")))
            perEuro[quote] = rate
        }
        val from = perEuro[currency] ?: return null
        val to = perEuro[home] ?: return null
        return Published(date ?: return null, to.divide(from, MathContext(10)))
    }

    suspend fun fetch(currency: String, home: String, day: LocalDate): Published? = withContext(Dispatchers.IO) {
        try {
            val connection = URL(url(currency, home, day)).openConnection() as HttpsURLConnection
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.instanceFollowRedirects = false
            // Android's own default names the phone's model.
            connection.setRequestProperty("User-Agent", "Qashy")
            try {
                if (connection.responseCode != 200) return@withContext null
                parse(connection.inputStream.bufferedReader().readText(), currency, home)
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            // An answer that isn't what was asked for.
            null
        } catch (_: org.json.JSONException) {
            null
        }
    }
}
