package ai.nima.realestate

/** Offline-first generator. Online ChatGPT can replace this engine later. */
class ContentEngine {
    fun generate(command: String, b: PropertyBrief): List<Draft> {
        val place = b.district.ifBlank { "منطقه منتخب" }
        val area = b.area.ifBlank { "—" }
        val rooms = b.rooms.ifBlank { "—" }
        val price = b.price.ifBlank { "برای اطلاع تماس بگیرید" }
        val points = b.highlights.ifBlank { "نور عالی، نقشه کاربردی و دسترسی مناسب" }
        val listing = "ملک ویژه در $place\nمتراژ: $area متر | خواب: $rooms\n$points\nقیمت: $price\nبرای دریافت جزئیات و هماهنگی بازدید پیام دهید."
        val post = "فرصتی برای یک انتخاب مطمئن در $place ✨\n\n$points\n▪️ $area متر\n▪️ $rooms خواب\n▪️ $price\n\nبرای فایل کامل و بازدید، دایرکت بدهید.\n#املاک #خرید_خانه #$place"
        val story = "اسلاید ۱: فایل تازه در $place\nاسلاید ۲: $area متر | $rooms خواب\nاسلاید ۳: $points\nاسلاید ۴: برای قیمت و بازدید، پیام بدهید"
        val reel = "۰–۳ ثانیه: نمای شاخص + تیتر «فایل تازه $place»\n۳–۱۲: ورودی و نشیمن؛ متن $area متر\n۱۲–۲۱: اتاق‌ها و امکانات؛ $points\n۲۱–۲۷: بهترین نمای ملک\n۲۷–۳۰: دعوت به پیام و رزرو بازدید"
        val flow = "Create a cinematic vertical 9:16 real-estate teaser for a property in $place. Use the selected property photos as visual references. Smooth gimbal motion, realistic daylight, premium neutral color grade, elegant Persian-safe empty text areas, no invented rooms or features, 30 seconds, strong opening shot and clean CTA ending. Property facts: $area sqm, $rooms bedrooms, $points."
        return listOf(
            Draft(type = ContentType.LISTING, title = "آگهی ملک", body = listing),
            Draft(type = ContentType.POST, title = "کپشن پست", body = post),
            Draft(type = ContentType.STORY, title = "سناریوی ۴ استوری", body = story),
            Draft(type = ContentType.REEL, title = "سناریوی ریلز ۳۰ ثانیه", body = reel),
            Draft(type = ContentType.FLOW, title = "پرامپت ویدئو برای Flow", body = flow)
        )
    }
}
