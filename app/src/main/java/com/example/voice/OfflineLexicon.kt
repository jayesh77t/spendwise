package com.example.voice

import com.example.data.local.SpokenLang
import com.example.data.local.TransactionType
import java.util.concurrent.ConcurrentHashMap

data class LexiconEntry(
    val tokens: List<String>,
    val englishLabel: String,
    val categoryId: String,
    val subcategory: String = "",
    val suggestedType: String = TransactionType.EXPENSE,
)

object OfflineLexicon {

    private val devanagariDigits = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9',
    )

    fun normalizeDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            append(devanagariDigits[ch] ?: ch)
        }
    }

    private val marathiMarkers = listOf(
        "केले", "केला", "केली", "दिले", "दिला", "दिली", "मिळाले", "मिळाली", "भेटले", "घेतले",
        "घेतला", "घेतली", "भाजी", "जेवण", "जेवणासाठी", "नाश्ता", "चहा", "पगार", "आणि", "म्हणजे",
        "माझ्या", "मी", "आत्ता", "काल", "परवा", "उद्या", "रोख", "खर्च", "पाहिजे", "करा", "भरले",
        "भरला", "भाडे", "वीज", "किराणा", "औषध", "प्रवास", "रिक्षा", "साहित्य", "वस्तू", "ने",
        "साठी", "पासून", "मध्ये", "झाले", "झाला", "नाही", "खरेदी", "वाटप", "कमाई", "बचत",
        "jevan", "bhaji", "pagar", "aani", "rokh", "bharle", "ghatle", "ghetle", "kele", "dile", "milale",
        "sathi", "vyavahar", "kharch kele", "udya", "parva", "doodh", "vij", "chaha", "bhade",
    )

    private val hindiMarkers = listOf(
        "किया", "किये", "किए", "दिया", "दिए", "दिये", "मिला", "मिली", "मिले", "पाया", "खरीदा",
        "खरीदी", "खरीदे", "सब्जी", "खाना", "खाने", "नाश्ता", "चाय", "वेतन", "सैलरी", "तन्ख्वाह",
        "और", "मैंने", "मेरा", "मेरे", "कल", "परसों", "आज", "नकद", "नगद", "खर्च", "दिए", "भरा",
        "भरे", "किराया", "बिजली", "दवाई", "दवा", "रिक्शा", "पेट्रोल", "के लिए", "में", "से", "को",
        "हुआ", "हुए", "नहीं", "कमाया", "बचत", "बाजार", "राशन", "दूध", "किराना", "खरीदारी", "पैसे",
        "kharcha", "kharch kiya", "diya", "diye", "liya", "mila", "sabzi", "khana", "chai", "dawai",
        "kiraya", "bijli", "aur", "maine", "nagad", "tankhwah", "ke liye", "bhar diya", "parso",
    )

    private val phraseRegexCache = ConcurrentHashMap<String, Regex>()

    private fun wholePhraseRegex(phrase: String): Regex {
        val key = phrase.trim().lowercase()
        return phraseRegexCache.getOrPut(key) {
            val escaped = Regex.escape(key)
            val boundary = """(?<![\p{L}\p{M}\p{N}])""" + escaped + """(?![\p{L}\p{M}\p{N}])"""
            Regex(boundary, RegexOption.IGNORE_CASE)
        }
    }

    private fun containsWholePhrase(text: String, phrase: String): Boolean {
        val trimmed = phrase.trim()
        if (trimmed.isEmpty() || !text.contains(trimmed, ignoreCase = true)) return false
        return wholePhraseRegex(trimmed).containsMatchIn(text)
    }

    fun replaceWholePhrase(text: String, phrase: String, replacement: String): String {
        val trimmed = phrase.trim()
        if (trimmed.isEmpty() || !text.contains(trimmed, ignoreCase = true)) return text
        return wholePhraseRegex(trimmed).replace(text, replacement)
    }

    private val marathiMarkersLower: List<String> by lazy { marathiMarkers.map { it.lowercase() } }
    private val hindiMarkersLower: List<String> by lazy { hindiMarkers.map { it.lowercase() } }
    private val devanagariLexiconTokens: List<Pair<String, String>> by lazy {
        buildList {
            for (entry in itemLexicon) {
                val enLabel = " ${entry.englishLabel.lowercase()} "
                for (token in entry.tokens) {
                    if (token.any { it in '\u0900'..'\u097F' }) {
                        add(token to enLabel)
                    }
                }
            }
        }
    }
    private val multiSpaceRegex = Regex("""\s+""")

    fun detectLanguage(rawText: String): String {
        val lower = rawText.lowercase()
        val hasDevanagari = rawText.any { it in '\u0900'..'\u097F' }
        val mrScore = marathiMarkersLower.count { containsWholePhrase(lower, it) }
        val hiScore = hindiMarkersLower.count { containsWholePhrase(lower, it) }
        return when {
            mrScore > hiScore && mrScore > 0 -> SpokenLang.MARATHI
            hiScore > mrScore && hiScore > 0 -> SpokenLang.HINDI
            hasDevanagari && (lower.contains("ळ") || lower.contains("साठी") || containsWholePhrase(lower, "आणि")) -> SpokenLang.MARATHI
            hasDevanagari -> SpokenLang.HINDI
            else -> SpokenLang.ENGLISH
        }
    }

    /** Multi-word & compound spoken Indian numeric phrases converted to digits before regex extraction. */
    val spokenNumberPhrases: List<Pair<String, String>> = listOf(
        "डेढ़ हजार" to "1500", "दीड हजार" to "1500", "dedh hazaar" to "1500", "dedh hajar" to "1500",
        "ढाई हजार" to "2500", "अडीच हजार" to "2500", "dhai hazaar" to "2500", "adich hajar" to "2500",
        "डेढ़ सौ" to "150", "दीडशे" to "150", "dedh sau" to "150", "didshe" to "150",
        "ढाई सौ" to "250", "अडीचशे" to "250", "dhai sau" to "250", "adichshe" to "250",
        "सवा सौ" to "125", "सव्वाशे" to "125", "sava sau" to "125",
        "साढ़े तीन सौ" to "350", "साडेतीनशे" to "350",
        "साढ़े चार सौ" to "450", "साडेचारशे" to "450",
        "पाचशे" to "500", "पांच सौ" to "500", "paach sau" to "500", "pachshe" to "500",
        "दोनशे" to "200", "दो सौ" to "200", "donshe" to "200", "do sau" to "200",
        "तीनशे" to "300", "तीन सौ" to "300", "tinshe" to "300", "teen sau" to "300",
        "चारशे" to "400", "चार सौ" to "400", "charshe" to "400", "char sau" to "400",
        "सहाशे" to "600", "छह सौ" to "600", "सातशे" to "700", "सात सौ" to "700",
        "आठशे" to "800", "आठ सौ" to "800", "नऊशे" to "900", "नौ सौ" to "900",
        "शंभर" to "100", "एक सौ" to "100", "एकशे" to "100", "सौ" to "100", "ek sau" to "100", "shambhar" to "100",
        "एक हजार" to "1000", "हजार" to "1000", "ek hazaar" to "1000", "hazaar" to "1000", "hajar" to "1000",
        "पन्नास" to "50", "पचास" to "50", "pannas" to "50", "pachas" to "50",
        "वीस" to "20", "बीस" to "20", "दहा" to "10", "दस" to "10",
        "तीस" to "30", "चाळीस" to "40", "चालीस" to "40", "साठ" to "60", "सत्तर" to "70", "ऐंशी" to "80", "अस्सी" to "80", "नव्वद" to "90", "नब्बे" to "90",
        "दोन हजार" to "2000", "दो हजार" to "2000", "तीन हजार" to "3000", "पाच हजार" to "5000", "पांच हजार" to "5000",
        "दहा हजार" to "10000", "दस हजार" to "10000", "पंचवीस हजार" to "25000", "पच्चीस हजार" to "25000",
    )

    val itemLexicon: List<LexiconEntry> = listOf(
        // Food & Dining
        LexiconEntry(listOf("lunch", "दोपहर का खाना", "दुपारचे जेवण", "दुपारचे", "जेवण", "जेवणासाठी", "jevan", "khana", "खाना", "खाने", "भोजन", "थाली", "thali", "tiffin", "टिफिन"), "Lunch", "cat_food", "Restaurants"),
        LexiconEntry(listOf("dinner", "रात का खाना", "रात्रीचे जेवण", "रात्रीचे", "डिनर"), "Dinner", "cat_food", "Restaurants"),
        LexiconEntry(listOf("breakfast", "नाश्ता", "नाष्टा", "nashta", "poha", "पोहे", "पोहा", "idli", "इडली", "dosa", "डोसा", "upma", "उत्तपा", "samosa", "समोसा", "vada pav", "वडापाव", "misal", "मिसळ"), "Breakfast", "cat_food", "Restaurants"),
        LexiconEntry(listOf("restaurant", "रेस्टोरेंट", "रेस्टॉरंट", "होटल", "हॉटेल", "hotel", "dhaba", "ढाबा", "cafe", "कॅफे", "कैफे", "pizza", "पिझ्झा", "burger", "बर्गर", "biryani", "बिरयानी", "swiggy", "zomato"), "Restaurant meal", "cat_food", "Restaurants"),
        LexiconEntry(listOf("coffee", "कॉफी", "कॅफेटेरिया"), "Coffee", "cat_food", "Coffee"),
        LexiconEntry(listOf("tea", "चाय", "चहा", "chai", "chaha", "snacks", "स्नॅक्स", "बिस्किट", "biscuit", "pav", "ब्रेड", "bread"), "Tea & snacks", "cat_food", "Tea & Snacks"),
        LexiconEntry(listOf("juice", "ज्यूस", "जूस", "ice cream", "आइसक्रीम", "sweet", "मिठाई", "mithai", "cake", "केक", "water bottle", "पाण्याची बाटली", "पानी की बोतल"), "Snacks & drinks", "cat_food", "Delivery"),

        // Groceries
        LexiconEntry(listOf("vegetables", "vegetable", "sabzi", "sabji", "सब्जी", "सब्जियां", "भाजी", "भाजीपाला", "bhaji", "bhajipala", "potato", "बटाटा", "आलू", "onion", "कांदा", "प्याज", "tomato", "टोमॅटो", "टमाटर"), "Vegetables", "cat_groceries", "Vegetables"),
        LexiconEntry(listOf("milk", "दूध", "doodh", "dudh", "paneer", "पनीर", "curd", "दही", "dahi", "butter", "लोणी", "मक्खन", "cheese", "चीज", "eggs", "अंडे", "अंडी"), "Milk & dairy", "cat_groceries", "Milk & Dairy"),
        LexiconEntry(listOf("fruits", "fruit", "फल", "फळे", "fale", "apple", "सफरचंद", "सेब", "banana", "केळी", "केला", "mango", "आंबा", "आम"), "Fruits", "cat_groceries", "Fruits"),
        LexiconEntry(listOf("groceries", "grocery", "kirana", "किराणा", "किराना", "राशन", "ration", "supermarket", "dmart", "डीमार्ट", "rice", "तांदूळ", "चावल", "wheat", "गहू", "आटा", "atta", "oil", "तेल", "sugar", "साखर", "चीनी", "dal", "डाळ", "दाल", "blinkit", "zepto", "instamart"), "Groceries", "cat_groceries", "Staples"),

        // Transportation
        LexiconEntry(listOf("petrol", "diesel", "fuel", "gas", "पेट्रोल", "डिझेल", "डीजल", "इंधन", "ईंधन", "cng"), "Fuel", "cat_transport", "Fuel"),
        LexiconEntry(listOf("auto", "rickshaw", "cab", "taxi", "uber", "ola", "rapido", "रिक्षा", "रिक्शा", "ऑटो", "टॅक्सी", "टैक्सी", "कॅब"), "Auto / Taxi", "cat_transport", "Taxi & Auto"),
        LexiconEntry(listOf("bus", "बस", "ticket", "तिकीट", "टिकट", "travel", "प्रवास", "यात्रा"), "Bus ticket", "cat_transport", "Bus"),
        LexiconEntry(listOf("train", "metro", "रेल्वे", "रेलवे", "ट्रेन", "मेट्रो", "local", "लोकल", "flight", "फ्लाइट"), "Train / Metro", "cat_transport", "Train & Metro"),
        LexiconEntry(listOf("parking", "पार्किंग", "toll", "टोल", "service", "सर्विसिंग", "repair", "दुरुस्ती", "मरम्मत", "puncture", "पंक्चर"), "Parking & vehicle", "cat_transport", "Parking"),

        // Housing & Bills
        LexiconEntry(listOf("rent", "भाडे", "भाडं", "किराया", "bhade", "kiraya", "room rent", "house rent", "घरभाडे"), "Rent", "cat_housing", "Rent"),
        LexiconEntry(listOf("electricity", "light bill", "vij bill", "वीज बिल", "वीजबिल", "बिजली बिल", "बिजली", "लाईट बिल", "लाइट बिल", "mseb", "mahavitaran"), "Electricity bill", "cat_housing", "Electricity"),
        LexiconEntry(listOf("water bill", "पाणी बिल", "पाण्याचे बिल", "पानी बिल"), "Water bill", "cat_housing", "Water"),
        LexiconEntry(listOf("internet", "wifi", "broadband", "इंटरनेट", "वायफाय", "वाईफाई", "recharge", "रिचार्ज", "mobile bill", "मोबाईल बिल", "मोबाइल बिल", "phone bill", "jio", "airtel", "vi"), "Internet & mobile bill", "cat_housing", "Internet"),
        LexiconEntry(listOf("cylinder", "lpg", "गॅस सिलेंडर", "गैस सिलेंडर", "गॅस", "maintenance", "मेंटेनन्स", "सोसायटी"), "Gas & maintenance", "cat_housing", "Maintenance"),

        // Healthcare
        LexiconEntry(listOf("medicine", "medicines", "tablet", "medical", "pharmacy", "दवा", "दवाई", "दवाइयां", "औषध", "औषधे", "मेडिकल", "गोळ्या", "dawa", "dawai", "aushadh"), "Medicines", "cat_health", "Medicines"),
        LexiconEntry(listOf("doctor", "hospital", "clinic", "checkup", "डॉक्टर", "दवाखाना", "हॉस्पिटल", "अस्पताल", "तपासणी", "जांच", "test", "lab"), "Doctor / Medical", "cat_health", "Doctor"),
        LexiconEntry(listOf("insurance", "विमा", "बीमा", "premium", "प्रीमियम"), "Insurance", "cat_health", "Insurance"),

        // Shopping
        LexiconEntry(listOf("clothes", "shirt", "tshirt", "jeans", "saree", "dress", "कपडे", "कपड़े", "शर्ट", "जीन्स", "साडी", "साड़ी", "shoes", "बूट", "जूते", "चप्पल"), "Clothing", "cat_shopping", "Clothing"),
        LexiconEntry(listOf("electronics", "phone", "mobile", "laptop", "charger", "headphones", "इलेक्ट्रॉनिक्स", "चार्जर", "हेडफोन", "मोबाईल"), "Electronics", "cat_shopping", "Electronics"),
        LexiconEntry(listOf("shopping", "खरेदी", "खरीदारी", "amazon", "flipkart", "myntra", "meesho", "mall", "मॉल", "वस्तू", "सामान", "gift", "गिफ्ट", "भेट"), "Shopping", "cat_shopping", "Household"),

        // Education
        LexiconEntry(listOf("books", "book", "notebook", "पुस्तक", "पुस्तके", "किताब", "किताबें", "वही", "pen", "पेन", "stationery"), "Books & stationery", "cat_education", "Books"),
        LexiconEntry(listOf("fees", "fee", "tuition", "course", "class", "school", "college", "फी", "फीस", "ट्यूशन", "क्लास", "कोर्स", "शाळा", "कॉलेज", "exam"), "Education fees", "cat_education", "Tuition"),

        // Entertainment
        LexiconEntry(listOf("movie", "movies", "cinema", "चित्रपट", "सिनेमा", "पिक्चर", "मूवी", "netflix", "hotstar", "spotify", "prime", "youtube", "subscription", "सबस्क्रिप्शन", "game", "गेम", "gym", "जिम"), "Entertainment", "cat_entertainment", "Movies"),

        // Income entries
        LexiconEntry(listOf("salary", "पगार", "वेतन", "सैलरी", "तन्ख्वाह", "pagar", "vetan", "tankhwah"), "Salary", "cat_salary", "Monthly Salary", TransactionType.INCOME),
        LexiconEntry(listOf("freelance", "project", "फ्रीलांस", "फ्रीलान्स", "प्रोजेक्ट", "प्रकल्प", "client payment"), "Freelance income", "cat_freelance", "Projects", TransactionType.INCOME),
        LexiconEntry(listOf("business", "profit", "sales", "व्यवसाय", "व्यापार", "धंदा", "नफा", "विक्री", "बिक्री"), "Business income", "cat_business", "Sales", TransactionType.INCOME),
        LexiconEntry(listOf("dividend", "interest", "व्याज", "ब्याज", "डिव्हिडंड", "लाभांश"), "Interest / Dividend", "cat_investment", "Interest", TransactionType.INCOME),
        LexiconEntry(listOf("cashback", "कॅशबॅक", "कैशबैक", "bonus", "बोनस", "prize", "बक्षीस", "इनाम"), "Cashback / Bonus", "cat_cashback", "Cashback", TransactionType.INCOME),

        // Refund / Adjustment
        LexiconEntry(listOf("refund", "परतावा", "रिफंड", "वापस मिला", "परत मिळाले"), "Refund", "cat_other", "Miscellaneous", TransactionType.REFUND),
    )

    val paymentMethodPatterns: List<Pair<List<String>, String>> = listOf(
        listOf("gpay", "google pay", "phonepe", "paytm", "bhim", "upi", "यूपीआय", "यूपीआई", "फोनपे", "गुगल पे", "गूगल पे", "पेटीएम") to "UPI",
        listOf("credit card", "क्रेडिट कार्ड", "credit") to "Credit Card",
        listOf("debit card", "डेबिट कार्ड", "atm", "एटीएम", "card", "कार्ड") to "Debit Card",
        listOf("cash", "नगद", "नकद", "रोख", "रोख रक्कम", "कैश", "nagad", "rokh") to "Cash",
        listOf("net banking", "neft", "imps", "rtgs", "bank transfer", "बँक", "बैंक", "खात्यातून", "खाते में") to "Bank Transfer",
        listOf("wallet", "वॉलेट") to "Digital Wallet",
    )

    val incomeKeywords = listOf(
        "received", "earned", "salary", "credited", "income", "got paid", "bonus", "dividend",
        "मिळाले", "मिळाली", "मिळाला", "भेटले", "आले", "जमा", "पगार", "कमावले", "उत्पन्न", "आली",
        "मिला", "मिली", "मिले", "आया", "आयी", "आए", "कमाया", "वेतन", "सैलरी", "तन्ख्वाह", "प्राप्त",
        "milale", "mila", "mili", "aaya", "credited", "jama", "pagar",
    )

    val refundKeywords = listOf("refund", "परतावा", "रिफंड", "वापस मिला", "वापसी", "परत मिळाले", "cashback returned")

    val transferKeywords = listOf(
        "transferred", "transfer", "moved to savings", "sent to savings", "ट्रान्सफर", "ट्रांसफर", "बचत खात्यात", "बचत खाते में",
    )

    val correctionKeywords = listOf(
        "actually", "make that", "change to", "change amount", "instead", "sorry",
        "नाही", "नहीं", "बदला", "बदलो", "करा", "करो", "एवजी", "की जगह", "माफ",
    )

    val clauseSplitRegex = Regex(
        pattern = """\s+(?:and|also|plus|aur|aani|ani|और|आणि|तथा|व)\s+|[,;]+""",
        option = RegexOption.IGNORE_CASE,
    )

    /** Lightweight zero-download phrase translator for common Hindi/Marathi words into English. */
    fun fallbackTranslateToEnglish(text: String): String {
        var result = normalizeDigits(text)
        spokenNumberPhrases.forEach { (k, v) ->
            result = replaceWholePhrase(result, k, " $v ")
        }
        val replacements = listOf(
            "मी आज" to "Today I",
            "आज मी" to "Today I",
            "आज" to "today",
            "काल" to "yesterday",
            "कल" to "yesterday",
            "परवा" to "day before yesterday",
            "परसों" to "day before yesterday",
            "उद्या" to "tomorrow",
            "रुपये खर्च केले" to "rupees spent",
            "रुपये दिले" to "rupees paid",
            "रुपये दिए" to "rupees paid",
            "रुपये खर्च किए" to "rupees spent",
            "रुपये खर्च किया" to "rupees spent",
            "रुपये मिळाले" to "rupees received",
            "रुपये मिले" to "rupees received",
            "रुपये" to "rupees",
            "रुपया" to "rupees",
            "रु." to "rupees",
            "₹" to "rupees ",
            "खर्च केले" to "spent",
            "खर्च किए" to "spent",
            "खर्च किया" to "spent",
            "खर्च" to "spent",
            "घेतले" to "bought",
            "खरीदा" to "bought",
            "दिला" to "paid",
            "दिले" to "paid",
            "दिया" to "paid",
            "दिए" to "paid",
            "भरले" to "paid",
            "भरला" to "paid",
            "मिळाले" to "received",
            "मिले" to "received",
            "मिला" to "received",
            "आणि" to "and",
            "और" to "and",
            "रोख" to "cash",
            "नकद" to "cash",
            "नगद" to "cash",
            "ने" to "using",
            "से" to "using",
            "साठी" to "for",
            "के लिए" to "for",
        )
        for ((src, dst) in replacements) {
            result = if (src == "₹" || src == "रु.") {
                result.replace(src, " $dst ", ignoreCase = true)
            } else {
                replaceWholePhrase(result, src, " $dst ")
            }
        }
        if (result.any { it in '\u0900'..'\u097F' }) {
            for ((token, replacement) in devanagariLexiconTokens) {
                if (result.contains(token)) {
                    result = replaceWholePhrase(result, token, replacement)
                }
            }
        }
        return result.replace(multiSpaceRegex, " ").trim()
    }
}
