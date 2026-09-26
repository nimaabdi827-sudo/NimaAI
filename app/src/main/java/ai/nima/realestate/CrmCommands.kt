package ai.nima.realestate

/** Deterministic Persian CRM commands, independent of an AI subscription. */
object CrmCommands {
    fun run(input: String, data: CrmData): String? {
        val q = input.trim().replace('ي', 'ی').replace('ك', 'ک')
        if (q.isBlank()) return "فرمان را بنویس یا با میکروفون بگو."
        val normalized = q.replace(Regex("[۰-۹]")) { "۰۱۲۳۴۵۶۷۸۹".indexOf(it.value[0]).toString() }
        if (normalized.contains("چند تا") || normalized.contains("تعداد") || normalized.contains("آمار")) {
            return "${data.properties.size} فایل زمین، ${data.clients.size} مشتری و ${data.followUps.count { !it.done }} پیگیری باز داری."
        }
        if (normalized.contains("پیگیری") && (normalized.contains("امروز") || normalized.contains("باز") || normalized.contains("نشده"))) {
            val items = data.followUps.filter { !it.done && (normalized.contains("امروز").not() || it.dueAt <= System.currentTimeMillis() + 86_400_000) }
            return if (items.isEmpty()) "پیگیری بازی پیدا نشد." else items.take(10).joinToString("\n") { "• ${it.note}" }
        }
        if (normalized.contains("مشتری") && (normalized.contains("پیدا") || normalized.contains("جست") || normalized.contains("نشان"))) {
            val term = normalized.substringAfter("مشتری").replace(Regex("^(رو|را|به نام|پیدا کن|جستجو کن|نشان بده)\\s*"), "").replace(Regex("\\s+(را|رو)?\\s*(پیدا کن|جستجو کن|نشان بده)$"), "").trim()
            val matches = data.clients.filter { it.name.contains(term, true) || it.phone.contains(term) }
            return if (term.isBlank()) "بعد از «مشتری»، نام یا شماره را بگو." else if (matches.isEmpty()) "مشتری «$term» پیدا نشد." else matches.take(10).joinToString("\n") { "• ${it.name} | ${it.phone} | ${it.desiredDistrict}" }
        }
        if ((normalized.contains("زمین") || normalized.contains("فایل")) && (normalized.contains("پیدا") || normalized.contains("جست") || normalized.contains("نشان"))) {
            val term = normalized.substringAfter(when { normalized.contains("زمین") -> "زمین"; else -> "فایل" })
                .replace(Regex("^(های|ها|در|تو|رو|را|پیدا کن|جستجو کن|نشان بده)\\s*"), "").replace(Regex("\\s+(را|رو)?\\s*(پیدا کن|جستجو کن|نشان بده)$"), "").trim()
            val matches = data.properties.filter { it.title.contains(term, true) || it.district.contains(term, true) || it.area.contains(term) || it.description.contains(term, true) }
            return if (term.isBlank()) "بعد از «زمین»، منطقه، نام یا متراژ را بگو." else if (matches.isEmpty()) "فایل زمینی برای «$term» پیدا نشد." else matches.take(10).joinToString("\n") { "• ${it.title} | ${it.district} | ${it.area} متر | ${it.price}" }
        }
        return null
    }
}
