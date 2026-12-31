package com.stepplayer.turbo

import android.content.Context
import android.content.res.Resources
import kotlin.random.Random

/** أشكال الإعلانات العشرون: الألوان والأيقونة ونوع الحركة والنصوص بالعربية والإنجليزية. */
class AdCreative private constructor(private val index: Int, val arabic: Boolean) {

    class Palette(val main: Int, val second: Int, val onButton: Int)

    val palette = PALETTES[index % PALETTES.size]
    val icon = index % AdArt.ICONS
    /** النصف "فيديو" (حلقات وشرارات) والنصف الآخر لمعة ونبض على الزر. */
    val video = index % 2 == 1
    val frame = index % 3

    private val texts = (if (arabic) ARABIC else ENGLISH)[index]

    val title: String
        get() {
            val custom = AdConfig.current.let { if (arabic) it.arabicTitle else it.englishTitle }
            return custom.ifEmpty { texts.first }
        }
    val subtitle = texts.second
    val button = (if (arabic) BUTTONS_AR else BUTTONS_EN).let { it[index % it.size] }
    val label = if (arabic) "إعلان • AD" else "Sponsored • AD"
    val hint = if (arabic) "يفتح رابطاً خارجياً في المتصفح" else "Opens an external link in your browser"

    companion object {
        const val COUNT = 20

        private val PALETTES = listOf(
            Palette(0xFFFFB300.toInt(), 0xFFDC143C.toInt(), 0xFF1A0F00.toInt()), // ذهبي وقرمزي
            Palette(0xFF00E5FF.toInt(), 0xFFFFB300.toInt(), 0xFF001A1F.toInt()), // سماوي وذهبي
            Palette(0xFF00E58A.toInt(), 0xFFFFD54A.toInt(), 0xFF00180E.toInt()), // زمردي وذهبي
            Palette(0xFFB44CFF.toInt(), 0xFFFF8C1A.toInt(), 0xFFFFFFFF.toInt())  // بنفسجي وبرتقالي
        )

        private val BUTTONS_AR = listOf("اكتشف الآن ⚡", "شاهد العرض 🔥", "زيارة الرابط 🚀", "ألقِ نظرة ✨", "افتح الرابط ↗")
        private val BUTTONS_EN = listOf("Discover ⚡", "View Offer 🔥", "Visit Link 🚀", "Take a Look ✨", "Open Link ↗")

        private val ARABIC = listOf(
            "عرض من أحد الرعاة" to "اضغط لتتعرف على ما يقدمه",
            "فضولك يناديك؟" to "محتوى ممول ينتظر نظرتك",
            "استراحة بين المباريات" to "تصفح إعلاناً من شركائنا",
            "جرّب شيئاً مختلفاً" to "رابط برعاية المعلنين",
            "ادعم Step Player" to "زيارتك للإعلان تساعد التطبيق على الاستمرار",
            "ماذا لدى الراعي؟" to "الجواب على بعد ضغطة",
            "وقت مستقطع!" to "ألقِ نظرة على العرض الممول",
            "للاعبين الفضوليين" to "اكتشف صفحة أحد معلنينا",
            "محتوى ممول جديد" to "استكشفه إن أحببت",
            "بوابة خارجية" to "تنقلك إلى موقع المعلن",
            "لحظة من فضلك" to "هذا الإعلان يبقي التطبيق مجانياً",
            "هل ترى هذا؟" to "إعلان من شركائنا يستحق نظرة",
            "خطوة نحو الجديد" to "تعرّف على عرض المعلن",
            "طاقة إضافية للتطبيق" to "بزيارتك للراعي تدعم التطوير",
            "رابط اليوم" to "محتوى يقدمه أحد المعلنين",
            "انطلق واستكشف" to "صفحة ممولة خارج التطبيق",
            "من رعاتنا" to "اضغط الزر لفتح صفحتهم",
            "شيء للتصفح" to "إعلان ممول يفتح في المتصفح",
            "بعد التحسين.. نظرة؟" to "عرض من أحد شركائنا",
            "شكراً لأنك معنا" to "هذه مساحة إعلانية تدعم التطبيق"
        )
        private val ENGLISH = listOf(
            "A Sponsor Offer" to "Tap to see what they offer",
            "Feeling Curious?" to "Sponsored content is waiting",
            "Break Between Matches" to "Browse an ad from our partners",
            "Try Something Different" to "A link from our advertisers",
            "Support Step Player" to "Visiting the ad helps keep the app going",
            "What's the Sponsor Up To?" to "One tap to find out",
            "Time Out!" to "Take a look at the sponsored offer",
            "For Curious Gamers" to "Check out an advertiser's page",
            "New Sponsored Content" to "Explore it if you like",
            "External Portal" to "Takes you to the advertiser's site",
            "One Moment" to "This ad keeps the app free",
            "Seen This?" to "A partner ad worth a glance",
            "Step Into Something New" to "Meet the advertiser's offer",
            "Power Up the App" to "Visiting our sponsor supports development",
            "Today's Link" to "Presented by an advertiser",
            "Go Explore" to "A sponsored page outside the app",
            "From Our Sponsors" to "Press the button to open their page",
            "Something to Browse" to "A sponsored ad opens in your browser",
            "Boost Done. Peek?" to "An offer from one of our partners",
            "Thanks for Being Here" to "This ad space supports the app"
        )

        /** لغة التطبيق إن اختارها المستخدم من زر AR|EN، وإلا لغة الجهاز. */
        fun isArabic(context: Context): Boolean {
            val prefs = Prefs.get(context)
            val code = if (prefs.contains("lang")) Lang.code(context)
            else Resources.getSystem().configuration.locales[0].language
            return code == "ar"
        }

        private val bags = mutableMapOf<String, MutableList<Int>>()

        /** عشوائي دون تكرار حتى تمر الأشكال العشرون كلها. */
        fun next(context: Context, slot: String): AdCreative {
            val bag = bags.getOrPut(slot) { mutableListOf() }
            if (bag.isEmpty()) bag.addAll((0 until COUNT).shuffled(Random(System.nanoTime())))
            return AdCreative(bag.removeAt(bag.lastIndex), isArabic(context))
        }
    }
}
