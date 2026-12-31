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

        private val BUTTONS_AR = listOf("اكتشف الآن ⚡", "شاهد العرض 🔥", "انطلق الآن 🚀", "ألقِ نظرة ✨", "افتح الآن 🔥")
        private val BUTTONS_EN = listOf("Discover Now ⚡", "View Offer 🔥", "Go Now 🚀", "Take a Look ✨", "Open Now 🔥")

        private val ARABIC = listOf(
            "توقّف.. شاهد هذا! 👀" to "عرض من أحد رعاتنا بانتظارك",
            "فضولك يناديك! 🔥" to "ضغطة واحدة وتعرف ما خلف الإعلان",
            "استراحة محارب ⚔️" to "تصفح عرض شركائنا بين المباريات",
            "جاهز لشيء مختلف؟ ⚡" to "اكتشف ما يقدمه المعلن",
            "ادعم فريقك التقني 💪" to "زيارتك للإعلان تبقي التطبيق مستمراً",
            "ماذا خلف البوابة؟ 🗝️" to "افتحها وشاهد صفحة الراعي",
            "وقت مستقطع! ⏱️" to "ألقِ نظرة سريعة على العرض الممول",
            "للاعبين الفضوليين فقط 🎮" to "اكتشف صفحة أحد معلنينا",
            "جديد من رعاتنا ✨" to "كن أول من يلقي نظرة",
            "بوابة إلى الخارج 🚀" to "انطلق إلى موقع المعلن",
            "لا تمرّ دون نظرة! 👁️" to "هذا الإعلان يبقي التطبيق مجانياً",
            "هل رأيت هذا؟ 🤔" to "إعلان من شركائنا يستحق لحظة",
            "خطوة نحو الجديد ⚡" to "تعرّف على عرض المعلن الآن",
            "اشحن طاقة التطبيق 🔋" to "بزيارتك للراعي تدعم التطوير",
            "رابط اليوم 🔥" to "محتوى يقدمه أحد المعلنين",
            "انطلق واستكشف! 🚀" to "صفحة ممولة على بعد ضغطة",
            "رعاتنا يحيّونك 👑" to "اضغط الزر وزر صفحتهم",
            "تصفّح شيئاً جديداً 💎" to "يفتح العرض الممول في متصفحك",
            "جولة أخيرة قبل اللعب؟ 🎯" to "عرض سريع من أحد شركائنا",
            "شكراً أيها البطل! 🏆" to "هذه المساحة الإعلانية تدعمنا"
        )
        private val ENGLISH = listOf(
            "Wait.. Check This Out! 👀" to "A sponsor offer is waiting for you",
            "Curiosity Calling! 🔥" to "One tap shows what's behind this ad",
            "Warrior's Break ⚔️" to "Browse a partner offer between matches",
            "Ready for Something New? ⚡" to "See what the advertiser has",
            "Back Your Turbo Team 💪" to "Visiting the ad keeps the app going",
            "What's Behind the Gate? 🗝️" to "Open it and see the sponsor's page",
            "Time Out! ⏱️" to "Take a quick look at this sponsored offer",
            "Curious Gamers Only 🎮" to "Check out an advertiser's page",
            "Fresh From Our Sponsors ✨" to "Be the first to take a look",
            "Portal Is Open 🚀" to "Jump to the advertiser's site",
            "Don't Scroll Past! 👁️" to "This ad keeps the app free",
            "Seen This Yet? 🤔" to "A partner ad worth a moment",
            "Level Into Something New ⚡" to "Meet the advertiser's offer",
            "Power Up the App 🔋" to "Visiting our sponsor supports development",
            "Today's Hot Link 🔥" to "Presented by an advertiser",
            "Go Explore! 🚀" to "A sponsored page, one tap away",
            "Our Sponsors Say Hi 👑" to "Press the button and visit their page",
            "Browse Something New 💎" to "The sponsored offer opens in your browser",
            "One Stop Before You Play? 🎯" to "A quick offer from a partner",
            "Thanks, Champion! 🏆" to "This ad space supports us"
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
