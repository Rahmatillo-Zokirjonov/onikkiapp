package com.onikki.app.domain.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankSmsDeclinedTest {
    @Test
    fun realDeclinedPurchaseIsNotAnExpense() {
        // The user's real SMS: refused for lack of funds, yet it carries "-5.60 USD".
        val sms = "OTKAZANO.NEDOSTATOCHN O SREDSTV Virtual VE *60: 26-11-27 15:13 purchase ANTHROPIC>+141523605 -5.60 USD. Avail: 5.49 USD"
        val parsed = BankSmsParser.parse(sms)!!
        assertTrue(parsed.isDeclined)
        assertEquals("mablag' yetarli emas", parsed.declined)
        assertFalse(parsed.isCancellation)
        assertEquals(5.60, parsed.amount, 0.001)
    }

    @Test
    fun otherFailureWordings() {
        listOf(
            "Declined authorization for card Virtual VE *60: 26-11-27 15:13 purchase NETFLIX.COM -9.99 USD. Avail: 1.62 USD",
            "Operation unsuccessful card *1234 oplata 50 000 UZS",
            "ОТКАЗАНО: недостаточно средств. Карта *1234 Покупка 120 000 UZS",
            "Karta *0365: to'lov amalga oshmadi. Miqdor: 30000.00 UZS",
            "Karta ***0365. Mablag' yetarli emas. To'lov 45000 UZS",
            "Pokupka 80 000 UZS karta *1234 Neverniy PIN. nevernyy PIN",
            "Prevyshen limit. Oplata 2 000 000 UZS karta *9876",
            "Transaction failed: payment -15.00 USD card *60"
        ).forEach { sms ->
            assertTrue(sms, BankSmsParser.parse(sms)?.isDeclined ?: true)
        }
    }

    @Test
    fun normalOperationsAreNotDeclined() {
        listOf(
            "Successful authorization for card Virtual VE *60: 26-09-25 16:29 credit HMB TIETO FO>Andijan +6.00 USD. Avail: 6.61 USD",
            // Uzbek "o'tkazma" written without the apostrophe must not read as Russian "otkaz".
            "Kartadan otkazma: CLICK P2P, UZ,22.09.26 12:10,karta ***0365. Miqdor:30000.00 UZS Qoldiq:59205.15 UZS",
            "Kartaga o'tkazma: BEEPUL P2P, UZ,21.09.26 08:40,karta ***0365. Miqdor:80000.00 UZS Qoldiq:89205.15 UZS",
            "Pokupka: KORZINKA SUPERMARKET, Toshkent 29.09.26 14:35 karta ***1234. summa: 125 000,00 UZS, balans: 1 500 000,00 UZS"
        ).forEach { sms ->
            val p = BankSmsParser.parse(sms)!!
            assertNull(sms, p.declined)
        }
        assertNull(BankSmsParser.declineReason("Summa zablokirovana 50 000 UZS karta *1234"))
    }
}
