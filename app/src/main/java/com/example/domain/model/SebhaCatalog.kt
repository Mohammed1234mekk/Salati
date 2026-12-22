package com.example.domain.model

data class SebhaDhikrOption(
    val id: String,
    val arabicText: String,
    val shortTitle: String,
    val virtue: String,
    val defaultTarget: Int
)

object SebhaCatalog {
    val presets: List<SebhaDhikrOption> = listOf(
        SebhaDhikrOption(
            id = "subhanallah",
            arabicText = "سُبْحَانَ اللَّهِ",
            shortTitle = "سبحان الله",
            virtue = "تملأ الميزان أو ما بين السماء والأرض، وتُقال 33 مرة دبر كل صلاة.",
            defaultTarget = 33
        ),
        SebhaDhikrOption(
            id = "alhamdulillah",
            arabicText = "الْحَمْدُ لِلَّهِ",
            shortTitle = "الحمد لله",
            virtue = "أفضل الدعاء، وتملأ ما بين السماوات والأرض.",
            defaultTarget = 33
        ),
        SebhaDhikrOption(
            id = "allahuakbar",
            arabicText = "اللَّهُ أَكْبَرُ",
            shortTitle = "الله أكبر",
            virtue = "تعظيم الله جل وعلا وتمام التسبيح بعد الصلوات.",
            defaultTarget = 33
        ),
        SebhaDhikrOption(
            id = "subhan_wabihamdihi",
            arabicText = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
            shortTitle = "سبحان الله وبحمده",
            virtue = "من قالها مائة مرة حُطّت خطاياه وإن كانت مثل زبد البحر.",
            defaultTarget = 100
        ),
        SebhaDhikrOption(
            id = "subhan_azeem",
            arabicText = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
            shortTitle = "سبحان الله العظيم",
            virtue = "كلمتان خفيفتان على اللسان ثقيلتان في الميزان حبيبتان إلى الرحمن.",
            defaultTarget = 100
        ),
        SebhaDhikrOption(
            id = "istighfar",
            arabicText = "أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ وَأَتُوبُ إِلَيْهِ",
            shortTitle = "الاستغفار",
            virtue = "تفريج للهموم وسعة في الرزق ومغفرة للذنوب.",
            defaultTarget = 100
        ),
        SebhaDhikrOption(
            id = "tahlil",
            arabicText = "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",
            shortTitle = "التهليل",
            virtue = "أفضل ما قيل من الذكر، ولها فضل عظيم كعتق الرقاب والحرز من الشيطان.",
            defaultTarget = 100
        ),
        SebhaDhikrOption(
            id = "salawat",
            arabicText = "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
            shortTitle = "الصلاة على النبي",
            virtue = "من صلى عليّ صلاة صلى الله عليه بها عشراً.",
            defaultTarget = 100
        ),
        SebhaDhikrOption(
            id = "hawqala",
            arabicText = "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ",
            shortTitle = "الحوقلة",
            virtue = "كنز من كنوز الجنة وفرج عند الشدائد.",
            defaultTarget = 33
        ),
        SebhaDhikrOption(
            id = "hasbi",
            arabicText = "حَسْبِيَ اللَّهُ وَنِعْمَ الْوَكِيلُ",
            shortTitle = "حسبي الله",
            virtue = "كفاية وتوكل على الله في كل أمر.",
            defaultTarget = 33
        ),
        SebhaDhikrOption(
            id = "rabbighfirli",
            arabicText = "رَبِّ اغْفِرْ لِي وَلِوَالِدَيَّ وَلِلْمُؤْمِنِينَ",
            shortTitle = "دعاء المغفرة",
            virtue = "ذكر جامع للبر والمغفرة.",
            defaultTarget = 33
        )
    )

    val targets = listOf(33, 99, 100, 1000, 0) // 0 = open / unlimited mode
}

data class SebhaState(
    val selectedId: String = SebhaCatalog.presets.first().id,
    val customText: String? = null,
    val currentCount: Int = 0,
    val target: Int = 33,
    val totalTodayCount: Int = 0,
    val roundsCompleted: Int = 0
) {
    val activeDhikr: SebhaDhikrOption
        get() = if (!customText.isNullOrBlank()) {
            SebhaDhikrOption(
                id = "custom",
                arabicText = customText,
                shortTitle = "ذكر مخصص",
                virtue = "ذِكر مضاف بواسطتك",
                defaultTarget = target
            )
        } else {
            SebhaCatalog.presets.firstOrNull { it.id == selectedId } ?: SebhaCatalog.presets.first()
        }
}
